package _959.server_waypoint.crossserver.catalog;

import _959.server_waypoint.core.network.message.RemoteCatalogMessage;
import _959.server_waypoint.crossserver.*;
import java.util.*;
import java.util.function.LongSupplier;

/** Per-player bounded request admission; callers evaluate player permissions on their owning thread. */
public final class ClientCatalogSync<P> {
    private final Map<P, Long> requests = new HashMap<>();
    private final LongSupplier clock;
    private RemoteCatalogMessage.Body cachedBody;
    public ClientCatalogSync() { this(System::nanoTime); }
    public ClientCatalogSync(LongSupplier clock) { this.clock = Objects.requireNonNull(clock); }
    public synchronized boolean admit(P player) {
        long now = clock.getAsLong();
        Long last = requests.get(player);
        if (last != null && now - last < 4_000_000_000L) return false;
        if (last == null && requests.size() >= 4096) return false;
        requests.put(player, now); return true;
    }
    public synchronized void disconnect(P player) { requests.remove(player); }
    public synchronized void clear() {
        requests.clear();
        cachedBody = null;
    }

    public synchronized RemoteCatalogMessage snapshot(UUID request, boolean authorized,
                                                     Map<RemoteServerId, CatalogReceiver.View> views) {
        if (!authorized) return new RemoteCatalogMessage(request, RemoteCatalogState.UNAUTHORIZED, Map.of());
        Map<RemoteServerId, CatalogReceiver.View> filtered = new HashMap<>();
        views.forEach((id, view) -> {
            if (view.state() != RemoteCatalogState.UNAUTHORIZED) filtered.put(id, view);
        });
        if (cachedBody != null) {
            var response = new RemoteCatalogMessage(request, cachedBody);
            if (response.servers().equals(filtered)) return response;
        }
        try {
            cachedBody = new RemoteCatalogMessage(request, RemoteCatalogState.AVAILABLE, filtered).prepareBody();
            return new RemoteCatalogMessage(request, cachedBody);
        } catch (IllegalArgumentException | IndexOutOfBoundsException failure) {
            cachedBody = null;
            return new RemoteCatalogMessage(request, RemoteCatalogState.UNAVAILABLE, Map.of());
        }
    }
}
