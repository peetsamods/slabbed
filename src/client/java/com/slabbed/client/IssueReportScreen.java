package com.slabbed.client;

import static com.slabbed.client.SlabbedRows.PlacedWidget;

import com.slabbed.client.SlabbedRows.PlacedWidget;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** The same reviewed-draft boundary applies to bugs, ideas and feedback. */
final class IssueReportScreen extends Screen {
    private final Screen parent;
    private final IssueReport versions;
    private final IssueReportSession session;
    private final Supplier<Iterable<IssueReport.ClientMod>> modSource;
    private final Consumer<String> clipboard;
    private final IssueReportSession.Browser browser;
    private String title = "";
    private String message = "";
    private String steps = "";
    private String happened = "";
    private IssueReport.Topic topic = IssueReport.Topic.UNSPECIFIED;
    private IssueReport.WorldType worldType = IssueReport.WorldType.UNSPECIFIED;
    private boolean includeMods;
    private String mods = "";
    private int collectionOmissions;
    private boolean preferenceSaveFailed;
    private Button review;
    private SlabbedRows rows;

    IssueReportScreen(Screen parent, IssueReport versions) {
        this(parent, versions, IssueReportClient::loadedClientMods,
                text -> Minecraft.getInstance().keyboardHandler.setClipboard(text), IssueReportClient::openBrowser);
    }

    IssueReportScreen(Screen parent, IssueReport versions, Supplier<Iterable<IssueReport.ClientMod>> modSource,
            Consumer<String> clipboard, IssueReportSession.Browser browser) {
        super(Component.translatable(switch (versions.kind()) {
            case BUG -> "slabbed.report.entry";
            case FEATURE -> "slabbed.settings.feature";
            case FEEDBACK -> "slabbed.settings.feedback";
        }));
        this.parent = parent;
        this.versions = versions.versionsOnly();
        session = new IssueReportSession(this.versions);
        this.modSource = modSource;
        this.clipboard = clipboard;
        this.browser = browser;
    }

    @Override
    protected void init() {
        if (session.closed()) return;
        int bodyWidth = Math.min(435, width - 20);
        int left = (width - bodyWidth) / 2;
        boolean editing = session.state() == IssueReportSession.State.EDIT;
        rows = addRenderableWidget(new SlabbedRows(minecraft, left, 30, bodyWidth, height - 65, editing ? 58 : 26));
        int buttonWidth = (bodyWidth - 8) / 2;
        if (editing) {
            addDraft();
            review = addRenderableWidget(Button.builder(label("review"), b -> {
                if (session.review(draft())) redraw(false);
            }).bounds(left, height - 27, buttonWidth, 20).build());
            refreshReview();
        } else {
            addReview();
            addRenderableWidget(Button.builder(label("edit"), b -> {
                session.back();
                redraw(false);
            }).bounds(left, height - 27, buttonWidth, 20).build());
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
                .bounds(left + bodyWidth - buttonWidth, height - 27, buttonWidth, 20).build());
    }

    private void addDraft() {
        if (versions.kind() != IssueReport.Kind.BUG) {
            boolean feature = versions.kind() == IssueReport.Kind.FEATURE;
            note(feature ? "feature_intro" : "feedback_intro", 0xffffcf77);
            if (feature) {
                int width = rows.getRowWidth() - 10;
                var chooser = CycleButton.<IssueReport.Topic>builder(
                                value -> label("topic." + value.name().toLowerCase(Locale.ROOT)))
                        .withValues(IssueReport.Topic.values()).withInitialValue(topic).create(0, 0, width, 22, label("topic"),
                                (button, value) -> { topic = value; refreshReview(); });
                controls(chooser);
            }
            title(feature ? "idea_title" : "feedback_title");
            String key = feature ? "idea" : "feedback";
            editor(key, key + "_hint", message, value -> { message = value; refreshReview(); });
            note("message_privacy", 0xffbbcee1);
            return;
        }

        checkbox("show_pause_button", IssueReportPreferences.showPauseButton(), selected -> {
            preferenceSaveFailed = !IssueReportPreferences.setShowPauseButton(selected);
            redraw(true);
        });
        note("menu_preference_hint", 0xffbbcee1);
        if (preferenceSaveFailed) note("preference_save_failed", 0xffffae99);
        note("draft_explanation", 0xffbbcee1);
        title("title_hint");
        editor("steps", "steps_hint", steps, value -> { steps = value; refreshReview(); });
        editor("happened", "happened_hint", happened, value -> { happened = value; refreshReview(); });
        controls(CycleButton.<IssueReport.WorldType>builder(value -> Component.literal(value.label()))
                .withValues(IssueReport.WorldType.values()).withInitialValue(worldType)
                .create(0, 0, rows.getRowWidth() - 10, 22, label("world_type"),
                        (button, value) -> { worldType = value; refreshReview(); }));
        note("mods_scope", 0xffbbcee1);
        checkbox("include_mods", includeMods, this::toggleMods);
        if (includeMods) {
            editor("mods_edit", "mods_hint", mods, value -> mods = value);
            if (collectionOmissions > 0) rows.paragraph(
                    Component.translatable("slabbed.report.omitted", collectionOmissions), 0xffffcf77);
        }
        note("required", 0xffbbcee1);
    }

    private void title(String hint) {
        var field = new EditBox(font, 0, 0, rows.getRowWidth() - 10, 20, label("short_title"));
        field.setMaxLength(IssueReport.MAX_TITLE_LENGTH);
        field.setHint(label(hint));
        field.setValue(title);
        field.setResponder(value -> { title = value; refreshReview(); });
        field("short_title", field);
    }

    private void editor(String key, String hint, String value, Consumer<String> changed) {
        var field = new MultiLineEditBox(font, 0, 0, rows.getRowWidth() - 10, 37, label(hint), label(key));
        field.setValue(value);
        field.setValueListener(changed);
        field(key, field);
    }

    private void field(String key, net.minecraft.client.gui.components.AbstractWidget widget) {
        rows.row((context, x, y, w, h) -> context.drawString(font, label(key), x + 4, y + 2, 0xffeef8ff),
                new PlacedWidget(widget, 4, 15));
    }

    private void controls(net.minecraft.client.gui.components.AbstractWidget widget) {
        rows.row((context, x, y, w, h) -> { }, new PlacedWidget(widget, 4, 4));
    }

    private void checkbox(String key, boolean selected, Consumer<Boolean> changed) {
        Component fullLabel = label(key);
        int labelWidth = Math.max(0, rows.getRowWidth() - 34);
        boolean clipped = font.width(fullLabel) > labelWidth;
        Component visible = clipped ? Component.literal(font.plainSubstrByWidth(fullLabel.getString(),
                Math.max(0, labelWidth - 8)) + "…") : fullLabel;
        var checkbox = new Checkbox(0, 0, rows.getRowWidth() - 10, 20, visible, selected) {
            @Override
            public void onPress() {
                super.onPress();
                changed.accept(selected());
            }
        };
        if (clipped) {
            checkbox.setTooltip(net.minecraft.client.gui.components.Tooltip.create(fullLabel));
        }
        controls(checkbox);
    }

    private void addReview() {
        IssueReport report = session.report();
        boolean shortLink = report.prefilledUri().isPresent();
        note(shortLink ? "public_notice" : "long_notice", 0xffffcf77);
        rows.paragraph(Component.literal(report.copyText()), 0xffeef8ff, true);
        if (report.mods().hasContext()) {
            controls(button("remove_mods", b -> {
                includeMods = false;
                clearMods();
                session.back();
                session.review(draft());
                redraw(false);
            }));
        }
        note(statusKey(shortLink), 0xffbbcee1);
        Button open = button(shortLink ? "open" : "open_blank", b -> {
            session.open(browser);
            redraw(true);
        });
        open.active = session.state() == IssueReportSession.State.REVIEW;
        controls(open);
        int half = (rows.getRowWidth() - 14) / 2;
        Button copyText = Button.builder(label("copy_text"), b ->
                b.setMessage(label(session.copyText(clipboard) ? "text_copied" : "copy_failed"))).width(half).build();
        Button copyLink = Button.builder(label("copy"), b ->
                b.setMessage(label(session.copyLink(clipboard) ? "copied" : "copy_failed"))).width(half).build();
        copyLink.active = shortLink;
        rows.row((context, x, y, w, h) -> { }, new PlacedWidget(copyText, 4, 4),
                new PlacedWidget(copyLink, 8 + half, 4));
        var link = new EditBox(font, 0, 0, rows.getRowWidth() - 10, 20, label("safe_link"));
        link.setMaxLength(IssueReport.MAX_URL_LENGTH);
        link.setValue(report.browserUri().toString());
        link.setEditable(false);
        link.moveCursorToStart();
        note("safe_link", 0xffbbcee1);
        controls(link);
    }

    private Button button(String key, Button.OnPress action) {
        return Button.builder(label(key), action).width(rows.getRowWidth() - 10).build();
    }

    private void note(String key, int color) {
        rows.paragraph(label(key), color);
    }

    private void redraw(boolean retainScroll) {
        double scroll = retainScroll ? rows.getScrollAmount() : 0;
        rebuildWidgets();
        rows.setScrollAmount(scroll);
    }

    private boolean ready() {
        return versions.kind() != IssueReport.Kind.BUG ? draft().valid()
                : versions.withDetails(title, steps, happened, worldType, IssueReport.ModList.empty()).valid();
    }

    private void refreshReview() {
        if (review != null) review.active = session.state() == IssueReportSession.State.EDIT && ready();
    }

    private IssueReport draft() {
        if (versions.kind() != IssueReport.Kind.BUG) return IssueReport.message(versions.kind(), topic, title, message);
        IssueReport.ModList included = includeMods
                ? IssueReport.editedMods(mods).withAdditionalOmissions(collectionOmissions) : IssueReport.ModList.empty();
        return versions.withDetails(title, steps, happened, worldType, included);
    }

    private void toggleMods(boolean selected) {
        if (session.closed() || includeMods == selected) return;
        includeMods = selected;
        if (selected) {
            IssueReport.ModList collected;
            try {
                collected = IssueReport.collectMods(modSource.get());
            } catch (RuntimeException | LinkageError failure) {
                collected = IssueReport.collectMods(null);
            }
            mods = collected.text();
            collectionOmissions = collected.omitted();
        } else clearMods();
        redraw(true);
    }

    private String statusKey(boolean shortLink) {
        return switch (session.state()) {
            case REQUESTED -> shortLink ? "requested" : "blank_requested";
            case FAILED -> "failed";
            default -> "ready";
        };
    }

    private Component label(String key) {
        if (versions.kind() != IssueReport.Kind.BUG) {
            key = switch (key) {
                case "draft_explanation" -> "message_privacy";
                case "review", "edit", "public_notice", "long_notice", "copy_text", "text_copied", "copy",
                        "requested", "failed", "blank_requested" -> "message_" + key;
                default -> key;
            };
        }
        return Component.translatable("slabbed.report." + key);
    }

    private void clearMods() {
        mods = "";
        collectionOmissions = 0;
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void renderBackground(GuiGraphics context) {
        super.renderBackground(context);
        int half = Math.min(225, width / 2 - 4);
        context.fillGradient(width / 2 - half, 2, width / 2 + half, height - 2, 0xf31d3349, 0xf5102033);
        context.fill(width / 2 - half, 28, width / 2 + half, 29, 0xff56758e);
        context.fill(width / 2 - half, height - 34, width / 2 + half, height - 33, 0xff56758e);
        context.drawCenteredString(font, getTitle(), width / 2, 12, 0xffffd582);
    }

    @Override
    public Component getNarrationMessage() {
        String notice = session.state() == IssueReportSession.State.EDIT ? "draft_explanation"
                : session.report().prefilledUri().isPresent() ? "public_notice" : "long_notice";
        var narration = getTitle().copy().append(". ").append(label(notice));
        if (session.state() != IssueReportSession.State.EDIT) {
            narration.append("\n").append(session.report().copyText());
        }
        return narration;
    }

    @Override
    public void onClose() {
        session.close();
        clearMods();
        minecraft.setScreen(parent);
    }

    @Override
    public void removed() {
        session.close();
        clearMods();
    }
}
