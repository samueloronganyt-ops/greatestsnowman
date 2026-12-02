package com.greatestsnowman.server;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class KnockoutLifecycleTest {
    @Test
    void oneKnockoutEventIsSentWhenAPlayerDies() throws InterruptedException {
        GameRoom room = new GameRoom("KO001", "killer", 2, 20, "SMALL");
        PlayerState killer = new PlayerState("killer", "Killer", "#ffffff", 0, 0);
        PlayerState victim = new PlayerState("victim", "Victim", "#ffffff", 0, 0);
        room.addPlayer(killer);
        room.addPlayer(victim);
        room.start();
        killer.setSpawn(0, -6);
        Thread.sleep(1250);
        assertFalse(victim.takeDamage(48));
        killer.setInput(0, 0, 0, 0, 0, 0, true, false, false);
        ThrowHandResolver.Position hand = ThrowHandResolver.resolve(killer);
        victim.setSpawn(hand.x(), hand.z() + 1.36);
        assertTrue(killer.startCharge());
        Thread.sleep(1160);
        room.throwSnowball("killer");
        for (int tick = 0; tick < 12 && victim.isAlive(); tick++) room.tick(0.05);

        List<?> effects = (List<?>) room.snapshot(false).get("effects");
        List<?> knockouts = effects.stream().map(Map.class::cast)
                .filter(effect -> "knockout".equals(effect.get("type"))).toList();
        assertFalse(victim.isAlive());
        assertEquals(1, knockouts.size());
        Map<?, ?> knockout = (Map<?, ?>) knockouts.get(0);
        assertEquals("victim", knockout.get("victimId"));
        assertEquals("killer", knockout.get("killerId"));
        assertEquals(Boolean.TRUE, knockout.get("critical"));
        assertTrue(knockout.get("hitDir") instanceof Map);
    }

    @Test
    void aDeadPlayerCannotMoveDealDamageOrTakeMoreDamage() throws InterruptedException {
        GameRoom room = new GameRoom("KO002", "killer", 2, 20, "SMALL");
        PlayerState killer = new PlayerState("killer", "Killer", "#ffffff", 0, 0);
        PlayerState victim = new PlayerState("victim", "Victim", "#ffffff", 0, 0);
        room.addPlayer(killer);
        room.addPlayer(victim);
        room.start();
        killer.setSpawn(0, -4);
        victim.setSpawn(0, 0);
        Thread.sleep(1250);
        killer.setInput(0, 0, 0, 0, 0, 0, true, false, false);
        room.throwSnowball("killer");
        assertTrue(killer.takeDamage(100));
        double deadX = killer.getX();
        double deadZ = killer.getZ();
        killer.setInput(0, 1, 0, 0, 0, 0, false, false, false);
        room.tick(0.05);

        assertEquals(deadX, killer.getX(), 1e-9);
        assertEquals(deadZ, killer.getZ(), 1e-9);
        assertEquals(100, victim.getHealth());
        assertFalse(killer.takeDamage(10));
        assertTrue(((List<?>) room.snapshot(false).get("snowballs")).isEmpty());
    }

    @Test
    void deadPlayerRespawnsAtItsAssignedSpawnAfterFourSeconds() throws InterruptedException {
        PlayerState player = new PlayerState("player", "Player", "#ffffff", 2, 3);
        ArenaMap arena = new MapGenerator().generate("SMALL");
        CollisionSystem collisions = new CollisionSystem();
        assertTrue(player.takeDamage(100));
        assertFalse(player.isAlive());
        player.setInput(0, 1, 0);
        player.tick(0.05, arena, collisions);
        assertEquals(2, player.getX(), 1e-9);
        assertEquals(3, player.getZ(), 1e-9);

        Thread.sleep(4100);
        player.tick(0.05, arena, collisions);
        assertTrue(player.isAlive());
        assertEquals(100, player.getHealth());
        assertEquals(2, player.getX(), 1e-9);
        assertEquals(3, player.getZ(), 1e-9);
        assertEquals(0, player.getRespawnSeconds(), 1e-9);
        assertEquals(MovementState.STANDING, player.getMovementState());
        assertTrue(player.isInvulnerable());

        assertTrue(player.startCharge(), "respawned player can charge another throw");
        assertTrue(player.isCharging());
    }
}
