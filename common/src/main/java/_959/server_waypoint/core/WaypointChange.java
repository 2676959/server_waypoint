package _959.server_waypoint.core;

import _959.server_waypoint.core.edit.EditResultStatus;
import _959.server_waypoint.core.edit.EditTarget;
import _959.server_waypoint.core.edit.WaypointListPatch;
import _959.server_waypoint.core.edit.WaypointPatch;
import _959.server_waypoint.core.waypoint.SimpleWaypoint;
import _959.server_waypoint.core.waypoint.WaypointList;
import _959.server_waypoint.core.waypoint.WaypointListRevision;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

import static _959.server_waypoint.core.edit.EditResultStatus.*;

/** One conditional write. A missing opening revision means the list must still be absent. */
public record WaypointChange(EditTarget target, @Nullable WaypointListRevision expected, Operation operation) {
    public sealed interface Operation permits CreateList, EditList, Add, Edit, Remove {}
    public record CreateList(String displayName) implements Operation {}
    public record EditList(WaypointListPatch patch) implements Operation {}
    public record Add(SimpleWaypoint waypoint) implements Operation {}
    public record Edit(WaypointPatch patch) implements Operation {}
    public record Remove() implements Operation {}

    public WaypointChange {
        Objects.requireNonNull(operation);
        if (!(operation instanceof Remove) && (target.type() == EditTarget.Type.WAYPOINT)
                != (operation instanceof Add || operation instanceof Edit)) {
            throw new IllegalArgumentException("Operation does not match target");
        }
        if (!(operation instanceof CreateList || operation instanceof Add)) Objects.requireNonNull(expected);
        if (operation instanceof Add add && !add.waypoint.name().equals(target.requiredWaypointIdentifier())) {
            throw new IllegalArgumentException("Wrong waypoint identifier");
        }
    }

    public record Result(EditResultStatus status, @Nullable WaypointList list,
                         @Nullable SimpleWaypoint before, @Nullable SimpleWaypoint after) {
        static Result rejected(EditResultStatus status) {
            return new Result(status, null, null, null);
        }
    }

    public boolean matchesRevision(@Nullable WaypointList current) {
        return Objects.equals(expected, current == null ? null : current.revision());
    }

    Result apply(WaypointFileManager file) {
        String name = target.listIdentifier();
        WaypointList current = file.getWaypointListByName(name);
        if (operation instanceof CreateList create) {
            if (current != null) return Result.rejected(IDENTIFIER_COLLISION);
            var result = file.addWaypointListIfAbsent(name, create.displayName, false);
            return new Result(SUCCESS, result.waypointList().deepCopy(), null, null);
        }
        if (!matchesRevision(current)) {
            return Result.rejected(STALE_REVISION);
        }
        if (operation instanceof Add add) {
            var result = file.addWaypointIfAbsent(name, name, add.waypoint, false);
            if (result.status() != WaypointFilesManagerCore.AddWaypointStatus.ADDED) {
                return Result.rejected(IDENTIFIER_COLLISION);
            }
            return new Result(SUCCESS, result.waypointList().deepCopy(), null, result.waypointSnapshot());
        }
        if (operation instanceof EditList edit) {
            var result = file.updateWaypointList(name, expected, edit.patch);
            return new Result(result.status(), result.afterSnapshot(), null, null);
        }
        if (operation instanceof Edit edit) {
            var result = file.updateWaypoint(name, target.requiredWaypointIdentifier(), expected, edit.patch);
            return new Result(result.status(), result.listSnapshot(), result.beforeSnapshot(), result.afterSnapshot());
        }
        if (target.type() == EditTarget.Type.LIST) {
            var result = file.removeWaypointListIfEmpty(name);
            if (result.status() != WaypointFilesManagerCore.RemoveWaypointListStatus.REMOVED) {
                return Result.rejected(INVALID_VALUE);
            }
            return new Result(SUCCESS, result.waypointList().deepCopy(), null, null);
        }
        var result = file.removeWaypoint(name, target.requiredWaypointIdentifier());
        if (result.status() != WaypointFilesManagerCore.RemoveWaypointStatus.REMOVED) {
            return Result.rejected(WAYPOINT_NOT_FOUND);
        }
        return new Result(SUCCESS, result.waypointList().deepCopy(), result.waypointSnapshot(), null);
    }
}
