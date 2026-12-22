package _959.server_waypoint.core.waypoint;

import java.util.Objects;
import java.util.UUID;

/** Only revisions from the same lifetime of a list have comparable counters. */
public record WaypointListRevision(UUID generation, int syncNum) {
    public WaypointListRevision {
        Objects.requireNonNull(generation, "generation");
    }

    public static WaypointListRevision fresh(int syncNum) {
        return new WaypointListRevision(UUID.randomUUID(), syncNum);
    }

    public boolean sameGeneration(WaypointListRevision other) {
        return generation.equals(other.generation);
    }

    public WaypointListRevision withSyncNum(int value) {
        return new WaypointListRevision(generation, value);
    }
}
