package com.slabbed.config;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.slabbed.Slabbed;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Only placement reads this policy. A saved height never depends on a later setting (LAW.md). */
public record SlabbedConfig(PotSeat potSeat, boolean automaticSlabStacking, boolean lowerFullBlocks,
                            boolean mixedSlabs, boolean pourAbove) {
    public enum PotSeat { FLUSH, VANILLA_FLOAT }

    public static final String POT_SEAT_SHIPPED_DEFAULT = "FLUSH";
    public static final int FORMAT_VERSION = 1;
    private static volatile SlabbedConfig active = defaults();
    private static volatile SlabbedConfig remote;

    public static SlabbedConfig get() {
        return active;
    }

    public static SlabbedConfig effective(BlockGetter world) {
        var received = remote;
        return received != null && world instanceof Level level && level.isClientSide() ? received : active;
    }

    private static volatile boolean shared;

    public static boolean receivedServerRules() {
        return shared;
    }

    public static void setRemote(SlabbedConfig rules, boolean complete) {
        remote = rules;
        shared = complete;
    }

    public static boolean automaticSlabStacking(BlockGetter world) {
        return effective(world).automaticSlabStacking();
    }

    public static SlabbedConfig withPotSeat(PotSeat seat) {
        return defaults().withSeat(seat == null ? defaults().potSeat() : seat);
    }

    public SlabbedConfig withSeat(PotSeat seat) {
        return new SlabbedConfig(seat, automaticSlabStacking, lowerFullBlocks, mixedSlabs, pourAbove);
    }

    public SlabbedConfig withAutomaticSlabStacking(boolean enabled) {
        return new SlabbedConfig(potSeat, enabled, lowerFullBlocks, mixedSlabs, pourAbove);
    }

    public SlabbedConfig withFullBlocks(boolean enabled) {
        return new SlabbedConfig(potSeat, automaticSlabStacking, enabled, mixedSlabs, pourAbove);
    }

    public SlabbedConfig withMixing(boolean enabled) {
        return new SlabbedConfig(potSeat, automaticSlabStacking, lowerFullBlocks, enabled, pourAbove);
    }

    public SlabbedConfig withPourAbove(boolean enabled) {
        return new SlabbedConfig(potSeat, automaticSlabStacking, lowerFullBlocks, mixedSlabs, enabled);
    }

    public static SlabbedConfig defaults() {
        return new SlabbedConfig(PotSeat.valueOf(POT_SEAT_SHIPPED_DEFAULT), true, true, true, true);
    }

    static Path configFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("slabbed.json");
    }

    public static void init() {
        active = readFrom(configFile());
    }

    private static boolean enabled(JsonObject root, String key) {
        var value = root.get(key);
        return value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()
                || value.getAsBoolean();
    }

    static SlabbedConfig readFrom(Path file) {
        if (file == null || !Files.exists(file)) return defaults();
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            if (root.get("formatVersion").getAsInt() != FORMAT_VERSION) return defaults();
            PotSeat seat = root.has("potSeat") ? PotSeat.valueOf(root.get("potSeat").getAsString()) : defaults().potSeat();
            return new SlabbedConfig(seat, enabled(root, "automaticSlabStacking"),
                    enabled(root, "lowerFullBlocks"), enabled(root, "mixedSlabs"), enabled(root, "pourAbove"));
        } catch (IOException | RuntimeException exception) {
            Slabbed.LOGGER.warn("[slabbed] config unreadable; using defaults");
            return defaults();
        }
    }

    public static boolean apply(SlabbedConfig next) {
        return apply(configFile(), next);
    }

    static boolean apply(Path path, SlabbedConfig next) {
        if (!writeTo(path, next)) return false;
        active = next;
        return true;
    }

    static boolean writeTo(Path file, SlabbedConfig config) {
        if (file == null || config == null) return false;
        Path temporary = null;
        try {
            JsonObject root = new JsonObject();
            root.addProperty("formatVersion", FORMAT_VERSION);
            root.addProperty("potSeat", config.potSeat.name());
            root.addProperty("automaticSlabStacking", config.automaticSlabStacking);
            root.addProperty("lowerFullBlocks", config.lowerFullBlocks);
            root.addProperty("mixedSlabs", config.mixedSlabs);
            root.addProperty("pourAbove", config.pourAbove);
            Path directory = file.toAbsolutePath().getParent();
            Files.createDirectories(directory);
            temporary = Files.createTempFile(directory, "slabbed-", ".tmp");
            Files.writeString(temporary, new GsonBuilder().setPrettyPrinting().create().toJson(root));
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException | RuntimeException exception) {
            Slabbed.LOGGER.warn("[slabbed] Could not save placement settings");
            return false;
        } finally {
            if (temporary != null) {
                try { Files.deleteIfExists(temporary); } catch (IOException ignored) { }
            }
        }
    }

    /** Restore the prior value in a finally block before the synchronous test returns. */
    public static SlabbedConfig setActiveForTesting(SlabbedConfig next) {
        SlabbedConfig previous = active;
        active = next == null ? defaults() : next;
        return previous;
    }
}
