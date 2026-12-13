package com.slabbed.client;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.text.Text;

import java.net.URI;
import java.util.ArrayList;

public final class IssueReportClient {
    private record PendingRequest(Screen screen, Object level) { }
    private static PendingRequest pendingChatRequest;

    public static void init() {
        IssueReportPreferences.load();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) ->
                dispatcher.register(ClientCommandManager.literal("slabbed_report_issue").executes(context -> {
                    queueReview();
                    return 1;
                })));
        // Defer until the click/command handler finishes. RunCommand may retain ChatScreen,
        // while a typed command may close it; both must reach the same review. A replacement
        // screen or disconnected/replaced world invalidates the one-tick request.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            PendingRequest request = pendingChatRequest;
            pendingChatRequest = null;
            if (request == null) return;
            Screen current = client.currentScreen;
            if (IssueReportSession.canOpenRequest(request.level(), client.world,
                    request.screen(), current, client.player != null)) {
                open(client, current);
            }
        });
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            boolean optionsMenu = screen instanceof OptionsScreen
                    && !FabricLoader.getInstance().isModLoaded("modmenu");
            boolean pauseMenu = screen instanceof GameMenuScreen
                    && Screens.getButtons(screen).stream().anyMatch(button ->
                            button.getMessage().getContent() instanceof net.minecraft.text.TranslatableTextContent text
                                    && text.getKey().equals("menu.returnToGame"));
            if (!optionsMenu && (!pauseMenu || !IssueReportPreferences.showPauseButton())) return;
            Text entry = Text.translatable(optionsMenu ? "slabbed.settings.title" : "slabbed.report.entry");
            ButtonWidget button = ButtonWidget.builder(entry, ignored -> {
                if (optionsMenu) client.setScreen(new SlabbedSettingsScreen(screen));
                else open(client, screen);
            }).dimensions(0, 0, 176, 20).build();
            button.setTooltip(Tooltip.of(entry));
            var positioner = new MenuEntryPositioner(screen, button, optionsMenu);
            positioner.update();
            Screens.getButtons(screen).add(button);
            // Recheck after other callbacks/mods have added their controls.
            ScreenEvents.beforeRender(screen).register((current, graphics, mouseX, mouseY, delta) ->
                    positioner.update());
        });
    }

    /** Consume only the notice's exact local action before vanilla can forward a command. */
    public static boolean handleNoticeClick(String command) {
        if (!IssueReportSession.isReportCommand(command)) return false;
        queueReview();
        return true;
    }

    private static void queueReview() {
        MinecraftClient client = MinecraftClient.getInstance();
        pendingChatRequest = new PendingRequest(client.currentScreen, client.world);
    }

    private static final class MenuEntryPositioner {
        private final Screen screen;
        private final ButtonWidget button;
        private final boolean optionsMenu;
        private java.util.List<IssueReportPlacement.Box> previous = java.util.List.of();

        MenuEntryPositioner(Screen screen, ButtonWidget button, boolean optionsMenu) {
            this.screen = screen;
            this.button = button;
            this.optionsMenu = optionsMenu;
        }

        void update() {
            if (!optionsMenu && !IssueReportPreferences.showPauseButton()) {
                button.visible = false;
                previous = java.util.List.of();
                return;
            }
            var geometry = new ArrayList<IssueReportPlacement.Box>();
            geometry.add(new IssueReportPlacement.Box(0, 0, screen.width, screen.height));
            geometry.add(new IssueReportPlacement.Box(screen.width / 2 - 100,
                    optionsMenu ? 8 : 32, 200, 20));
            int preferredY = optionsMenu ? screen.height - 24 : screen.height / 4 + 132;
            for (var child : screen.children()) {
                if (child != button && child instanceof ClickableWidget widget && widget.visible) {
                    geometry.add(new IssueReportPlacement.Box(widget.getX(), widget.getY(),
                            widget.getWidth(), widget.getHeight()));
                    if (!optionsMenu && (widget.getMessage().equals(Text.translatable("menu.returnToMenu"))
                            || widget.getMessage().equals(Text.translatable("menu.disconnect")))) {
                        preferredY = widget.getY() + widget.getHeight() + 8;
                    }
                }
            }
            if (geometry.equals(previous)) return;
            previous = java.util.List.copyOf(geometry);
            var occupied = geometry.subList(1, geometry.size());
            var place = IssueReportPlacement.findNear(screen.width, screen.height, 176, preferredY, occupied);
            button.setMessage(Text.translatable(optionsMenu ? "slabbed.settings.title" : "slabbed.report.entry"));
            if (place.isEmpty()) {
                // A crowded modded menu may have room for the compact label and full tooltip.
                place = IssueReportPlacement.findNear(screen.width, screen.height, 100, preferredY, occupied);
                button.setMessage(Text.translatable(optionsMenu ? "mod.slabbed.name" : "slabbed.report.compact_entry"));
            }
            button.visible = place.isPresent();
            place.ifPresent(box -> {
                button.setX(box.x());
                button.setY(box.y());
                button.setWidth(box.width());
            });
        }
    }

    private static void open(MinecraftClient client, Screen parent) {
        client.setScreen(createScreen(parent));
    }

    /** Creates a fresh local draft for either the optional mod menu or the fallback menus. */
    public static Screen createScreen(Screen parent) {
        return new IssueReportScreen(parent, new IssueReport(
                version("minecraft"), version("fabricloader"), version("slabbed"), version("fabric-api")));
    }

    private static String version(String id) {
        return FabricLoader.getInstance().getModContainer(id)
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse(null);
    }

    /** Only the explicit client-mod opt-in reads this list; no paths or other metadata are queried. */
    static Iterable<IssueReport.ClientMod> loadedClientMods() {
        var rows = new ArrayList<IssueReport.ClientMod>();
        for (var mod : FabricLoader.getInstance().getAllMods()) {
            try {
                var metadata = mod.getMetadata();
                rows.add(new IssueReport.ClientMod(metadata.getId(), metadata.getVersion().getFriendlyString()));
            } catch (RuntimeException | LinkageError failure) {
                rows.add(null);
            }
        }
        return rows;
    }

    static void openBrowser(URI uri) {
        net.minecraft.util.Util.getOperatingSystem().open(uri);
    }

    private IssueReportClient() { }
}
