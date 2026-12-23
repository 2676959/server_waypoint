package _959.server_waypoint.dialog;

import _959.server_waypoint.core.waypoint.SimpleWaypoint;
import _959.server_waypoint.core.waypoint.WaypointPos;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static _959.server_waypoint.dialog.WaypointDraft.Field.*;
import static org.junit.jupiter.api.Assertions.*;

class WaypointDraftTest {
    private final SimpleWaypoint base = new SimpleWaypoint("Home", "H", new WaypointPos(1, 2, 3), 0, 0, true);

    @Test void rawValuesSurviveBothFormsAndRevertingClearsTheDirtyFlag() {
        var original = WaypointDraft.waypoint(base);
        var advanced = original.merge(Map.of(DESCRIPTION, "New home"));
        assertTrue(advanced.dirty());
        assertFalse(advanced.merge(Map.of(DESCRIPTION, "")).dirty());
        var changed = advanced.merge(Map.of(X, "-", Y, "64", DISPLAY, "House"));
        var error = assertThrows(WaypointDraft.Invalid.class, () -> changed.value(icon -> true));
        assertEquals(X, error.field());
        var fixed = changed.merge(Map.of(X, "-7", COLOR, "#123456", ICON, "minecraft:diamond",
                GLOBAL, "false", KEYWORDS, "red, blue", YAW, "90"));
        var value = fixed.value(icon -> true);
        assertEquals("New home", value.description());
        assertEquals("House", value.displayName());
        assertEquals(new WaypointPos(-7, 64, 3), value.pos());
        assertEquals(0x123456, value.rgb());
        assertEquals(List.of("red", "blue"), value.keywords());
        assertFalse(value.global());
        assertEquals(90, value.yaw());
        assertEquals(ICON, assertThrows(WaypointDraft.Invalid.class, () -> fixed.value(icon -> false)).field());
    }

    @Test void unrelatedEditsPreserveUnavailableIcons() {
        var original = WaypointDraft.waypoint(base).merge(Map.of(ICON, "missing:item")).value(icon -> true);
        var draft = WaypointDraft.waypoint(original).merge(Map.of(X, "42"));
        assertEquals(original.icon(), draft.value(icon -> false).icon());
        assertThrows(WaypointDraft.Invalid.class, () -> draft.merge(Map.of(ICON, "missing:other")).value(icon -> false));
    }

    @Test void appendingAKeywordPreservesExistingBoundariesAndEscapes() {
        var original = List.of("red,blue", "red", "a, \"b\"\\c", " spaced ", "", "茶");
        var draft = WaypointDraft.waypoint(new SimpleWaypoint("Base", "B", base.pos(), 0, 0, true, original, ""));
        assertEquals(original, draft.value(icon -> true).keywords());
        var appended = draft.merge(Map.of(KEYWORDS, draft.get(KEYWORDS) + ", new word"));
        assertEquals(List.of("red,blue", "red", "a, \"b\"\\c", " spaced ", "", "茶", "new word"),
                appended.value(icon -> true).keywords());
        for (String malformed : List.of("\"unfinished", "\"quoted\"extra")) {
            var invalid = draft.merge(Map.of(KEYWORDS, malformed));
            assertEquals(KEYWORDS, assertThrows(WaypointDraft.Invalid.class, () -> invalid.value(icon -> true)).field());
        }
    }

    @Test void malformedHexColorsAreNotTruncated() {
        for (String color : List.of("#123456garbage", "123456FF", "#+12345")) {
            var draft = WaypointDraft.waypoint(base).merge(Map.of(COLOR, color));
            assertThrows(WaypointDraft.Invalid.class, () -> draft.value(icon -> true));
        }
    }

    @Test void invalidValuesLeadBackToTheirOwnField() {
        for (var entry : Map.of(COLOR, "not a color", KEYWORDS, "abc, abc", DESCRIPTION, "{broken",
                DISPLAY, "{broken", YAW, "NaN", GLOBAL, "yes", ICON, "Bad Icon", Z, "2147483648").entrySet()) {
            var draft = WaypointDraft.waypoint(base).merge(Map.of(entry.getKey(), entry.getValue()));
            assertEquals(entry.getKey(), assertThrows(WaypointDraft.Invalid.class, () -> draft.value(icon -> true)).field());
        }
    }
}
