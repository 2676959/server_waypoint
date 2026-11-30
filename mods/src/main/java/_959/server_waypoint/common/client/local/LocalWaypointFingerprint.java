package _959.server_waypoint.common.client.local;

import java.util.List;
import java.util.Objects;

/** Stable fields from the backend's Join Game packet, independent of player and proxy state. */
public record LocalWaypointFingerprint(long seed, String dimension, List<String> dimensions, String dimensionType, boolean flat) {
    public LocalWaypointFingerprint {
        Objects.requireNonNull(dimension);
        dimensions = dimensions.stream().distinct().sorted().toList();
        Objects.requireNonNull(dimensionType);
    }
}
