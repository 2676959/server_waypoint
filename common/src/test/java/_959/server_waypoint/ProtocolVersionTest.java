package _959.server_waypoint;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/** A version a 3.0.4 peer also sends lets it pass the version check while its packets mean something else. */
class ProtocolVersionTest {
    @Test
    void listGenerationsAdvanceThePublicProtocolOnceFromRelease410() {
        int release410Protocol = 3;
        assertEquals(release410Protocol + 1, ProtocolVersion.PROTOCOL_VERSION);
        assertEquals(Integer.toString(ProtocolVersion.PROTOCOL_VERSION), ProtocolVersion.PROTOCOL_VERSION_STRING);
    }

    @Test
    void handshakeVersionDiffersFromRelease40x() {
        assertNotEquals(2, ProtocolVersion.PROTOCOL_VERSION, "4.0.x releases sent handshake version 2");
    }

    @Test
    void handshakeVersionDiffersFromRelease304() {
        assertNotEquals(0, ProtocolVersion.PROTOCOL_VERSION, "release 3.0.4 sent handshake version 0");
    }

    @Test
    void forgeAndNeoForgeChannelVersionDiffersFromRelease304() {
        assertNotEquals("1", ProtocolVersion.PROTOCOL_VERSION_STRING,
                "release 3.0.4 declared Forge and NeoForge channel version \"1\"");
    }
}
