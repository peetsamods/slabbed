package com.slabbed.client;

import com.slabbed.config.SlabbedConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.function.Supplier;

/** A single draft survives navigation and window changes until the player saves or cancels. */
public final class SlabbedSettingsScreen extends Screen {
    private static final int INK = 0xfff4f8ff, MUTED = 0xffbbcee1, SKY = 0xff94dafa, GOLD = 0xffffcf77;
    private static final Identifier LOGO = Identifier.fromNamespaceAndPath("slabbed", "icon.png");
    private static final Identifier STONE = Identifier.withDefaultNamespace("textures/block/stone.png");
    private static final String VERSION = FabricLoader.getInstance().getModContainer("slabbed")
            .map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("");
    private final Screen parent;
    private SlabbedConfig draft = SlabbedConfig.get();
    private int left, top, right, bottom, bodyX, bodyWidth, bodyTop;
    private boolean compact;
    private LinearLayout rows;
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
        navigation();
        rows = LinearLayout.vertical().spacing(5);
        buildRows();
        ScrollableLayout viewport = new ScrollableLayout(minecraft, rows, Math.max(24, bottom - 39 - bodyTop));
        viewport.setMinWidth(bodyWidth);
        viewport.setScrollbarSpacing(2);
        viewport.arrangeElements();
        viewport.setX(bodyX);
        viewport.setY(bodyTop);
        viewport.visitWidgets(this::addRenderableWidget);
        footer();
    }

    private void navigation() {
        addRenderableWidget(new Action(left + 9, top + 43, compact ? 74 : 96, label("building"),
                Style.TAB, true, b -> {}));
    }

    private void buildRows() {
        option("stacking", Illustration.STACK, draft::automaticSlabStacking,
                () -> draft = draft.withAutomaticSlabStacking(!draft.automaticSlabStacking()));
        option("pot_seat", Illustration.POT, () -> draft.potSeat() == SlabbedConfig.PotSeat.FLUSH,
                () -> draft = SlabbedConfig.withPotSeat(draft.potSeat() == SlabbedConfig.PotSeat.FLUSH
                        ? SlabbedConfig.PotSeat.VANILLA_FLOAT : SlabbedConfig.PotSeat.FLUSH)
                        .withAutomaticSlabStacking(draft.automaticSlabStacking()));
        note("future");
    }

    private void option(String key, Illustration art, Supplier<Boolean> enabled, Runnable change) {
        rows.addChild(new SettingRow(key, art, enabled, change));
    }

    private void note(String key) {
        rows.addChild(new net.minecraft.client.gui.components.MultiLineTextWidget(label(key).copy().withColor(MUTED), font)
                .setMaxWidth(bodyWidth - 2));
    }

    private void footer() {
        int w = Math.min(84, (right - left - 38) / 3);
        int y = bottom - 28;
        addRenderableWidget(new Action(left + 9, y, Math.min(120, right - left - 30 - 2 * w),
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
        if (!draft.equals(SlabbedConfig.get())) SlabbedConfig.apply(draft);
        onClose();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    protected void repositionElements() {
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
        g.blit(LOGO, left + 10, top + 7, left + 36, top + 33, 0, 1, 0, 1);
        g.text(font, label("brand").copy().withStyle(net.minecraft.ChatFormatting.BOLD), left + 44, top + 9, INK);
        g.text(font, label("tagline"), left + 44, top + 22, GOLD);
        if (font.width(VERSION) + 166 < right - left) {
            g.text(font, VERSION, right - 12 - font.width(VERSION), top + 15, MUTED);
        }
        if (!compact) {
            g.fill(left + 2, top + 39, bodyX - 11, bottom - 34, 0x52061121);
            g.fill(bodyX - 11, top + 39, bodyX - 10, bottom - 34, 0xff344c64);
        }
        g.fill(left + 2, bottom - 35, right - 2, bottom - 34, 0xff39536c);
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
            if (art == Illustration.POT) return label(enabled.get() ? "flush" : "gap");
            return enabled.get() ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
        }

        private Component detail() {
            return label(key + (enabled.get() ? ".on" : ".off"));
        }

        private void refresh() {
            setMessage(label(key).copy().append("  ").append(value()).append(". ").append(detail()));
            setTooltip(Tooltip.create(getMessage()));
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
            g.text(font, fit(label(key), vx - x - 52), x + 47, y + 8, INK);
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

    // Title menus have textures before they have a world with bound item components.
    private static final Identifier WOOD = Identifier.withDefaultNamespace("textures/block/oak_planks.png");
    private static final Identifier POT = Identifier.withDefaultNamespace("textures/item/flower_pot.png");

    private static void slab(GuiGraphicsExtractor g, Identifier texture, int x, int y) {
        g.blit(texture, x - 10, y, x + 10, y + 8, 0, 1, 0.5f, 1);
        g.fill(x - 10, y, x + 10, y + 1, 0x55ffffff);
        g.fill(x - 10, y + 7, x + 10, y + 8, 0x55000000);
        g.fill(x + 6, y + 1, x + 10, y + 7, 0x39000000);
    }

    private static void illustrate(GuiGraphicsExtractor g, Illustration art, int x, int y, boolean on) {
        slab(g, STONE, x, y + 5);
        int seat = y + 5 - (on ? 0 : 7);
        if (art == Illustration.POT) {
            g.blit(POT, x - 8, seat - 14, x + 8, seat + 2, 0, 1, 0, 1);
        } else {
            slab(g, WOOD, x, seat - 8);
        }
    }
}
