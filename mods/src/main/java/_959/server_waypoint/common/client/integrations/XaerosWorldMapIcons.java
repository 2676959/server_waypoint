//~ gui_graphics_26
package _959.server_waypoint.common.client.integrations;

import _959.server_waypoint.access.XaerosWorldMapWaypointAccess;
import _959.server_waypoint.common.client.WaypointClientMod;
import _959.server_waypoint.common.client.gui.render.DrawContextHelper;
import _959.server_waypoint.common.client.gui.render.WaypointIconRenderer;
import _959.server_waypoint.common.util.SyncedWaypointName;
import _959.server_waypoint.common.util.XaeroMinimapHelper;
import _959.server_waypoint.core.WaypointFilesManagerCore;
import _959.server_waypoint.core.waypoint.SimpleWaypoint;
import _959.server_waypoint.core.waypoint.WaypointList;
import _959.server_waypoint.util.NamespacedId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import xaero.map.mods.SupportMods;

/** One icon cache and pending draw list per open World Map screen. */
public final class XaerosWorldMapIcons {
    public interface Host {
        XaerosWorldMapIcons sw$waypointIcons();
    }

    record Marker(WaypointIconRenderer.ResolvedIcon icon, int color, int alpha, float x, float y, float scale) {
        private static final float SIZE = 24.0F;
        private static final float GAP = 3.0F;

        static Marker abovePin(WaypointIconRenderer.ResolvedIcon icon, int color, float alpha,
                               Matrix4f pose, boolean background) {
            // Xaero places the flag top 42 pixels above the anchor, or the bare label top 14 pixels above it.
            float heightAboveAnchor = background ? 42.0F : 14.0F;
            float scale = pose.m00();
            return new Marker(icon, color, Math.round(alpha * 255),
                    pose.m30() - SIZE * 0.5F * scale, pose.m31() - (heightAboveAnchor + GAP + SIZE) * scale,
                    SIZE / 16.0F * scale);
        }
    }

    private final List<Marker> pending = new ArrayList<>();
    private final Map<NamespacedId, WaypointIconRenderer.ResolvedIcon> icons = new HashMap<>();
    private final Map<String, IndexedList> lists = new HashMap<>();

    // WaypointList.getWaypointByName scans the list. Index once per revision instead of once per marker.
    private record IndexedList(WaypointList source, int revision, Map<String, SimpleWaypoint> waypoints) {
        static IndexedList index(WaypointList list, int revision) {
            Map<String, SimpleWaypoint> waypoints = new HashMap<>();
            for (SimpleWaypoint waypoint : list.simpleWaypoints()) {
                waypoints.put(waypoint.name(), waypoint);
            }
            return new IndexedList(list, revision, waypoints);
        }
    }

    @Nullable SimpleWaypoint lookup(WaypointFilesManagerCore files, @Nullable String dimension,
                                    String rawSetName, String rawName) {
        String listName = XaeroMinimapHelper.getSyncedWaypointListName(rawSetName, rawName);
        if (dimension == null || listName == null) return null;
        var file = files.getWaypointFileManager(dimension);
        WaypointList list = file == null ? null : file.getWaypointListByName(listName);
        if (list == null) return null;
        int revision = list.getSyncNum();
        IndexedList index = lists.get(listName);
        if (index == null || index.source() != list || index.revision() != revision) {
            index = IndexedList.index(list, revision);
            lists.put(listName, index);
        }
        return index.waypoints().get(SyncedWaypointName.toDisplayWaypointName(rawName));
    }

    public void queue(XaerosWorldMapWaypointAccess marker, Matrix4f pose, boolean background, float alpha) {
        if (SupportMods.xaeroMinimap == null) return;
        String dimension = XaerosWorldMapWaypointHelper.getWaypointDimensionName(
                SupportMods.xaeroMinimap.getWaypointWorld());
        SimpleWaypoint saved = lookup(WaypointClientMod.getInstance(), dimension,
                marker.sw$getRawSetName(), marker.sw$getRawName());
        NamespacedId id = saved == null ? null : saved.icon();
        if (id == null) return;
        var icon = icons.computeIfAbsent(id, WaypointIconRenderer::resolve);
        if (icon.kind() == WaypointIconRenderer.Kind.INITIALS) return;

        pending.add(Marker.abovePin(icon, saved.rgb(), alpha, pose, background));
    }

    // Xaero batches the flags, so draw after the map elements have flushed and before the map controls.
    public void draw(GuiGraphicsExtractor graphics) {
        if (pending.isEmpty()) return;
        DrawContextHelper.push(graphics);
        try {
            //? if <1.21.6
            /*graphics.pose().setIdentity();*/
            for (Marker marker : pending) {
                if (marker.icon().kind() == WaypointIconRenderer.Kind.ITEM) {
                    WaypointIconRenderer.drawScaledWorldItem(graphics, marker.icon(),
                            marker.x(), marker.y(), marker.scale(), marker.alpha());
                } else {
                    WaypointIconRenderer.drawScaledVoxelMap(graphics, marker.icon(),
                            marker.x(), marker.y(), marker.scale(), marker.alpha(), marker.color());
                }
            }
        } finally {
            DrawContextHelper.pop(graphics);
            pending.clear();
        }
    }
}
