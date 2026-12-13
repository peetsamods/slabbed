package com.slabbed.client;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.ParentElement;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.option.KeybindsScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.client.gui.widget.EditBoxWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.text.Text;
import com.slabbed.config.SlabbedConfig;
import org.lwjgl.glfw.GLFW;

/** Drives real screens in a disposable client, with browser and clipboard effects recorded locally. */
public final class SettingsClientProbe implements ClientModInitializer {
    private final List<String> copied = new ArrayList<>();
    private final List<URI> opened = new ArrayList<>();
    private final AtomicInteger modReads = new AtomicInteger();
    private int phase;
    private int ticks;
    private int scaleIndex;
    private int settle = 4;
    private static final int[] SCALES = {1, 2, 4};
    private static final KeyInput ACTIVATE = new KeyInput(GLFW.GLFW_KEY_ENTER, 0, 0);

    @Override
    public void onInitializeClient() {
        if (!Boolean.getBoolean("slabbed.settingsClientProbe")) return;
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (phase == 99) return;
            try {
                if (++ticks > 1000) throw new AssertionError("Settings probe timed out");
                if (!client.isFinishedLoading() || client.getOverlay() != null || --settle > 0) return;
                tick(client);
                settle = 4;
            } catch (Throwable failure) {
                failure.printStackTrace();
                System.err.println("[SETTINGS_CLIENT] RED " + failure);
                phase = 99;
                client.scheduleStop();
            }
        });
    }

    private void tick(MinecraftClient client) throws Exception {
        if (client.world != null) throw new AssertionError("This proof must run from the title without a world");
        if (phase == 0) {
            client.options.pauseOnLostFocus = false;
            client.options.getGuiScale().setValue(SCALES[scaleIndex]);
            client.onResolutionChanged();
            require(client.getWindow().getScaleFactor() == SCALES[scaleIndex], "requested scale was not applied");
            var options = new OptionsScreen(new TitleScreen(), client.options);
            client.setScreen(options);
            if (FabricLoader.getInstance().isModLoaded("modmenu")) {
                require(Screens.getButtons(options).stream().noneMatch(button -> hasLabel(button, "slabbed.settings.title")),
                        "Mod Menu should own the settings entry");
                var api = Class.forName("com.terraformersmc.modmenu.api.ModMenuApi");
                var entry = FabricLoader.getInstance().getEntrypointContainers("modmenu", api).stream()
                        .filter(container -> container.getProvider().getMetadata().getId().equals("slabbed"))
                        .findFirst().orElseThrow();
                var factory = api.getMethod("getModConfigScreenFactory").invoke(entry.getEntrypoint());
                var contract = Class.forName("com.terraformersmc.modmenu.api.ConfigScreenFactory");
                client.setScreen((Screen) contract.getMethod("create", Screen.class).invoke(factory, options));
            } else {
                press(options, "slabbed.settings.title");
            }
            phase = 1;
            return;
        }

        if (phase == 1) {
            require(client.currentScreen instanceof SlabbedSettingsScreen, "settings failed to open");
            screenshot(client, "building-scale-" + SCALES[scaleIndex]);
            if (scaleIndex == 0) {
                press(client.currentScreen, "slabbed.settings.stacking");
                press(client.currentScreen, "gui.cancel");
                require(SlabbedConfig.get().automaticSlabStacking(), "Cancel must discard placement changes");
            }
            if (++scaleIndex < SCALES.length) {
                phase = 0;
            } else {
                press(client.currentScreen, "slabbed.settings.controls");
                phase = 2;
            }
            return;
        }

        if (phase == 2) {
            require(find(client.currentScreen, ButtonWidget.class, "slabbed.settings.raise").active, "raise key shortcut");
            screenshot(client, "controls");
            press(client.currentScreen, "slabbed.settings.raise");
            require(client.currentScreen instanceof KeybindsScreen, "the shortcut must open Minecraft key bindings");
            client.currentScreen.close();
            press(client.currentScreen, "slabbed.settings.advanced");
            phase = 3;
            return;
        }

        if (phase == 3) {
            screenshot(client, "advanced");
            press(client.currentScreen, "slabbed.settings.exceptions");
            phase = 4;
            return;
        }

        if (phase == 4) {
            var search = find(client.currentScreen, TextFieldWidget.class, "slabbed.settings.search");
            search.setText("minecraft:oak_slab");
            phase = 5;
            return;
        }

        if (phase == 5) {
            require(find(client.currentScreen, ButtonWidget.class, "block.minecraft.oak_slab").active,
                    "the block-id search must find Oak Slab");
            press(client.currentScreen, "block.minecraft.oak_slab");
            phase = 6;
            return;
        }

        if (phase == 6) {
            require(find(client.currentScreen, ButtonWidget.class, "block.minecraft.oak_slab").getMessage().getString()
                    .contains(Text.translatable("slabbed.settings.chosen").getString()), "selection must update");
            screenshot(client, "exceptions");
            press(client.currentScreen, "gui.back");
            press(client.currentScreen, "slabbed.settings.about");
            phase = 7;
            return;
        }

        if (phase == 7) {
            require(client.currentScreen.getNarratedTitle().getString().contains(
                    Text.translatable("slabbed.settings.about.disclosure").getString()), "about narrative");
            screenshot(client, "about");
            client.currentScreen.keyPressed(new KeyInput(GLFW.GLFW_KEY_END, 0, 0));
            phase = 8;
            return;
        }

        if (phase == 8) {
            screenshot(client, "about-end");
            press(client.currentScreen, "slabbed.settings.building");
            phase = 9;
            return;
        }

        if (phase == 9) {
            press(client.currentScreen, "slabbed.settings.stacking");
            press(client.currentScreen, "slabbed.settings.pot_seat");
            require(SlabbedConfig.get().automaticSlabStacking(), "draft changed live placement before Done");
            phase = 10;
            return;
        }

        if (phase == 10) {
            screenshot(client, "building-edited");
            press(client.currentScreen, "gui.done");
            require(!SlabbedConfig.get().automaticSlabStacking()
                    && SlabbedConfig.get().potSeat() == SlabbedConfig.PotSeat.VANILLA_FLOAT
                    && SlabbedConfig.get().selectedBlocks().contains(net.minecraft.util.Identifier.ofVanilla("oak_slab")),
                    "Done must persist the draft and the block selection");
            client.options.getGuiScale().setValue(2);
            client.onResolutionChanged();
            client.setScreen(new SlabbedSettingsScreen());
            press(client.currentScreen, "slabbed.settings.help");
            phase = 11;
            return;
        }

        if (phase == 11) {
            screenshot(client, "help");
            Screen settings = client.currentScreen;
            press(settings, "slabbed.settings.feedback");
            require(client.currentScreen instanceof IssueReportScreen, "Help feedback button");
            var feedback = IssueReport.message(IssueReport.Kind.FEEDBACK, IssueReport.Topic.UNSPECIFIED, "", "");
            client.setScreen(new IssueReportScreen(settings, feedback, () -> {
                modReads.incrementAndGet();
                return List.of(new IssueReport.ClientMod("fixture", "1.0"));
            }, copied::add, opened::add));
            phase = 12;
            return;
        }

        if (phase == 12) {
            require(!find(client.currentScreen, ButtonWidget.class, "slabbed.report.message_review").active,
                    "incomplete feedback cannot be reviewed");
            screenshot(client, "feedback");
            find(client.currentScreen, TextFieldWidget.class, "slabbed.report.short_title").setText("Settings menu");
            find(client.currentScreen, EditBoxWidget.class, "slabbed.report.feedback").setText("Block search was easy to find.");
            press(client.currentScreen, "slabbed.report.message_review");
            require(modReads.get() == 0 && opened.isEmpty() && copied.isEmpty(), "Review must stay local");
            phase = 13;
            return;
        }

        screenshot(client, "feedback-review");
        press(client.currentScreen, "slabbed.report.message_copy_text");
        require(copied.size() == 1 && copied.getFirst().contains("[Feedback] Settings menu")
                && !copied.getFirst().contains("Fabric Loader"), "only reviewed feedback should be copied");
        press(client.currentScreen, "slabbed.report.open");
        require(opened.size() == 1 && opened.getFirst().getHost().equals("github.com"),
                "the approved browser action should open a GitHub draft");
        verifyFeatureAndBugReports(client);
        System.out.println("[SETTINGS_CLIENT] GREEN all five pages, three scales, settings saves and reviewed feedback"
                + " modmenu=" + FabricLoader.getInstance().isModLoaded("modmenu"));
        phase = 99;
        client.scheduleStop();
    }

    private void verifyFeatureAndBugReports(MinecraftClient client) throws Exception {
        var feature = new IssueReportScreen(null, IssueReport.message(
                IssueReport.Kind.FEATURE, IssueReport.Topic.UNSPECIFIED, "", ""),
                () -> { modReads.incrementAndGet(); return List.of(); }, copied::add, opened::add);
        client.setScreen(feature);
        find(feature, CyclingButtonWidget.class, "slabbed.report.topic").onPress(ACTIVATE);
        find(feature, TextFieldWidget.class, "slabbed.report.short_title").setText("A stairs request");
        find(feature, EditBoxWidget.class, "slabbed.report.idea").setText("A new setting would help with stairs.");
        press(feature, "slabbed.report.message_review");
        press(feature, "slabbed.report.message_copy_text");
        require(copied.getLast().contains("[Feature request") && modReads.get() == 0,
                "feature request should include its topic without collecting mods");

        var bug = new IssueReportScreen(null, new IssueReport("1.21.1", "0.19.2", "0.6.15-alpha", "0.115.6"),
                () -> { modReads.incrementAndGet(); return List.of(new IssueReport.ClientMod("fixture", "1.0")); },
                copied::add, opened::add);
        client.setScreen(bug);
        find(bug, TextFieldWidget.class, "slabbed.report.short_title").setText("Placement failure");
        find(bug, EditBoxWidget.class, "slabbed.report.steps").setText("I placed a lantern.");
        find(bug, EditBoxWidget.class, "slabbed.report.happened").setText("The lantern floated.");
        find(bug, CyclingButtonWidget.class, "slabbed.report.world_type").onPress(ACTIVATE);
        find(bug, net.minecraft.client.gui.widget.CheckboxWidget.class, "slabbed.report.include_mods").onPress(ACTIVATE);
        require(modReads.get() == 1, "bug report opt-in may collect the editable list");
        press(bug, "slabbed.report.review");
        press(bug, "slabbed.report.copy_text");
        require(copied.getLast().contains("fixture 1.0"), "bug report includes only the reviewed mod list");
        press(bug, "slabbed.report.remove_mods");
        press(bug, "slabbed.report.copy_text");
        require(!copied.getLast().contains("fixture") && opened.size() == 1,
                "the reviewed list can be removed without opening a browser");
    }

    private static void screenshot(MinecraftClient client, String path) {
        ScreenshotRecorder.takeScreenshot(client.getFramebuffer(), image -> {
            try (image) {
                image.writeTo(client.runDirectory.toPath().resolve(path + ".png"));
            } catch (IOException failure) {
                System.err.println("[SETTINGS_CLIENT] RED screenshot failed: " + failure.getMessage());
            }
        });
    }

    private static boolean hasLabel(ClickableWidget element, String key) {
        return element.getMessage().getString().startsWith(Text.translatable(key).getString());
    }

    private static <T extends ClickableWidget> T find(ParentElement parent, Class<T> type, String key) {
        var result = findOrNull(parent, type, key);
        if (result == null) throw new AssertionError("Missing widget " + key);
        return result;
    }

    private static <T extends ClickableWidget> T findOrNull(ParentElement parent, Class<T> type, String key) {
        for (Element child : parent.children()) {
            if (type.isInstance(child) && hasLabel(type.cast(child), key)) return type.cast(child);
            if (child instanceof ParentElement nested) {
                var result = findOrNull(nested, type, key);
                if (result != null) return result;
            }
        }
        return null;
    }

    private static void press(Screen screen, String key) {
        ButtonWidget button = find(screen, ButtonWidget.class, key);
        require(button.active && button.visible, "Button is unavailable: " + key);
        button.onPress(ACTIVATE);
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new AssertionError(message);
    }
}
