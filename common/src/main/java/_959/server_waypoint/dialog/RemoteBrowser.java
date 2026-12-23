package _959.server_waypoint.dialog;

import _959.server_waypoint.core.waypoint.WaypointListDisplayModel;
import _959.server_waypoint.core.waypoint.WaypointQueryEngine;
import _959.server_waypoint.core.waypoint.WaypointSorting.SortMode;
import _959.server_waypoint.crossserver.RemoteCatalogSnapshot;
import _959.server_waypoint.crossserver.RemoteCatalogState;
import _959.server_waypoint.crossserver.RemoteServerId;
import _959.server_waypoint.crossserver.RemoteWaypointKey;
import _959.server_waypoint.crossserver.catalog.CatalogReceiver;
import _959.server_waypoint.crossserver.catalog.RemoteCatalogQuery;
import _959.server_waypoint.crossserver.handoff.RemoteTeleportInitiator;
import _959.server_waypoint.dialog.WaypointDialogs.Action;
import _959.server_waypoint.dialog.WaypointDialogs.Button;
import _959.server_waypoint.dialog.WaypointDialogs.Page;
import _959.server_waypoint.dialog.WaypointDialogs.Screen;
import _959.server_waypoint.dialog.WaypointDialogs.Selection;
import _959.server_waypoint.text.chat.ChatIcons;
import _959.server_waypoint.text.chat.ListQuery;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.Map;

import static _959.server_waypoint.dialog.WaypointBrowser.identifier;
import static _959.server_waypoint.dialog.WaypointBrowser.name;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;

/** Read one cache snapshot per response. Routes retain identities and revisions, never catalog contents. */
public final class RemoteBrowser extends BrowserPage {
    sealed interface Route extends WaypointBrowser.View {}
    private record Servers(int page) implements Route {}
    private record Results(Servers back, RemoteServerId server, ListQuery query) implements Route {
        @Override public String search() {
            return query.search();
        }

        Results with(ListQuery query) {
            return new Results(back, server, query);
        }
    }
    private record Sort(Results back) implements Route {}
    private record Details(Results back, RemoteWaypointKey key,
                           @Nullable RemoteTeleportInitiator.Selection shown) implements Route {}

    private final Map<RemoteServerId, CatalogReceiver.View> catalogs;
    private final boolean canTeleport;

    public RemoteBrowser(Map<RemoteServerId, CatalogReceiver.View> catalogs, boolean canTeleport, int limit, ChatIcons icons) {
        super(limit, icons);
        this.catalogs = catalogs;
        this.canTeleport = canTeleport;
    }

    public static boolean readable(@Nullable CatalogReceiver.View view) {
        return view != null && view.snapshot() != null
                && (view.state() == RemoteCatalogState.AVAILABLE || view.state() == RemoteCatalogState.STALE);
    }

    public static @Nullable RemoteTeleportInitiator.Selection travelTarget(Selection selection) {
        return selection.action() == Action.TELEPORT && selection.destination() instanceof Details details
                ? details.shown : null;
    }

    public @Nullable Screen open(Selection selection) {
        var route = selection.destination();
        if (route == null) return servers(new Servers(1));
        if (route instanceof Servers servers) return servers(servers);
        Results results = route instanceof Details details ? details.back
                : route instanceof Sort sort ? sort.back : (Results) route;
        var view = catalogs.get(results.server);
        if (!readable(view)) return servers(results.back);

        body.add(name(view.displayName(), results.server.value()));
        if (view.state() == RemoteCatalogState.STALE && canTeleport) {
            body.add(translatable("wp.dialog.remote_stale"));
        }
        if (route instanceof Sort) {
            body.add(translatable("wp.sort"));
            for (SortMode mode : SortMode.values()) {
                if (mode != SortMode.DISTANCE) sortOptions(mode, results.query, true, results::with);
            }
            buttons.add(new Button(Action.BACK, results));
        } else {
            var server = RemoteCatalogQuery.server(catalogs, results.server.value()).orElseThrow();
            if (route instanceof Details details) {
                details(details, server, view.snapshot());
            } else {
                if (selection.action() == Action.SEARCH) {
                    route = results.with(results.query.withSearch(selection.search().strip()));
                }
                results((Results) route, server);
            }
        }
        return new Screen(Page.REMOTE, route, body, buttons);
    }

    private @Nullable Screen servers(Servers route) {
        var ids = catalogs.keySet().stream().filter(id -> readable(catalogs.get(id)))
                .sorted(Comparator.comparing(RemoteServerId::value)).toList();
        if (ids.isEmpty()) return null;
        body.add(translatable("wp.remote.choose"));
        int page = page(route.page, ids.size());
        var here = new Servers(page);
        for (var id : slice(ids, page)) {
            var view = catalogs.get(id);
            var label = name(view.displayName(), id.value());
            if (view.state() == RemoteCatalogState.STALE) {
                label = label.append(text(" · ")).append(translatable("wp.remote.state.stale"));
            }
            buttons.add(new Button(Action.SERVER, label, new Results(here, id, ListQuery.DEFAULT)));
        }
        controls(page, ids.size(), Servers::new, null);
        return new Screen(Page.REMOTE, here, body, buttons);
    }

    private void results(Results route, RemoteCatalogQuery.Server server) {
        var query = route.query;
        var result = WaypointQueryEngine.queryLists(server.dimensions(),
                new WaypointQueryEngine.Query(query.search(), query.sort(), null, null, query.descending()));
        var rows = WaypointListDisplayModel.build(result, false).flatWaypoints();
        int page = page(query.page(), rows.size());
        var here = route.with(query.withPage(page));
        if (query.searching()) body.add(translatable("wp.search.results", text(query.search())));
        body.add(sortLabel(query, true));
        if (rows.isEmpty()) {
            body.add(query.searching() ? translatable("wp.search.none", text(query.search()))
                    : translatable("wp.remote.nothing"));
        }
        for (var row : slice(rows, page)) {
            var waypoint = row.waypoint();
            var key = new RemoteWaypointKey(server.id(), row.dimensionName(), row.sourceList().name(), waypoint.name());
            var label = waypointName(waypoint)
                    .append(text(" · " + identifier(key.listName()) + " · " + key.dimensionName()));
            buttons.add(new Button(Action.DETAILS, label, new Details(here, key, null)));
        }
        buttons.add(new Button(Action.SEARCH, here));
        if (query.searching()) buttons.add(new Button(Action.CLEAR, here.with(query.withSearch(""))));
        buttons.add(new Button(Action.SORT, new Sort(here)));
        controls(page, rows.size(), next -> here.with(query.withPage(next)), route.back);
    }

    private void details(Details route, RemoteCatalogQuery.Server server, RemoteCatalogSnapshot snapshot) {
        var key = route.key;
        var list = server.list(key.dimensionName(), key.listName());
        var waypoint = list == null ? null : list.getWaypointByName(key.waypointName());
        if (waypoint == null) {
            body.add(translatable("wp.error.no_waypoint", text(identifier(key.waypointName())), text(identifier(key.listName()))));
        } else {
            body.add(text(key.dimensionName() + " / ").append(name(list.displayName(), list.name())));
            properties(waypoint);
            if (canTeleport && server.available()) {
                var revision = snapshot.dimensions().get(key.dimensionName()).get(key.listName()).listRevision();
                var current = new RemoteTeleportInitiator.Selection(key, snapshot.catalogRevision(), revision);
                if (route.shown != null && !current.equals(route.shown)) {
                    body.add(translatable("wp.dialog.remote_changed", name(server.displayName(), server.id().value())));
                }
                buttons.add(new Button(Action.TELEPORT, new Details(route.back, key, current)));
            }
        }
        buttons.add(new Button(Action.BACK, route.back));
    }
}
