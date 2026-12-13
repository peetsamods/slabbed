package com.slabbed.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

/** Scrollable text and controls built on Minecraft's native list and focus navigation. */
final class SlabbedRows extends ContainerObjectSelectionList<SlabbedRows.Row> {
    @FunctionalInterface
    interface Contents {
        void draw(GuiGraphics context, int x, int y, int width, int height);
    }

    record PlacedWidget(AbstractWidget widget, int x, int y) { }

    private final Font font;
    private final int rowHeight;

    SlabbedRows(Minecraft client, int x, int y, int width, int height, int rowHeight) {
        super(client, width, Math.max(24, height), y, rowHeight);
        setX(x);
        font = client.font;
        this.rowHeight = rowHeight;
        centerListVertically = false;
    }

    @Override
    protected void renderListBackground(GuiGraphics context) { }

    @Override
    protected void renderListSeparators(GuiGraphics context) { }

    @Override
    public int getRowWidth() {
        return width - 17;
    }

    @Override
    public int getRowLeft() {
        return getX() + 4;
    }

    @Override
    protected int getScrollbarPosition() {
        return getX() + getWidth() - 6;
    }

    Row row(Contents contents, PlacedWidget... widgets) {
        var row = new Row(contents, List.copyOf(Arrays.asList(widgets)));
        addEntry(row);
        return row;
    }

    void paragraph(Component text, int color) {
        paragraph(text, color, false);
    }

    void paragraph(Component text, int color, boolean inset) {
        List<FormattedCharSequence> lines = font.split(text, getRowWidth() - 14);
        int stride = Math.max(1, (rowHeight - 4) / 10);
        for (int i = 0; i < lines.size(); i += stride) {
            var segment = new ArrayList<>(lines.subList(i, Math.min(lines.size(), i + stride)));
            row((context, x, y, w, h) -> {
                if (inset) context.fill(x, y, x + w, y + rowHeight, 0xff101c2b);
                for (int line = 0; line < segment.size(); line++) {
                    context.drawString(font, segment.get(line), x + (inset ? 7 : 4), y + 2 + 10 * line, color, false);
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
                setScrollAmount(getScrollAmount() - height + rowHeight);
                yield true;
            }
            case GLFW.GLFW_KEY_PAGE_DOWN -> {
                setScrollAmount(getScrollAmount() + height - rowHeight);
                yield true;
            }
            default -> false;
        };
    }

    static final class Row extends ContainerObjectSelectionList.Entry<Row> {
        private final Contents contents;
        private final List<PlacedWidget> widgets;
        private final List<AbstractWidget> controls;

        Row(Contents contents, List<PlacedWidget> widgets) {
            this.contents = contents;
            this.widgets = widgets;
            controls = widgets.stream().map(PlacedWidget::widget).toList();
        }

        @Override
        public void render(GuiGraphics context, int index, int y, int x, int width, int height,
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
        public List<? extends GuiEventListener> children() {
            return controls;
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return controls;
        }
    }
}
