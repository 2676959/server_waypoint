package _959.server_waypoint.dialog;

import _959.server_waypoint.core.waypoint.SimpleWaypoint;
import _959.server_waypoint.core.waypoint.WaypointSorting.SortMode;
import _959.server_waypoint.dialog.WaypointBrowser.View;
import _959.server_waypoint.dialog.WaypointDialogs.Action;
import _959.server_waypoint.dialog.WaypointDialogs.Button;
import _959.server_waypoint.text.chat.ChatIcons;
import _959.server_waypoint.text.chat.DimensionStyle;
import _959.server_waypoint.text.chat.ListQuery;
import _959.server_waypoint.text.feedback.PickerScreens;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.IntFunction;

import static _959.server_waypoint.dialog.WaypointBrowser.name;
import static _959.server_waypoint.text.FormattedTextHelper.plainText;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;

/** Presentation shared by local collections and read-only remote catalogs. */
abstract class BrowserPage {
    final List<Component> body = new ArrayList<>();
    final List<Button> buttons = new ArrayList<>();
    private final int limit;
    private final ChatIcons icons;

    BrowserPage(int limit, ChatIcons icons) {
        this.limit = limit;
        this.icons = icons;
    }

    static Component sortLabel(ListQuery query, boolean remote) {
        if (query.sort() == SortMode.DEFAULT) return translatable(remote ? "wp.sort.default.published" : "wp.sort.default.saved");
        return translatable("wp.sort." + query.sort().name().toLowerCase(Locale.ROOT)
                + (query.descending() ? ".descending" : ".ascending"));
    }

    final void sortOptions(SortMode mode, ListQuery query, boolean remote, Function<ListQuery, View> route) {
        ListQuery ascending = query.withSort(mode);
        buttons.add(new Button(Action.SORT, sortLabel(ascending, remote), route.apply(ascending)));
        if (mode != SortMode.DEFAULT) {
            var descending = ascending.reversed();
            buttons.add(new Button(Action.SORT, sortLabel(descending, remote), route.apply(descending)));
        }
    }

    final Component waypointName(SimpleWaypoint waypoint) {
        return icons.withItem(waypoint.icon(), name(waypoint.displayName(), waypoint.name()));
    }

    final void properties(SimpleWaypoint waypoint) {
        body.add(waypointName(waypoint));
        property("initials", text(waypoint.initials()));
        property("position", text(DimensionStyle.coordinates(waypoint.pos())));
        property("color", PickerScreens.colorValue(waypoint.rgb()));
        property("yaw", PickerScreens.yawValue(waypoint.yaw()));
        property("visibility", translatable(waypoint.global() ? "wp.visibility.global" : "wp.visibility.local"));
        if (waypoint.icon() != null) property("icon", text(waypoint.icon().toString()));
        if (!waypoint.keywords().isEmpty()) property("keywords", text(WaypointDraft.formatKeywords(waypoint.keywords())));
        if (!waypoint.description().isBlank()) property("description", text(plainText(waypoint.description())));
    }

    private void property(String key, Component value) {
        body.add(translatable("wp.details.property", translatable("wp.details." + key), value));
    }

    final int page(int requested, int size) {
        return Math.min(requested, Math.max(1, (size + limit - 1) / limit));
    }

    final <T> List<T> slice(List<T> items, int page) {
        return items.subList((page - 1) * limit, Math.min(page * limit, items.size()));
    }

    final void controls(int page, int size, IntFunction<View> go, @Nullable View back) {
        int pages = (size + limit - 1) / limit;
        if (pages > 1) body.add(translatable("wp.page.of", text(page), text(pages)));
        if (page > 1) buttons.add(new Button(Action.PREVIOUS, go.apply(page - 1)));
        if (page < pages) buttons.add(new Button(Action.NEXT, go.apply(page + 1)));
        buttons.add(new Button(Action.BACK, back));
    }
}
