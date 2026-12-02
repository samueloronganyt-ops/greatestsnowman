package com.greatestsnowman.account;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CoinEconomyTest {
    @TempDir Path temporaryDirectory;
    private final ObjectMapper mapper = new ObjectMapper();
    private final RewardRules rules = new RewardRules(Path.of("config", "coin-rewards.json"), mapper);

    @Test
    void rewardCalculationIncludesKillsParticipationWinAndFirstDailyWin() {
        CoinReward reward = rules.calculate(10, true, true, true, 1, 4);
        assertEquals(new CoinReward(10, 50, 10, 25, 95, 99), reward);
        assertEquals(47, rules.calculate(10, true, true, true, 0.5, 0).total());
        assertEquals(0, rules.calculate(10, true, false, true, 1, 0).total());
    }

    @Test
    void killAntiAbuseRejectsSelfDuplicateRoomAndRepeatedVictim() {
        assertEquals(0, rules.killCoins("same", "same", List.of("same", "same"), 1_000, false));
        assertEquals(0, rules.killCoins("a", "b", List.of("a", "a"), 1_000, false));
        assertEquals(5, rules.killCoins("a", "b", List.of("a", "b"), 1_000, false));
        assertEquals(0, rules.killCoins("a", "b", List.of("a", "b"), 20_999, false));
        assertEquals(5, rules.killCoins("a", "b", List.of("a", "b"), 41_000, false));
        assertEquals(2, rules.killCoins("a", "bot", List.of("a", "bot"), 42_000, true));
        assertFalse(rules.roomEligible(List.of("same", "same")));
        assertFalse(rules.matchDurationEligible(59_999));
        assertTrue(rules.matchDurationEligible(60_000));
        assertEquals(1.0, rules.matchMultiplier(true, 9));
        assertEquals(0.5, rules.matchMultiplier(true, 10));
        assertEquals(1.0, rules.matchMultiplier(false, 20));
    }

    @Test
    void migratesOldAccountsAndAtomicallyPersistsWalletAndLedger() throws Exception {
        Path store = temporaryDirectory.resolve("accounts.json");
        AccountManager accounts = new AccountManager(store, mapper, rules);
        accounts.register("SnowFox", "snowy-password-42").get("token");
        JsonNode legacy = mapper.readTree(store.toFile());
        ((com.fasterxml.jackson.databind.node.ObjectNode) legacy.get(0)).remove(List.of(
                "wallet", "ledger", "ownedSkins", "equippedSkin", "lastFirstWinRewardDate"));
        mapper.writeValue(store.toFile(), legacy);

        AccountManager migrated = new AccountManager(store, mapper, rules);
        String migratedToken = (String) migrated.login("SnowFox", "snowy-password-42").get("token");
        Map<String, Object> profile = migrated.profile(migratedToken);
        assertEquals(0, profile.get("coinBalance"));
        assertEquals(0, profile.get("lifetimeEarned"));
        assertTrue(((List<?>) profile.get("ledger")).isEmpty());

        CoinReward credited = migrated.settleMatch(migratedToken, 5, true, 5, true, 1);
        assertEquals(90, credited.total());
        AccountManager reloaded = new AccountManager(store, mapper, rules);
        String restored = (String) reloaded.login("SnowFox", "snowy-password-42").get("token");
        Map<String, Object> saved = reloaded.profile(restored);
        assertEquals(90, saved.get("coinBalance"));
        assertEquals(90, saved.get("lifetimeEarned"));
        assertFalse(((List<?>) saved.get("ledger")).isEmpty());
        try (var files = Files.list(temporaryDirectory)) {
            assertFalse(files.anyMatch(path -> path.getFileName().toString().endsWith(".tmp")));
        }
    }

    @Test
    void clientProfileUpdateCannotChangeWalletOrLedger() throws Exception {
        Path store = temporaryDirectory.resolve("accounts.json");
        AccountManager accounts = new AccountManager(store, mapper, rules);
        String token = (String) accounts.register("SnowFox", "snowy-password-42").get("token");
        assertThrows(com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException.class, () ->
                mapper.readValue("{\"username\":\"SnowFox\",\"coins\":999999,\"wallet\":{\"balance\":999999}}",
                        AccountRoutes.UpdateRequest.class));
        assertEquals(0, accounts.profile(token).get("coinBalance"));
        assertEquals(0, accounts.profile(token).get("lifetimeEarned"));
    }

    @Test
    void practiceLevelClearUnlocksOnceAndShortMatchesPayNoCoins() throws Exception {
        Path store = temporaryDirectory.resolve("practice-accounts.json");
        AccountManager accounts = new AccountManager(store, mapper, rules);
        String token = (String) accounts.register("SnowBot", "snowy-password-42").get("token");
        assertEquals(1, accounts.profile(token).get("botHighestLevelUnlocked"));
        assertThrows(AccountException.class, () -> accounts.settleBotPractice(token, 2, true, 15,
                5, 20, 25, 1.0));

        Map<String, Object> shortMatch = accounts.settleBotPractice(token, 1, true, 15,
                5, 15, 25, 0);
        assertEquals(0, shortMatch.get("total"));
        assertEquals(2, shortMatch.get("highestLevelUnlocked"));
        Map<String, Object> clearedAgain = accounts.settleBotPractice(token, 1, true, 15,
                0, 15, 25, 1.0);
        assertEquals(15, clearedAgain.get("winBonus"));
        assertEquals(0, clearedAgain.get("firstClearBonus"));

        AccountManager restored = new AccountManager(store, mapper, rules);
        String reloadedToken = (String) restored.login("SnowBot", "snowy-password-42").get("token");
        assertEquals(2, restored.profile(reloadedToken).get("botHighestLevelUnlocked"));
        assertEquals(15, restored.profile(reloadedToken).get("coinBalance"));
    }
}
