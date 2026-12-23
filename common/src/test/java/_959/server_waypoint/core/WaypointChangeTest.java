package _959.server_waypoint.core;

import _959.server_waypoint.core.edit.EditResultStatus;
import _959.server_waypoint.core.edit.EditTarget;
import _959.server_waypoint.core.edit.PatchField;
import _959.server_waypoint.core.edit.WaypointListPatch;
import _959.server_waypoint.core.edit.WaypointPatch;
import _959.server_waypoint.core.waypoint.SimpleWaypoint;
import _959.server_waypoint.core.waypoint.WaypointPos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class WaypointChangeTest {
    @TempDir Path directory;
    private final EditTarget list = EditTarget.list("minecraft:overworld", "Homes");

    @Test void writerFailureDuringJsonEncodingPropagatesAsIoFailure() {
        var file = WaypointFileManager.buildFromDimensionName(directory, list.dimensionName());
        var full = new IOException("disk full");
        var writer = new Writer() {
            @Override public void write(char[] chars, int offset, int count) throws IOException { throw full; }
            @Override public void flush() {}
            @Override public void close() {}
        };
        assertSame(full, assertThrows(IOException.class, () -> file.writeJson(java.util.List.of(), writer)));
    }

    @Test void failureRollsBackBeforePublicationAndCanBeRetried() throws Exception {
        var files = new WaypointFilesManagerCore(directory);
        var published = new AtomicInteger();
        var create = new WaypointChange(list, null, new WaypointChange.CreateList("Houses"));
        var result = files.commitChange(create, ignored -> {}, ignored -> published.incrementAndGet());
        assertEquals(EditResultStatus.SUCCESS, result.status());
        var edit = new WaypointChange(list, result.list().revision(), new WaypointChange.EditList(
                new WaypointListPatch(PatchField.set("Bases"), PatchField.clear())));
        var file = files.getWaypointFileManager(list.dimensionName());
        assertThrows(IllegalArgumentException.class, () -> files.commitChange(edit, ignored -> {
            throw new IllegalArgumentException("encoding failed");
        }, ignored -> fail()));
        Path path = file.getDimensionFile();
        Files.delete(path);
        Files.createDirectory(path);
        assertEquals(EditResultStatus.PERSISTENCE_FAILED, files.commitChange(edit, ignored -> {}, ignored -> fail()).status());
        assertEquals(result.list().revision(), file.getWaypointListByName("Homes").revision());
        assertNull(file.getWaypointListByName("Bases"));
        Files.delete(path);
        files.commitChange(edit, ignored -> {}, ignored -> published.incrementAndGet());
        assertEquals(2, published.get());
        var restarted = new WaypointFilesManagerCore(directory);
        restarted.initOrReadCurrentWaypointFiles();
        assertNotNull(restarted.getWaypointFileManager(list.dimensionName()).getWaypointListByName("Bases"));
    }

    @Test void persistedCoordinatesAndColorsKeepTheirCompactFormat() throws IOException {
        var files = new WaypointFilesManagerCore(directory);
        var target = EditTarget.waypoint(list.dimensionName(), "Homes", "Base");
        var pos = new WaypointPos(-16_777_219, 64, 0);
        var add = new WaypointChange.Add(new SimpleWaypoint("Base", "B", pos, 0xABCD, 0, true));
        files.commitChange(new WaypointChange(target, null, add), ignored -> {}, ignored -> {});
        String json = Files.readString(files.getWaypointFileManager(list.dimensionName()).getDimensionFile());
        assertTrue(json.contains("[-16777219, 64, 0]"));
        assertTrue(json.contains("\"#00ABCD\""));
    }

    @Test void rejectedWaypointEditRestoresPositionAndRevisionBeforeRetry() {
        var files = new WaypointFilesManagerCore(directory);
        var target = EditTarget.waypoint(list.dimensionName(), "Homes", "Base");
        var start = new WaypointPos(1, 2, 3);
        var add = new WaypointChange.Add(new SimpleWaypoint("Base", "B", start, 0, 0, true));
        var revision = files.commitChange(new WaypointChange(target, null, add), ignored -> {}, ignored -> {})
                .list().revision();
        var end = new WaypointPos(-8, 64, 12);
        var patch = new WaypointPatch(PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(),
                PatchField.set(end), PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(),
                PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged());
        var edit = new WaypointChange(target, revision, new WaypointChange.Edit(patch));
        assertThrows(IllegalArgumentException.class, () -> files.commitChange(edit, change -> {
            assertEquals(end, change.after().pos());
            throw new IllegalArgumentException("encoding failed");
        }, ignored -> fail()));
        var restored = files.getWaypointFileManager(list.dimensionName()).getWaypointListByName("Homes");
        assertEquals(revision, restored.revision());
        assertEquals(start, restored.getWaypointByName("Base").pos());
        assertEquals(end, files.commitChange(edit, ignored -> {}, ignored -> {}).after().pos());
    }

    @Test void addAndDeleteCheckTheExactListIncludingItsGeneration() {
        var files = new WaypointFilesManagerCore(directory);
        var create = new WaypointChange(list, null, new WaypointChange.CreateList("Homes"));
        var first = files.commitChange(create, ignored -> {}, ignored -> {}).list().revision();
        var remove = new WaypointChange(list, first, new WaypointChange.Remove());
        files.commitChange(remove, ignored -> {}, ignored -> {});
        var second = files.commitChange(create, ignored -> {}, ignored -> {}).list().revision();
        assertEquals(first.syncNum(), second.syncNum());
        assertNotEquals(first, second);
        var add = new WaypointChange.Add(new SimpleWaypoint("Base", "B", new WaypointPos(1, 2, 3), 0, 0, true));
        var target = EditTarget.waypoint(list.dimensionName(), "Homes", "Base");
        for (var stale : java.util.List.of(remove, new WaypointChange(target, first, add))) {
            assertEquals(EditResultStatus.STALE_REVISION,
                    files.commitChange(stale, ignored -> fail(), ignored -> fail()).status());
        }
        var added = files.commitChange(new WaypointChange(target, second, add), ignored -> {}, ignored -> {});
        assertEquals(EditResultStatus.SUCCESS, added.status());
        var nonEmpty = new WaypointChange(list, added.list().revision(), new WaypointChange.Remove());
        assertNotEquals(EditResultStatus.SUCCESS, files.commitChange(nonEmpty, ignored -> fail(), ignored -> fail()).status());
        assertEquals(1, files.getWaypointFileManager(list.dimensionName()).getWaypointListByName("Homes").size());
    }
}
