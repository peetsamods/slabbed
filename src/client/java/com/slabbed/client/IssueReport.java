package com.slabbed.client;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/** Immutable reviewed text shared by the preview, clipboard and browser. */
record IssueReport(String minecraft, String loader, String slabbed, String fabricApi,
                   String title, String steps, String description, WorldType worldType, ModList mods,
                   Kind kind, Topic topic) {
    enum Kind { BUG, FEATURE, FEEDBACK }

    enum Topic {
        UNSPECIFIED(""), BUILDING("Building and placement"), SETTINGS("New settings"),
        COMPATIBILITY("Mod compatibility"), VERSION("Minecraft version support"),
        ACCESSIBILITY("Accessibility"), OTHER("Something else");

        final String category;
        Topic(String category) { this.category = category; }
    }

    static final String DESTINATION = "https://github.com/peetsamods/slabbed/issues/new";
    static final int MAX_URL_LENGTH = 2048;
    static final int MAX_VERSION_LENGTH = 80;
    static final int MAX_TITLE_LENGTH = 100;
    static final int MAX_MOD_ROWS = 4096;
    private static final Set<String> STARTER_TEXT = Set.of(
            "describe the symptoms here.", "describe the symptoms here",
            "describe what you expected.", "describe what you expected",
            "tell me what you clicked or did, in order, so i can try it too.",
            "tell me what you clicked or did, in order, so i can try it too. 1.", "1.");

    enum WorldType {
        UNSPECIFIED("Choose one"), SINGLEPLAYER("Singleplayer"), MULTIPLAYER("Multiplayer"),
        MENUS("Before joining a world");
        private final String label;
        WorldType(String label) { this.label = label; }
        String label() { return label; }
    }

    /** Raw loaded-client metadata; no other metadata field is accepted by this boundary. */
    record ClientMod(String id, String version) { }

    static final class ModList {
        private final List<ClientMod> rows;
        private final int omitted;

        private ModList(List<ClientMod> rows, int omitted) {
            this.rows = List.copyOf(rows);
            this.omitted = omitted;
        }

        static ModList empty() { return new ModList(List.of(), 0); }
        List<ClientMod> rows() { return rows; }
        int omitted() { return omitted; }
        boolean hasContext() { return !rows.isEmpty() || omitted > 0; }
        String text() {
            return String.join("\n", rows.stream().map(row -> row.id() + " " + row.version()).toList());
        }
        ModList withAdditionalOmissions(int count) {
            return new ModList(rows, (int) Math.min(Integer.MAX_VALUE, (long) omitted + Math.max(0, count)));
        }
    }

    IssueReport(String minecraft, String loader, String slabbed, String fabricApi) {
        this(minecraft, loader, slabbed, fabricApi, "", "", "", WorldType.UNSPECIFIED, ModList.empty(), Kind.BUG, Topic.UNSPECIFIED);
    }

    IssueReport {
        minecraft = safeVersion(minecraft);
        loader = safeVersion(loader);
        slabbed = safeVersion(slabbed);
        fabricApi = safeVersion(fabricApi);
        title = title == null ? "" : title.strip();
        steps = steps == null ? "" : steps.strip();
        description = description == null ? "" : description.strip();
        if (kind != Kind.BUG) {
            minecraft = loader = slabbed = fabricApi = "";
            worldType = WorldType.UNSPECIFIED;
            mods = ModList.empty();
            steps = "";
        }
        if (kind != Kind.FEATURE || topic == null) topic = Topic.UNSPECIFIED;
        worldType = worldType == null ? WorldType.UNSPECIFIED : worldType;
        mods = mods == null ? ModList.empty() : mods;
    }

    private static String safeVersion(String value) {
        // Reject, rather than truncate, malformed version context.
        return value != null && value.length() <= MAX_VERSION_LENGTH
                && value.matches("[0-9][0-9A-Za-z.+_-]*") ? value : "unavailable";
    }

    IssueReport withDetails(String title, String steps, String happened, WorldType type, ModList mods) {
        return new IssueReport(minecraft, loader, slabbed, fabricApi, title, steps, happened, type, mods, Kind.BUG, Topic.UNSPECIFIED);
    }

    static IssueReport message(Kind kind, Topic topic, String title, String description) {
        if (kind != Kind.FEATURE && kind != Kind.FEEDBACK) throw new IllegalArgumentException("Expected a message");
        return new IssueReport(null, null, null, null, title, "", description, WorldType.UNSPECIFIED,
                ModList.empty(), kind, topic);
    }

    IssueReport versionsOnly() {
        return kind == Kind.BUG ? new IssueReport(minecraft, loader, slabbed, fabricApi)
                : message(kind, Topic.UNSPECIFIED, "", "");
    }

    boolean valid() {
        if (title.isBlank() || title.length() > MAX_TITLE_LENGTH || !wellFormed(title)
                || !meaningful(description)) return false;
        return switch (kind) {
            case BUG -> meaningful(steps) && worldType != WorldType.UNSPECIFIED;
            case FEATURE -> topic != Topic.UNSPECIFIED;
            case FEEDBACK -> true;
        };
    }

    static boolean meaningful(String text) {
        if (text == null || text.isBlank() || !wellFormed(text)) return false;
        String normalized = text.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        return !STARTER_TEXT.contains(normalized) && text.codePoints().anyMatch(Character::isLetterOrDigit);
    }

    private static boolean wellFormed(String text) {
        for (int index = 0; index < text.length(); index++) {
            char value = text.charAt(index);
            if (Character.isHighSurrogate(value)) {
                if (++index >= text.length() || !Character.isLowSurrogate(text.charAt(index))) return false;
            } else if (Character.isLowSurrogate(value)) return false;
        }
        return true;
    }

    static ModList collectMods(Iterable<ClientMod> input) {
        var rows = new TreeMap<String, ClientMod>();
        int inspected = 0;
        int omitted = 0;
        if (input == null) return new ModList(List.of(), 1);
        for (ClientMod row : input) {
            if (inspected++ >= MAX_MOD_ROWS || row == null || row.id() == null || row.version() == null
                    || row.id().length() > 64 || row.version().length() > MAX_VERSION_LENGTH
                    || !row.id().matches("[a-z][a-z0-9_-]*")
                    || !row.version().matches("[0-9A-Za-z][0-9A-Za-z.+_-]*")) {
                omitted++;
            } else if (rows.putIfAbsent(row.id(), row) != null) omitted++;
        }
        return new ModList(List.copyOf(rows.values()), omitted);
    }

    static ModList editedMods(String text) {
        var rows = new ArrayList<ClientMod>();
        if (text != null) {
            text.lines().filter(line -> !line.isBlank()).forEach(line -> {
                String[] pair = line.strip().split("\\s+", 2);
                rows.add(new ClientMod(pair[0], pair.length == 2 ? pair[1] : null));
            });
        }
        return collectMods(rows);
    }

    String diagnostics() {
        return "Minecraft: " + minecraft + "\nFabric Loader: " + loader
                + "\nSlabbed: " + slabbed + "\nFabric API: " + fabricApi;
    }

    private String issueTitle() {
        return switch (kind) {
            case BUG -> title;
            case FEATURE -> "[Feature request · " + topic.category + "] " + title;
            case FEEDBACK -> "[Feedback] " + title;
        };
    }

    String body() {
        if (kind == Kind.FEATURE) return "### Feature request\n" + topic.category + "\n\n" + description + "\n";
        if (kind == Kind.FEEDBACK) return "### Feedback\n" + description + "\n";
        return "### Client versions\n" + diagnostics()
                + "\n\n### Where were you playing?\n" + worldType.label()
                + "\n\n### What did you do?\n" + steps
                + "\n\n### What happened?\n" + description
                + (mods.hasContext() ? "\n\n### Included client mods\n"
                + "Client IDs and versions reviewed by the reporter; this list may be edited or partial."
                + " Server-only mods, resource packs, shaders and configuration are not automatically collected.\n"
                + (mods.rows().isEmpty() ? "No mod entries included.\n" : "~~~text\n" + mods.text() + "\n~~~\n")
                + (mods.omitted() == 0 ? "" : "Omitted " + mods.omitted()
                + " invalid, duplicate or over-limit entries; this is not a complete inventory.\n") : "") + "\n";
    }

    String copyText() { return "Title: " + issueTitle() + "\n\n" + body(); }

    Optional<URI> prefilledUri() {
        if (!valid()) return Optional.empty();
        String body = body();
        String subject = issueTitle();
        // Encoding cannot make these strings shorter. Avoid encoding large clipboard-only reports.
        if (DESTINATION.length() + subject.length() + body.length() > MAX_URL_LENGTH) return Optional.empty();
        String url = DESTINATION + "?title=" + URLEncoder.encode(subject, StandardCharsets.UTF_8) + "&body="
                + URLEncoder.encode(body, StandardCharsets.UTF_8);
        return url.length() <= MAX_URL_LENGTH ? Optional.of(URI.create(url)) : Optional.empty();
    }

    URI browserUri() {
        if (!valid()) throw new IllegalStateException("An actual description must be reviewed first");
        return prefilledUri().orElseGet(() -> URI.create(DESTINATION));
    }
}
