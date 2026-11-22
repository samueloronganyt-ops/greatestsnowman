package com.greatestsnowman.account;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/** Loads the single coin economy configuration and enforces kill anti-abuse rules. */
public final class RewardRules {
    private final int kill, matchWin, participation, firstWinOfDay, repeatVictimWindowSeconds;
    private final int minimumMatchSeconds, customMatchThresholdPerHour;
    private final double customRewardMultiplier, botRewardMultiplier, botKillMultiplier;
    private final Map<String, Long> lastKillByPair = new HashMap<>();

    public RewardRules(Path configFile, ObjectMapper mapper) {
        JsonNode config;
        try { config = mapper.readTree(Files.readString(configFile)); }
        catch (IOException error) { throw new IllegalStateException("Could not read coin rules: " + configFile, error); }
        kill = integer(config, "kill", 5);
        matchWin = integer(config, "matchWin", 50);
        participation = integer(config, "participation", 10);
        firstWinOfDay = integer(config, "firstWinOfDay", 25);
        repeatVictimWindowSeconds = integer(config, "repeatVictimWindowSeconds", 20);
        minimumMatchSeconds = integer(config, "minimumMatchSeconds", 60);
        customMatchThresholdPerHour = integer(config, "customMatchThresholdPerHour", 10);
        customRewardMultiplier = decimal(config, "customRewardMultiplier", 0.5);
        botRewardMultiplier = decimal(config, "botRewardMultiplier", 1.0);
        botKillMultiplier = decimal(config, "botKillMultiplier", 0.5);
    }

    public int killValue() { return kill; }
    public int minimumMatchSeconds() { return minimumMatchSeconds; }
    public int customMatchThresholdPerHour() { return customMatchThresholdPerHour; }
    public double customRewardMultiplier() { return customRewardMultiplier; }
    public double botRewardMultiplier() { return botRewardMultiplier; }
    public double botKillMultiplier() { return botKillMultiplier; }
    public int participationValue() { return participation; }
    public int winValue() { return matchWin; }
    public int firstWinOfDayValue() { return firstWinOfDay; }
    public boolean roomEligible(Collection<String> roomAccounts) {
        return roomAccounts != null && roomAccounts.size() >= 2
                && roomAccounts.stream().noneMatch(java.util.Objects::isNull)
                && roomAccounts.stream().distinct().count() == roomAccounts.size();
    }
    public boolean matchDurationEligible(long durationMillis) {
        return durationMillis >= minimumMatchSeconds * 1000L;
    }
    public double matchMultiplier(boolean customRoom, int completedCustomMatchesPastHour) {
        return customRoom && completedCustomMatchesPastHour >= customMatchThresholdPerHour
                ? customRewardMultiplier : 1.0;
    }

    public synchronized int killCoins(String killerAccount, String victimAccount,
                                      Collection<String> roomAccounts, long nowMillis, boolean victimIsBot) {
        lastKillByPair.entrySet().removeIf(entry -> nowMillis - entry.getValue() > repeatVictimWindowSeconds * 1000L);
        if (killerAccount == null || victimAccount == null || killerAccount.equals(victimAccount)
                || !roomEligible(roomAccounts)) return 0;
        String pair = killerAccount + "\u0000" + victimAccount;
        Long previous = lastKillByPair.put(pair, nowMillis);
        if (previous != null && nowMillis - previous < repeatVictimWindowSeconds * 1000L) return 0;
        double multiplier = victimIsBot ? botKillMultiplier : 1.0;
        return (int) Math.floor(kill * multiplier);
    }

    public CoinReward calculate(int killCoins, boolean won, boolean finishedEligibleMatch,
                                boolean firstDailyWin, double multiplier, int balance) {
        int kills = finishedEligibleMatch ? scale(killCoins, multiplier) : 0;
        int win = finishedEligibleMatch && won ? scale(matchWin, multiplier) : 0;
        int participationCoins = finishedEligibleMatch ? scale(participation, multiplier) : 0;
        int daily = finishedEligibleMatch && won && firstDailyWin ? scale(firstWinOfDay, multiplier) : 0;
        int total = kills + win + participationCoins + daily;
        return new CoinReward(kills, win, participationCoins, daily, total, balance + total);
    }

    private static int scale(int amount, double multiplier) {
        return amount <= 0 || !Double.isFinite(multiplier) ? 0 : (int) Math.floor(amount * Math.max(0, multiplier));
    }
    private static int integer(JsonNode node, String key, int fallback) {
        int value = node.path(key).asInt(fallback);
        return Math.max(0, value);
    }
    private static double decimal(JsonNode node, String key, double fallback) {
        double value = node.path(key).asDouble(fallback);
        return Double.isFinite(value) && value >= 0 ? value : fallback;
    }
}
