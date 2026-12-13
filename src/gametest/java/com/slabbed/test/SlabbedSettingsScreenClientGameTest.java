package com.slabbed.test;

import com.mojang.blaze3d.platform.InputConstants;
import com.slabbed.Slabbed;
import com.slabbed.anchor.SlabAnchorAttachment;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import com.slabbed.client.SlabbedSettingsScreen;
import com.slabbed.config.SlabbedConfig;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

import java.nio.file.Files;
import java.nio.file.Path;

/** Settings draft, command entry, persistence, world reload and server-owned controls. */
public final class SlabbedSettingsScreenClientGameTest implements FabricClientGameTest {

    private static final String CLIENT_GAMETEST_PASS =
            "CLIENT_GAMETEST | SlabbedSettingsScreenClientGameTest | PASS";

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String role = System.getProperty("slabbed.loopbackRole");
        if (role != null) {
            verifyLoopback(ctx, role);
            Slabbed.LOGGER.info(CLIENT_GAMETEST_PASS);
            return;
        }
        SlabbedConfig restore = SlabbedConfig.setActiveForTesting(
                SlabbedConfig.withPotSeat(SlabbedConfig.PotSeat.FLUSH));
        try {
            ctx.runOnClient(client -> client.setScreenAndShow(new SlabbedSettingsScreen()));
            ctx.waitFor(client -> client.screen instanceof SlabbedSettingsScreen, 400);

            ctx.waitTicks(4);
            ctx.takeScreenshot("slabbed-building");
            // Cycling the control moves the PENDING value only: nothing is saved until Done.
            ctx.runOnClient(client -> {
                press(button(client, "slabbed.settings.pot_seat"));
                press(button(client, "slabbed.settings.stacking"));
                if (SlabbedConfig.get().potSeat() != SlabbedConfig.PotSeat.FLUSH) {
                    throw new AssertionError("cycling the control must not change the active config before "
                            + "Done is pressed; it already reads " + SlabbedConfig.get().potSeat());
                }
                if (!SlabbedConfig.get().automaticSlabStacking()) {
                    throw new AssertionError("cycling stacking must not save before Done");
                }
                if (!button(client, "slabbed.settings.stacking").getMessage().getString()
                        .contains(net.minecraft.network.chat.CommonComponents.OPTION_OFF.getString())) {
                    throw new AssertionError("The pending stacking value must update immediately");
                }
            });

            ctx.waitTicks(3);
            ctx.takeScreenshot("slabbed-gap");
            verifyAbout(ctx);
            ctx.runOnClient(client -> press(button(client, "slabbed.settings.controls")));
            ctx.waitTicks(3);
            ctx.takeScreenshot("slabbed-controls");
            ctx.runOnClient(client -> press(button(client, "slabbed.settings.raise")));
            ctx.waitForScreen(net.minecraft.client.gui.screens.options.controls.KeyBindsScreen.class);
            ctx.runOnClient(client -> client.screen.onClose());
            ctx.waitForScreen(SlabbedSettingsScreen.class);
            ctx.runOnClient(client -> {
                press(button(client, "slabbed.settings.building"));
                if (!button(client, "slabbed.settings.pot_seat").getMessage().getString()
                        .contains(Component.translatable("slabbed.settings.gap").getString())) {
                    throw new AssertionError("Changing tabs must preserve the pending pot height");
                }
            });
            // Closing any other way discards the pending value.
            ctx.runOnClient(client -> requireScreen(client).onClose());
            ctx.waitFor(client -> !(client.screen instanceof SlabbedSettingsScreen), 400);
            ctx.runOnClient(client -> {
                if (SlabbedConfig.get().potSeat() != SlabbedConfig.PotSeat.FLUSH) {
                    throw new AssertionError("closing the screen without pressing Done must leave the config "
                            + "untouched; it now reads " + SlabbedConfig.get().potSeat());
                }
            });

            // Reopen, cycle, and press Done: now it is applied AND persisted.
            ctx.runOnClient(client -> client.setScreenAndShow(new SlabbedSettingsScreen()));
            ctx.waitFor(client -> client.screen instanceof SlabbedSettingsScreen, 400);
            ctx.runOnClient(client -> {
                press(button(client, "slabbed.settings.pot_seat"));
                press(button(client, "slabbed.settings.stacking"));
                press(button(client, "slabbed.settings.mix"));
                press(button(client, "slabbed.settings.water"));
                press(button(client, "slabbed.settings.advanced"));
                press(button(client, "slabbed.settings.full"));
                press(button(client, "slabbed.settings.exceptions"));
            });
            ctx.getInput().typeChars("minecraft:oak_slab");
            ctx.waitTicks(3);
            ctx.runOnClient(client -> {
                press(button(client, "block.minecraft.oak_slab"));
                press(button(client, "slabbed.settings.exclude"));
            });
            ctx.getInput().resizeWindow(1024, 680);
            ctx.waitTicks(4);
            ctx.takeScreenshot("slabbed-exceptions");
            ctx.runOnClient(client -> {
                if (!button(client, "block.minecraft.oak_slab").getMessage().getString()
                        .contains(Component.translatable("slabbed.settings.chosen").getString())) {
                    throw new AssertionError("Lost pending block selection on resize");
                }
                press(button(client, "gui.back"));
            });
            ctx.waitTicks(3);
            ctx.takeScreenshot("slabbed-advanced");
            ctx.runOnClient(client -> press(button(client, "slabbed.settings.help")));
            ctx.waitTicks(3);
            ctx.takeScreenshot("slabbed-help");
            ctx.runOnClient(client -> {
                press(button(client, "gui.done"));
            });
            ctx.waitFor(client -> !(client.screen instanceof SlabbedSettingsScreen), 400);
            ctx.runOnClient(client -> {
                if (SlabbedConfig.get().potSeat() != SlabbedConfig.PotSeat.VANILLA_FLOAT) {
                    throw new AssertionError("pressing Done must apply the pending value; the active config "
                            + "still reads " + SlabbedConfig.get().potSeat());
                }
                if (SlabbedConfig.get().automaticSlabStacking()) {
                    throw new AssertionError("Done must apply the stacking switch");
                }
                if (SlabbedConfig.get().lowerFullBlocks() || SlabbedConfig.get().mixedSlabs()
                        || SlabbedConfig.get().pourAbove()) throw new AssertionError("Lost advanced rules");
                if (!SlabbedConfig.get().onlySelected() || !SlabbedConfig.get().selectedBlocks().equals(
                        java.util.Set.of(net.minecraft.resources.Identifier.parse("minecraft:oak_slab")))) {
                    throw new AssertionError("Lost block policy on Done");
                }
                Path file = FabricLoader.getInstance().getConfigDir().resolve("slabbed.json");
                if (!Files.exists(file)) {
                    throw new AssertionError("pressing Done must persist the setting, but no config file was "
                            + "written under this run's config directory");
                }
            });
            verifyReopen(ctx);
else {
                Slabbed.LOGGER.info("Dedicated server joins require EULA acceptance in this test run directory");
            }
            Slabbed.LOGGER.info(CLIENT_GAMETEST_PASS);
        } finally {
            SlabbedConfig.setActiveForTesting(restore);
        }
    }

    private static void verifyAbout(ClientGameTestContext ctx) {
        int scale = ctx.computeOnClient(client -> client.options.guiScale().get());
        ctx.getInput().resizeWindow(1024, 720);
        ctx.runOnClient(client -> {
            client.options.guiScale().set(2);
            client.resizeGui();
            press(button(client, "slabbed.settings.about"));
            String narration = requireScreen(client).getNarrationMessage().getString();
            for (String key : java.util.List.of("about.life", "about.disclosure", "about.developers", "about.thanks")) {
                if (!narration.contains(Component.translatable("slabbed.settings." + key).getString())) {
                    throw new AssertionError("Missing creator note in narration");
                }
            }
        });
        ctx.waitTicks(4);
        ctx.takeScreenshot("about-opening");
        ctx.getInput().pressKey(InputConstants.KEY_END);
        ctx.waitTicks(3);
        ctx.takeScreenshot("about-contribute");
        ctx.runOnClient(client -> {
            if (button(client, "slabbed.settings.about.curseforge").getBottom()
                    > button(client, "gui.done").getY()) throw new AssertionError("About links are hidden");
        });
        for (String key : java.util.List.of("about.github", "guide", "about.modrinth", "about.curseforge")) {
            ctx.runOnClient(client -> press(button(client, "slabbed.settings." + key)));
            ctx.waitForScreen(net.minecraft.client.gui.screens.ConfirmLinkScreen.class);
            ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
            ctx.waitForScreen(SlabbedSettingsScreen.class);
            ctx.waitTicks(2);
            ctx.runOnClient(client -> {
                if (button(client, "slabbed.settings.about.curseforge").getBottom()
                        > button(client, "gui.done").getY()) throw new AssertionError("Lost reading position");
            });
        }
        ctx.runOnClient(client -> press(button(client, "slabbed.settings.feedback")));
        ctx.waitFor(client -> client.screen != null && client.screen.getTitle().getString()
                .equals(Component.translatable("slabbed.settings.feedback").getString()), 100);
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitForScreen(SlabbedSettingsScreen.class);
        ctx.getInput().resizeWindow(1280, 960);
        ctx.runOnClient(client -> {
            client.options.guiScale().set(4);
            client.resizeGui();
            if (client.getWindow().getGuiScale() != 4) throw new AssertionError("Expected GUI scale four");
        });
        ctx.getInput().pressKey(InputConstants.KEY_HOME);
        ctx.waitTicks(3);
        ctx.takeScreenshot("about-large");
        int startY = ctx.computeOnClient(client -> button(client, "slabbed.settings.about.github").getY());
        if (startY < ctx.computeOnClient(client -> button(client, "gui.done").getY())) {
            throw new AssertionError("Home did not return to the opening");
        }
        ctx.getInput().pressKey(InputConstants.KEY_PAGEDOWN);
        ctx.waitTicks(3);
        ctx.takeScreenshot("about-disclosure");
        if (ctx.computeOnClient(client -> button(client, "slabbed.settings.about.github").getY()) >= startY) {
            throw new AssertionError("Page Down did not advance the note");
        }
        ctx.getInput().pressKey(InputConstants.KEY_PAGEUP);
        ctx.waitTicks(2);
        if (ctx.computeOnClient(client -> button(client, "slabbed.settings.about.github").getY()) != startY) {
            throw new AssertionError("Page Up did not return to the opening");
        }
        ctx.getInput().pressKey(InputConstants.KEY_END);
        ctx.waitTicks(3);
        ctx.takeScreenshot("about-large-links");
        ctx.runOnClient(client -> {
            for (String key : java.util.List.of("about.github", "feedback", "guide", "about.modrinth", "about.curseforge")) {
                Button link = button(client, "slabbed.settings." + key);
                if (link.getX() < 0 || link.getRight() > client.screen.width
                        || link.getBottom() > button(client, "gui.done").getY()
                        || client.font.width(link.getMessage()) > link.getWidth() - 8) {
                    throw new AssertionError("Link does not fit at scale four");
                }
            }
            client.options.guiScale().set(scale);
            client.resizeGui();
        });
        ctx.getInput().resizeWindow(854, 480);
    }

    private static void verifyChatEntry(ClientGameTestContext ctx, String command) {
        ctx.waitFor(client -> client.screen == null, 200);
        ctx.getInput().pressKey(InputConstants.KEY_T);
        ctx.waitForScreen(net.minecraft.client.gui.screens.ChatScreen.class);
        ctx.getInput().typeChars(command);
        ctx.getInput().pressKey(InputConstants.KEY_RETURN);
        ctx.waitForScreen(SlabbedSettingsScreen.class);
        ctx.waitTicks(3);
        ctx.runOnClient(client -> press(button(client, "slabbed.settings.stacking")));
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitFor(client -> client.screen == null, 200);
        if (SlabbedConfig.get().automaticSlabStacking()) throw new AssertionError("Escape saved a placement rule");
    }

    private static void verifyReopen(ClientGameTestContext ctx) {
        TestWorldSave save;
        BlockPos target;
        try (var world = ctx.worldBuilder().setUseConsistentSettings(true).create()) {
            world.getClientLevel().waitForChunksDownload();
            save = world.getWorldSave();
            verifyChatEntry(ctx, "/slabdy settings");
            verifyChatEntry(ctx, "/slabbed settings");
            target = world.getServer().computeOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var level = server.overworld();
                BlockPos support = player.blockPosition().above(4);
                level.setBlockAndUpdate(support, Blocks.STONE_SLAB.defaultBlockState());
                var stack = new ItemStack(Items.OAK_SLAB);
                player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                var hit = new BlockHitResult(Vec3.atCenterOf(support), Direction.UP, support, false);
                if (!stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction()) {
                    throw new AssertionError("Slab placement failed");
                }
                return support.above();
            });
            ctx.runOnClient(client -> {
                client.setScreenAndShow(new SlabbedSettingsScreen());
                press(button(client, "slabbed.settings.reset"));
                if (SlabbedConfig.get().automaticSlabStacking()) throw new AssertionError("Reset saved early");
                press(button(client, "gui.done"));
            });
            if (!SlabbedConfig.get().equals(SlabbedConfig.defaults())) throw new AssertionError("Reset lost");
        }
        try (var reopened = save.open()) {
            reopened.getClientLevel().waitForChunksDownload();
            ctx.runOnClient(client -> {
                var override = SlabbedConfig.defaults().withPourAbove(false);
                try {
                    SlabbedConfig.setRemote(override, true);
                    if (!SlabbedConfig.effective(client.level).equals(override)
                            || SlabbedConfig.get().equals(override)) throw new AssertionError("Prediction lost server rules");
                } finally {
                    SlabbedConfig.setRemote(null, false);
                }
            });
            reopened.getServer().runOnServer(server -> {
                var level = server.overworld();
                if (!level.getBlockState(target).is(Blocks.OAK_SLAB)
                        || SlabAnchorAttachment.storedPlacementDy(level, target) != 0.0d) {
                    throw new AssertionError("Changed stacking moved the saved slab on reopen");
                }
            });
        }
    }

    private static SlabbedConfig firstRules() {
        return SlabbedConfig.defaults().withAutomaticSlabStacking(false).withSelection(true,
                java.util.Set.of(net.minecraft.resources.Identifier.parse("minecraft:oak_slab"),
                        net.minecraft.resources.Identifier.parse("unavailable:slab")));
    }

    private static SlabbedConfig secondRules() {
        return SlabbedConfig.defaults().withMixing(false).withPourAbove(false);
    }

    private static void verifyLoopback(ClientGameTestContext ctx, String role) {
        Path proof = Path.of(System.getProperty("slabbed.loopbackProofDir"));
        Path run = FabricLoader.getInstance().getGameDir();
        if (!run.getFileName().toString().equals("settings-loopback-" + role)) {
            throw new AssertionError("Loopback proof must run in its own disposable game folder");
        }
        try {
            int port = Integer.parseInt(Files.readString(proof.resolve("port")).strip());
            if (role.equals("host")) verifyLoopbackHost(ctx, proof, port);
            else if (role.equals("guest")) verifyLoopbackGuest(ctx, proof, port);
            else throw new AssertionError("Unknown loopback proof role");
        } catch (java.io.IOException failure) {
            throw new AssertionError("Could not coordinate loopback proof", failure);
        }
    }

    private static void verifyLoopbackHost(ClientGameTestContext ctx, Path proof, int port) throws java.io.IOException {
        SlabbedConfig restore = SlabbedConfig.get();
        try (var world = ctx.worldBuilder().setUseConsistentSettings(true).create()) {
            world.getClientLevel().waitForChunksDownload();
            ctx.runOnClient(client -> client.options.pauseOnLostFocus = false);
            world.getServer().runOnServer(server -> {
                SlabbedConfig.setActiveForTesting(firstRules());
                // The fixture accepts only local connections with a generated test profile.
                server.setUsesAuthentication(false);
                try {
                    server.getConnection().startTcpServerListener(java.net.InetAddress.getByName("127.0.0.1"), port);
                } catch (java.io.IOException failure) {
                    throw new AssertionError("Could not open the isolated loopback listener", failure);
                }
            });
            Files.writeString(proof.resolve("ready"), "ready");
            ctx.waitFor(client -> Files.isRegularFile(proof.resolve("peer-initial")), 1200);
            world.getServer().runOnServer(server -> {
                var peer = server.getPlayerList().getPlayerByName("SlabbedProofPeer");
                if (peer == null) throw new AssertionError("The remote test client did not join");
                placeLoopbackSlab(server, peer, 0.0d);
                SlabbedConfig.setActiveForTesting(secondRules());
                com.slabbed.network.PlacementRulesPayload.send(peer);
            });
            ctx.waitFor(client -> Files.isRegularFile(proof.resolve("peer-updated")), 600);
            world.getServer().runOnServer(server -> {
                var peer = server.getPlayerList().getPlayerByName("SlabbedProofPeer");
                if (peer == null) throw new AssertionError("The peer disconnected before the second placement");
                placeLoopbackSlab(server, peer, -0.5d);
            });
            Files.writeString(proof.resolve("host-placed"), "verified");
            ctx.waitFor(client -> Files.isRegularFile(proof.resolve("peer-disconnected")), 600);
            Slabbed.LOGGER.info("Placement loopback host verified both stacking results");
        } finally {
            SlabbedConfig.setActiveForTesting(restore);
        }
    }

    private static void placeLoopbackSlab(net.minecraft.server.MinecraftServer server,
            net.minecraft.server.level.ServerPlayer peer, double expected) {
        var level = server.overworld();
        BlockPos support = peer.blockPosition().above(expected == 0.0d ? 4 : 7);
        level.setBlockAndUpdate(support, Blocks.STONE_SLAB.defaultBlockState());
        var stack = new ItemStack(Items.OAK_SLAB);
        peer.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atCenterOf(support), Direction.UP, support, false);
        if (!stack.useOn(new UseOnContext(peer, InteractionHand.MAIN_HAND, hit)).consumesAction()
                || SlabAnchorAttachment.storedPlacementDy(level, support.above()) != expected) {
            throw new AssertionError("Loopback server did not place with the active stacking rule");
        }
    }

    private static void verifyLoopbackGuest(ClientGameTestContext ctx, Path proof, int port) throws java.io.IOException {
        var local = SlabbedConfig.get();
        ctx.waitFor(client -> Files.isRegularFile(proof.resolve("ready")), 1200);
        ctx.runOnClient(client -> {
            var endpoint = "127.0.0.1:" + port;
            var data = new net.minecraft.client.multiplayer.ServerData("Slabbed loopback proof",
                    endpoint, net.minecraft.client.multiplayer.ServerData.Type.OTHER);
            net.minecraft.client.gui.screens.ConnectScreen.startConnecting(
                    new net.minecraft.client.gui.screens.TitleScreen(), client,
                    net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(endpoint), data, false, null);
        });
        ctx.waitFor(client -> client.level != null && SlabbedConfig.receivedServerRules()
                && SlabbedConfig.effective(client.level).equals(firstRules()), 600);
        ctx.runOnClient(client -> {
            if (client.hasSingleplayerServer() || !SlabbedConfig.get().equals(local)) {
                throw new AssertionError("The guest must be remote and keep its local settings");
            }
            client.setScreenAndShow(new SlabbedSettingsScreen());
            if (button(client, "slabbed.settings.stacking").active) throw new AssertionError("Server rule is editable");
            if (!button(client, "slabbed.settings.stacking").getMessage().getString().contains(
                    net.minecraft.network.chat.CommonComponents.OPTION_OFF.getString())) {
                throw new AssertionError("Settings did not display the first server rule");
            }
        });
        ctx.waitTicks(3);
        ctx.takeScreenshot("settings-loopback-locked");
        Files.writeString(proof.resolve("peer-initial"), "verified");
        ctx.waitFor(client -> client.level != null && SlabbedConfig.effective(client.level).equals(secondRules()), 600);
        ctx.waitTicks(3);
        ctx.runOnClient(client -> {
            if (button(client, "slabbed.settings.stacking").active
                    || !button(client, "slabbed.settings.stacking").getMessage().getString().contains(
                        net.minecraft.network.chat.CommonComponents.OPTION_ON.getString())) {
                throw new AssertionError("The open settings screen failed to refresh its locked rules");
            }
            press(button(client, "slabbed.settings.controls"));
            if (!button(client, "slabbed.settings.pause").active) {
                throw new AssertionError("Personal preference was locked by server rules");
            }
            press(button(client, "gui.done"));
        });
        Files.writeString(proof.resolve("peer-updated"), "verified");
        ctx.waitFor(client -> Files.isRegularFile(proof.resolve("host-placed")), 600);
        ctx.runOnClient(client -> client.disconnectFromWorld(
                net.minecraft.client.multiplayer.ClientLevel.DEFAULT_QUIT_MESSAGE));
        ctx.waitFor(client -> client.level == null && !SlabbedConfig.receivedServerRules(), 200);
        if (!local.equals(SlabbedConfig.get())) throw new AssertionError("Server rules changed the local config");
        ctx.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screens.TitleScreen()));
        Files.writeString(proof.resolve("peer-disconnected"), "verified");
        Slabbed.LOGGER.info("Placement loopback guest verified locked rules, live updates and disconnect");
    }

    private static SlabbedSettingsScreen requireScreen(Minecraft client) {
        Screen screen = client.screen;
        if (!(screen instanceof SlabbedSettingsScreen settings)) {
            throw new AssertionError("the settings screen is not open; the current screen is " + screen);
        }
        return settings;
    }

    private static Button button(Minecraft client, String key) {
        Button found = find(requireScreen(client), Component.translatable(key).getString());
        if (found == null) throw new AssertionError("Missing setting " + key);
        return found;
    }

    private static Button find(ContainerEventHandler node, String label) {
        for (GuiEventListener child : node.children()) {
            if (child instanceof Button button && button.getMessage().getString().startsWith(label)) return button;
            if (child instanceof ContainerEventHandler group) {
                Button found = find(group, label);
                if (found != null) return found;
            }
        }
        return null;
    }

    /** Presses a button the way a keyboard confirmation does; no mouse position is involved. */
    private static void press(AbstractButton button) {
        button.onPress(new KeyEvent(0, 0, 0));
    }
}
