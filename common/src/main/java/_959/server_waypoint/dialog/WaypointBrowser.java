package _959.server_waypoint.dialog;

import _959.server_waypoint.core.WaypointFilesManagerCore;
import _959.server_waypoint.core.waypoint.SimpleWaypoint;
import _959.server_waypoint.core.waypoint.WaypointList;
import _959.server_waypoint.core.waypoint.WaypointListDisplayModel;
import _959.server_waypoint.core.waypoint.WaypointListRevision;
import _959.server_waypoint.core.waypoint.WaypointQueryEngine;
import _959.server_waypoint.core.waypoint.WaypointSorting;
import _959.server_waypoint.core.waypoint.WaypointSorting.SortMode;
import _959.server_waypoint.dialog.WaypointDialogs.Action;
import _959.server_waypoint.dialog.WaypointDialogs.Button;
import _959.server_waypoint.dialog.WaypointDialogs.Page;
import _959.server_waypoint.dialog.WaypointDialogs.Screen;
import _959.server_waypoint.dialog.WaypointDialogs.Selection;
import _959.server_waypoint.text.chat.DimensionStyle;
import _959.server_waypoint.text.chat.ListQuery;
import _959.server_waypoint.text.chat.Viewer;
import _959.server_waypoint.text.feedback.PickerScreens;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.IntFunction;

import static _959.server_waypoint.text.FormattedTextHelper.plainText;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;

/** Built inside the current collection scope. Only immutable routes survive the request. */
public final class WaypointBrowser {
    public sealed interface View permits Dimensions, Lists, Results, Sort, Details, WaypointEditor.Route {
        default String search() {
            return "";
        }
    }

    private record Dimensions(int page) implements View {}
    private record Lists(Dimensions back, String dimension, int page) implements View {}
    private record Results(@Nullable View back, @Nullable String dimension, @Nullable String list,
                           ListQuery query) implements View {
        @Override
        public String search() {
            return query.search();
        }

        Results with(ListQuery query) {
            return new Results(back, dimension, list, query);
        }
    }
    private record Sort(Results back) implements View {}
    private record Details(Results back, String dimension, String list, String name,
                           @Nullable WaypointListRevision revision) implements View {}

    /** Resolved only for the duration of one action, never retained by a button. */
    public record Target(String dimension, WaypointList list, SimpleWaypoint waypoint, WaypointListRevision revision) {}

    private final WaypointFilesManagerCore files;
    private final DimensionStyle dims;
    private final Map<String, String> loadedDimensions;
    private final int limit;
    private final boolean canCopy;
    private final List<Component> body = new ArrayList<>();
    private final List<Button> buttons = new ArrayList<>();

    public WaypointBrowser(WaypointFilesManagerCore files, Viewer viewer, Map<String, String> loadedDimensions,
                           int limit, boolean canCopy) {
        this.files = files;
        this.loadedDimensions = loadedDimensions;
        this.dims = DimensionStyle.local(viewer, loadedDimensions);
        this.limit = limit;
        this.canCopy = canCopy;
    }

    public Screen open(Selection selection) {
        View view = selection.destination();
        if (selection.action() == Action.BROWSE) {
            view = new Dimensions(1);
        } else if (selection.action() == Action.SEARCH) {
            Results scope = view instanceof Results results ? results : new Results(null, null, null, ListQuery.DEFAULT);
            view = scope.with(scope.query.withSearch(selection.search().strip()));
        }

        if (view instanceof Dimensions dimensions) dimensions(dimensions);
        else if (view instanceof Lists lists) lists(lists);
        else if (view instanceof Results results) results(results);
        else if (view instanceof Sort sort) sort(sort.back);
        else if (view instanceof Details details) details(details, selection.page());
        else throw new IllegalArgumentException("Missing dialog destination");
        return new Screen(selection.page(), view, body, buttons);
    }

    private void dimensions(Dimensions view) {
        body.add(translatable("wp.dimensions.choose"));
        var ids = new TreeSet<>(dims.order());
        ids.addAll(files.getFileManagerMap().keySet());
        ids.addAll(loadedDimensions.keySet());
        var names = List.copyOf(ids);
        int page = page(view.page, names.size());
        var here = new Dimensions(page);
        buttons.add(new Button(Action.ALL, translatable("wp.all.title"), new Results(here, null, null, ListQuery.DEFAULT)));
        for (String id : slice(names, page)) {
            buttons.add(new Button(Action.DIMENSION, dimensionName(id), new Lists(here, id, 1)));
        }
        controls(page, names.size(), Dimensions::new, null);
    }

    private Component dimensionName(String id) {
        return id.startsWith("minecraft:") ? dims.name(id) : text(id);
    }

    private void lists(Lists view) {
        body.add(dimensionName(view.dimension));
        var manager = files.getWaypointFileManager(view.dimension);
        List<WaypointList> lists = manager == null ? List.of() : manager.getWaypointLists();
        int page = page(view.page, lists.size());
        Lists here = new Lists(view.back, view.dimension, page);
        if (lists.isEmpty()) {
            body.add(translatable("wp.dimension.no_lists.sentence"));
        } else {
            buttons.add(new Button(Action.ALL, new Results(here, view.dimension, null, ListQuery.DEFAULT)));
            for (WaypointList list : slice(lists, page)) {
                Component label = name(list.displayName(), list.name()).append(text(" (" + list.size() + ")"));
                buttons.add(new Button(Action.LIST, label, new Results(here, view.dimension, list.name(), ListQuery.DEFAULT)));
            }
        }
        if (!dims.isUnloaded(view.dimension) && dims.viewer().can(Viewer.Permission.ADD)) {
            buttons.add(new Button(Action.NEW_LIST, new WaypointEditor.Request(Action.NEW_LIST, view.dimension, null, null, here)));
        }
        controls(page, lists.size(), next -> new Lists(view.back, view.dimension, next), view.back);
    }

    static String identifier(String id) {
        return id.isBlank() ? "\"" + id + "\"" : id;
    }

    static Component name(String display, String id) {
        String label = plainText(display);
        return text(label.isBlank() || label.equals(id) ? identifier(id) : label + " (" + identifier(id) + ")");
    }

    private void results(Results view) {
        ListQuery filter = view.query;
        var viewer = dims.viewer();
        var query = new WaypointQueryEngine.Query(filter.search(), filter.sort(), viewer.position(),
                viewer.dimension(), filter.descending());
        var engine = new WaypointQueryEngine(files);
        var result = view.dimension == null ? engine.queryAll(query)
                : view.list == null ? engine.queryDimension(view.dimension, query)
                : engine.queryList(view.dimension, view.list, query);
        int count = result.waypointCount();
        int page = page(filter.page(), count);
        Results here = view.with(filter.withPage(page));
        Component path = view.dimension == null ? translatable("wp.all.title") : dimensionName(view.dimension);
        if (view.list != null) path = path.append(text(" / " + identifier(view.list)));
        body.add(path);
        if (filter.searching()) body.add(translatable("wp.search.results", text(filter.search())));
        body.add(sortLabel(filter));
        if (count == 0) {
            body.add(filter.searching() ? translatable("wp.search.none", text(filter.search()))
                    : translatable("wp.list.empty.sentence"));
        }

        // The query engine sorts within lists. A flat page needs the order across the entire result.
        var rows = WaypointListDisplayModel.build(result, false).flatWaypoints();
        for (var row : slice(rows, page)) {
            SimpleWaypoint waypoint = row.waypoint();
            String list = row.sourceList().name();
            Component label = name(waypoint.displayName(), waypoint.name());
            if (view.list == null) label = label.append(text(" · " + identifier(list)));
            if (view.dimension == null) label = label.append(text(" · ")).append(dimensionName(row.dimensionName()));
            buttons.add(new Button(Action.DETAILS, label,
                    new Details(here, row.dimensionName(), list, waypoint.name(), null)));
        }
        buttons.add(new Button(Action.SEARCH, here));
        if (filter.searching()) buttons.add(new Button(Action.CLEAR, here.with(filter.withSearch(""))));
        buttons.add(new Button(Action.SORT, new Sort(here)));
        if (view.list != null && !dims.isUnloaded(view.dimension)) {
            var manager = files.getWaypointFileManager(view.dimension);
            var list = manager == null ? null : manager.getWaypointListByName(view.list);
            if (list != null) {
                body.add(name(list.displayName(), list.name()));
                if (viewer.can(Viewer.Permission.ADD)) buttons.add(new Button(Action.ADD,
                        new WaypointEditor.Request(Action.ADD, view.dimension, view.list, null, here)));
                if (viewer.can(Viewer.Permission.EDIT)) buttons.add(new Button(Action.EDIT_LIST,
                        new WaypointEditor.Request(Action.EDIT_LIST, view.dimension, view.list, null, view.back)));
                if (viewer.can(Viewer.Permission.REMOVE)) {
                    if (list.isEmpty()) buttons.add(new Button(Action.REMOVE_LIST,
                            new WaypointEditor.Request(Action.REMOVE_LIST, view.dimension, view.list, null, view.back, list.revision())));
                    else body.add(translatable("wp.action.remove.blocked"));
                }
            }
        }
        controls(page, count, next -> here.with(filter.withPage(next)), view.back);
    }

    private static Component sortLabel(ListQuery query) {
        if (query.sort() == SortMode.DEFAULT) return translatable("wp.sort.default.saved");
        return translatable("wp.sort." + query.sort().name().toLowerCase(Locale.ROOT)
                + (query.descending() ? ".descending" : ".ascending"));
    }

    private void sort(Results back) {
        body.add(translatable("wp.sort"));
        for (SortMode mode : SortMode.values()) {
            if (mode == SortMode.DISTANCE && back.dimension != null
                    && !WaypointSorting.canCompareDistance(dims.viewer().dimension(), back.dimension)) {
                body.add(translatable("wp.sort.distance.unavailable", dimensionName(back.dimension)));
                continue;
            }
            ListQuery ascending = back.query.withSort(mode);
            buttons.add(new Button(Action.SORT, sortLabel(ascending), back.with(ascending)));
            if (mode != SortMode.DEFAULT) {
                buttons.add(new Button(Action.SORT, sortLabel(ascending.reversed()), back.with(ascending.reversed())));
            }
        }
        buttons.add(new Button(Action.BACK, back));
    }

    /** Check the current collection's grants and resolve a fresh snapshot of the exact destination shown. */
    public @Nullable Target travelTarget(Selection selection) {
        if (!(selection.destination() instanceof Details view) || dims.isUnloaded(view.dimension)) return null;
        boolean allowed = switch (selection.action()) {
            case NAVIGATE -> dims.viewer().can(Viewer.Permission.NAVIGATE);
            case TELEPORT -> dims.viewer().can(Viewer.Permission.TP);
            default -> false;
        };
        if (!allowed) return null;
        Target target = resolve(view);
        return target != null && target.revision.equals(view.revision) ? target : null;
    }

    private @Nullable Target resolve(Details view) {
        return resolve(files, view.dimension, view.list, view.name);
    }

    static @Nullable Target resolve(WaypointFilesManagerCore files, String dimension, String listName, String name) {
        var manager = files.getWaypointFileManager(dimension);
        var list = manager == null ? null : manager.getWaypointListByName(listName);
        if (list == null) return null;
        synchronized (list) {
            var waypoint = list.getWaypointByName(name);
            return waypoint == null ? null : new Target(dimension, list, new SimpleWaypoint(waypoint), list.revision());
        }
    }

    private void details(Details view, Page page) {
        Target target = resolve(view);
        body.add(dimensionName(view.dimension).append(text(" / " + identifier(view.list))));
        if (target == null) {
            body.add(translatable("wp.error.no_waypoint", text(identifier(view.name)), text(identifier(view.list))));
        } else {
            if (view.revision != null && !view.revision.equals(target.revision)) {
                body.add(translatable("wp.dialog.target_changed"));
            }
            SimpleWaypoint waypoint = target.waypoint;
            body.add(name(waypoint.displayName(), view.name));
            property("initials", text(waypoint.initials()));
            property("position", text(DimensionStyle.coordinates(waypoint.pos())));
            property("color", PickerScreens.colorValue(waypoint.rgb()));
            property("yaw", PickerScreens.yawValue(waypoint.yaw()));
            property("visibility", translatable(waypoint.global() ? "wp.visibility.global" : "wp.visibility.local"));
            if (waypoint.icon() != null) property("icon", text(waypoint.icon().toString()));
            if (!waypoint.keywords().isEmpty()) property("keywords", text(String.join(", ", waypoint.keywords())));
            if (!waypoint.description().isBlank()) property("description", text(plainText(waypoint.description())));

            boolean navigate = dims.viewer().can(Viewer.Permission.NAVIGATE);
            boolean teleport = dims.viewer().can(Viewer.Permission.TP);
            if (dims.isUnloaded(view.dimension)) {
                if (canCopy || navigate || teleport || dims.viewer().can(Viewer.Permission.EDIT)
                        || dims.viewer().can(Viewer.Permission.REMOVE)) body.add(translatable("wp.dimension.not_loaded"));
            } else {
                Details confirmed = new Details(view.back, view.dimension, view.list, view.name, target.revision);
                if (navigate) buttons.add(new Button(Action.NAVIGATE, confirmed));
                if (teleport) buttons.add(new Button(Action.TELEPORT, confirmed));
                if (dims.viewer().can(Viewer.Permission.EDIT)) buttons.add(new Button(Action.EDIT,
                        new WaypointEditor.Request(Action.EDIT, view.dimension, view.list, view.name, view.back)));
                if (dims.viewer().can(Viewer.Permission.REMOVE)) buttons.add(new Button(Action.REMOVE,
                        new WaypointEditor.Request(Action.REMOVE, view.dimension, view.list, view.name, view.back, target.revision)));
                if (canCopy) {
                    var source = new WaypointEditor.CopySource(view.list, view.name, target.revision);
                    buttons.add(new Button(Action.COPY, WaypointEditor.copyTitle(page),
                            source.copyTo(view.dimension, null, view.back)));
                }
            }
        }
        buttons.add(new Button(Action.BACK, view.back));
    }

    private void property(String key, Component value) {
        body.add(translatable("wp.details.property", translatable("wp.details." + key), value));
    }

    private int page(int requested, int size) {
        return Math.min(requested, Math.max(1, (size + limit - 1) / limit));
    }

    private <T> List<T> slice(List<T> items, int page) {
        return items.subList((page - 1) * limit, Math.min(page * limit, items.size()));
    }

    private void controls(int page, int size, IntFunction<View> go, @Nullable View back) {
        int pages = (size + limit - 1) / limit;
        if (pages > 1) body.add(translatable("wp.page.of", text(page), text(pages)));
        if (page > 1) buttons.add(new Button(Action.PREVIOUS, go.apply(page - 1)));
        if (page < pages) buttons.add(new Button(Action.NEXT, go.apply(page + 1)));
        buttons.add(new Button(Action.BACK, back));
    }
}
