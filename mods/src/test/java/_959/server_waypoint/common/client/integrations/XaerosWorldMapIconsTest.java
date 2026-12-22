package _959.server_waypoint.common.client.integrations;

import _959.server_waypoint.common.client.gui.render.WaypointIconRenderer;
import _959.server_waypoint.core.WaypointFilesManagerCore;
import _959.server_waypoint.core.waypoint.SimpleWaypoint;
import _959.server_waypoint.core.waypoint.WaypointList;
import _959.server_waypoint.core.waypoint.WaypointListRevision;
import _959.server_waypoint.core.waypoint.WaypointPos;
import _959.server_waypoint.util.NamespacedId;
import java.nio.file.Path;
import java.util.List;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class XaerosWorldMapIconsTest {
    private static final String OVERWORLD = "minecraft:overworld";
    private static final String NETHER = "minecraft:the_nether";
    private static final String BASES = "sw\u241FBases";
    private static final String DEFAULT = "gui.xaero_default";
    private final XaerosWorldMapIcons icons = new XaerosWorldMapIcons();

    @Test
    void iconStaysCenteredAboveThePinOrBareInitialsAtMapScale() {
        var icon = new WaypointIconRenderer.ResolvedIcon(WaypointIconRenderer.Kind.ITEM,
                NamespacedId.parse("minecraft:diamond"), null, null);
        for (float scale : new float[]{0.5F, 1.0F, 2.0F}) {
            var pose = new Matrix4f().translation(120, 80, 0).scale(scale, scale, 1);
            var pin = XaerosWorldMapIcons.Marker.abovePin(icon, 0x55AAFF, 1, pose, true);
            var bare = XaerosWorldMapIcons.Marker.abovePin(icon, 0x55AAFF, 1, pose, false);
            assertEquals(120, pin.x() + 8 * pin.scale());
            assertEquals(pin.x(), bare.x());
            assertEquals(3 * scale, (80 - 42 * scale) - (pin.y() + 16 * pin.scale()));
            assertEquals(3 * scale, (80 - 14 * scale) - (bare.y() + 16 * bare.scale()));
            assertEquals(24 * scale, 16 * pin.scale());
        }
    }

    @Test
    void onlyOwnedMarkersUseIconsFromTheSelectedWorld(@TempDir Path dir) {
        var files = new WaypointFilesManagerCore(dir);
        files.putWaypointList(OVERWORLD, new WaypointList("Bases", 1, List.of(saved("Home", "minecraft:diamond"))));
        files.putWaypointList(NETHER, new WaypointList("Bases", 1, List.of(saved("Home", "minecraft:gold_ingot"))));
        files.putWaypointList(NETHER, new WaypointList(DEFAULT, 1, List.of(saved("Home", "voxelmap:star"))));

        assertNull(icons.lookup(files, null, BASES, "Home"));
        assertNull(icons.lookup(files, OVERWORLD, "Bases", "Home"));
        assertNull(icons.lookup(files, NETHER, DEFAULT, "Home"));
        assertNull(icons.lookup(files, NETHER, "sw\u241FMissing", "Home"));
        assertEquals(NamespacedId.parse("minecraft:diamond"), icons.lookup(files, OVERWORLD, BASES, "Home").icon());
        assertEquals(NamespacedId.parse("minecraft:gold_ingot"), icons.lookup(files, NETHER, BASES, "Home").icon());
        assertEquals(NamespacedId.parse("voxelmap:star"), icons.lookup(files, NETHER, DEFAULT, "sw\u241FHome").icon());
    }

    @Test
    void openMapFollowsRenameRemovalAndListReplacementAtTheSameRevision(@TempDir Path dir) {
        var files = new WaypointFilesManagerCore(dir);
        files.addWaypointFromRemoteServer(OVERWORLD, "Bases", "Bases", saved("Home", "minecraft:diamond"), WaypointListRevision.fresh(1));
        assertEquals(0x55AAFF, icons.lookup(files, OVERWORLD, BASES, "Home").rgb());

        files.updateWaypointFromRemoteServer(OVERWORLD, "Bases", "Home", saved("Mine", "voxelmap:star"), 2);
        assertNull(icons.lookup(files, OVERWORLD, BASES, "Home"));
        assertEquals(NamespacedId.parse("voxelmap:star"), icons.lookup(files, OVERWORLD, BASES, "Mine").icon());

        files.removeWaypointFromRemoteServer(OVERWORLD, "Bases", "Mine", 3);
        assertNull(icons.lookup(files, OVERWORLD, BASES, "Mine"));
        files.putWaypointList(OVERWORLD, new WaypointList("Bases", 3, List.of(saved("Mine", "minecraft:stone"))));
        assertEquals(NamespacedId.parse("minecraft:stone"), icons.lookup(files, OVERWORLD, BASES, "Mine").icon());
    }

    private static SimpleWaypoint saved(String name, String icon) {
        return new SimpleWaypoint(name, name, "H", new WaypointPos(4, 64, 8),
                0x55AAFF, 0, true, List.of(), "", NamespacedId.parse(icon));
    }
}
