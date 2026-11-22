package com.greatestsnowman.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** Immutable, data-loaded tuning for fair bot perception, aim and tactics. */
public final class BotDifficulty {
    private static final String RESOURCE = "/bot-difficulty.json";
    private final Map<Integer, Level> levels;
    private final int firstClearBonus;
    private final int diminishingAfterMatchesPerHour;
    private final double diminishingMultiplier;

    private BotDifficulty(JsonNode root) {
        Map<Integer, Level> loaded = new HashMap<>();
        for (JsonNode row : root.path("levels")) {
            int level = integer(row, "level", 0);
            if (level < 1 || level > 10) continue;
            loaded.put(level, new Level(level, integer(row, "reactionMs", 700),
                    decimal(row, "aimErrorDegrees", 14), decimal(row, "targetLeading", 0),
                    decimal(row, "dodgeChance", 0.05), bool(row, "cover"), bool(row, "gifts"),
                    bool(row, "flanking"), bool(row, "dashDodge"), bool(row, "centerControl"),
                    bool(row, "chargedThrows"), bool(row, "focusWeakest"), bool(row, "retreatHeal"),
                    integer(row, "botCount", 1), integer(row, "winCoins", 10 + 5 * level)));
        }
        for (int level = 1; level <= 10; level++) {
            if (!loaded.containsKey(level)) throw new IllegalStateException("Missing bot difficulty level " + level);
        }
        levels = Map.copyOf(loaded);
        JsonNode rewards = root.path("rewards");
        firstClearBonus = integer(rewards, "firstClearBonus", 25);
        diminishingAfterMatchesPerHour = integer(rewards, "diminishingAfterMatchesPerHour", 10);
        diminishingMultiplier = Math.max(0, Math.min(1, decimal(rewards, "diminishingMultiplier", 0.5)));
    }

    public static BotDifficulty loadDefault() {
        try (InputStream input = BotDifficulty.class.getResourceAsStream(RESOURCE)) {
            if (input == null) throw new IllegalStateException("Missing bot difficulty data " + RESOURCE);
            return new BotDifficulty(new ObjectMapper().readTree(input));
        } catch (IOException error) {
            throw new IllegalStateException("Could not load bot difficulty data", error);
        }
    }

    public Level level(int level) { return levels.get(Math.max(1, Math.min(10, level))); }
    public int firstClearBonus() { return firstClearBonus; }
    public int diminishingAfterMatchesPerHour() { return diminishingAfterMatchesPerHour; }
    public double diminishingMultiplier() { return diminishingMultiplier; }
    public Map<String, Object> snapshot() {
        java.util.List<Map<String, Object>> rows = new java.util.ArrayList<>();
        for (int level = 1; level <= 10; level++) {
            Level d = level(level);
            rows.add(Map.ofEntries(Map.entry("level", d.level()), Map.entry("reactionMs", d.reactionMs()),
                    Map.entry("aimErrorDegrees", d.aimErrorDegrees()), Map.entry("targetLeading", d.targetLeading()),
                    Map.entry("dodgeChance", d.dodgeChance()), Map.entry("cover", d.cover()), Map.entry("gifts", d.gifts()),
                    Map.entry("flanking", d.flanking()), Map.entry("dashDodge", d.dashDodge()),
                    Map.entry("centerControl", d.centerControl()), Map.entry("chargedThrows", d.chargedThrows()),
                    Map.entry("focusWeakest", d.focusWeakest()), Map.entry("retreatHeal", d.retreatHeal()),
                    Map.entry("botCount", d.botCount()), Map.entry("winCoins", d.winCoins())));
        }
        return Map.of("levels", rows, "firstClearBonus", firstClearBonus,
                "diminishingAfterMatchesPerHour", diminishingAfterMatchesPerHour,
                "diminishingMultiplier", diminishingMultiplier);
    }

    private static int integer(JsonNode node, String key, int fallback) { return node.path(key).asInt(fallback); }
    private static double decimal(JsonNode node, String key, double fallback) {
        double value = node.path(key).asDouble(fallback);
        return Double.isFinite(value) ? value : fallback;
    }
    private static boolean bool(JsonNode node, String key) { return node.path(key).asBoolean(false); }

    /** POLYMORPHISM: the controller consumes one immutable difficulty profile for every level. */
    public record Level(int level, int reactionMs, double aimErrorDegrees, double targetLeading,
                        double dodgeChance, boolean cover, boolean gifts, boolean flanking,
                        boolean dashDodge, boolean centerControl, boolean chargedThrows,
                        boolean focusWeakest, boolean retreatHeal, int botCount, int winCoins) { }
}
