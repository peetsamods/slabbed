package com.slabbed.test;

import com.mojang.blaze3d.platform.InputConstants;
import com.slabbed.Slabbed;
import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.test.support.TestConnections;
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
import com.slabbed.network.PersonalPlacementPayload;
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
        SlabbedConfig restore = SlabbedConfig.setActiveForTesting(
                SlabbedConfig.withPotSeat(SlabbedConfig.PotSeat.FLUSH));
        try {
            ctx.runOnClient(client -> client.setScreenAndShow(new SlabbedSettingsScreen()));
            ctx.waitFor(client -> client.gui.screen() instanceof SlabbedSettingsScreen, 400);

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
            ctx.runOnClient(client -> client.gui.screen().onClose());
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
            ctx.waitFor(client -> !(client.gui.screen() instanceof SlabbedSettingsScreen), 400);
            ctx.runOnClient(client -> {
                if (SlabbedConfig.get().potSeat() != SlabbedConfig.PotSeat.FLUSH) {
                    throw new AssertionError("closing the screen without pressing Done must leave the config "
                            + "untouched; it now reads " + SlabbedConfig.get().potSeat());
                }
            });

            // Reopen, cycle, and press Done: now it is applied AND persisted.
            ctx.runOnClient(client -> client.setScreenAndShow(new SlabbedSettingsScreen()));
            ctx.waitFor(client -> client.gui.screen() instanceof SlabbedSettingsScreen, 400);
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
            ctx.waitFor(client -> !(client.gui.screen() instanceof SlabbedSettingsScreen), 400);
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
            var eula = FabricLoader.getInstance().getGameDir().resolve("eula.txt");
            if (Files.isRegularFile(eula) && new net.minecraft.server.Eula(eula).hasAgreedToEULA()) {
                verifyServers(ctx);
                Slabbed.LOGGER.info("Server rules and personal placement verified across dedicated server joins");
            } else {
                Slabbed.LOGGER.warn("Dedicated server joins skipped because the test EULA is unaccepted");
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
        ctx.waitFor(client -> client.gui.screen() != null && client.gui.screen().getTitle().getString()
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
                if (link.getX() < 0 || link.getRight() > client.gui.screen().width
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
        ctx.waitFor(client -> client.gui.screen() == null, 200);
        ctx.getInput().pressKey(InputConstants.KEY_T);
        ctx.waitForScreen(net.minecraft.client.gui.screens.ChatScreen.class);
        ctx.getInput().typeChars(command);
        ctx.getInput().pressKey(InputConstants.KEY_RETURN);
        ctx.waitForScreen(SlabbedSettingsScreen.class);
        ctx.waitTicks(3);
        ctx.runOnClient(client -> press(button(client, "slabbed.settings.stacking")));
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitFor(client -> client.gui.screen() == null, 200);
        if (SlabbedConfig.get().automaticSlabStacking()) throw new AssertionError("Escape saved a placement rule");
    }

    private static void verifyReopen(ClientGameTestContext ctx) {
        TestWorldSave save;
        BlockPos target;
        try (var world = ctx.worldBuilder().setUseConsistentSettings(true).create()) {
            TestConnections.waitForChunksDownload(world);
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
            TestConnections.waitForChunksDownload(reopened);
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

    private static void verifyServers(ClientGameTestContext ctx) {
        var local = SlabbedConfig.get();
        var properties = new java.util.Properties();
        properties.setProperty("server-ip", "127.0.0.1");
        properties.setProperty("spawn-protection", "0");
        var remoteOnlyBlock = net.minecraft.resources.Identifier.parse("missing:brick");
        try {
            for (var rules : java.util.List.of(local.withFullBlocks(false).withSelection(true,
                    java.util.Set.of(remoteOnlyBlock)), local.withMixing(false))) {
                boolean reconnect = !rules.selectedBlocks().contains(remoteOnlyBlock);
                try (var server = ctx.worldBuilder().setUseConsistentSettings(true).createServer(properties)) {
                    server.runOnServer(instance -> SlabbedConfig.setActiveForTesting(rules));
                    try (var connection = server.connect()) {
                        ctx.waitFor(client -> client.level != null && SlabbedConfig.receivedServerRules(), 600);
                        // Both logical sides share a JVM. Prove client prediction uses the received snapshot.
                        SlabbedConfig.setActiveForTesting(local);
                        ctx.runOnClient(client -> {
                            if (!SlabbedConfig.effective(client.level).equals(rules)) {
                                throw new AssertionError("Wrong rules after joining a different server");
                            }
                            client.setScreenAndShow(new SlabbedSettingsScreen());
                            if (button(client, "slabbed.settings.stacking").active) {
                                throw new AssertionError("Server rule is editable");
                            }
                        });
                        ctx.waitFor(client -> find(requireScreen(client),
                                Component.translatable("slabbed.settings.personal_placement").getString()) != null, 200);
                        ctx.waitFor(client -> PersonalPlacementPayload.usesVanilla(client.player) == reconnect, 200);
                        server.runOnServer(instance -> {
                            var player = instance.getPlayerList().getPlayers().getFirst();
                            if (PersonalPlacementPayload.usesVanilla(player) != reconnect) {
                                throw new AssertionError("Joined server did not receive the saved personal mode");
                            }
                        });
                        ctx.runOnClient(client -> {
                            Button personal = button(client, "slabbed.settings.personal_placement");
                            if (!personal.active) throw new AssertionError("Personal placement is disabled");
                            press(personal);
                            if (PersonalPlacementPayload.usesVanilla(client.player) != reconnect) {
                                throw new AssertionError("Changing the draft applied the personal mode before Done");
                            }
                            press(button(client, "gui.done"));
                        });
                        ctx.waitFor(client -> PersonalPlacementPayload.usesVanilla(client.player) != reconnect, 200);
                        ctx.waitTicks(3);
                        server.runOnServer(instance -> {
                            var player = instance.getPlayerList().getPlayers().getFirst();
                            if (PersonalPlacementPayload.usesVanilla(player) == reconnect) {
                                throw new AssertionError("Done did not update the personal mode on the server");
                            }
                        });
                        if (!reconnect) {
                            BlockPos support = ctx.computeOnClient(client -> client.player.blockPosition().east(2));
                            server.runOnServer(instance -> {
                                var level = instance.overworld();
                                level.setBlockAndUpdate(support.below(), Blocks.STONE.defaultBlockState());
                                level.setBlockAndUpdate(support, Blocks.STONE_SLAB.defaultBlockState());
                                level.removeBlock(support.above(), false);
                                instance.getPlayerList().getPlayers().getFirst()
                                        .setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE));
                            });
                            ctx.waitFor(client -> client.level.getBlockState(support).is(Blocks.STONE_SLAB)
                                    && client.player.getMainHandItem().is(Items.STONE), 200);
                            ctx.runOnClient(client -> {
                                var hit = new BlockHitResult(Vec3.atCenterOf(support), Direction.UP, support, false);
                                if (!client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND, hit).consumesAction()) {
                                    throw new AssertionError("Personal placement was refused in a clear grid cell");
                                }
                            });
                            ctx.waitTicks(5);
                            server.runOnServer(instance -> {
                                var level = instance.overworld();
                                if (!level.getBlockState(support.above()).is(Blocks.STONE)
                                        || SlabAnchorAttachment.storedPlacementDy(level, support.above()) != 0.0d) {
                                    throw new AssertionError("The placement packet must author a grid-height block");
                                }
                            });
                        }
                        ctx.runOnClient(client -> client.setScreenAndShow(new SlabbedSettingsScreen()));
                        ctx.waitTicks(3);
                        ctx.takeScreenshot(reconnect ? "slabbed-locked-mixing" : "slabbed-personal-placement");
                        ctx.runOnClient(client -> {
                            press(button(client, "slabbed.settings.advanced"));
                            press(button(client, "slabbed.settings.exceptions"));
                            if (button(client, rules.onlySelected() ? "slabbed.settings.include" : "slabbed.settings.exclude").active) {
                                throw new AssertionError("Server selection is editable");
                            }
                        });
                        ctx.waitTicks(3);
                        ctx.takeScreenshot(rules.onlySelected() ? "slabbed-server-list" : "slabbed-server-default");
                        ctx.runOnClient(client -> {
                            press(button(client, "gui.back"));
                            press(button(client, "slabbed.settings.controls"));
                            if (!button(client, "slabbed.settings.pause").active) {
                                throw new AssertionError("Server locked a personal preference");
                            }
                            press(button(client, "gui.done"));
                        });
                    }
                    if (SlabbedConfig.receivedServerRules() || !local.equals(SlabbedConfig.get())) {
                        throw new AssertionError("Disconnect leaked server settings");
                    }
                }
                if (!reconnect) verifySingleplayerDoesNotUsePersonalPlacement(ctx);
            }
        } finally {
            SlabbedConfig.setActiveForTesting(local);
        }
    }

    private static void verifySingleplayerDoesNotUsePersonalPlacement(ClientGameTestContext ctx) {
        try (var world = ctx.worldBuilder().setUseConsistentSettings(true).create()) {
            TestConnections.waitForChunksDownload(world);
            ctx.runOnClient(client -> {
                if (PersonalPlacementPayload.usesVanilla(client.player)) {
                    throw new AssertionError("A saved multiplayer preference applied in singleplayer");
                }
            });
            world.getServer().runOnServer(server -> {
                if (PersonalPlacementPayload.usesVanilla(server.getPlayerList().getPlayers().getFirst())) {
                    throw new AssertionError("A saved multiplayer preference reached the integrated server");
                }
            });
        }
    }

    private static SlabbedSettingsScreen requireScreen(Minecraft client) {
        Screen screen = client.gui.screen();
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
        button.onPress(new KeyEvent(0, 0, 0, false));
    }
}
