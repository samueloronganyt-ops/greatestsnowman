package com.greatestsnowman.server;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BotSystemTest {
    private static final int SIMULATION_MATCHES = 300;

    @Test
    void difficultyTableIsCompleteAndUnlocksTacticsInOrder() {
        BotDifficulty difficulty = BotDifficulty.loadDefault();
        BotDifficulty.Level previous = difficulty.level(1);
        assertEquals(10, difficulty.snapshot().get("levels") instanceof java.util.List<?> rows ? rows.size() : 0);
        for (int level = 2; level <= 10; level++) {
            BotDifficulty.Level current = difficulty.level(level);
            assertTrue(current.reactionMs() < previous.reactionMs());
            assertTrue(current.aimErrorDegrees() < previous.aimErrorDegrees());
            assertTrue(current.dodgeChance() > previous.dodgeChance());
            assertEquals(level >= 3, current.cover());
            assertEquals(level >= 4, current.gifts());
            assertEquals(level >= 5, current.flanking());
            assertEquals(level >= 6, current.dashDodge());
            assertEquals(level >= 7, current.centerControl());
            assertEquals(level >= 8, current.chargedThrows());
            assertEquals(level >= 9, current.focusWeakest());
            assertEquals(level >= 10, current.retreatHeal());
            previous = current;
        }
    }

    @Test
    void navigationConnectsSpawnPadsWithoutSegmentsCrossingSolids() {
        ArenaMap arena = new ArenaMap(MapDefinition.load());
        NavigationGrid navigation = new NavigationGrid(arena, new CollisionSystem());
        var spawns = MapDefinition.load().getSpawnPoints();
        var north = spawns.stream().filter(spawn -> "north-main".equals(spawn.getId())).findFirst().orElseThrow();
        var south = spawns.stream().filter(spawn -> "south-main".equals(spawn.getId())).findFirst().orElseThrow();
        var path = navigation.findPath(north.getX(), north.getZ(), south.getX(), south.getZ());
        assertFalse(path.isEmpty(), "A* should find an alternate route between main spawn lanes");
        double x = north.getX(), z = north.getZ();
        for (NavigationGrid.Point point : path) {
            assertTrue(navigation.hasLineOfSight(x, z, point.x(), point.z()),
                    "Smoothed path segment crossed a map collider");
            x = point.x(); z = point.z();
        }
        assertTrue(Math.hypot(x - south.getX(), z - south.getZ()) < 2.0);
    }

    @Test
    void botsMoveThroughTheAuthoritativeCollisionSystem() throws InterruptedException {
        GameRoom room = new GameRoom("BOTTEST", "human", 3, 15, "CHRISTMAS");
        room.addPlayer(new PlayerState("human", "Player", "#ffffff", 0, 0));
        assertEquals(2, room.addBots(1, 2));
        room.start();
        PlayerState bot = room.getPlayers().stream().filter(PlayerState::isBot).findFirst().orElseThrow();
        double startX = bot.getX(), startZ = bot.getZ();
        CollisionSystem collisions = new CollisionSystem();
        for (int tick = 0; tick < 20; tick++) {
            room.tick(0.1);
            assertFalse(collisions.playerBlocked(room.getArena(), bot.getX(), bot.getZ(), bot.getHitboxRadius()));
            Thread.sleep(105);
        }
        assertTrue(Math.hypot(bot.getX() - startX, bot.getZ() - startZ) > 0.1,
                "Bot should take a path using normal server movement");
    }

    @Test
    void headlessBotDuelSimulationShowsEachLevelBeatingThePreviousOne() {
        BotDifficulty config = BotDifficulty.loadDefault();
        for (int level = 2; level <= 10; level++) {
            int wins = 0;
            for (int match = 0; match < SIMULATION_MATCHES; match++) {
                long seed = 91_777L + level * 10_000L + match;
                int result = simulateDuel(config.level(level), config.level(level - 1), seed);
                if (result > 0) wins += 2;
                else if (result == 0) wins++;
            }
            double winRate = wins / (2.0 * SIMULATION_MATCHES);
            System.out.printf("Bot Lv %d vs Lv %d: %.1f%% wins (%d/%d, ties count half)%n",
                    level, level - 1, winRate * 100, wins, SIMULATION_MATCHES * 2);
            assertTrue(winRate > 0.55, "Level " + level + " should beat level " + (level - 1)
                    + " more than 55% of simulated matches; got " + winRate);
        }
    }

    /** Headless 1v1 balance model uses production aim-error, dodge, reaction and charge tuning. */
    private static int simulateDuel(BotDifficulty.Level left, BotDifficulty.Level right, long seed) {
        java.util.Random random = new java.util.Random(seed);
        SimFighter a = new SimFighter(left, 0);
        SimFighter b = new SimFighter(right, 1);
        double time = 0;
        while (time < 180 && a.score < 15 && b.score < 15) {
            SimFighter attacker = a.nextShot <= b.nextShot ? a : b;
            SimFighter target = attacker == a ? b : a;
            time = attacker.nextShot;
            boolean critical = attacker.level.chargedThrows() && target.health <= 52;
            double sigma = Math.max(0.15, attacker.level.aimErrorDegrees() * 0.42
                    + (1 - attacker.level.targetLeading()) * 2.0);
            double tolerance = critical ? 6.5 : 5.5;
            boolean avoided = random.nextDouble() < target.level.dodgeChance();
            boolean hit = !avoided && Math.abs(random.nextGaussian() * sigma) <= tolerance;
            if (hit) {
                target.health -= critical ? 52 : 26;
                if (target.health <= 0) {
                    attacker.score++;
                    target.health = 100;
                }
            }
            attacker.nextShot = time + (critical ? 1.54 : 0.56);
        }
        return Integer.compare(a.score, b.score);
    }

    private static final class SimFighter {
        private final BotDifficulty.Level level;
        private double nextShot;
        private double health = 100;
        private int score;
        private SimFighter(BotDifficulty.Level level, int seat) {
            this.level = level;
            nextShot = level.reactionMs() / 1000.0 + seat * 0.01;
        }
    }
}
