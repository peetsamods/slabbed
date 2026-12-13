package com.slabbed.test;

import com.slabbed.Slabbed;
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

/**
 * THE SETTINGS SCREEN'S ONLY AUTOMATED PROOF. Everything else about this feature is covered
 * headlessly — the command routing by {@code ShippedDebugCommandsTest}, the file contract by
 * {@code SlabbedConfigFileTest}, the placement values by {@code PotSeatOptionTest}. What is left is
 * the widget wiring, and only a client run can see it.
 *
 * <p>It GATES NOTHING: {@code runClientGameTest} is invoked by no build task, so this row is proof
 * only when a run's log carries its PASS line.
 *
 * <p>WHAT IT CANNOT ASSERT, and does not claim to: that typing the command into the chat box survives
 * the chat screen closing itself in the same call. No harness types into the chat box, so the queued
 * open stays a live-only row. It also says nothing about how the screen LOOKS.
 */
public final class SlabbedSettingsScreenClientGameTest implements FabricClientGameTest {

    private static final String CLIENT_GAMETEST_PASS =
            "CLIENT_GAMETEST | SlabbedSettingsScreenClientGameTest | PASS";

    @Override
    public void runTest(ClientGameTestContext ctx) {
        SlabbedConfig restore = SlabbedConfig.setActiveForTesting(
                SlabbedConfig.withPotSeat(SlabbedConfig.PotSeat.FLUSH));
        try {
            // Open exactly the way the shipped command does.
            ctx.runOnClient(client -> client.execute(() -> client.setScreenAndShow(new SlabbedSettingsScreen())));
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
            ctx.runOnClient(client -> client.execute(() -> client.setScreenAndShow(new SlabbedSettingsScreen())));
            ctx.waitFor(client -> client.gui.screen() instanceof SlabbedSettingsScreen, 400);
            ctx.runOnClient(client -> {
                press(button(client, "slabbed.settings.pot_seat"));
                press(button(client, "slabbed.settings.stacking"));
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
                Path file = FabricLoader.getInstance().getConfigDir().resolve("slabbed.json");
                if (!Files.exists(file)) {
                    throw new AssertionError("pressing Done must persist the setting, but no config file was "
                            + "written under this run's config directory");
                }
            });
            Slabbed.LOGGER.info(CLIENT_GAMETEST_PASS);
        } finally {
            SlabbedConfig.setActiveForTesting(restore);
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
        button.onPress(new KeyEvent(0, 0, 0));
    }
}
