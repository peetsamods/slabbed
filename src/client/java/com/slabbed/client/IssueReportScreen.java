package com.slabbed.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.FittingMultiLineTextWidget;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** All entrypoints share the same editable draft and explicit review boundary. */
final class IssueReportScreen extends Screen {
    private final Screen parent;
    private final IssueReport versions;
    private final IssueReportSession session;
    private final Supplier<Iterable<IssueReport.ClientMod>> modSource;
    private final Consumer<String> clipboard;
    private final IssueReportSession.Browser browser;
    private String title = "";
    private IssueReport.Topic topic = IssueReport.Topic.UNSPECIFIED;
    private String message = "";
    private String steps = "";
    private String happened = "";
    private IssueReport.WorldType worldType = IssueReport.WorldType.UNSPECIFIED;
    private boolean includeMods;
    private String modText = "";
    private int collectionOmissions;
    private Button reviewButton;
    private boolean preferenceSaveFailed;

    IssueReportScreen(Screen parent, IssueReport versions) {
        this(parent, versions, IssueReportClient::loadedClientMods,
                text -> Minecraft.getInstance().keyboardHandler.setClipboard(text),
                IssueReportClient::openBrowser);
    }

    IssueReportScreen(Screen parent, IssueReport versions,
                      Supplier<Iterable<IssueReport.ClientMod>> modSource,
                      Consumer<String> clipboard, IssueReportSession.Browser browser) {
        super(Component.translatable(switch (versions.kind()) {
            case BUG -> "slabbed.report.entry";
            case FEATURE -> "slabbed.settings.feature";
            case FEEDBACK -> "slabbed.settings.feedback";
        }));
        this.parent = parent;
        this.versions = versions.versionsOnly();
        this.session = new IssueReportSession(this.versions);
        this.modSource = modSource;
        this.clipboard = clipboard;
        this.browser = browser;
    }

    private int contentWidth() {
        return Math.min(420, Math.max(80, width - 32));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float delta) {
        super.extractBackground(g, mx, my, delta);
        if (versions.kind() == IssueReport.Kind.BUG) return;
        int left = (width - contentWidth()) / 2 - 13;
        int right = width - left;
        int footer = height - (contentWidth() < 260 ? 52 : 30);
        g.fillGradient(left, 0, right, height, 0xf51b3046, 0xf70e1c2d);
        g.fill(left, 0, right, 27, 0xff213951);
        g.fill(left, 27, right, 28, 0xff456681);
        g.fill(left + 12, 27, left + 40, 28, 0xffffcf77);
        g.fill(left, footer - 1, right, footer, 0xff39536c);
        g.outline(left, 0, right - left, height, 0xff506983);
        if (font.width(getTitle()) < contentWidth() - 48) {
            String icon = versions.kind() == IssueReport.Kind.FEATURE ? "glowstone_dust" : "feather";
            g.blit(Identifier.withDefaultNamespace("textures/item/" + icon + ".png"),
                    left + 15, 6, left + 31, 22, 0, 1, 0, 1);
        }
    }

    @Override
    protected void init() {
        if (session.closed()) return;
        int contentWidth = contentWidth();
        boolean stackedFooter = contentWidth < 260;
        int footerHeight = stackedFooter ? 52 : 30;
        var layout = new HeaderAndFooterLayout(this, 28, footerHeight);
        layout.addTitleHeader(getTitle(), font);
        var content = LinearLayout.vertical().spacing(6);
        if (session.state() == IssueReportSession.State.EDIT) addDraft(content, contentWidth);
        else addReview(content, contentWidth);
        var scroll = new ScrollableLayout(minecraft, content, Math.max(20, height - 36 - footerHeight));
        scroll.setMinWidth(contentWidth);
        layout.addToContents(scroll);
        var footer = stackedFooter ? LinearLayout.vertical().spacing(4) : LinearLayout.horizontal().spacing(4);
        int buttonWidth = stackedFooter ? contentWidth : (contentWidth - 4) / 2;
        if (session.state() == IssueReportSession.State.EDIT) {
            reviewButton = footer.addChild(Button.builder(label("review"), button -> review())
                    .width(buttonWidth).build());
            updateReviewButton();
        } else {
            footer.addChild(Button.builder(label("edit"), button -> {
                session.back();
                rebuildWidgets();
            }).width(buttonWidth).build());
        }
        footer.addChild(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
                .width(buttonWidth).build());
        layout.addToFooter(footer);
        layout.arrangeElements();
        layout.visitWidgets(this::addRenderableWidget);
    }

    private void addDraft(LinearLayout content, int width) {
        if (versions.kind() != IssueReport.Kind.BUG) {
            addMessage(content, width);
            return;
        }
        content.addChild(Checkbox.builder(label("show_pause_button"), font).maxWidth(width)
                .selected(IssueReportPreferences.showPauseButton()).onValueChange((box, selected) -> {
                    preferenceSaveFailed = !IssueReportPreferences.setShowPauseButton(selected);
                    rebuildWidgets();
                }).build());
        content.addChild(text(label("menu_preference_hint"), width));
        if (preferenceSaveFailed) content.addChild(text(label("preference_save_failed"), width));
        content.addChild(text(label("draft_explanation"), width));
        addTitle(content, width, "title_hint");
        content.addChild(text(label("steps"), width));
        content.addChild(editor("steps", "steps_hint", steps, width, 54,
                value -> { steps = value; updateReviewButton(); }));
        content.addChild(text(label("happened"), width));
        content.addChild(editor("happened", "happened_hint", happened, width, 54,
                value -> { happened = value; updateReviewButton(); }));
        content.addChild(CycleButton.<IssueReport.WorldType>builder(
                        value -> Component.literal(value.label()), worldType)
                .withValues(IssueReport.WorldType.values())
                .create(0, 0, width, 20, label("world_type"),
                        (button, value) -> { worldType = value; updateReviewButton(); }));
        content.addChild(text(label("mods_scope"), width));
        content.addChild(Checkbox.builder(label("include_mods"), font).maxWidth(width)
                .selected(includeMods).onValueChange((box, selected) -> toggleMods(selected)).build());
        if (includeMods) {
            content.addChild(text(label("mods_edit"), width));
            content.addChild(editor("mods_edit", "mods_hint", modText, width, 90, value -> modText = value));
            if (collectionOmissions > 0) content.addChild(text(
                    Component.translatable("slabbed.report.omitted", collectionOmissions), width));
        }
        content.addChild(text(label("required"), width));
    }

    private void addTitle(LinearLayout content, int width, String hint) {
        content.addChild(text(label("short_title"), width));
        EditBox titleBox = content.addChild(new EditBox(font, width, 20, label("short_title")));
        titleBox.setMaxLength(IssueReport.MAX_TITLE_LENGTH);
        titleBox.setHint(label(hint));
        titleBox.setValue(title);
        titleBox.setResponder(value -> { title = value; updateReviewButton(); });
    }

    private void addMessage(LinearLayout content, int width) {
        boolean feature = versions.kind() == IssueReport.Kind.FEATURE;
        content.addChild(text(label(feature ? "feature_intro" : "feedback_intro").copy().withColor(0xffffcf77), width));
        if (feature) {
            content.addChild(CycleButton.<IssueReport.Topic>builder(
                    value -> label("topic." + value.name().toLowerCase(java.util.Locale.ROOT)), topic)
                    .withValues(IssueReport.Topic.values())
                    .create(0, 0, width, 20, label("topic"),
                            (button, value) -> { topic = value; updateReviewButton(); }));
        }
        addTitle(content, width, feature ? "idea_title" : "feedback_title");
        String field = feature ? "idea" : "feedback";
        content.addChild(text(label(field), width));
        content.addChild(editor(field, field + "_hint", message, width, 72,
                value -> { message = value; updateReviewButton(); }));
        content.addChild(text(label("message_privacy").copy().withColor(0xffbbcee1), width));
    }

    private MultiLineEditBox editor(String name, String hint, String value, int width, int height,
                                   Consumer<String> changed) {
        MultiLineEditBox box = MultiLineEditBox.builder().setPlaceholder(label(hint))
                .build(font, width, height, label(name));
        box.setCharacterLimit(Integer.MAX_VALUE);
        box.setValue(value);
        box.setValueListener(changed);
        return box;
    }

    private boolean ready() {
        if (versions.kind() != IssueReport.Kind.BUG) return draft().valid();
        return versions.withDetails(title, steps, happened, worldType, IssueReport.ModList.empty()).valid();
    }

    private void updateReviewButton() {
        if (reviewButton != null) reviewButton.active = session.state() == IssueReportSession.State.EDIT && ready();
    }

    private IssueReport draft() {
        if (versions.kind() != IssueReport.Kind.BUG) return IssueReport.message(versions.kind(), topic, title, message);
        IssueReport.ModList mods = includeMods
                ? IssueReport.editedMods(modText).withAdditionalOmissions(collectionOmissions)
                : IssueReport.ModList.empty();
        return versions.withDetails(title, steps, happened, worldType, mods);
    }

    private void review() {
        if (!session.closed() && session.review(draft())) rebuildWidgets();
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
            modText = collected.text();
            collectionOmissions = collected.omitted();
        } else clearMods();
        rebuildWidgets();
    }

    private void addReview(LinearLayout content, int width) {
        IssueReport report = session.report();
        boolean shortLink = report.prefilledUri().isPresent();
        content.addChild(text(label(shortLink ? "public_notice" : "long_notice"), width));
        content.addChild(new FittingMultiLineTextWidget(0, 0, width,
                Math.max(72, Math.min(144, height / 3)), Component.literal(report.copyText()), font));
        if (report.mods().hasContext()) {
            content.addChild(Button.builder(label("remove_mods"), button -> {
                if (session.closed()) return;
                includeMods = false;
                clearMods();
                session.back();
                session.review(draft());
                rebuildWidgets();
            }).width(width).build());
        }
        content.addChild(text(label(statusKey(shortLink)), width));
        Button open = content.addChild(Button.builder(label(shortLink ? "open" : "open_blank"), button -> {
            session.open(browser);
            rebuildWidgets();
        }).width(width).build());
        open.active = session.state() == IssueReportSession.State.REVIEW;
        content.addChild(Button.builder(label("copy_text"), button ->
                button.setMessage(label(session.copyText(clipboard) ? "text_copied" : "copy_failed")))
                .width(width).build());
        Button copyLink = content.addChild(Button.builder(label("copy"), button ->
                button.setMessage(label(session.copyLink(clipboard) ? "copied" : "copy_failed")))
                .width(width).build());
        copyLink.active = shortLink;
        content.addChild(text(label("safe_link"), width));
        EditBox link = content.addChild(new EditBox(font, width, 20, label("safe_link")));
        link.setMaxLength(IssueReport.MAX_URL_LENGTH);
        link.setValue(report.browserUri().toString());
        link.setEditable(false);
        link.moveCursorToStart(false);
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
    private MultiLineTextWidget text(Component message, int width) {
        return new MultiLineTextWidget(message, font).setMaxWidth(width);
    }
    private void clearMods() { modText = ""; collectionOmissions = 0; }

    @Override
    public Component getNarrationMessage() {
        String notice = session.state() == IssueReportSession.State.EDIT ? "draft_explanation"
                : session.report().prefilledUri().isPresent() ? "public_notice" : "long_notice";
        return getTitle().copy().append(". ").append(label(notice));
    }

    @Override
    public void onClose() {
        session.close();
        clearMods();
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void removed() {
        session.close();
        clearMods();
    }
}
