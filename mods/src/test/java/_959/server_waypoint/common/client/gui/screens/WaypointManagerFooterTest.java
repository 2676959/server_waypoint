package _959.server_waypoint.common.client.gui.screens;

import _959.server_waypoint.ProtocolVersion;
import _959.server_waypoint.common.client.ClientWaypointCollections;
import _959.server_waypoint.common.client.ClientWaypointSource;
import _959.server_waypoint.common.client.WaypointClientMod.ClientNetworkState;
import _959.server_waypoint.common.client.gui.render.WidgetThemeManager;
import _959.server_waypoint.core.WaypointFilesManagerCore;
import _959.server_waypoint.core.collection.WaypointScope;
import _959.server_waypoint.core.network.message.WaypointCollectionStateMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static _959.server_waypoint.common.client.gui.render.WidgetThemeVariable.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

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

    @Test
    void tooltipColorsStatusValuesWithTheCurrentTheme() throws Exception {
        var collections = new ClientWaypointCollections(new WaypointFilesManagerCore());
        collections.beginConnection(UUID.randomUUID(), "example.test");
        Component syncing = WaypointManagerFooter.statusTooltip(WaypointManagerFooter.Status.SYNCING, null,
                "example.test", collections);
        assertEquals(WidgetThemeManager.getColor(WARNING) & 0xFFFFFF,
                line(syncing, "waypoint.manager.footer.syncing").getStyle().getColor().getValue());
        assertEquals(WidgetThemeManager.getColor(WARNING) & 0xFFFFFF,
                line(syncing, "waypoint.collection.state.loading").getStyle().getColor().getValue());

        collections.markSnapshotApplied(ClientWaypointSource.SHARED);
        collections.apply(new WaypointCollectionStateMessage(WaypointScope.PRIVATE, false), collections.generation());
        Component mismatch = WaypointManagerFooter.statusTooltip(WaypointManagerFooter.Status.OUTDATED_CLIENT,
                ProtocolVersion.PROTOCOL_VERSION + 1, "example.test", collections);
        assertEquals(WidgetThemeManager.getColor(DANGER) & 0xFFFFFF,
                line(mismatch, "waypoint.manager.footer.outdated_client").getStyle().getColor().getValue());
        assertEquals(WidgetThemeManager.getColor(SUCCESS) & 0xFFFFFF,
                line(mismatch, "waypoint.collection.state.ready").getStyle().getColor().getValue());
        assertEquals(WidgetThemeManager.getColor(DANGER) & 0xFFFFFF,
                line(mismatch, "waypoint.collection.state.denied").getStyle().getColor().getValue());
        assertEquals(WidgetThemeManager.getColor(TEXT_MUTED) & 0xFFFFFF,
                line(mismatch, "waypoint.collection.state.unavailable").getStyle().getColor().getValue());
        assertNull(mismatch.getStyle().getColor());
        assertNull(line(mismatch, "waypoint.manager.footer.protocols").getStyle().getColor());
        assertNull(line(mismatch, "waypoint.collection.shared").getStyle().getColor());
    }

    private static Component line(Component tooltip, String key) {
        return tooltip.getSiblings().stream()
                .filter(part -> part.getContents() instanceof TranslatableContents translated && translated.getKey().equals(key))
                .findFirst().orElseThrow();
    }
}
