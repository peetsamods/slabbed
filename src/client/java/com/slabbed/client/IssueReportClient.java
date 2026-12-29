package com.slabbed.client;

import com.slabbed.loader.Loader;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.minecraft.commands.Commands;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.net.URI;
import java.util.ArrayList;

public final class IssueReportClient {
    private record PendingRequest(Screen screen, Object level, boolean report) { }
    private static PendingRequest pending;
    private static MenuEntryPositioner menuEntry;

    public static void init() {
        IssueReportPreferences.load();
        NeoForge.EVENT_BUS.addListener(IssueReportClient::registerCommands);
        NeoForge.EVENT_BUS.addListener(IssueReportClient::clientTick);
        NeoForge.EVENT_BUS.addListener(IssueReportClient::addMenuEntry);
        NeoForge.EVENT_BUS.addListener(IssueReportClient::positionMenuEntry);
    }

    private static void registerCommands(RegisterClientCommandsEvent event) {
        for (String name : new String[] {"slabbed", "slabdy"}) {
            event.getDispatcher().register(Commands.literal(name).then(Commands.literal("settings")
                    .executes(context -> queue(false))));
        }
        event.getDispatcher().register(Commands.literal("slabbed_report_issue").executes(context -> queue(true)));
    }

    private static int queue(boolean report) {
        Minecraft client = Minecraft.getInstance();
        pending = new PendingRequest(client.gui.screen(), client.level, report);
        return 1;
    }

    private static void clientTick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (menuEntry != null && client.gui.screen() != menuEntry.screen) {
            menuEntry = null;
        }
        PendingRequest request = pending;
        pending = null;
        if (request != null && IssueReportSession.canOpenRequest(
                request.level(), client.level, request.screen(), client.gui.screen(), client.player != null)) {
            client.gui.setScreen(request.report() ? createScreen(client.gui.screen()) : new SlabbedSettingsScreen(client.gui.screen()));
        }
    }

    private static void addMenuEntry(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        boolean optionsMenu = screen instanceof OptionsScreen;
        boolean pauseMenu = screen instanceof PauseScreen && event.getListenersList().stream().anyMatch(widget ->
                widget instanceof Button button
                        && button.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents text
                        && text.getKey().equals("menu.returnToGame"));
        if (!optionsMenu && (!pauseMenu || !IssueReportPreferences.showPauseButton())) {
            return;
        }
        Component label = Component.translatable(optionsMenu ? "slabbed.settings.title" : "slabbed.report.entry");
        Button button = Button.builder(label, ignored -> Minecraft.getInstance().gui.setScreen(
                optionsMenu ? new SlabbedSettingsScreen(screen) : createScreen(screen)))
                .bounds(0, 0, 176, 20).build();
        button.setTooltip(Tooltip.create(label));
        menuEntry = new MenuEntryPositioner(screen, button, optionsMenu);
        menuEntry.update();
        event.addListener(button);
    }

    private static void positionMenuEntry(ScreenEvent.Render.Pre event) {
        if (menuEntry != null && menuEntry.screen == event.getScreen()) {
            menuEntry.update();
        }
    }

    private static final class MenuEntryPositioner {
        private final Screen screen;
        private final Button button;
        private final boolean optionsMenu;
        private java.util.List<IssueReportPlacement.Box> previous = java.util.List.of();

        MenuEntryPositioner(Screen screen, Button button, boolean optionsMenu) {
            this.screen = screen;
            this.button = button;
            this.optionsMenu = optionsMenu;
        }

        void update() {
            if (!optionsMenu && !IssueReportPreferences.showPauseButton()) {
                button.setVisible(false);
                previous = java.util.List.of();
                return;
            }
            var geometry = new ArrayList<IssueReportPlacement.Box>();
            geometry.add(new IssueReportPlacement.Box(0, 0, screen.width, screen.height));
            geometry.add(new IssueReportPlacement.Box(screen.width / 2 - 100,
                    optionsMenu ? 8 : 32, 200, 20));
            int preferredY = optionsMenu ? screen.height - 24 : screen.height / 4 + 132;
            for (var child : screen.children()) {
                if (child != button && child instanceof AbstractWidget widget && widget.isVisible()) {
                    geometry.add(new IssueReportPlacement.Box(widget.getX(), widget.getY(),
                            widget.getWidth(), widget.getHeight()));
                    if (!optionsMenu && (widget.getMessage().equals(CommonComponents.disconnectButtonLabel(true))
                            || widget.getMessage().equals(CommonComponents.disconnectButtonLabel(false)))) {
                        preferredY = widget.getY() + widget.getHeight() + 8;
                    }
                }
            }
            if (geometry.equals(previous)) return;
            previous = java.util.List.copyOf(geometry);
            var occupied = geometry.subList(1, geometry.size());
            var place = IssueReportPlacement.findNear(screen.width, screen.height, 176, preferredY, occupied);
            button.setMessage(Component.translatable(optionsMenu ? "slabbed.settings.title" : "slabbed.report.entry"));
            if (place.isEmpty()) {
                // A crowded modded menu may have room for the compact label and full tooltip.
                place = IssueReportPlacement.findNear(screen.width, screen.height, 100, preferredY, occupied);
                button.setMessage(Component.translatable(optionsMenu ? "mod.slabbed.name" : "slabbed.report.compact_entry"));
            }
            button.setVisible(place.isPresent());
            place.ifPresent(box -> {
                button.setX(box.x());
                button.setY(box.y());
                button.setWidth(box.width());
            });
        }
    }

    public static Screen createScreen(Screen parent) {
        return new IssueReportScreen(parent, new IssueReport(
                Loader.minecraftVersion(), Loader.modVersion("neoforge").orElse(null),
                Loader.modVersion("slabbed").orElse(null)));
    }

    static Iterable<IssueReport.ClientMod> loadedClientMods() {
        var rows = new ArrayList<IssueReport.ClientMod>();
        for (var mod : ModList.get().getMods()) {
            rows.add(new IssueReport.ClientMod(mod.getModId(), mod.getVersion().toString()));
        }
        return rows;
    }

    static void openBrowser(URI uri) throws ReflectiveOperationException {
        // The native URI opener moved in 26.3. Resolve only this vanilla compatibility seam;
        // both implementations may report OS failure asynchronously, so Copy link stays visible.
        if ("26.2".equals(Loader.minecraftVersion())) {
            Object platform = net.minecraft.util.Util.getPlatform();
            platform.getClass().getMethod("openUri", URI.class).invoke(platform, uri);
        } else {
            Class.forName("com.mojang.blaze3d.Blaze3D").getMethod("openUri", URI.class).invoke(null, uri);
        }
    }

    private IssueReportClient() { }
}
