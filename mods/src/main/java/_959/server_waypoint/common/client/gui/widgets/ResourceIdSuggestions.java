package _959.server_waypoint.common.client.gui.widgets;

import _959.server_waypoint.util.NamespacedId;
import java.util.Locale;
import org.jetbrains.annotations.Nullable;

//? if >=26.4 {
/*import static net.minecraft.commands.suggestions.SuggestionContext.matchesSubStr;
*///?} else {
import static net.minecraft.commands.SharedSuggestionProvider.matchesSubStr;
//?}

/** Vanilla resource-ID matching shared by item-icon and dimension inputs. */
final class ResourceIdSuggestions {
    private ResourceIdSuggestions() {
    }

    static boolean matches(String suggestion, String query) {
        try {
            return matches(NamespacedId.parse(suggestion), query);
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    static boolean matches(NamespacedId id, String query) {
        String needle = query.toLowerCase(Locale.ROOT);
        // Same namespace/path branches as vanilla filterResources.
        return needle.indexOf(':') >= 0
                ? matchesSubStr(needle, id.toString())
                : matchesSubStr(needle, id.namespace()) || matchesSubStr(needle, id.path());
    }

    static @Nullable NamespacedId parseInput(String value) {
        try {
            return NamespacedId.parse(value.indexOf(':') >= 0 ? value : "minecraft:" + value);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
