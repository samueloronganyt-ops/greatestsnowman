package com.greatestsnowman.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class GameRoomLobbySettingsTest {
    @Test
    void hostSettingsUpdateRoomSnapshotAndRespectCurrentCapacity() {
        GameRoom room = new GameRoom("LOBBY1", "host", 8, 15, "CHRISTMAS");
        room.addPlayer(new PlayerState("host", "Host", "#ffffff", 0, 0));
        room.addPlayer(new PlayerState("guest", "Guest", "#ffffff", 0, 0));

        assertFalse(room.updateSettings(1, 25));
        assertTrue(room.updateSettings(2, 25));
        Map<String, Object> snapshot = room.snapshot(false);
        assertEquals(2, snapshot.get("maxPlayers"));
        assertEquals(25, snapshot.get("scoreGoal"));
        assertEquals("host", snapshot.get("hostId"));
    }

    @Test
    void leavingHostTransfersOwnershipToHumanBeforeBots() {
        GameRoom room = new GameRoom("LOBBY2", "host", 4, 15, "CHRISTMAS");
        room.addPlayer(new PlayerState("host", "Host", "#ffffff", 0, 0));
        room.addBots(1, 1);
        room.addPlayer(new PlayerState("guest", "Guest", "#ffffff", 0, 0));
        String botId = room.getPlayers().stream().filter(PlayerState::isBot).findFirst().orElseThrow().getId();

        room.removePlayer("host");

        assertEquals("guest", room.getHostId());
        assertTrue(room.isHost("guest"));
        assertFalse(room.isHost(botId));
    }

    @Test
    void roomWithoutHumanHostStillProducesRoomStateAndAcceptsNextHumanAsHost() {
        GameRoom room = new GameRoom("LOBBY3", "host", 3, 15, "CHRISTMAS");
        room.addPlayer(new PlayerState("host", "Host", "#ffffff", 0, 0));
        room.addBots(1, 1);
        room.removePlayer("host");

        assertEquals("", room.snapshot(false).get("hostId"));
        room.addPlayer(new PlayerState("next-human", "Guest", "#ffffff", 0, 0));
        assertTrue(room.isHost("next-human"));
    }
}
