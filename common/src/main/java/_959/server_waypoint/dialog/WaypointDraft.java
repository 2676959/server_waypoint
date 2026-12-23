package _959.server_waypoint.dialog;

import _959.server_waypoint.core.edit.PatchField;
import _959.server_waypoint.core.edit.WaypointListPatch;
import _959.server_waypoint.core.edit.WaypointPatch;
import _959.server_waypoint.core.waypoint.SimpleWaypoint;
import _959.server_waypoint.core.waypoint.WaypointIconPolicy;
import _959.server_waypoint.core.waypoint.WaypointPos;
import _959.server_waypoint.util.ColorUtils;
import _959.server_waypoint.util.NamespacedId;
import _959.server_waypoint.util.WaypointInitials;
import net.kyori.adventure.text.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

import static _959.server_waypoint.dialog.WaypointDraft.Field.*;
import static _959.server_waypoint.text.FormattedTextHelper.*;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;

/** Raw form entries, including temporarily invalid values, never become live waypoint data. */
public record WaypointDraft(Map<Field, String> opening, Map<Field, String> values,
                            List<String> openingKeywords, boolean explicitEmptyDisplay) {
    public enum Field {
        SEARCH("wp.search", 128), LIST("wp.menu.list", MAX_NAME_LENGTH),
        ID("wp.details.identifier", MAX_NAME_LENGTH), DISPLAY("wp.details.display_name", MAX_NAME_LENGTH),
        X("X", 16), Y("Y", 16), Z("Z", 16),
        INITIALS("wp.details.initials", MAX_NAME_LENGTH), COLOR("wp.details.color", 32),
        ICON("wp.details.icon", WaypointIconPolicy.MAX_LENGTH), YAW("wp.details.yaw", 16),
        GLOBAL("wp.visibility.global", 5), KEYWORDS("wp.details.keywords", (MAX_KEYWORD_LENGTH + 2) * MAX_KEYWORDS),
        DESCRIPTION("wp.details.description", MAX_DESCRIPTION_LENGTH);

        private final String label;
        private final int limit;

        Field(String label, int limit) {
            this.label = label;
            this.limit = limit;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public int limit() {
            return limit;
        }

        public Component label() {
            return label.startsWith("wp.") ? translatable(label) : text(label);
        }
    }

    static final List<Field> LIST_FIELDS = List.of(ID, DISPLAY);
    static final List<Field> MAIN = List.of(ID, DISPLAY, X, Y, Z);
    static final List<Field> ADVANCED = List.of(INITIALS, COLOR, ICON, YAW, GLOBAL, KEYWORDS, DESCRIPTION);

    public WaypointDraft {
        opening = Map.copyOf(opening);
        values = Map.copyOf(values);
        openingKeywords = List.copyOf(openingKeywords);
    }

    static WaypointDraft start(Map<Field, String> fields) {
        return new WaypointDraft(fields, fields, List.of(), false);
    }

    static WaypointDraft waypoint(SimpleWaypoint waypoint) {
        var fields = new EnumMap<Field, String>(Field.class);
        fields.put(ID, waypoint.name());
        fields.put(DISPLAY, Objects.toString(waypoint.displayNameOverride(), ""));
        fields.put(X, Integer.toString(waypoint.x()));
        fields.put(Y, Integer.toString(waypoint.y()));
        fields.put(Z, Integer.toString(waypoint.z()));
        fields.put(INITIALS, waypoint.initials());
        fields.put(COLOR, ColorUtils.rgbToHexCode(waypoint.rgb(), true));
        fields.put(ICON, Objects.toString(waypoint.icon(), ""));
        fields.put(YAW, Integer.toString(waypoint.yaw()));
        fields.put(GLOBAL, Boolean.toString(waypoint.global()));
        List<String> keywords = waypoint.keywords();
        fields.put(KEYWORDS, String.join(", ", keywords));
        fields.put(DESCRIPTION, waypoint.description());
        return new WaypointDraft(fields, fields, keywords, "".equals(waypoint.displayNameOverride()));
    }

    WaypointDraft merge(Map<Field, String> submitted) {
        var next = new EnumMap<Field, String>(Field.class);
        next.putAll(values);
        next.putAll(submitted);
        return new WaypointDraft(opening, next, openingKeywords, explicitEmptyDisplay);
    }

    boolean dirty() {
        return !opening.equals(values);
    }

    static final class Invalid extends IllegalArgumentException {
        private final Field field;
        private final Component message;

        Invalid(Field field, String key, Component... arguments) {
            this.field = field;
            this.message = translatable(key, arguments);
        }

        Field field() { return field; }
        Component feedback() { return message; }
    }

    String get(Field field) {
        return values.get(field);
    }

    private int number(Field field) {
        try {
            return Integer.parseInt(get(field).strip());
        } catch (NumberFormatException invalid) {
            throw new Invalid(field, field == YAW ? "wp.dialog.yaw" : "wp.error.position");
        }
    }

    private NamespacedId icon(Predicate<NamespacedId> registered) {
        String raw = get(ICON).strip();
        if (raw.isEmpty()) return null;
        NamespacedId id;
        try {
            id = NamespacedId.parse(raw.contains(":") ? raw : "minecraft:" + raw);
        } catch (IllegalArgumentException malformed) {
            throw new Invalid(ICON, "wp.error.icon", text(raw));
        }
        if (!get(ICON).equals(opening.get(ICON)) && !registered.test(id)) throw new Invalid(ICON, "wp.error.icon", text(raw));
        return id;
    }

    String displayName() {
        if (!isValidInput(get(DISPLAY))) throw new Invalid(DISPLAY, "wp.error.edit.invalid_display_text");
        // A stored empty override and the identifier fallback both render as a blank input.
        return get(DISPLAY).isEmpty() && !explicitEmptyDisplay ? get(ID) : get(DISPLAY);
    }

    SimpleWaypoint value(Predicate<NamespacedId> registered) {
        return value(registered, false);
    }

    SimpleWaypoint value(Predicate<NamespacedId> registered, boolean generateInitials) {
        String display = displayName();
        WaypointPos pos = new WaypointPos(number(X), number(Y), number(Z));
        String color = get(COLOR).strip();
        int rgb = color.matches("#?[0-9a-fA-F]{6}")
                ? ColorUtils.hexCodeToRgb(color, color.startsWith("#")) : ColorUtils.colorNameToRgb(color);
        if (rgb < 0) throw new Invalid(COLOR, "wp.error.color", text(color));
        NamespacedId icon = icon(registered);
        int yaw = number(YAW);
        if (!List.of("true", "false").contains(get(GLOBAL))) throw new Invalid(GLOBAL, "wp.error.edit.invalid_value");
        // Joining for the text field loses boundaries when a stored keyword contains a comma.
        List<String> keywords = get(KEYWORDS).equals(opening.get(KEYWORDS)) ? openingKeywords : parseKeywords(get(KEYWORDS));
        if (keywords.size() > MAX_KEYWORDS) throw new Invalid(KEYWORDS, "wp.error.keywords.too_many", text(MAX_KEYWORDS));
        if (hasDuplicateKeywords(keywords)) throw new Invalid(KEYWORDS, "wp.error.keywords.duplicate");
        if (keywords.stream().anyMatch(word -> word.length() > MAX_KEYWORD_LENGTH)) {
            throw new Invalid(KEYWORDS, "wp.error.too_long", KEYWORDS.label(), text(MAX_KEYWORD_LENGTH));
        }
        if (!isValidInput(get(DESCRIPTION))) throw new Invalid(DESCRIPTION, "wp.error.formatted_text");
        String initials = get(INITIALS);
        if (generateInitials && initials.isEmpty()) initials = WaypointInitials.getDefaultInitials(plainText(get(ID)));
        return new SimpleWaypoint(get(ID), display, initials, pos, rgb, yaw, Boolean.parseBoolean(get(GLOBAL)),
                keywords, get(DESCRIPTION), icon);
    }

    private <T> PatchField<T> changed(Field field, T value) {
        if (get(field).equals(opening.get(field))) return PatchField.unchanged();
        return value == null ? PatchField.clear() : PatchField.set(value);
    }

    WaypointListPatch listPatch() {
        displayName();
        return new WaypointListPatch(changed(ID, get(ID)), changed(DISPLAY, get(DISPLAY).isEmpty() ? null : get(DISPLAY)));
    }

    WaypointPatch patch(SimpleWaypoint value) {
        boolean moved = List.of(X, Y, Z).stream().anyMatch(field -> !get(field).equals(opening.get(field)));
        return new WaypointPatch(changed(ID, value.name()), changed(DISPLAY, value.displayNameOverride()),
                changed(INITIALS, value.initials()), moved ? PatchField.set(value.pos()) : PatchField.unchanged(),
                changed(COLOR, value.rgb()), changed(YAW, value.yaw()), changed(GLOBAL, value.global()),
                changed(KEYWORDS, value.keywords()), changed(DESCRIPTION, value.description()), changed(ICON, value.icon()));
    }
}
