package _959.server_waypoint.common.client.gui.screens;

import _959.server_waypoint.ProtocolVersion;
import _959.server_waypoint.common.client.WaypointClientMod.ClientNetworkState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WaypointManagerFooterTest {
    @Test
    void diagnosesBothDirectionsAndAcceptsProtocolZero() {
        int client = ProtocolVersion.PROTOCOL_VERSION;
        assertEquals("outdated_client", WaypointManagerFooter.status(ClientNetworkState.INCOMPATIBLE_PROTOCOL, false, client + 1).key());
        assertEquals("outdated_server", WaypointManagerFooter.status(ClientNetworkState.INCOMPATIBLE_PROTOCOL, false, 0).key());
        assertEquals("incompatible", WaypointManagerFooter.status(ClientNetworkState.INCOMPATIBLE_PROTOCOL, false, -1).key());
        assertEquals("incompatible", WaypointManagerFooter.status(ClientNetworkState.INCOMPATIBLE_PROTOCOL, false, null).key());
    }

    @Test
    void reportsNetworkReadinessIndependentlyOfTheVisibleCollection() {
        assertEquals("checking", WaypointManagerFooter.status(ClientNetworkState.NOT_READY, false, null).key());
        assertEquals("syncing", WaypointManagerFooter.status(ClientNetworkState.HANDSHAKE_FINISHED, false, null).key());
        assertEquals("ready", WaypointManagerFooter.status(ClientNetworkState.SYNC_FINISHED, false, null).key());
        assertEquals("local_only", WaypointManagerFooter.status(ClientNetworkState.NO_SERVERSIDE_SUPPORT, false, null).key());
        assertEquals("singleplayer", WaypointManagerFooter.status(ClientNetworkState.SYNC_FINISHED, true, null).key());
    }
}
