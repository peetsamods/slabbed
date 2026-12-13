package com.slabbed.client;

import com.slabbed.config.SlabbedConfig;
import com.slabbed.network.PlacementRulesPayload;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraftforge.fml.ModList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.controls.KeyBindsScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;

/** One placement draft is shared by all pages and applied only with Done. */
public final class SlabbedSettingsScreen extends Screen {
    private static final int INK = 0xfff4f8ff;
    private static final int MUTED = 0xffbbcee1;
    private static final int SKY = 0xff94dafa;
    private static final int GOLD = 0xffffcf77;
    private static final ResourceLocation LOGO = ResourceLocation.tryBuild("slabbed", "icon.png");
    private static final ResourceLocation STONE = new ResourceLocation("minecraft", "textures/block/stone.png");
    private static final URI GUIDE = URI.create("https://latitude-slabbed-field-guide.joolcode.chatgpt.site/slabbed/how-it-works");
    private static final String VERSION = ModList.get().getModContainerById("slabbed")
            .map(mod -> mod.getModInfo().getVersion().toString()).orElse("");
    private static final List<String> ABOUT_NOTE = List.of("about.title", "about.origin", "about.life", "about.hobby",
            "about.ai", "about.disclosure", "about.care", "about.contribute", "about.developers", "about.players");
    private static final boolean OFFGRID = ModList.get().isLoaded("offgrid");

    private enum Page { BUILDING, CONTROLS, ADVANCED, HELP, ABOUT }
    private enum Art { STACK, POT, MIX, WATER, BLOCK, KEYS, BOOK }

    private final Screen parent;
    private SlabbedConfig draft = SlabbedConfig.get();
    private Page page = Page.BUILDING;
    private SlabbedRows rows;
    private int left, top, right, bottom;
    private boolean compact;
    private boolean locked;
    private boolean shared;
    private boolean picking;
    private boolean selectedOnly;
    private boolean saveFailed;
    private boolean preferenceFailed;
    private boolean selectionFull;
    private double readingPosition;
    private String query = "";
    private List<BlockChoice> choices;

    private record BlockChoice(ResourceLocation id, Block block, Component name, String modName, String searchable) { }

    public SlabbedSettingsScreen() {
        this(null);
    }

    public SlabbedSettingsScreen(Screen parent) {
        super(label("title"));
        this.parent = parent;
    }

    static Component label(String key, Object... args) {
        return Component.translatable("slabbed.settings." + key, args);
    }

    @Override
    protected void init() {
        locked = minecraft.level != null && minecraft.getSingleplayerServer() == null;
        if (locked) {
            draft = SlabbedConfig.effective(minecraft.level);
            shared = SlabbedConfig.receivedServerRules();
        }
        int panelWidth = Math.min(526, width - 12);
        int panelHeight = Math.min(340, height - 12);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        right = left + panelWidth;
        bottom = top + panelHeight;
        compact = panelWidth < 416;
        if (picking) {
            picker();
            return;
        }

        navigation();
        int bodyX = left + (compact ? 10 : 124);
        int bodyTop = top + (compact ? 69 : 48);
        int rowHeight = switch (page) {
            case BUILDING, ADVANCED -> 48;
            case CONTROLS -> 27;
            case HELP, ABOUT -> 25;
        };
        rows = addRenderableWidget(new SlabbedRows(minecraft, bodyX, bodyTop, right - bodyX - 8,
                bottom - 39 - bodyTop, rowHeight));
        if (locked && (page == Page.BUILDING || page == Page.ADVANCED)) {
            note(shared ? "locked" : "local_only", GOLD);
        }
        switch (page) {
            case BUILDING -> building();
            case CONTROLS -> controls();
            case ADVANCED -> advanced();
            case HELP -> help();
            case ABOUT -> about();
        }
        rows.setScrollAmount(readingPosition);
        footer();
    }

    @Override
    public void tick() {
        if (locked && minecraft.level != null && (shared != SlabbedConfig.receivedServerRules()
                || !draft.equals(SlabbedConfig.effective(minecraft.level)))) redraw(true);
    }

    private void navigation() {
        int step = compact ? (right - left - 16) / Page.values().length : 0;
        for (Page target : Page.values()) {
            int index = target.ordinal();
            var button = new Action(left + 9 + step * index, top + 43 + (compact ? 0 : index * 25),
                    compact ? step - 2 : 96, 21, label(target.name().toLowerCase(Locale.ROOT)),
                    target == page, false, b -> {
                        page = target;
                        readingPosition = 0;
                        rebuildWidgets();
                        setFocused(children().get(index));
                    });
            addRenderableWidget(button);
        }
    }

    private void building() {
        stacking();
        option("pot_seat", Art.POT, () -> draft.potSeat() == SlabbedConfig.PotSeat.FLUSH,
                () -> draft = draft.withSeat(draft.potSeat() == SlabbedConfig.PotSeat.FLUSH
                        ? SlabbedConfig.PotSeat.VANILLA_FLOAT : SlabbedConfig.PotSeat.FLUSH));
        materialsAndWater();
        note("future", MUTED);
    }

    private void advanced() {
        action(label("exceptions").copy().append("   ·   ").append(Integer.toString(draft.selectedBlocks().size())),
                b -> {
                    picking = true;
                    selectionFull = false;
                    readingPosition = 0;
                    rebuildWidgets();
                });
        option("full", Art.BLOCK, () -> draft.lowerFullBlocks(),
                () -> draft = draft.withFullBlocks(!draft.lowerFullBlocks()));
        stacking();
        materialsAndWater();
        note("future", MUTED);
    }

    private void stacking() {
        option("stacking", Art.STACK, () -> draft.automaticSlabStacking(),
                () -> draft = draft.withAutomaticSlabStacking(!draft.automaticSlabStacking()));
    }

    private void materialsAndWater() {
        option("mix", Art.MIX, () -> draft.mixedSlabs(), () -> draft = draft.withMixing(!draft.mixedSlabs()));
        option("water", Art.WATER, () -> draft.pourAbove(), () -> draft = draft.withPourAbove(!draft.pourAbove()));
    }

    private void controls() {
        note("controls_hint", MUTED);
        for (boolean up : new boolean[] {true, false}) {
            action(label(up ? "raise" : "lower").copy().append("   ·   ").append(ManualDyKeybind.binding(up)),
                    b -> minecraft.setScreen(new KeyBindsScreen(this, minecraft.options)));
        }
        heading("mix_help");
        note("normal", MUTED);
        var pauseLabel = label("pause").copy().append("   ·   ")
                .append(IssueReportPreferences.showPauseButton() ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
        action(pauseLabel, button -> {
            preferenceFailed = !IssueReportPreferences.setShowPauseButton(!IssueReportPreferences.showPauseButton());
            redraw(true);
        });
        if (preferenceFailed) {
            rows.paragraph(Component.translatable("slabbed.report.preference_save_failed"), 0xffffae99);
        }
    }

    private void help() {
        heading("contact");
        action(label("report"), b -> minecraft.setScreen(IssueReportClient.createScreen(this)));
        action(label("feature"), b -> openMessage(IssueReport.Kind.FEATURE));
        action(label("feedback"), b -> openMessage(IssueReport.Kind.FEEDBACK));
        heading("guide");
        guide("ordinary", "ordinary.text", Art.STACK);
        guide("mix_help", "normal", Art.MIX);
        guide("height", "height.text", Art.KEYS);
        guide("pour", "pour.text", Art.WATER);
        guide("multi", "multi.text", Art.BOOK);
        action(label("online"), ConfirmLinkScreen.confirmLink(GUIDE.toString(), this, true));
    }

    private void guide(String title, String detail, Art art) {
        rows.row((context, x, y, w, h) -> {
            var matrices = context.pose();
            matrices.pushPose();
            try {
                matrices.translate(x + 15.0f, y + 11.0f, 0.0f);
                matrices.scale(0.55f, 0.55f, 1.0f);
                drawArt(context, art, 0, 0, true);
            } finally {
                matrices.popPose();
            }
            context.drawString(font, label(title), x + 32, y + 7, GOLD);
        });
        note(detail, MUTED);
    }

    private void about() {
        for (String key : ABOUT_NOTE) {
            int color = switch (key) {
                case "about.title" -> GOLD;
                case "about.ai", "about.contribute" -> SKY;
                default -> INK;
            };
            rows.paragraph(label(key), color);
        }
        rows.paragraph(label("about.thanks"), GOLD);
        rows.row((context, x, y, w, h) -> {
            int center = x + w / 2;
            SlabPreview.draw(context, Blocks.OAK_SLAB.defaultBlockState(), center + 13, y + 17, 13);
            SlabPreview.draw(context, Blocks.LANTERN.defaultBlockState(), center + 13, y + 11, 15);
            SlabPreview.draw(context, Blocks.STONE_SLAB.defaultBlockState(), center - 10, y + 19, 13);
            SlabPreview.draw(context, Blocks.POTTED_POPPY.defaultBlockState(), center - 10, y + 13, 15);
        });
        inlineActions(List.of("about.github", "feedback"), List.of(
                ConfirmLinkScreen.confirmLink("https://github.com/peetsamods/slabbed", this, true),
                b -> openMessage(IssueReport.Kind.FEEDBACK)));
        inlineActions(List.of("guide", "about.modrinth", "about.curseforge"), List.of(
                ConfirmLinkScreen.confirmLink(GUIDE.toString(), this, true),
                ConfirmLinkScreen.confirmLink("https://modrinth.com/mod/slabbed", this, true),
                ConfirmLinkScreen.confirmLink("https://www.curseforge.com/minecraft/mc-mods/slabbed", this, true)));
    }

    @Override
    public Component getNarrationMessage() {
        if (picking) return label("exceptions");
        if (page == Page.ABOUT) {
            var narration = label("about.by").copy();
            ABOUT_NOTE.forEach(key -> narration.append("\n").append(label(key)));
            return narration.append("\n").append(label("about.thanks"));
        }
        if (page == Page.HELP) {
            var narration = label("contact").copy();
            for (String key : List.of("ordinary.text", "normal", "height.text", "pour.text", "multi.text")) {
                narration.append("\n").append(label(key));
            }
            return narration;
        }
        return super.getNarrationMessage();
    }

    private void openMessage(IssueReport.Kind kind) {
        minecraft.setScreen(new IssueReportScreen(this, IssueReport.message(kind, IssueReport.Topic.UNSPECIFIED, "", "")));
    }

    private void heading(String key) {
        note(key, GOLD);
    }

    private void note(String key, int color) {
        rows.paragraph(label(key), color);
    }

    private void option(String name, Art art, BooleanSupplier enabled, Runnable change) {
        var card = new SettingCard(rows.getRowWidth(), name, art, enabled, change);
        card.active = !locked && !(art == Art.MIX && OFFGRID);
        rows.row((context, x, y, w, h) -> { }, new SlabbedRows.PlacedWidget(card, 0, 0));
    }

    private void action(Component text, Button.OnPress press) {
        int w = rows.getRowWidth();
        rows.row((context, x, y, width, height) -> { },
                new SlabbedRows.PlacedWidget(new Action(0, 0, w, 21, text, false, false, press), 0, 0));
    }

    private void inlineActions(List<String> keys, List<Button.OnPress> actions) {
        int count = keys.size();
        int w = (rows.getRowWidth() - (count - 1) * 4) / count;
        var widgets = new SlabbedRows.PlacedWidget[count];
        for (int i = 0; i < count; i++) {
            widgets[i] = new SlabbedRows.PlacedWidget(
                    new Action(0, 0, w, 21, label(keys.get(i)), false, i == 0, actions.get(i)), i * (w + 4), 0);
        }
        rows.row((context, x, y, width, height) -> { }, widgets);
    }

    private void footer() {
        int w = Math.min(84, (right - left - 38) / 3);
        int y = bottom - 28;
        if (!locked) {
            addRenderableWidget(new Action(left + 9, y, Math.min(120, right - left - 28 - 2 * w),
                    21, label("reset"), false, false, b -> {
                        draft = SlabbedConfig.defaults();
                        redraw(true);
                    }));
        }
        addRenderableWidget(new Action(right - 14 - 2 * w, y, w, 21, CommonComponents.GUI_CANCEL, false, false, b -> onClose()));
        addRenderableWidget(new Action(right - 9 - w, y, w, 21, CommonComponents.GUI_DONE, false, true, b -> save()));
    }

    private void save() {
        if (!locked && !draft.equals(SlabbedConfig.get())) {
            if (!SlabbedConfig.apply(draft)) {
                saveFailed = true;
                return;
            }
            var server = minecraft.getSingleplayerServer();
            if (server != null && server.isPublished()) {
                server.execute(() -> server.getPlayerList().getPlayers().forEach(PlacementRulesPayload::send));
            }
        }
        onClose();
    }

    private void redraw(boolean preserveScroll) {
        readingPosition = preserveScroll && rows != null ? rows.getScrollAmount() : 0;
        rebuildWidgets();
    }

    @Override
    public void resize(net.minecraft.client.Minecraft client, int width, int height) {
        if (rows != null) readingPosition = rows.getScrollAmount();
        super.resize(client, width, height);
    }

    @Override
    public void removed() {
        if (rows != null) readingPosition = rows.getScrollAmount();
    }

    @Override
    public void onClose() {
        if (picking) {
            picking = false;
            readingPosition = 0;
            rebuildWidgets();
        } else {
            minecraft.setScreen(parent);
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (rows != null && (!picking || !(getFocused() instanceof EditBox)) && rows.scrollKey(key)) return true;
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void renderBackground(GuiGraphics context) {
        if (minecraft != null && minecraft.level == null) {
            TitleScreen.CUBE_MAP.render(minecraft, 10.0f, 0.0f, 1.0f);
        } else {
            super.renderBackground(context);
        }
        context.fill(0, 0, width, height, 0x6506111e);
        context.fill(left + 3, top + 4, right + 3, bottom + 4, 0x60000000);
        context.blit(STONE, left, top, right - left, bottom - top, 0, 0, 16, 16, 16, 16);
        context.fill(left, top, right, bottom, 0x99476280);
        context.fillGradient(left + 2, top + 2, right - 2, bottom - 2, 0xfa1b3046, 0xfc0e1c2d);
        context.fill(left + 2, top + 2, right - 2, top + 38, 0xff213951);
        context.fill(left + 2, top + 38, right - 2, top + 39, 0xff456681);
        context.fill(left + 10, top + 38, left + 42, top + 39, GOLD);
        boolean about = page == Page.ABOUT && !picking;
        int logoSize = about ? 33 : 26;
        context.blit(LOGO, left + 9, top + (about ? 3 : 7), logoSize, logoSize, 0, 0, 512, 512, 512, 512);
        context.drawString(font, label("brand").copy().withStyle(net.minecraft.ChatFormatting.BOLD),
                left + 45, top + 9, INK);
        Component subtitle = saveFailed ? label("save_error")
                : selectionFull ? label("limit") : label(picking ? "exceptions" : about ? "about.by" : "tagline");
        context.drawString(font, fit(subtitle, right - left - 54), left + 45, top + 22,
                saveFailed ? 0xffffb097 : GOLD);
        if (font.width(VERSION) + 145 < right - left) {
            context.drawString(font, VERSION, right - 12 - font.width(VERSION),
                    top + 9, MUTED);
        }
        if (!compact && !picking) {
            context.fill(left + 2, top + 39, left + 113, bottom - 34, 0x52061121);
            context.fill(left + 113, top + 39, left + 114, bottom - 34, 0xff344c64);
        }
        context.fill(left + 2, bottom - 35, right - 2, bottom - 34, 0xff39536c);
    }

    private void picker() {
        if (choices == null) choices = inventory();
        int x = left + 10;
        int y = top + 43;
        int w = right - left - 20;
        int selectedWidth = Math.min(104, w / 3);
        var mode = new Action(x, y, w - selectedWidth - 5, 21,
                label(draft.onlySelected() ? "include" : "exclude"), draft.onlySelected(), false, button -> {
                    draft = draft.withSelection(!draft.onlySelected(), draft.selectedBlocks());
                    redraw(true);
                });
        mode.setTooltip(Tooltip.create(label(locked ? "locked" : draft.onlySelected() ? "include.tip" : "exclude.tip")));
        mode.active = !locked;
        addRenderableWidget(mode);
        addRenderableWidget(new Action(right - 10 - selectedWidth, y, selectedWidth, 21,
                label("selected", draft.selectedBlocks().size()), selectedOnly, false, button -> {
                    selectedOnly = !selectedOnly;
                    redraw(false);
                }));
        var search = new EditBox(font, x + 1, y + 26, w - 2, 19, label("search"));
        search.setMaxLength(128);
        search.setValue(query);
        search.setHint(label("search"));
        search.setResponder(value -> {
            query = value;
            renderMatches(false);
        });
        addRenderableWidget(search);
        setInitialFocus(search);
        rows = addRenderableWidget(new SlabbedRows(minecraft, x, y + 50, w + 2, bottom - y - 90, 29));
        renderMatches(true);

        if (!locked) {
            addRenderableWidget(new Action(x, bottom - 28, 86, 21, label("clear"), false, false, button -> {
                draft = draft.withSelection(false, Set.of());
                selectionFull = false;
                selectedOnly = false;
                redraw(false);
            }));
        }
        addRenderableWidget(new Action(right - 94, bottom - 28, 84, 21, CommonComponents.GUI_BACK, false, true, button -> onClose()));
    }

    private List<BlockChoice> inventory() {
        return BuiltInRegistries.BLOCK.keySet().stream().sorted().filter(id -> BuiltInRegistries.BLOCK.get(id).asItem() != Items.AIR)
                .map(id -> {
                    Block block = BuiltInRegistries.BLOCK.get(id);
                    String mod = ModList.get().getModContainerById(id.getNamespace())
                            .map(m -> m.getModInfo().getDisplayName()).orElse(id.getNamespace());
                    return choice(id, block, block.getName(), mod);
                }).toList();
    }

    private static BlockChoice choice(ResourceLocation id, Block block, Component name, String mod) {
        return new BlockChoice(id, block, name, mod, (id + " " + name.getString() + " " + mod).toLowerCase(Locale.ROOT));
    }

    private void renderMatches(boolean restoreScroll) {
        double scroll = restoreScroll ? readingPosition : 0;
        rows.reset();
        String term = query.strip().toLowerCase(Locale.ROOT);
        var available = new HashSet<ResourceLocation>();
        for (BlockChoice item : choices) {
            available.add(item.id());
            if ((!selectedOnly || draft.selectedBlocks().contains(item.id())) && item.searchable().contains(term)) {
                blockRow(item);
            }
        }
        for (ResourceLocation id : draft.selectedBlocks().stream().filter(id -> !available.contains(id)).sorted().toList()) {
            var missing = choice(id, null, Component.literal(id.toString()), label("missing").getString());
            if (missing.searchable().contains(term)) blockRow(missing);
        }
        if (rows.children().isEmpty()) note("none", GOLD);
        rows.setScrollAmount(scroll);
    }

    private void blockRow(BlockChoice item) {
        int w = rows.getRowWidth();
        boolean chosen = draft.selectedBlocks().contains(item.id());
        var row = new Action(0, 0, w, 25, item.name(), chosen, false, b -> {
            var selected = new HashSet<>(draft.selectedBlocks());
            if (!selected.remove(item.id())) selected.add(item.id());
            try {
                draft = draft.withSelection(draft.onlySelected(), selected);
                selectionFull = false;
            } catch (IllegalArgumentException limit) {
                selectionFull = true;
            }
            redraw(true);
        }) {
            @Override
            protected void renderWidget(GuiGraphics context, int mouseX, int mouseY, float delta) {
                paint(context, isHoveredOrFocused(), false);
                int x = getX(), y = getY();
                if (item.block() != null) context.renderItem(item.block().asItem().getDefaultInstance(), x + 5, y + 5);
                else context.drawString(font, "?", x + 10, y + 7, GOLD);
                context.drawString(font, fit(item.name(), w - 53), x + 28, y + 3, INK);
                context.drawString(font, fit(Component.literal(item.modName() + " · " + item.id()), w - 53),
                        x + 28, y + 14, MUTED);
                context.renderOutline(x + w - 18, y + 7, 11, 11, chosen ? GOLD : MUTED);
                if (chosen) context.fill(x + w - 15, y + 10, x + w - 10, y + 15, GOLD);
            }
        };
        row.active = !locked;
        row.setMessage(item.name().copy().append(" · ").append(label(chosen ? "chosen" : "unchosen")));
        row.setTooltip(Tooltip.create(item.name().copy().append("\n").append(item.id().toString())));
        rows.row((context, x, y, width, height) -> { }, new SlabbedRows.PlacedWidget(row, 0, 0));
    }

    private String fit(Component text, int w) {
        String value = text.getString();
        if (font.width(value) <= w) return value;
        return font.plainSubstrByWidth(value, Math.max(0, w - 9)) + "…";
    }

    private class Action extends Button {
        private final boolean selected;
        private final boolean primary;

        Action(int x, int y, int w, int h, Component text, boolean selected, boolean primary, OnPress press) {
            super(x, y, w, h, text, press, DEFAULT_NARRATION);
            this.selected = selected;
            this.primary = primary;
            if (font.width(text) > w - 8) setTooltip(Tooltip.create(text));
        }

        protected void paint(GuiGraphics context, boolean hot, boolean primaryStyle) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            int fill = primaryStyle ? 0xff25668d : selected ? 0xff2c516e : 0xff23394e;
            context.fill(x, y, x + w, y + h, hot ? 0xff355e7d : fill);
            context.renderOutline(x, y, w, h, hot ? INK : primaryStyle ? SKY : 0xff506983);
            if (selected) context.fill(x, y + 2, x + 2, y + h - 2, GOLD);
        }

        @Override
        protected void renderWidget(GuiGraphics context, int mouseX, int mouseY, float delta) {
            paint(context, isHoveredOrFocused(), primary);
            context.drawCenteredString(font, fit(getMessage(), getWidth() - 8),
                    getX() + getWidth() / 2, getY() + (getHeight() - 8) / 2, selected ? GOLD : INK);
        }
    }

    private final class SettingCard extends Action {
        private final String name;
        private final Art art;
        private final BooleanSupplier enabled;

        SettingCard(int width, String name, Art art, BooleanSupplier enabled, Runnable change) {
            super(0, 0, width, 43, label(name), false, false, b -> {
                change.run();
                ((SettingCard) b).refreshMessage();
            });
            this.name = name;
            this.art = art;
            this.enabled = enabled;
            refreshMessage();
        }

        private Component value() {
            return switch (art) {
                case POT -> label(enabled.getAsBoolean() ? "flush" : "gap");
                case WATER -> label(enabled.getAsBoolean() ? "above" : "waterlog");
                default -> enabled.getAsBoolean() ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
            };
        }

        private Component detail() {
            return art == Art.MIX && OFFGRID ? label("offgrid")
                    : label(name + (enabled.getAsBoolean() ? ".on" : ".off"));
        }

        private void refreshMessage() {
            Component description = label(name).copy().append("  ").append(value()).append(". ").append(detail());
            setMessage(description);
            setTooltip(Tooltip.create(description));
        }

        @Override
        protected void renderWidget(GuiGraphics context, int mouseX, int mouseY, float delta) {
            paint(context, isHoveredOrFocused() && active, false);
            int x = getX(), y = getY(), w = getWidth();
            boolean on = enabled.getAsBoolean();
            context.fill(x + 4, y + 4, x + 41, y + 39, 0xff14273a);
            drawArt(context, art, x + 22, y + 20, on);
            int pillWidth = Math.min(w / 3, Math.max(43, font.width(value()) + 10));
            int pillX = x + w - pillWidth - 6;
            context.fill(pillX, y + 5, pillX + pillWidth, y + 19, on ? 0xff225774 : 0xff354558);
            context.drawCenteredString(font, fit(value(), pillWidth - 5), pillX + pillWidth / 2,
                    y + 8, on ? SKY : INK);
            if (!active) {
                context.renderOutline(pillX - 9, y + 6, 5, 6, GOLD);
                context.fill(pillX - 10, y + 9, pillX - 3, y + 15, GOLD);
            }
            context.drawString(font, fit(label(name), pillX - x - (active ? 52 : 63)), x + 46, y + 8, INK);
            var lines = font.split(detail(), w - 53);
            for (int i = 0; i < Math.min(2, lines.size()); i++) {
                context.drawString(font, lines.get(i), x + 46, y + 23 + i * 10, MUTED, false);
            }
        }
    }

    private void drawArt(GuiGraphics context, Art art, int x, int y, boolean on) {
        var bottomSlab = Blocks.STONE_SLAB.defaultBlockState();
        var oak = Blocks.OAK_SLAB.defaultBlockState();
        if (art == Art.KEYS || art == Art.BOOK) {
            var item = art == Art.KEYS ? Items.FEATHER : Items.BOOK;
            context.renderItem(item.getDefaultInstance(), x - 8, y - 8);
            return;
        }
        int floor = y + 12;
        float scale = art == Art.POT ? 21.0f : art == Art.BLOCK ? 13.0f : 17.0f;
        if (art == Art.WATER) {
            if (!on) water(context, x, y + 10);
            SlabPreview.draw(context, oak, x, on ? y + 6 : y + 3, scale);
            if (on) water(context, x, y - 6);
            return;
        }
        SlabPreview.draw(context, bottomSlab, x, floor, scale);
        switch (art) {
            case POT -> SlabPreview.draw(context, Blocks.FLOWER_POT.defaultBlockState(), x, floor - (on ? 9 : 17), scale);
            case STACK -> SlabPreview.draw(context, oak, x, floor - (on ? 8 : 15), scale);
            case MIX -> {
                if (on) SlabPreview.draw(context, Blocks.PURPUR_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP),
                        x, floor, scale);
            }
            case BLOCK -> SlabPreview.draw(context, Blocks.OAK_PLANKS.defaultBlockState(), x, floor - (on ? 6 : 12), scale);
            default -> { }
        }
    }

    private static void water(GuiGraphics context, int x, int y) {
        for (int i = -5; i <= 5; i++) {
            int w = (6 - Math.abs(i)) * 2;
            context.fill(x - w, y + i, x + w + 1, y + i + 1, 0xff67c6ef);
            if (i > 0) context.fill(x - w, y + i + 5, x + w + 1, y + i + 6, 0xd13982bd);
        }
    }
}
