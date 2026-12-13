package com.slabbed.client;

import com.slabbed.Slabbed;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.FittingMultiLineTextWidget;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/** Real widgets with synthetic metadata and local effect recorders; no report data leaves the test. */
public final class IssueReportScreenClientGameTest implements FabricClientGameTest {
    private static IssueReport versions() {
        return new IssueReport("26.3", "0.19.5", "0.6.10-alpha+26.2-26.3", "0.160.5+26.3");
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        var reads = new AtomicInteger();
        var opened = new ArrayList<URI>();
        var copied = new ArrayList<String>();
        Screen parent = context.computeOnClient(client -> new TitleScreen());
        IssueReportScreen form = context.computeOnClient(client -> new IssueReportScreen(parent, versions(), () -> {
            reads.incrementAndGet();
            return List.of(new IssueReport.ClientMod("alpha_mod", "1.2.3"),
                    new IssueReport.ClientMod("beta_mod", "2.0"));
        }, copied::add, opened::add));
        int originalScale = context.computeOnClient(client -> client.options.guiScale().get());
        try {
            show(context, form);
            context.takeScreenshot("report-initial-structure");
            context.runOnClient(client -> {
                require(reads.get() == 0 && !field(form, Checkbox.class, "include_mods").selected(),
                        "opening the form must not collect a mod list");
                Button review = button(form, "review");
                require(!review.active, "empty descriptions must disable review");
                press(review);
                require(opened.isEmpty() && copied.isEmpty(), "untouched form must not trigger effects");
                fill(form);
                require(button(form, "review").active, "real descriptions and world type must enable review");
            });
            for (int scale : new int[]{1, 2}) {
                context.runOnClient(client -> {
                    client.options.guiScale().set(scale);
                    client.resizeGui();
                    require(client.getWindow().getGuiScale() == scale,
                            "the requested GUI scale must actually be active");
                    require(field(form, EditBox.class, "short_title").getValue().equals("Glass floats"),
                            "GUI scaling must retain the draft");
                    require(!field(form, Checkbox.class, "include_mods").selected() && reads.get() == 0,
                            "GUI scaling must not opt into or collect metadata");
                    checkFooter(form, "review");
                    Slabbed.LOGGER.info("REPORT_FORM_LAYOUT scale={} width={} height={}", scale, form.width, form.height);
                });
                context.takeScreenshot("report-form-scale-" + scale);
            }
            context.runOnClient(client -> {
                press(field(form, Checkbox.class, "include_mods"));
                require(reads.get() == 1, "explicit opt-in must collect once");
                MultiLineEditBox mods = field(form, MultiLineEditBox.class, "mods_edit");
                require(mods.getValue().equals("alpha_mod 1.2.3\nbeta_mod 2.0"),
                        "the editor must display exactly the included IDs and versions");
                mods.setValue("alpha_mod 9.9");
                checkPreferenceFailure(form);
                String worldLabel = find(form, CycleButton.class).getMessage().getString();
                for (int toggle = 0; toggle < 2; toggle++) {
                    press(field(form, Checkbox.class, "show_pause_button"));
                    require(field(form, EditBox.class, "short_title").getValue().equals("Glass floats")
                                    && field(form, MultiLineEditBox.class, "steps").getValue().equals("Placed glass on a slab.")
                                    && field(form, MultiLineEditBox.class, "happened").getValue().equals("The glass floats above it.")
                                    && find(form, CycleButton.class).getMessage().getString().equals(worldLabel)
                                    && field(form, Checkbox.class, "include_mods").selected()
                                    && field(form, MultiLineEditBox.class, "mods_edit").getValue().equals("alpha_mod 9.9"),
                            "Menu toggle must retain all draft fields and edited mod list");
                    require(reads.get() == 1 && opened.isEmpty() && copied.isEmpty(),
                            "Menu toggle must not collect or transmit report data");
                }
                viewport(form).setScrollAmount(viewport(form).maxScrollAmount());
            });
            context.takeScreenshot("report-mod-editor");
            context.runOnClient(client -> {
                press(button(form, "review"));
                String preview = preview(form);
                require(preview.contains("alpha_mod 9.9") && !preview.contains("beta_mod"),
                        "review must reflect edited and removed rows");
                require(all(form).stream().anyMatch(node -> node instanceof net.minecraft.client.gui.components.MultiLineTextWidget widget
                                && widget.getMessage().getString().equals(
                                Component.translatable("slabbed.report.public_notice").getString())),
                        "public GitHub and pre-open transfer disclosure must be on the review");
                press(button(form, "copy_text"));
                require(copied.getLast().equals(preview), "copy text must equal the visible preview");
                press(button(form, "copy"));
                URI link = URI.create(copied.getLast());
                String rawBody = link.getRawQuery().split("&body=", 2)[1];
                require(URLDecoder.decode(rawBody, StandardCharsets.UTF_8)
                                .equals(preview.substring(preview.indexOf("\n\n") + 2)),
                        "the copied link body must equal the preview body");
            });
            context.takeScreenshot("report-review-before-open");
            context.runOnClient(client -> viewport(form).setScrollAmount(viewport(form).maxScrollAmount()));
            context.takeScreenshot("report-review-actions");
            context.runOnClient(client -> {
                URI link = URI.create(copied.getLast());
                Button open = button(form, "open");
                press(open);
                press(open);
                require(opened.size() == 1 && opened.getFirst().equals(link),
                        "only an explicit reviewed action may open one matching link");
                require(!button(form, "open").active, "repeated opening must be disabled");
            });
            context.takeScreenshot("report-reviewed-short");
            context.runOnClient(client -> {
                press(button(form, "edit"));
                require(reads.get() == 1 && field(form, Checkbox.class, "include_mods").selected(),
                        "back must preserve edits without recollecting");
                require(field(form, MultiLineEditBox.class, "mods_edit").getValue().equals("alpha_mod 9.9"),
                        "back must retain the edited list");
                press(button(form, "review"));
                press(button(form, "remove_mods"));
                require(!preview(form).contains("alpha_mod") && !preview(form).contains("Included client mods"),
                        "the entire list must be removable from review");
                press(button(form, "edit"));
                require(!field(form, Checkbox.class, "include_mods").selected(), "removing the list must turn off the opt-in");
                press(field(form, Checkbox.class, "include_mods"));
                require(reads.get() == 2, "a new explicit opt-in may take a fresh snapshot");
                field(form, MultiLineEditBox.class, "mods_edit").setValue("");
                press(button(form, "review"));
                require(!preview(form).contains("Included client mods"), "deleting every row must remove the list");
                Button oldCopy = button(form, "copy_text");
                form.onClose();
                int before = copied.size();
                press(oldCopy);
                require(copied.size() == before && opened.size() == 1,
                        "closed review callbacks must not copy or open old data");
            });
            var largeReads = new AtomicInteger();
            var many = new ArrayList<IssueReport.ClientMod>();
            for (int index = 0; index < 1000; index++)
                many.add(new IssueReport.ClientMod("sample_" + index, "1.2.3"));
            IssueReportScreen large = context.computeOnClient(client -> new IssueReportScreen(parent, versions(), () -> {
                largeReads.incrementAndGet();
                return many;
            }, copied::add, opened::add));
            show(context, large);
            context.runOnClient(client -> {
                require(!field(large, Checkbox.class, "include_mods").selected() && largeReads.get() == 0
                                && field(large, EditBox.class, "short_title").getValue().isEmpty(),
                        "reopening starts a fresh draft with mod opt-in off");
                fill(large);
                press(field(large, Checkbox.class, "include_mods"));
                require(field(large, MultiLineEditBox.class, "mods_edit").getValue().contains("sample_999 1.2.3"),
                        "a large list must not be silently clipped by the editor");
                press(button(large, "review"));
                require(!button(large, "copy").active, "an oversized report cannot produce a copied URL");
                require(field(large, EditBox.class, "safe_link").getValue().equals(IssueReport.DESTINATION),
                        "long-report link field must contain only the blank destination");
                press(button(large, "copy_text"));
                require(copied.getLast().equals(preview(large)) && copied.getLast().contains("sample_999 1.2.3"),
                        "long-report copy must contain the complete reviewed list");
                checkFooter(large, "edit");
                viewport(large).setScrollAmount(viewport(large).maxScrollAmount());
            });
            context.takeScreenshot("report-long-actions");
            context.runOnClient(client -> {
                FittingMultiLineTextWidget review = find(large, FittingMultiLineTextWidget.class);
                require(review.maxScrollAmount() > 0, "the large review must require inner scrolling");
                viewport(large).setScrollAmount(0);
                review.setScrollAmount(review.maxScrollAmount());
                require(Math.abs(review.scrollAmount() - review.maxScrollAmount()) < 0.001d,
                        "the review viewport must reach the end of the complete report");
                checkFooter(large, "edit");
                Slabbed.LOGGER.info("REPORT_PREVIEW_SCROLL final_row=sample_999 scroll={} max={}",
                        review.scrollAmount(), review.maxScrollAmount());
            });
            context.takeScreenshot("report-long-preview-end");
            context.runOnClient(client -> {
                viewport(large).setScrollAmount(viewport(large).maxScrollAmount());
                press(button(large, "open_blank"));
                require(opened.getLast().toString().equals(IssueReport.DESTINATION)
                                && opened.getLast().getRawQuery() == null,
                        "long reports open blank without transmitting report text");
                checkFooter(large, "edit");
            });
            context.takeScreenshot("report-long-preview");
            context.runOnClient(client -> large.onClose());
            verifyHelpMessages(context, parent);
            Slabbed.LOGGER.info("CLIENT_GAMETEST | IssueReportScreenClientGameTest | PASS");
        } finally {
            context.runOnClient(client -> {
                client.setScreen(parent);
                client.options.guiScale().set(originalScale);
                client.resizeGui();
            });
        }
    }

    private static Button setting(Screen screen, String key) {
        String label = Component.translatable("slabbed.settings." + key).getString();
        return all(screen).stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.getMessage().getString().equals(label)).findFirst().orElseThrow();
    }

    private static void verifyHelpMessages(ClientGameTestContext context, Screen parent) {
        var settings = context.computeOnClient(client -> new SlabbedSettingsScreen(parent));
        context.runOnClient(client -> {
            client.options.guiScale().set(1);
            client.resizeGui();
            client.setScreenAndShow(settings);
            press(setting(settings, "help"));
        });
        context.waitTicks(4);
        context.takeScreenshot("feedback-help");
        for (String key : List.of("feature", "feedback")) {
            boolean feature = key.equals("feature");
            String messageKey = feature ? "idea" : "feedback";
            String title = feature ? "Saved block groups" : "The flower pot preview";
            String message = feature ? "I’d like to switch between groups of blocks when building."
                    : "Seeing the pot move made the gap setting easy to understand.";
            context.runOnClient(client -> press(setting(settings, key)));
            context.waitForScreen(IssueReportScreen.class);
            var form = context.computeOnClient(client -> (IssueReportScreen) client.screen);
            context.waitTicks(3);
            context.takeScreenshot("feedback-" + key + "-empty");
            context.runOnClient(client -> {
                require(all(form).stream().noneMatch(Checkbox.class::isInstance), "No mod or pause options");
                require(!button(form, "message_review").active, "Empty message cannot be reviewed");
                field(form, EditBox.class, "short_title").setValue(title);
                field(form, MultiLineEditBox.class, messageKey).setValue(message);
                if (feature) {
                    require(!button(form, "message_review").active, "Choose a category before review");
                    press(find(form, CycleButton.class));
                }
                require(button(form, "message_review").active, "Message ready");
                client.options.guiScale().set(2);
                client.resizeGui();
                checkFooter(form, "message_review");
                require(button(form, "message_review").active, "Resize keeps topic and text");
            });
            context.waitTicks(3);
            context.takeScreenshot("feedback-" + key + "-compact");
            context.runOnClient(client -> {
                client.options.guiScale().set(1);
                client.resizeGui();
                press(button(form, "message_review"));
                String expected = feature ? "[Feature request · Building and placement] " : "[Feedback] ";
                String text = preview(form);
                require(text.startsWith("Title: " + expected + title) && text.contains(message)
                        && !text.contains("Client versions") && !text.contains("Included client mods"), "Exact review");
                require(field(form, EditBox.class, "safe_link").getValue().startsWith(IssueReport.DESTINATION + "?title="),
                        "Review should show the GitHub draft link");
            });
            context.waitTicks(3);
            context.takeScreenshot("feedback-" + key + "-review");
            context.runOnClient(client -> {
                press(button(form, "message_edit"));
                require(field(form, MultiLineEditBox.class, messageKey).getValue().equals(message)
                        && button(form, "message_review").active, "Keep the draft when editing");
                form.onClose();
                require(client.screen == settings && setting(settings, "report").active, "Return to Help");
            });
        }
        context.runOnClient(client -> {
            press(setting(settings, "about"));
            String narration = settings.getNarrationMessage().getString();
            for (String key : List.of("about.by", "about.disclosure", "about.developers", "about.thanks")) {
                require(narration.contains(Component.translatable("slabbed.settings." + key).getString()),
                        "About narration must include the creator note");
            }
        });
        context.getInput().resizeWindow(1024, 720);
        context.runOnClient(client -> {
            client.options.guiScale().set(2);
            client.resizeGui();
        });
        context.waitTicks(3);
        context.takeScreenshot("port-about");
        context.getInput().resizeWindow(1280, 960);
        context.runOnClient(client -> {
            client.options.guiScale().set(4);
            client.resizeGui();
            require(client.getWindow().getGuiScale() == 4, "Large GUI scale is active");
        });
        context.getInput().pressKey(InputConstants.KEY_END);
        context.waitTicks(3);
        context.takeScreenshot("port-about-large-links");
        context.runOnClient(client -> {
            Button link = setting(settings, "about.github");
            require(link.getY() >= 0 && setting(settings, "about.curseforge").getBottom()
                    < settings.height - 27, "About links remain reachable");
            press(link);
        });
        context.waitForScreen(ConfirmLinkScreen.class);
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitForScreen(SlabbedSettingsScreen.class);
        context.runOnClient(client -> settings.onClose());
    }

    private static void show(ClientGameTestContext context, IssueReportScreen screen) {
        context.runOnClient(client -> client.execute(() -> client.setScreenAndShow(screen)));
        context.waitFor(client -> client.screen == screen && !screen.children().isEmpty(), 400);
    }

    private static void checkPreferenceFailure(IssueReportScreen form) {
        var config = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
                .resolve("slabbed-report-menu.json");
        var backup = config.resolveSibling("slabbed-report-menu-test-backup.json");
        boolean existed = java.nio.file.Files.exists(config);
        boolean previous = IssueReportPreferences.showPauseButton();
        try {
            java.nio.file.Files.createDirectories(config.getParent());
            if (existed) java.nio.file.Files.move(config, backup);
            java.nio.file.Files.createDirectory(config);
            java.nio.file.Files.writeString(config.resolve("blocker"), "test");
            press(field(form, Checkbox.class, "show_pause_button"));
            require(IssueReportPreferences.showPauseButton() == previous
                            && field(form, Checkbox.class, "show_pause_button").selected() == previous,
                    "A failed save must retain the prior active setting and checkbox");
            require(all(form).stream().anyMatch(node -> node instanceof net.minecraft.client.gui.components.MultiLineTextWidget widget
                            && widget.getMessage().getString().equals(Component.translatable(
                            "slabbed.report.preference_save_failed").getString())),
                    "A failed preference save must be explained on screen");
        } catch (java.io.IOException failure) {
            throw new RuntimeException(failure);
        } finally {
            try {
                java.nio.file.Files.deleteIfExists(config.resolve("blocker"));
                java.nio.file.Files.deleteIfExists(config);
                if (existed) java.nio.file.Files.move(backup, config);
            } catch (java.io.IOException failure) { throw new RuntimeException(failure); }
        }
    }

    private static void fill(IssueReportScreen form) {
        field(form, EditBox.class, "short_title").setValue("Glass floats");
        field(form, MultiLineEditBox.class, "steps").setValue("Placed glass on a slab.");
        field(form, MultiLineEditBox.class, "happened").setValue("The glass floats above it.");
        press(find(form, CycleButton.class));
    }

    private static String preview(IssueReportScreen screen) {
        return find(screen, FittingMultiLineTextWidget.class).getMessage().getString();
    }

    private static Button button(Screen screen, String key) { return field(screen, Button.class, key); }

    private static <T extends net.minecraft.client.gui.components.AbstractWidget> T field(
            Screen screen, Class<T> type, String key) {
        Component label = Component.translatable("slabbed.report." + key);
        return all(screen).stream().filter(type::isInstance).map(type::cast)
                .filter(widget -> widget.getMessage().getString().equals(label.getString())).findFirst()
                .orElseThrow(() -> new AssertionError("missing report control: " + key));
    }

    private static <T> T find(Screen screen, Class<T> type) {
        return all(screen).stream().filter(type::isInstance).map(type::cast).findFirst()
                .orElseThrow(() -> new AssertionError("missing report widget: " + type.getSimpleName()));
    }

    static List<GuiEventListener> all(Screen screen) {
        var result = new ArrayList<GuiEventListener>();
        Set<GuiEventListener> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        collect(screen, result, seen);
        return result;
    }

    private static void collect(GuiEventListener node, List<GuiEventListener> result, Set<GuiEventListener> seen) {
        if (!seen.add(node)) return;
        result.add(node);
        if (node instanceof ContainerEventHandler container)
            for (GuiEventListener child : container.children()) collect(child, result, seen);
    }

    private static void checkFooter(Screen screen, String action) {
        Button primary = button(screen, action);
        require(primary.getX() >= 0 && primary.getY() >= 0
                        && primary.getX() + primary.getWidth() <= screen.width
                        && primary.getY() + primary.getHeight() <= screen.height,
                "the primary action must remain inside the viewport");
        AbstractScrollArea viewport = viewport(screen);
        require(viewport.getY() >= 0 && viewport.getY() + viewport.getHeight() <= primary.getY(),
                "scrolling content must not cover the footer actions");
    }

    private static AbstractScrollArea viewport(Screen screen) {
        return all(screen).stream()
                .filter(node -> node instanceof AbstractScrollArea && node instanceof ContainerEventHandler)
                .map(node -> (AbstractScrollArea) node).findFirst()
                .orElseThrow(() -> new AssertionError("missing scrolling report viewport"));
    }

    private static void press(AbstractButton button) { button.onPress(new KeyEvent(0, 0, 0)); }
    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
