package _959.server_waypoint.core.network.message;

import _959.server_waypoint.core.network.*;
import _959.server_waypoint.core.network.codec.RemoteCatalogMessageCodec;
import _959.server_waypoint.crossserver.*;
import _959.server_waypoint.crossserver.catalog.CatalogReceiver;
import java.util.*;

/** Atomic replacement of the remote-only client cache. Never local waypoint data. */
public record RemoteCatalogMessage(UUID requestId, Body body) implements ChunkedMessage {
    public RemoteCatalogMessage {
        Objects.requireNonNull(requestId);
        Objects.requireNonNull(body);
    }

    public RemoteCatalogMessage(UUID requestId, RemoteCatalogState state, Map<RemoteServerId, CatalogReceiver.View> servers) {
        this(requestId, new Body(state, servers));
    }

    public RemoteCatalogState state() {
        return body.state;
    }

    public Map<RemoteServerId, CatalogReceiver.View> servers() {
        return body.servers;
    }

    /** Immutable server views shared by polls. Only outgoing snapshots prepare a wire representation. */
    public static final class Body {
        private final RemoteCatalogState state;
        private final Map<RemoteServerId, CatalogReceiver.View> servers;
        private final RemoteCatalogMessageCodec.PreparedBody prepared;

        private Body(RemoteCatalogState state, Map<RemoteServerId, CatalogReceiver.View> servers) {
            this.state = Objects.requireNonNull(state);
            this.servers = Map.copyOf(servers);
            this.prepared = null;
            if (this.servers.size() > 256 || state != RemoteCatalogState.AVAILABLE && !this.servers.isEmpty()) {
                throw new IllegalArgumentException("Invalid remote cache replacement");
            }
            this.servers.forEach((id, view) -> {
                Objects.requireNonNull(view.state()); Objects.requireNonNull(view.displayName());
                if (view.state() == RemoteCatalogState.UNAUTHORIZED
                        || view.snapshot() != null && !id.equals(view.snapshot().serverId())
                        || view.state() == RemoteCatalogState.AVAILABLE && view.snapshot() == null
                        || view.state() == RemoteCatalogState.UNAVAILABLE && view.snapshot() != null) {
                    throw new IllegalArgumentException("Invalid remote server view");
                }
            });
        }

        private Body(Body source, RemoteCatalogMessageCodec.PreparedBody prepared) {
            this.state = source.state;
            this.servers = source.servers;
            this.prepared = prepared;
        }

        public RemoteCatalogMessageCodec.PreparedBody prepared() {
            return prepared;
        }

        @Override
        public boolean equals(Object other) {
            return this == other || other instanceof Body that && state == that.state && servers.equals(that.servers);
        }

        @Override
        public int hashCode() {
            return Objects.hash(state, servers);
        }
    }

    public Body prepareBody() {
        return new Body(body, RemoteCatalogMessageCodec.prepare(this));
    }

    @Override public ChunkedMessageType<RemoteCatalogMessage> getType() {
        return ChunkedMessageRegistry.REMOTE_CATALOG;
    }
}
