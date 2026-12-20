package com.slabbed.client;

import com.slabbed.config.SlabbedConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import java.net.URI;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;

import java.util.function.Supplier;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/** A single draft survives navigation and window changes until the player saves or cancels. */
public final class SlabbedSettingsScreen extends Screen {
    private static final int INK = 0xfff4f8ff, MUTED = 0xffbbcee1, SKY = 0xff94dafa, GOLD = 0xffffcf77;
    private static final Identifier LOGO = Identifier.fromNamespaceAndPath("slabbed", "icon.png");
    private static final Identifier STONE = Identifier.withDefaultNamespace("textures/block/stone.png");
    private static final URI GUIDE = URI.create("https://latitude-slabbed-field-guide.joolcode.chatgpt.site/slabbed/how-it-works");
    private static final String VERSION = FabricLoader.getInstance().getModContainer("slabbed")
            .map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("");
    private final Screen parent;
    private SlabbedConfig draft = SlabbedConfig.get();
    private boolean locked;
    private boolean shared;
    private boolean personalSupported;
    private boolean personalDraft = PersonalPlacementClient.preferred();

    @Override
    public void tick() {
        if (locked && (personalSupported != PersonalPlacementClient.supported()
                || shared != SlabbedConfig.receivedServerRules()
                || !draft.equals(SlabbedConfig.effective(minecraft.level)))) rebuildWidgets();
    }
    private boolean saveFailed;
    private int left, top, right, bottom, bodyX, bodyWidth, bodyTop;
    private boolean compact;
    private LinearLayout rows;
    private enum Page { BUILDING, CONTROLS, ADVANCED, HELP, ABOUT }
    private AbstractScrollArea aboutViewport;
    private double readingPosition;
    private Page page = Page.BUILDING;
    private boolean preferenceFailed;
    private enum Illustration { STACK, POT, MIX, WATER, BLOCK, KEYS, BOOK, REPORT }
    private enum Style { TAB, ACTION, PRIMARY, QUIET }

    public SlabbedSettingsScreen() {
        this(null);
    }

    public SlabbedSettingsScreen(Screen parent) {
        super(label("title"));
        this.parent = parent;
    }

    private static Component label(String name, Object... args) {
        return Component.translatable("slabbed.settings." + name, args);
    }

    @Override
    protected void init() {
        locked = minecraft.level != null && !minecraft.hasSingleplayerServer();
        personalSupported = locked && PersonalPlacementClient.supported();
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
        bodyX = left + (compact ? 10 : 124);
        bodyWidth = right - bodyX - 18;
        bodyTop = top + (compact ? 68 : 49);
        if (picking) {
            picker();
            return;
        }
        navigation();
        rows = LinearLayout.vertical().spacing(page == Page.ABOUT ? 8 : 5);
        buildRows();
        ScrollableLayout viewport = new ScrollableLayout(minecraft, rows, Math.max(24, bottom - 39 - bodyTop));
        viewport.setMinWidth(bodyWidth);
        viewport.setScrollbarSpacing(2);
        viewport.arrangeElements();
        viewport.setX(bodyX);
        viewport.setY(bodyTop);
        aboutViewport = null;
        viewport.visitWidgets(widget -> {
            addRenderableWidget(widget);
            if (page == Page.ABOUT && widget instanceof AbstractScrollArea scroll) {
                aboutViewport = scroll;
                scroll.setScrollAmount(readingPosition);
            }
        });
        footer();
    }

    private void navigation() {
        int step = compact ? (right - left - 16) / Page.values().length : 0;
        for (Page target : Page.values()) {
            int index = target.ordinal();
            addRenderableWidget(new Action(left + 9 + step * index, top + 43 + (compact ? 0 : index * 25),
                    compact ? step - 2 : 96, label(target.name().toLowerCase(java.util.Locale.ROOT)),
                    Style.TAB, target == page, b -> {
                        readingPosition = 0;
                        page = target;
                        rebuildWidgets();
                        setFocused(children().get(index));
                    }));
        }
    }

    private void buildRows() {
        if (locked && (page == Page.BUILDING || page == Page.ADVANCED)) note(shared ? "locked" : "local_only");
        switch (page) {
            case BUILDING -> building();
            case ADVANCED -> {
                action(label("exceptions").copy().append("   ·   " + draft.selectedBlocks().size()), b -> {
                    picking = true;
                    rebuildWidgets();
                    setFocused(search);
                });
                option("full", Illustration.BLOCK, () -> draft.lowerFullBlocks(),
                        () -> draft = draft.withFullBlocks(!draft.lowerFullBlocks()));
                stacking();
                materialsAndWater();
                note("future");
            }
            case CONTROLS -> controls();
            case HELP -> help();
            case ABOUT -> about();
        }
    }

    private void action(Component title, Button.OnPress press) {
        rows.addChild(new Action(0, 0, bodyWidth, title, Style.ACTION, false, press));
    }

    private void controls() {
        note("controls_hint");
        for (boolean up : new boolean[] {true, false}) {
            action(label(up ? "raise" : "lower").copy().append("   ·   ").append(ManualDyKeybind.binding(up)),
                    b -> minecraft.gui.setScreen(new KeyBindsScreen(this, minecraft.options)));
        }
        tip("mix_help", "normal", Illustration.MIX);
        option("pause", Illustration.REPORT, IssueReportPreferences::showPauseButton, () -> {
            preferenceFailed = !IssueReportPreferences.setShowPauseButton(!IssueReportPreferences.showPauseButton());
            rebuildWidgets();
        });
        if (preferenceFailed) rows.addChild(new net.minecraft.client.gui.components.MultiLineTextWidget(
                Component.translatable("slabbed.report.preference_save_failed"), font).setMaxWidth(bodyWidth));
    }

    private void help() {
        rows.addChild(new net.minecraft.client.gui.components.StringWidget(bodyWidth, 15,
                label("contact").copy().withColor(GOLD), font));
        contact("report", "spyglass", IssueReport.Kind.BUG);
        contact("feature", "glowstone_dust", IssueReport.Kind.FEATURE);
        contact("feedback", "feather", IssueReport.Kind.FEEDBACK);
        rows.addChild(new net.minecraft.client.gui.components.StringWidget(bodyWidth, 18,
                label("guide").copy().withColor(GOLD), font));
        tip("ordinary", "ordinary.text", Illustration.STACK);
        tip("mix_help", "normal", Illustration.MIX);
        tip("height", "height.text", Illustration.KEYS);
        tip("pour", "pour.text", Illustration.WATER);
        tip("multi", "multi.text", Illustration.BOOK);
        contactRow("online", "book", ConfirmLinkScreen.confirmLink(this, GUIDE));
    }

    private static final List<String> ABOUT_NOTE = List.of("about.title", "about.origin", "about.life", "about.hobby",
            "about.ai", "about.disclosure", "about.care", "about.contribute", "about.developers", "about.players");

    @Override
    public Component getNarrationMessage() {
        if (page != Page.ABOUT) return super.getNarrationMessage();
        var text = label("about.by").copy();
        for (String key : ABOUT_NOTE) text.append("\n").append(label(key));
        return text.append("\n").append(label("about.thanks"));
    }

    private void about() {
        for (String key : ABOUT_NOTE) {
            int color = switch (key) {
                case "about.title" -> GOLD;
                case "about.ai", "about.contribute" -> SKY;
                default -> INK;
            };
            paragraph(key, color);
        }
        signOff();

        var actions = rows.addChild(LinearLayout.horizontal().spacing(4));
        int split = (bodyWidth - 4) / 2;
        actions.addChild(new Action(0, 0, split, label("about.github"), Style.PRIMARY, false,
                ConfirmLinkScreen.confirmLink(this, URI.create("https://github.com/peetsamods/slabbed"))));
        actions.addChild(new Action(0, 0, bodyWidth - 4 - split, label("feedback"), Style.ACTION, false,
                b -> openContact(IssueReport.Kind.FEEDBACK)));
        var links = rows.addChild(LinearLayout.horizontal().spacing(4));
        int w = (bodyWidth - 8) / 3;
        links.addChild(projectLink("guide", GUIDE, w));
        links.addChild(projectLink("about.modrinth", URI.create("https://modrinth.com/mod/slabbed"), w));
        links.addChild(projectLink("about.curseforge", URI.create("https://www.curseforge.com/minecraft/mc-mods/slabbed"),
                bodyWidth - 8 - 2 * w));
    }

    private Action projectLink(String key, URI destination, int width) {
        return new Action(0, 0, width, label(key), Style.ACTION, false, ConfirmLinkScreen.confirmLink(this, destination));
    }

    private void paragraph(String key, int color) {
        rows.addChild(new net.minecraft.client.gui.components.MultiLineTextWidget(
                label(key).copy().withColor(color), font).setMaxWidth(bodyWidth - 6));
    }

    private void signOff() {
        var line = rows.addChild(LinearLayout.horizontal().spacing(6));
        line.addChild(new net.minecraft.client.gui.components.MultiLineTextWidget(
                label("about.thanks").copy().withColor(GOLD), font).setMaxWidth(bodyWidth - 92));
        line.addChild(new net.minecraft.client.gui.components.AbstractWidget(0, 0, 80, 42, Component.empty()) {
            @Override
            protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
                int x = getX() + 40, y = getY() + 23;
                preview.draw(g, Blocks.OAK_SLAB.defaultBlockState(), x, y, 18);
                preview.draw(g, Blocks.LANTERN.defaultBlockState(), x, y - 8, 22);
                preview.draw(g, Blocks.STONE_SLAB.defaultBlockState(), x - 13, y + 6, 18);
                preview.draw(g, Blocks.POTTED_POPPY.defaultBlockState(), x - 13, y - 2, 21);
                preview.draw(g, Blocks.STONE_SLAB.defaultBlockState(), x + 13, y + 6, 18);
                preview.draw(g, Blocks.OAK_SLAB.defaultBlockState(), x, y + 12, 18);
            }

            @Override
            protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput output) { }
        });
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (aboutViewport != null) {
            int step = Math.max(1, aboutViewport.getHeight() - 12);
            // Key numbers differ across Minecraft versions. The binding names are stable.
            double destination = switch (InputConstants.getKey(event).getName()) {
                case "key.keyboard.home" -> 0;
                case "key.keyboard.end" -> aboutViewport.maxScrollAmount();
                case "key.keyboard.page.up" -> aboutViewport.scrollAmount() - step;
                case "key.keyboard.page.down" -> aboutViewport.scrollAmount() + step;
                default -> Double.NaN;
            };
            if (!Double.isNaN(destination)) {
                aboutViewport.setScrollAmount(destination);
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public void removed() {
        if (aboutViewport != null) readingPosition = aboutViewport.scrollAmount();
        super.removed();
    }

    private void contact(String key, String icon, IssueReport.Kind kind) {
        contactRow(key, icon, b -> openContact(kind));
    }

    private void openContact(IssueReport.Kind kind) {
        minecraft.gui.setScreen(kind == IssueReport.Kind.BUG
                ? IssueReportClient.createScreen(this)
                : new IssueReportScreen(this, IssueReport.message(kind, IssueReport.Topic.UNSPECIFIED, "", "")));
    }

    private void contactRow(String key, String icon, Button.OnPress press) {
        var texture = Identifier.withDefaultNamespace("textures/item/" + icon + ".png");
        var row = rows.addChild(new Button(0, 0, bodyWidth, 28, label(key), press, Supplier::get) {
            @Override
            protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float delta) {
                int x = getX(), y = getY(), w = getWidth();
                boolean hot = isHoveredOrFocused();
                g.fillGradient(x, y, x + w, y + 28, hot ? 0xff355e7d : 0xff263d54, 0xff1b3046);
                g.outline(x, y, w, 28, hot ? SKY : 0xff405a73);
                g.blit(texture, x + 7, y + 6, x + 23, y + 22, 0, 1, 0, 1);
                g.text(font, fit(getMessage(), w - 54), x + 31, y + 10, hot ? GOLD : INK);
                g.text(font, "›", x + w - 15, y + 10, SKY);
            }
        });
        row.setTooltip(Tooltip.create(label(key + ".hint")));
    }

    private void tip(String title, String text, Illustration illustration) {
        var group = LinearLayout.horizontal().spacing(7);
        group.addChild(new net.minecraft.client.gui.components.AbstractWidget(0, 0, 36, 40, label(title)) {
            @Override
            protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
                illustrate(g, illustration, getX() + 18, getY() + 20, true);
            }

            @Override
            protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput output) {
                output.add(net.minecraft.client.gui.narration.NarratedElementType.TITLE, label(title));
                output.add(net.minecraft.client.gui.narration.NarratedElementType.HINT, label(text));
            }
        });
        var copy = group.addChild(LinearLayout.vertical().spacing(3));
        copy.addChild(new net.minecraft.client.gui.components.MultiLineTextWidget(
                label(title).copy().withColor(GOLD), font).setMaxWidth(bodyWidth - 50));
        copy.addChild(new net.minecraft.client.gui.components.MultiLineTextWidget(
                label(text).copy().withColor(MUTED), font).setMaxWidth(bodyWidth - 50));
        rows.addChild(group);
    }

    private void stacking() {
        option("stacking", Illustration.STACK, () -> draft.automaticSlabStacking(),
                () -> draft = draft.withAutomaticSlabStacking(!draft.automaticSlabStacking()));
    }

    private void materialsAndWater() {
        option("mix", Illustration.MIX, () -> draft.mixedSlabs(),
                () -> draft = draft.withMixing(!draft.mixedSlabs()));
        option("water", Illustration.WATER, () -> draft.pourAbove(),
                () -> draft = draft.withPourAbove(!draft.pourAbove()));
    }

    private void building() {
        if (personalSupported) {
            rows.addChild(new SettingRow("personal_placement", Illustration.BLOCK, () -> personalDraft,
                    () -> personalDraft = !personalDraft));
        }
        stacking();
        option("pot_seat", Illustration.POT, () -> draft.potSeat() == SlabbedConfig.PotSeat.FLUSH,
                () -> draft = draft.withSeat(draft.potSeat() == SlabbedConfig.PotSeat.FLUSH
                        ? SlabbedConfig.PotSeat.VANILLA_FLOAT : SlabbedConfig.PotSeat.FLUSH));
        materialsAndWater();
        note("future");
    }

    private void option(String key, Illustration art, Supplier<Boolean> enabled, Runnable change) {
        SettingRow row = rows.addChild(new SettingRow(key, art, enabled, change));
        row.active = (!locked || art == Illustration.REPORT)
                && !(art == Illustration.MIX && FabricLoader.getInstance().isModLoaded("offgrid"));
    }

    private void note(String key) {
        rows.addChild(new net.minecraft.client.gui.components.MultiLineTextWidget(label(key).copy().withColor(MUTED), font)
                .setMaxWidth(bodyWidth - 2));
    }

    private void footer() {
        int w = Math.min(84, (right - left - 38) / 3);
        int y = bottom - 28;
        if (!locked) addRenderableWidget(new Action(left + 9, y, Math.min(120, right - left - 30 - 2 * w),
                label("reset"), Style.QUIET, false, b -> {
                    draft = SlabbedConfig.defaults();
                    rebuildWidgets();
                }));
        addRenderableWidget(new Action(right - 14 - 2 * w, y, w, CommonComponents.GUI_CANCEL,
                Style.ACTION, false, b -> onClose()));
        addRenderableWidget(new Action(right - 9 - w, y, w, CommonComponents.GUI_DONE,
                Style.PRIMARY, false, b -> save()));
    }

    private void save() {
        if (personalSupported && !PersonalPlacementClient.save(personalDraft)) {
            saveFailed = true;
            return;
        }
        if (!locked && !draft.equals(SlabbedConfig.get())) {
            if (!SlabbedConfig.apply(draft)) {
                saveFailed = true;
                return;
            }
            var server = minecraft.getSingleplayerServer();
            if (server != null && server.isPublished()) {
                server.execute(() -> server.getPlayerList().getPlayers()
                        .forEach(com.slabbed.network.PlacementRulesPayload::send));
            }
        }
        onClose();
    }

    @Override
    public void onClose() {
        if (picking) {
            picking = false;
            rebuildWidgets();
            return;
        }
        minecraft.gui.setScreen(parent);
    }

    @Override
    protected void repositionElements() {
        if (aboutViewport != null) readingPosition = aboutViewport.scrollAmount();
        rebuildWidgets();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float delta) {
        if (minecraft.level == null) extractPanorama(g, delta);
        extractBlurredBackground(g);
        g.fill(0, 0, width, height, 0x6506111e);
        g.fill(left + 3, top + 4, right + 3, bottom + 4, 0x60000000);
        g.blit(STONE, left, top, right, bottom, 0, 1, 0, 1);
        g.fill(left, top, right, bottom, 0x99476280);
        g.fillGradient(left + 2, top + 2, right - 2, bottom - 2, 0xfa1b3046, 0xfc0e1c2d);
        g.fill(left + 2, top + 2, right - 2, top + 38, 0xff213951);
        g.fill(left + 2, top + 38, right - 2, top + 39, 0xff456681);
        g.fill(left + 10, top + 38, left + 42, top + 39, GOLD);
        int inset = page == Page.ABOUT ? 3 : 7;
        g.blit(LOGO, left + 3 + inset, top + inset, left + 43 - inset, top + 40 - inset, 0, 1, 0, 1);
        g.text(font, label("brand").copy().withStyle(net.minecraft.ChatFormatting.BOLD), left + 44, top + 9, INK);
        String subtitle = picking ? (selectionFull ? "limit" : "exceptions") : (page == Page.ABOUT ? "about.by" : "tagline");
        g.text(font, label(subtitle), left + 44, top + 22, GOLD);
        if (saveFailed && !picking) {
            g.fill(left + 43, top + 20, right - 4, top + 34, 0xff213951);
            g.text(font, fit(label("save_error"), right - left - 48), left + 44, top + 22, 0xffffb097);
        }
        if (!saveFailed && font.width(VERSION) + 166 < right - left) {
            g.text(font, VERSION, right - 12 - font.width(VERSION), top + (page == Page.ABOUT ? 9 : 15), MUTED);
        }
        if (!compact && !picking) {
            g.fill(left + 2, top + 39, bodyX - 11, bottom - 34, 0x52061121);
            g.fill(bodyX - 11, top + 39, bodyX - 10, bottom - 34, 0xff344c64);
        }
        g.fill(left + 2, bottom - 35, right - 2, bottom - 34, 0xff39536c);
    }

    private boolean picking, selectedOnly, selectionFull;
    private int resultPage, pages;
    private String query = "";
    private EditBox search;
    private final Map<Identifier, Entry> blocks = new TreeMap<>();

    private record Entry(Identifier id, Block block, Component name, String mod) {
        boolean matches(String term) {
            return id.toString().contains(term) || name.getString().toLowerCase(Locale.ROOT).contains(term)
                    || mod.toLowerCase(Locale.ROOT).contains(term);
        }
    }

    private void picker() {
        if (blocks.isEmpty()) {
            for (var id : BuiltInRegistries.BLOCK.keySet()) {
                Block block = BuiltInRegistries.BLOCK.getValue(id);
                if (block.asItem() == Items.AIR) continue;
                String mod = FabricLoader.getInstance().getModContainer(id.getNamespace())
                        .map(m -> m.getMetadata().getName()).orElse(id.getNamespace());
                blocks.put(id, new Entry(id, block, block.getName(), mod));
            }
        }
        for (var id : draft.selectedBlocks()) {
            blocks.putIfAbsent(id, new Entry(id, null, Component.literal(id.toString()), label("missing").getString()));
        }
        int x = left + 10, y = top + 45, w = right - left - 20;
        int side = Math.min(118, w / 3);
        boolean include = draft.onlySelected();
        var mode = addRenderableWidget(new Action(x, y, w - side - 5, label(include ? "include" : "exclude"),
                Style.ACTION, include, b -> {
                    draft = draft.withSelection(!include, draft.selectedBlocks());
                    rebuildWidgets();
                    setFocused(children().getFirst());
                }));
        mode.active = !locked;
        mode.setTooltip(Tooltip.create(label(locked ? "locked" : include ? "include.tip" : "exclude.tip")));
        addRenderableWidget(new Action(right - 10 - side, y, side, label("selected", draft.selectedBlocks().size()),
                Style.TAB, selectedOnly, b -> {
                    selectedOnly = !selectedOnly;
                    resultPage = 0;
                    rebuildWidgets();
                    setFocused(children().get(1));
                }));
        search = addRenderableWidget(new EditBox(font, x + 1, y + 26, w - 2, 19, label("search")));
        search.setMaxLength(128);
        search.setHint(label("search"));
        search.setValue(query);
        search.setResponder(text -> {
            int caret = search.getCursorPosition();
            query = text;
            resultPage = 0;
            rebuildWidgets();
            search.moveCursorTo(Math.min(caret, text.length()), false);
            setFocused(search);
        });
        String term = query.strip().toLowerCase(Locale.ROOT);
        List<Entry> matches = blocks.values().stream()
                .filter(e -> !selectedOnly && e.block != null || draft.selectedBlocks().contains(e.id))
                .filter(e -> e.matches(term)).toList();
        int capacity = Math.max(1, (bottom - 38 - (y + 50)) / 27);
        pages = Math.max(1, Math.ceilDiv(matches.size(), capacity));
        resultPage = Math.min(resultPage, pages - 1);
        int start = resultPage * capacity;
        int first = children().size();
        for (int i = start; i < Math.min(matches.size(), start + capacity); i++) {
            var row = addRenderableWidget(new BlockRow(matches.get(i), x, y + 50 + 27 * (i - start), w,
                    first + i - start));
            row.active = !locked;
        }
        if (matches.isEmpty()) {
            var message = label("none");
            addRenderableWidget(new net.minecraft.client.gui.components.StringWidget(
                    x, y + 50, w, 23, message.copy().withColor(GOLD), font));
        }
        int footer = bottom - 28;
        int edge = Math.min(85, (w - 120) / 2);
        if (!locked) addRenderableWidget(new Action(x, footer, edge, label("clear"), Style.QUIET, false, b -> {
            draft = draft.withSelection(false, java.util.Set.of());
            selectedOnly = selectionFull = false;
            resultPage = 0;
            rebuildWidgets();
        }));
        int mid = x + w / 2;
        addRenderableWidget(new Action(mid - 58, footer, 26, label("prev"), Style.ACTION, false,
                b -> changePage(-1))).active = resultPage > 0;
        addRenderableWidget(new net.minecraft.client.gui.components.StringWidget(mid - 32, footer, 64, 21,
                Component.literal((resultPage + 1) + " / " + pages).withColor(MUTED), font));
        addRenderableWidget(new Action(mid + 32, footer, 26, label("next"), Style.ACTION, false,
                b -> changePage(1))).active = resultPage + 1 < pages;
        addRenderableWidget(new Action(right - 10 - edge, footer, edge, CommonComponents.GUI_BACK,
                Style.PRIMARY, false, b -> onClose()));
    }

    private void changePage(int step) {
        resultPage = Math.clamp(resultPage + step, 0, pages - 1);
        rebuildWidgets();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (picking && vertical != 0) {
            changePage(vertical > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    private final class BlockRow extends Button {
        private final Entry entry;
        private final boolean selected;
        private final ItemStack icon;

        BlockRow(Entry e, int x, int y, int w, int index) {
            super(x, y, w, 25, e.name, b -> {
                var ids = new HashSet<>(draft.selectedBlocks());
                if (!ids.remove(e.id)) ids.add(e.id);
                try {
                    draft = draft.withSelection(draft.onlySelected(), ids);
                    selectionFull = false;
                } catch (IllegalArgumentException limit) {
                    selectionFull = true;
                }
                rebuildWidgets();
                SlabbedSettingsScreen.this.setFocused(children().get(Math.min(index, children().size() - 1)));
            }, DEFAULT_NARRATION);
            entry = e;
            selected = draft.selectedBlocks().contains(e.id);
            icon = e.block == null || minecraft.level == null ? null : new ItemStack(e.block.asItem());
            setMessage(e.name.copy().append(" · " + e.mod + " · ").append(label(selected ? "chosen" : "unchosen")));
            setTooltip(Tooltip.create(getMessage().copy().append("\n" + e.id)));
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float delta) {
            int x = getX(), y = getY(), w = getWidth();
            g.fill(x, y, x + w, y + 25, selected ? 0xff294f69 : 0xff22394e);
            g.outline(x, y, w, 25, isHoveredOrFocused() ? INK : selected ? SKY : 0xff405a73);
            if (icon != null) g.item(icon, x + 5, y + 4);
            else if (entry.block != null) preview.draw(g, entry.block.defaultBlockState(), x + 13, y + 18, 12);
            else g.text(font, "?", x + 10, y + 8, GOLD);
            g.text(font, fit(entry.name, w - 55), x + 28, y + 3, INK);
            g.text(font, fit(Component.literal(entry.mod + "  ·  " + entry.id), w - 55), x + 28, y + 14, MUTED);
            g.outline(x + w - 19, y + 7, 11, 11, selected ? GOLD : MUTED);
            if (selected) g.fill(x + w - 16, y + 10, x + w - 11, y + 15, GOLD);
        }
    }

    private final class Action extends Button {
        private final Style style;
        private final boolean selected;

        Action(int x, int y, int w, Component text, Style style, boolean selected, OnPress press) {
            super(x, y, w, 21, text, press, DEFAULT_NARRATION);
            this.style = style;
            this.selected = selected;
            if (font.width(text) > w - 8) setTooltip(Tooltip.create(text));
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float delta) {
            int x = getX(), y = getY(), w = getWidth();
            boolean hot = isHoveredOrFocused();
            int fill = style == Style.PRIMARY ? 0xff25668d : selected ? 0xff2c516e : 0xff23394e;
            if (style != Style.QUIET && style != Style.TAB || selected || hot) {
                g.fill(x, y, x + w, y + 21, hot ? 0xff355e7d : fill);
                g.outline(x, y, w, 21, hot ? INK : style == Style.PRIMARY ? SKY : 0xff506983);
            }
            if (selected) g.fill(x, y + 2, x + 2, y + 19, GOLD);
            String text = fit(getMessage(), w - 8);
            g.centeredText(font, text, x + w / 2, y + 6, selected ? GOLD : hot || style != Style.QUIET ? INK : MUTED);
        }
    }

    private String fit(Component text, int width) {
        return font.width(text) <= width ? text.getString() :
                font.plainSubstrByWidth(text.getString(), Math.max(0, width - 8)) + "…";
    }

    private final class SettingRow extends Button {
        private final String key;
        private final Illustration art;
        private final Supplier<Boolean> enabled;

        SettingRow(String key, Illustration art, Supplier<Boolean> enabled, Runnable change) {
            super(0, 0, SlabbedSettingsScreen.this.bodyWidth, 44, label(key),
                    b -> { change.run(); ((SettingRow) b).refresh(); }, DEFAULT_NARRATION);
            this.key = key;
            this.art = art;
            this.enabled = enabled;
            refresh();
            int lines = Math.max(font.split(label(key + ".on"), getWidth() - 56).size(),
                    font.split(label(key + ".off"), getWidth() - 56).size());
            setHeight(Math.max(43, 26 + 10 * lines));
        }

        private Component value() {
            if (art == Illustration.WATER) return label(enabled.get() ? "above" : "waterlog");
            if (art == Illustration.POT) return label(enabled.get() ? "flush" : "gap");
            return enabled.get() ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
        }

        private Component detail() {
            if (art == Illustration.MIX && FabricLoader.getInstance().isModLoaded("offgrid")) return label("offgrid");
            return label(key + (enabled.get() ? ".on" : ".off"));
        }

        private void refresh() {
            setMessage(label(key).copy().append("  ").append(value()).append(". ").append(detail()));
            if (font.width(label(key)) > getWidth() - 150) setTooltip(Tooltip.create(getMessage()));
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float delta) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean hot = isHoveredOrFocused();
            g.fillGradient(x, y, x + w, y + h, hot ? 0xff304e69 : 0xff263d54, 0xff1b3046);
            g.outline(x, y, w, h, hot ? SKY : 0xff3b5570);
            g.fill(x + 5, y + 4, x + 41, y + h - 4, 0xff14273a);
            illustrate(g, art, x + 23, y + h / 2, enabled.get());
            int valueWidth = Math.min(w / 3, Math.max(49, font.width(value()) + 16));
            int vx = x + w - valueWidth - 7;
            g.text(font, fit(label(key), vx - x - (active ? 52 : 60)), x + 47, y + 8, INK);
            if (!active) {
                g.outline(vx - 9, y + 7, 5, 6, GOLD);
                g.fill(vx - 10, y + 10, vx - 3, y + 16, GOLD);
            }
            g.fill(vx, y + 5, vx + valueWidth, y + 19, enabled.get() ? 0xff225774 : 0xff354558);
            g.centeredText(font, fit(value(), valueWidth - 6), vx + valueWidth / 2, y + 8,
                    enabled.get() ? SKY : INK);
            int lineY = y + 23;
            for (var line : font.split(detail(), w - 56)) {
                g.text(font, line, x + 47, lineY, MUTED, false);
                lineY += 10;
            }
        }
    }

    private final SlabPreview preview = new SlabPreview();

    private void illustrate(GuiGraphicsExtractor g, Illustration art, int x, int y, boolean on) {
        String icon = switch (art) {
            case BOOK -> "book";
            case KEYS -> "feather";
            case REPORT -> "writable_book";
            default -> null;
        };
        if (icon != null) {
            g.blit(Identifier.withDefaultNamespace("textures/item/" + icon + ".png"),
                    x - 10, y - 10, x + 10, y + 10, 0, 1, 0, 1);
            return;
        }
        if (art == Illustration.WATER) {
            if (!on) water(g, x, y + 11);
            preview.draw(g, Blocks.OAK_SLAB.defaultBlockState(), x, y + 3, 17);
            if (on) water(g, x, y - 5);
            return;
        }
        int floor = y + (art == Illustration.BLOCK ? 11 : 10);
        float size = switch (art) {
            case POT -> 21;
            case BLOCK -> 13;
            default -> 17;
        };
        int rise = Math.round(size * 0.45f);
        preview.draw(g, Blocks.STONE_SLAB.defaultBlockState(), x, floor, size);
        switch (art) {
            case POT -> preview.draw(g, Blocks.FLOWER_POT.defaultBlockState(), x, floor - rise - (on ? 0 : 8), 25);
            case STACK -> preview.draw(g, Blocks.OAK_SLAB.defaultBlockState(), x, floor - rise * (on ? 1 : 2), size);
            case MIX -> {
                if (on) preview.draw(g, Blocks.PURPUR_SLAB.defaultBlockState(), x, floor - rise, size);
            }
            case BLOCK -> preview.draw(g, Blocks.OAK_PLANKS.defaultBlockState(), x, floor - rise * (on ? 1 : 2), size);
            default -> { }
        }
    }

    private static void water(GuiGraphicsExtractor g, int x, int y) {
        // Project the surface and two translucent faces onto the same footprint as the slab.
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        waterFace(g, new org.joml.Matrix3x2f(12, 5, -12, 5, 0, -12), 0xe669c6ef);
        waterFace(g, new org.joml.Matrix3x2f(12, 5, 0, 7, -12, -7), 0xd23f8ed4);
        waterFace(g, new org.joml.Matrix3x2f(12, -5, 0, 7, 0, -2), 0xd22970b8);
        pose.popMatrix();
    }

    private static void waterFace(GuiGraphicsExtractor g, org.joml.Matrix3x2f face, int color) {
        g.pose().pushMatrix();
        g.pose().mul(face);
        g.fill(0, 0, 1, 1, color);
        g.pose().popMatrix();
    }
}
