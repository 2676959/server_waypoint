package _959.server_waypoint.common.client;

import _959.server_waypoint.core.waypoint.WaypointListRevision;
import org.jetbrains.annotations.Nullable;

/**
 * Classifies an incremental waypoint-list revision received by a client.
 */
public final class WaypointRevisionSequence {
    private WaypointRevisionSequence() {
    }

    public static Decision classify(@Nullable WaypointListRevision currentRevision, WaypointListRevision incomingRevision) {
        if (currentRevision == null || !currentRevision.sameGeneration(incomingRevision)) {
            return Decision.GAP;
        }
        if (incomingRevision.syncNum() <= currentRevision.syncNum()) {
            return Decision.STALE;
        }
        return (long) incomingRevision.syncNum() == (long) currentRevision.syncNum() + 1L
                ? Decision.APPLY
                : Decision.GAP;
    }

    public enum Decision {
        APPLY,
        STALE,
        GAP
    }
}
