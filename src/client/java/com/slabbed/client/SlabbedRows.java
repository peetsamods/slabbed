package com.slabbed.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.Selectable;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.ElementListWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Scrollable text and controls built on Minecraft's native list and focus navigation. */
final class SlabbedRows extends ElementListWidget<SlabbedRows.Row> {
    @FunctionalInterface
    interface Contents {
        void draw(DrawContext context, int x, int y, int width, int height);
    }

    record PlacedWidget(ClickableWidget widget, int x, int y) { }

    private final TextRenderer font;
    private final int rowHeight;

    SlabbedRows(MinecraftClient client, int x, int y, int width, int height, int rowHeight) {
        super(client, width, Math.max(24, height), y, rowHeight);
        setX(x);
        font = client.textRenderer;
        this.rowHeight = rowHeight;
        centerListVertically = false;
    }

    @Override
    public int getRowWidth() {
        return getWidth() - 17;
    }

    @Override
    public int getRowLeft() {
        return getX() + 4;
    }

    @Override
    protected int getScrollbarX() {
        return getRight() - 6;
    }

    @Override
    protected void drawMenuListBackground(DrawContext context) { }

    @Override
    protected void drawHeaderAndFooterSeparators(DrawContext context) { }

    Row row(Contents contents, PlacedWidget... widgets) {
        var row = new Row(contents, List.copyOf(Arrays.asList(widgets)));
        addEntry(row);
        return row;
    }

    void paragraph(Text text, int color) {
        paragraph(text, color, false);
    }

    void paragraph(Text text, int color, boolean inset) {
        List<OrderedText> lines = font.wrapLines(text, getRowWidth() - 14);
        int stride = Math.max(1, (rowHeight - 4) / 10);
        for (int i = 0; i < lines.size(); i += stride) {
            var segment = new ArrayList<>(lines.subList(i, Math.min(lines.size(), i + stride)));
            row((context, x, y, w, h) -> {
                if (inset) context.fill(x, y, x + w, y + rowHeight, 0xff101c2b);
                for (int line = 0; line < segment.size(); line++) {
                    context.drawText(font, segment.get(line), x + (inset ? 7 : 4), y + 2 + 10 * line, color, false);
                }
            });
        }
    }

    void reset() {
        clearEntries();
        setScrollAmount(0);
    }

    boolean scrollKey(int key) {
        return switch (key) {
            case GLFW.GLFW_KEY_HOME -> {
                setScrollAmount(0.0);
                yield true;
            }
            case GLFW.GLFW_KEY_END -> {
                setScrollAmount(getMaxScroll());
                yield true;
            }
            case GLFW.GLFW_KEY_PAGE_UP -> {
                setScrollAmount(getScrollAmount() - getHeight() + rowHeight);
                yield true;
            }
            case GLFW.GLFW_KEY_PAGE_DOWN -> {
                setScrollAmount(getScrollAmount() + getHeight() - rowHeight);
                yield true;
            }
            default -> false;
        };
    }

    static final class Row extends ElementListWidget.Entry<Row> {
        private final Contents contents;
        private final List<PlacedWidget> widgets;
        private final List<ClickableWidget> controls;

        Row(Contents contents, List<PlacedWidget> widgets) {
            this.contents = contents;
            this.widgets = widgets;
            controls = widgets.stream().map(PlacedWidget::widget).toList();
        }

        @Override
        public void render(DrawContext context, int index, int y, int x, int width, int height,
                int mouseX, int mouseY, boolean hovered, float delta) {
            contents.draw(context, x, y, width, height);
            for (PlacedWidget placed : widgets) {
                var widget = placed.widget();
                widget.setX(x + placed.x());
                widget.setY(y + placed.y());
                widget.render(context, mouseX, mouseY, delta);
            }
        }

        @Override
        public List<? extends Element> children() {
            return controls;
        }

        @Override
        public List<? extends Selectable> selectableChildren() {
            return controls;
        }
    }
}
