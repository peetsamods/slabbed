package com.slabbed.client;

import com.slabbed.anchor.SlabPlacementDyAttachment;
import com.slabbed.config.SlabbedConfig;
import com.slabbed.network.PlacementRulesPayload;
import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.ParentElement;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.option.KeybindsScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.client.gui.widget.EditBoxWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.rule.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;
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
        String role = System.getProperty("slabbed.settingsLoopbackRole");
        var loopback = role == null ? null : new Loopback(role);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (phase == 99) return;
            try {
                if (++ticks > (loopback == null ? 1000 : 2000)) throw new AssertionError("Settings probe timed out");
                if (!client.isFinishedLoading() || client.getOverlay() != null || --settle > 0) return;
                if (loopback == null) tick(client);
                else if (loopback.tick(client)) {
                    System.out.println("[SETTINGS_CLIENT] GREEN " + role + " multiplayer settings and command entry");
                    phase = 99;
                    client.scheduleStop();
                }
                settle = 4;
            } catch (Throwable failure) {
                failure.printStackTrace();
                System.err.println("[SETTINGS_CLIENT] RED " + failure);
                phase = 99;
                client.scheduleStop();
            }
        });
    }

    private static final class Loopback {
        private static final String HOST = "SlabbedProofHost";
        private static final String GUEST = "SlabbedProofPeer";
        private static final SlabbedConfig INITIAL = SlabbedConfig.defaults().withAutomaticSlabStacking(false)
                .withSelection(true, Set.of(Identifier.ofVanilla("oak_slab"), Identifier.of("absent:slab")));
        private static final SlabbedConfig UPDATED = SlabbedConfig.defaults().withMixing(false).withPourAbove(false);
        private final String role;
        private final Path proof;
        private SlabbedConfig local;
        private volatile Throwable failure;
        private int phase;

        private Loopback(String role) {
            this.role = role;
            this.proof = Path.of(System.getProperty("slabbed.settingsLoopbackProof"));
        }

        private boolean tick(MinecraftClient client) throws Exception {
            if (failure != null) throw new AssertionError("The test host failed", failure);
            if (phase == 0) {
                require(client.runDirectory.toPath().getFileName().toString().equals("settings-loopback-" + role)
                        && client.world == null
                        && !Files.exists(client.runDirectory.toPath().resolve("saves/slabbed-loopback-proof"))
                        && client.getSession().getUsername().equals(role.equals("host") ? HOST : GUEST),
                        "Loopback needs an unused test directory and its test profile");
                client.options.pauseOnLostFocus = false;
                local = SlabbedConfig.get();
                if (role.equals("host")) {
                    client.createIntegratedServerLoader().createAndStart("slabbed-loopback-proof",
                            new LevelInfo("Slabbed Loopback Proof", GameMode.CREATIVE, false, Difficulty.PEACEFUL,
                                    true, new GameRules(DataConfiguration.SAFE_MODE.enabledFeatures()),
                                    DataConfiguration.SAFE_MODE),
                            new GeneratorOptions(0L, false, false),
                            registries -> registries.getOrThrow(RegistryKeys.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)
                                    .value().createDimensionsRegistryHolder(), null);
                }
                phase = 1;
            }
            return role.equals("host") ? host(client) : guest(client);
        }

        private boolean host(MinecraftClient client) throws Exception {
            var server = client.getServer();
            if (client.player == null || server == null) return false;
            if (phase == 1) {
                int port = port();
                server.execute(() -> {
                    try {
                        SlabbedConfig.setActiveForTesting(INITIAL);
                        // Only the disposable world can accept the generated local test profile.
                        server.setOnlineMode(false);
                        server.getNetworkIo().bind(InetAddress.getByName("127.0.0.1"), port);
                        marker("ready");
                    } catch (Exception error) {
                        failure = error;
                    }
                });
                phase = 2;
            } else if (phase == 2 && marked("guest-initial")) {
                place(server, 0.0d, true);
                phase = 3;
            } else if (phase == 3 && marked("guest-updated")) {
                place(server, -0.5d, false);
                phase = 4;
            } else if (phase == 4 && marked("guest-disconnected")) {
                SlabbedConfig.setActiveForTesting(local);
                return true;
            }
            return false;
        }

        private void place(IntegratedServer server, double expected, boolean update) {
            server.execute(() -> {
                try {
                    var world = server.getOverworld();
                    ServerPlayerEntity peer = server.getPlayerManager().getPlayer(GUEST);
                    require(peer != null, "The guest must join over the socket");
                    BlockPos support = peer.getBlockPos().up(update ? 4 : 7);
                    world.setBlockState(support, Blocks.STONE_SLAB.getDefaultState(), Block.NOTIFY_ALL);
                    var held = new ItemStack(Items.OAK_SLAB);
                    peer.setStackInHand(Hand.MAIN_HAND, held);
                    var hit = new BlockHitResult(Vec3d.ofCenter(support), Direction.UP, support, false);
                    require(held.useOnBlock(new ItemUsageContext(peer, Hand.MAIN_HAND, hit)).isAccepted()
                                    && SlabPlacementDyAttachment.storedDy(world, support.up()) == expected,
                            "Server placement must follow the current stacking rule");
                    if (update) {
                        SlabbedConfig.setActiveForTesting(UPDATED);
                        PlacementRulesPayload.send(peer);
                    } else {
                        marker("host-placed");
                    }
                } catch (IOException | AssertionError error) {
                    failure = error;
                }
            });
        }

        private boolean guest(MinecraftClient client) throws Exception {
            if (phase == 1 && marked("ready")) {
                String address = "127.0.0.1:" + port();
                ConnectScreen.connect(new TitleScreen(), client, ServerAddress.parse(address),
                        new ServerInfo("Slabbed Loopback Proof", address, ServerInfo.ServerType.OTHER), false, null);
                phase = 2;
            } else if (phase == 2 && client.player != null && SlabbedConfig.receivedServerRules()) {
                require(client.getServer() == null && local.equals(SlabbedConfig.get())
                                && INITIAL.equals(SlabbedConfig.effective(client.world)),
                        "The guest must receive the remote rules and keep its local settings");
                client.getNetworkHandler().sendChatCommand("slabdy settings");
                phase = 3;
            } else if (phase == 3 && client.currentScreen instanceof SlabbedSettingsScreen) {
                verifyStacking(client, ScreenTexts.OFF);
                screenshot(client, "server-rules-locked");
                marker("guest-initial");
                phase = 4;
            } else if (phase == 4 && UPDATED.equals(SlabbedConfig.effective(client.world))) {
                verifyStacking(client, ScreenTexts.ON);
                press(client.currentScreen, "slabbed.settings.controls");
                require(find(client.currentScreen, ButtonWidget.class, "slabbed.settings.pause").active,
                        "The local pause-menu preference must be editable");
                press(client.currentScreen, "gui.done");
                client.getNetworkHandler().sendChatCommand("slabbed settings");
                phase = 5;
            } else if (phase == 5 && client.currentScreen instanceof SlabbedSettingsScreen) {
                verifyStacking(client, ScreenTexts.ON);
                press(client.currentScreen, "gui.done");
                marker("guest-updated");
                phase = 6;
            } else if (phase == 6 && marked("host-placed")) {
                client.disconnect(Text.translatable("disconnect.genericReason"));
                phase = 7;
            } else if (phase == 7 && client.world == null && !SlabbedConfig.receivedServerRules()) {
                require(local.equals(SlabbedConfig.get()), "The server must not overwrite local rules");
                marker("guest-disconnected");
                return true;
            }
            return false;
        }

        private void verifyStacking(MinecraftClient client, Text value) {
            var option = find(client.currentScreen, ButtonWidget.class, "slabbed.settings.stacking");
            require(!option.active && option.getMessage().getString().contains(value.getString()),
                    "The menu must display the current locked stacking rule");
        }

        private int port() throws IOException {
            return Integer.parseInt(Files.readString(proof.resolve("port")).strip());
        }

        private boolean marked(String name) {
            return Files.isRegularFile(proof.resolve(name));
        }

        private void marker(String name) throws IOException {
            Files.createFile(proof.resolve(name));
        }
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
