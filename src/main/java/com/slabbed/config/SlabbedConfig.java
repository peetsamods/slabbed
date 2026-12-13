package com.slabbed.config;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.slabbed.Slabbed;
import net.neoforged.fml.loading.FMLPaths;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.util.Set;
import java.util.HashSet;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Only placement reads this policy. A saved height never depends on a later setting (LAW.md). */
public record SlabbedConfig(PotSeat potSeat, boolean automaticSlabStacking, boolean lowerFullBlocks,
                            boolean mixedSlabs, boolean pourAbove, boolean onlySelected,
                            Set<ResourceLocation> selectedBlocks) {
    public static final int MAX_SELECTION = 16384;

    public SlabbedConfig {
        selectedBlocks = Set.copyOf(selectedBlocks);
        // ResourceLocations are ASCII. Reserve space for framing in the clientbound packet.
        if (selectedBlocks.size() > MAX_SELECTION
                || selectedBlocks.stream().anyMatch(id -> id.toString().length() > 32767)
                || selectedBlocks.stream().mapToLong(id -> id.toString().length() + 3L).sum() > 900_000) {
            throw new IllegalArgumentException("Selection exceeds the placement rules packet limit");
        }
    }

    public SlabbedConfig withSelection(boolean include, Set<ResourceLocation> ids) {
        return new SlabbedConfig(potSeat, automaticSlabStacking, lowerFullBlocks, mixedSlabs, pourAbove, include, ids);
    }

    public boolean adjusts(BlockState placed) {
        if (selectedBlocks.isEmpty()) return !onlySelected;
        return onlySelected == selectedBlocks.contains(BuiltInRegistries.BLOCK.getKey(placed.getBlock()));
    }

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
        return new SlabbedConfig(seat, automaticSlabStacking, lowerFullBlocks, mixedSlabs, pourAbove, onlySelected, selectedBlocks);
    }

    public SlabbedConfig withAutomaticSlabStacking(boolean enabled) {
        return new SlabbedConfig(potSeat, enabled, lowerFullBlocks, mixedSlabs, pourAbove, onlySelected, selectedBlocks);
    }

    public SlabbedConfig withFullBlocks(boolean enabled) {
        return new SlabbedConfig(potSeat, automaticSlabStacking, enabled, mixedSlabs, pourAbove, onlySelected, selectedBlocks);
    }

    public SlabbedConfig withMixing(boolean enabled) {
        return new SlabbedConfig(potSeat, automaticSlabStacking, lowerFullBlocks, enabled, pourAbove, onlySelected, selectedBlocks);
    }

    public SlabbedConfig withPourAbove(boolean enabled) {
        return new SlabbedConfig(potSeat, automaticSlabStacking, lowerFullBlocks, mixedSlabs, enabled, onlySelected, selectedBlocks);
    }

    public static SlabbedConfig defaults() {
        return new SlabbedConfig(PotSeat.valueOf(POT_SEAT_SHIPPED_DEFAULT), true, true, true, true, false, Set.of());
    }

    public static Path configFile() {
        return FMLPaths.CONFIGDIR.get().resolve("slabbed.json");
    }

    public static void init() {
        active = readFrom(configFile());
    }

    private static boolean enabled(JsonObject root, String key) {
        var value = root.get(key);
        return value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()
                || value.getAsBoolean();
    }

    public static SlabbedConfig readFrom(Path file) {
        if (file == null || !Files.exists(file)) return defaults();
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            if (root.get("formatVersion").getAsInt() != FORMAT_VERSION) return defaults();
            PotSeat seat = root.has("potSeat") ? PotSeat.valueOf(root.get("potSeat").getAsString()) : defaults().potSeat();
            Set<ResourceLocation> ids = new HashSet<>();
            if (root.has("selectedBlocks")) {
                for (var element : root.getAsJsonArray("selectedBlocks")) {
                    ids.add(ResourceLocation.parse(element.getAsString()));
                }
            }
            return new SlabbedConfig(seat, enabled(root, "automaticSlabStacking"),
                    enabled(root, "lowerFullBlocks"), enabled(root, "mixedSlabs"), enabled(root, "pourAbove"),
                    root.has("onlySelected") && root.get("onlySelected").getAsBoolean(), ids);
        } catch (IOException | RuntimeException exception) {
            Slabbed.LOGGER.warn("[slabbed] config unreadable; using defaults");
            return defaults();
        }
    }

    public static boolean apply(SlabbedConfig next) {
        return apply(configFile(), next);
    }

    public static boolean apply(Path path, SlabbedConfig next) {
        if (!writeTo(path, next)) return false;
        active = next;
        return true;
    }

    public static boolean writeTo(Path file, SlabbedConfig config) {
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
            root.addProperty("onlySelected", config.onlySelected);
            var ids = new com.google.gson.JsonArray();
            config.selectedBlocks.stream().map(ResourceLocation::toString).sorted().forEach(ids::add);
            root.add("selectedBlocks", ids);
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
