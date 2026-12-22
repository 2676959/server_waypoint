package _959.server_waypoint.common.client;

import _959.server_waypoint.core.waypoint.WaypointListRevision;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class WaypointRevisionSequenceTest {
    private final WaypointListRevision revision = WaypointListRevision.fresh(7);

    @Test
    void appliesOnlyTheExpectedNextRevision() {
        assertEquals(
                WaypointRevisionSequence.Decision.APPLY,
                WaypointRevisionSequence.classify(revision, revision.withSyncNum(8))
        );
    }

    @Test
    void nextCounterFromAnotherGenerationCannotBeApplied() {
        assertEquals(WaypointRevisionSequence.Decision.GAP,
                WaypointRevisionSequence.classify(revision, WaypointListRevision.fresh(8)));
    }

    @Test
    void ignoresStaleRevisions() {
        assertEquals(
                WaypointRevisionSequence.Decision.STALE,
                WaypointRevisionSequence.classify(revision, revision.withSyncNum(7))
        );
        assertEquals(
                WaypointRevisionSequence.Decision.STALE,
                WaypointRevisionSequence.classify(revision, revision.withSyncNum(5))
        );
    }

    @Test
    void detectsMissingStateAndRevisionGaps() {
        assertEquals(
                WaypointRevisionSequence.Decision.GAP,
                WaypointRevisionSequence.classify(null, revision.withSyncNum(1))
        );
        assertEquals(
                WaypointRevisionSequence.Decision.GAP,
                WaypointRevisionSequence.classify(revision, revision.withSyncNum(9))
        );
    }
}
