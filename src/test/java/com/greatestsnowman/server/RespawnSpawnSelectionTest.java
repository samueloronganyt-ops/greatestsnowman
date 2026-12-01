package com.greatestsnowman.server;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RespawnSpawnSelectionTest {
    @Test
    void respawnChoosesValidSpawnAwayFromPreviousAndNearbyOpponent() {
        GameRoom room = new GameRoom("SPAWN", "victim", 4, 15, "CHRISTMAS");
        PlayerState victim = new PlayerState("victim", "Victim", "#fff", 0, 0);
        PlayerState opponent = new PlayerState("opponent", "Opponent", "#fff", 0, 0);
        room.addPlayer(victim);
        room.addPlayer(opponent);
        room.start();
        opponent.setSpawn(0, 20);
        double[] previous = victim.getSpawn();

        room.chooseRespawnSpawn(victim);
        double[] selected = victim.getSpawn();

        assertTrue(Math.hypot(previous[0] - selected[0], previous[1] - selected[1]) > 0.1);
        assertFalse(new CollisionSystem().playerBlocked(room.getArena(), selected[0], selected[1], victim.getHitboxRadius()));
        assertTrue(Math.hypot(selected[0] - opponent.getX(), selected[1] - opponent.getZ()) > 5);
    }
}
