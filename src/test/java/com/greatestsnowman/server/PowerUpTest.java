package com.greatestsnowman.server;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PowerUpTest {
    @Test
    void eachPickupSubtypeAppliesItsOwnEffect() {
        PlayerState player = new PlayerState("player", "Player", "#ffffff", 0, 0);
        assertFalse(player.takeDamage(60));
        assertEquals(40, player.getHealth());

        PowerUp speed = PowerUp.create("SPEED", 1, 2);
        PowerUp strong = PowerUp.create("STRONG", 2, 3);
        PowerUp shield = PowerUp.create("SHIELD", 3, 4);
        PowerUp heal = PowerUp.create("HEAL", 4, 5);
        PowerUp triple = PowerUp.create("TRIPLE_SNOWBALL", 5, 6);
        for (PowerUp powerUp : new PowerUp[]{speed, strong, shield, heal, triple}) powerUp.applyTo(player);

        assertEquals("SPEED", speed.snapshot().get("type"));
        assertEquals("STRONG", strong.snapshot().get("type"));
        assertEquals("SHIELD", shield.snapshot().get("type"));
        assertEquals("HEAL", heal.snapshot().get("type"));
        assertEquals("TRIPLE_SNOWBALL", triple.snapshot().get("type"));
        assertEquals(85, player.getHealth());
        assertEquals(1.5, player.getDamageMultiplier());
        Map<String, Object> status = player.powerUpSnapshot();
        assertTrue(((Number) status.get("speed")).doubleValue() > 0);
        assertTrue(((Number) status.get("strong")).doubleValue() > 0);
        assertTrue(((Number) status.get("shield")).doubleValue() > 0);
        assertEquals(PowerUpConfig.TRIPLE_SNOWBALL_THROWS, status.get("tripleSnowballThrows"));
        assertTrue(((Number) status.get("tripleSnowballSeconds")).doubleValue() > 0);
        assertThrows(IllegalArgumentException.class, () -> PowerUp.create("UNKNOWN", 0, 0));
    }

    @Test
    void tripleSnowballUsesConfiguredSymmetricFanAndWrapsYaw() {
        double[] fan = TripleSnowball.fanYaws(0);
        assertEquals(3, fan.length);
        assertEquals(0, fan[0], 1e-9);
        assertEquals(-PowerUpConfig.TRIPLE_SNOWBALL_SPREAD_RADIANS, fan[1], 1e-9);
        assertEquals(PowerUpConfig.TRIPLE_SNOWBALL_SPREAD_RADIANS, fan[2], 1e-9);
        double[] wrapped = TripleSnowball.fanYaws(Math.PI - 0.02);
        assertTrue(wrapped[2] < 0);
    }

    @Test
    void tripleEffectExpiresAfterItsThrowCountOrConfiguredTime() {
        PlayerState player = new PlayerState("player", "Player", "#ffffff", 0, 0);
        TripleSnowball effect = (TripleSnowball) PowerUp.create("TRIPLE_SNOWBALL", 0, 0);
        long now = System.currentTimeMillis();
        player.activateTripleSnowball(effect, now);
        assertTrue(player.hasTripleSnowball(now));
        for (int remaining = PowerUpConfig.TRIPLE_SNOWBALL_THROWS - 1; remaining >= 0; remaining--) {
            assertTrue(player.consumeTripleSnowballThrow(now));
            assertEquals(remaining, player.getTripleSnowballThrowsRemaining(now));
        }
        assertFalse(player.hasTripleSnowball(now));

        TripleSnowball timed = (TripleSnowball) PowerUp.create("TRIPLE_SNOWBALL", 0, 0);
        timed.activate(now);
        assertTrue(timed.getSecondsRemaining(now) <= PowerUpConfig.TRIPLE_SNOWBALL_DURATION_MILLIS / 1000.0);
        assertTrue(timed.isExpired(now + PowerUpConfig.TRIPLE_SNOWBALL_DURATION_MILLIS));
    }

    @Test
    void tripleDamageIsSixtyFivePercentAndCriticalCenterRemainsCritical() {
        SnowballState normal = new SnowballState("p", 0, 0, 1, 0, 0, 0, 20, 0,
                PowerUpConfig.TRIPLE_SNOWBALL_DAMAGE_MULTIPLIER, false);
        SnowballState criticalCenter = new SnowballState("p", 0, 0, 1, 0, 0,
                SnowballState.CRITICAL_CHARGE_SECONDS, 20, 0, 1, true);
        assertEquals(26 * PowerUpConfig.TRIPLE_SNOWBALL_DAMAGE_MULTIPLIER, normal.getDamage(), 1e-9);
        assertEquals(52, criticalCenter.getDamage(), 1e-9);
        assertTrue(criticalCenter.isCritical());
    }

    @Test
    void roomSpawnsOneThreeBallVolleyAndCountsItAsOneThrow() {
        GameRoom room = new GameRoom("TRIP1", "host", 2, 20, "SMALL");
        PlayerState host = new PlayerState("host", "Host", "#ffffff", 0, 0);
        room.addPlayer(host);
        room.start();
        host.setInput(0, 0, 0, 0, 0, 0, false, false, false);
        host.activateTripleSnowball((TripleSnowball) PowerUp.create("TRIPLE_SNOWBALL", 0, 0),
                System.currentTimeMillis());

        room.throwSnowball("host");
        Map<String, Object> snapshot = room.snapshot(false);
        assertEquals(3, ((java.util.List<?>) snapshot.get("snowballs")).size());
        assertEquals(PowerUpConfig.TRIPLE_SNOWBALL_THROWS - 1,
                host.getTripleSnowballThrowsRemaining(System.currentTimeMillis()));

        room.throwSnowball("host");
        assertEquals(3, ((java.util.List<?>) room.snapshot(false).get("snowballs")).size(),
                "The cooldown applies once to the volley, not once per ball.");
    }
}
