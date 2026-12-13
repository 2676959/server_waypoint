package _959.server_waypoint.navigation;

import _959.server_waypoint.core.collection.WaypointCollectionKey;
import _959.server_waypoint.core.collection.WaypointScope;
import com.google.gson.Gson;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Encodes the platform-neutral portion of a navigation session. */
public final class NavigationSessionCodec {
    public static final int CURRENT_VERSION = 3;
    // NBT strings use DataOutput.writeUTF. Reserve space for every method and transformation
    // so changing display settings cannot make a previously accepted target unpersistable.
    private static final int MAX_ENCODED_BYTES = 65_535;
    private static final int MAX_IDENTITY_BYTES = MAX_ENCODED_BYTES - 1_024;
    private static final int MAX_DIMENSION_LENGTH = 1_024;
    private static final Gson GSON = new Gson();

    private NavigationSessionCodec() {
    }

    public static String encode(NavigationSession session) {
        if (!canPersist(session.target())) throw new IllegalArgumentException("Invalid navigation target identity");
        List<String> methodIds = session.enabledMethods().stream()
                .map(NavigationMethod::id)
                .toList();
        Payload payload = new Payload(
                CURRENT_VERSION,
                session.target().collectionKey().scope(),
                session.target().collectionKey().ownerUuid(),
                session.target().dimensionName(),
                session.target().listName(),
                session.target().waypointName(),
                methodIds,
                TransformationPayload.from(session.textDisplayTransformation()),
                session.worldMarkerSize(),
                session.worldMarkerDistance()
        );
        String encoded = GSON.toJson(payload);
        if (modifiedUtfLength(encoded) > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Navigation session exceeds the NBT string limit");
        }
        return encoded;
    }

    public static Optional<StoredNavigationSession> decode(String encoded) {
        if (encoded == null || encoded.isBlank() || encoded.length() > MAX_ENCODED_BYTES
                || modifiedUtfLength(encoded) > MAX_ENCODED_BYTES) {
            return Optional.empty();
        }
        try {
            Payload payload = GSON.fromJson(encoded, Payload.class);
            if (payload == null
                    || payload.version() != CURRENT_VERSION
                    || payload.scope() == null
                    || !validIdentity(payload.dimension(), payload.list(), payload.waypoint())
                    || payload.methods() == null
                    || payload.transformation() == null) {
                return Optional.empty();
            }

            EnumSet<NavigationMethod> methods = EnumSet.noneOf(NavigationMethod.class);
            for (String methodId : payload.methods()) {
                Optional<NavigationMethod> method = NavigationMethod.fromId(methodId);
                if (method.isEmpty() || !methods.add(method.get())) {
                    return Optional.empty();
                }
            }
            return Optional.of(new StoredNavigationSession(
                    new WaypointCollectionKey(payload.scope(), payload.owner()),
                    payload.dimension(),
                    payload.list(),
                    payload.waypoint(),
                    methods,
                    payload.transformation().toTransformation(),
                    payload.worldMarkerSize() == null
                            ? NavigationSession.DEFAULT_WORLD_MARKER_SIZE
                            : payload.worldMarkerSize(),
                    payload.worldMarkerDistance() == null
                            ? NavigationSession.DEFAULT_WORLD_MARKER_DISTANCE
                            : payload.worldMarkerDistance()
            ));
        } catch (RuntimeException exception) {
            return Optional.empty();
        }
    }

    static boolean canPersist(NavigationTarget target) {
        return validIdentity(target.dimensionName(), target.listName(), target.waypointName());
    }

    private static boolean validIdentity(String dimension, String list, String waypoint) {
        if (dimension == null || dimension.isBlank() || dimension.length() > MAX_DIMENSION_LENGTH
                || list == null || waypoint == null) return false;
        long characters = (long) dimension.length() + list.length() + waypoint.length();
        if (characters > MAX_IDENTITY_BYTES) return false;
        // A JSON escape takes at most six bytes per UTF-16 code unit.
        if (characters * 6 <= MAX_IDENTITY_BYTES) return true;
        return modifiedUtfLength(GSON.toJson(dimension)) + modifiedUtfLength(GSON.toJson(list))
                + modifiedUtfLength(GSON.toJson(waypoint)) - 6 <= MAX_IDENTITY_BYTES;
    }

    private static int modifiedUtfLength(String value) {
        int bytes = 0;
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch >= 1 && ch <= 127) bytes++;
            else if (ch <= 2047) bytes += 2;
            else bytes += 3;
        }
        return bytes;
    }

    private record Payload(
            int version,
            WaypointScope scope,
            UUID owner,
            String dimension,
            String list,
            String waypoint,
            List<String> methods,
            TransformationPayload transformation,
            Float worldMarkerSize,
            Float worldMarkerDistance
    ) {
        private Payload {
            methods = methods == null ? null : new ArrayList<>(methods);
        }
    }

    private record TransformationPayload(
            VectorPayload translation,
            VectorPayload rotation,
            VectorPayload scale
    ) {
        private static TransformationPayload from(TextDisplayTransformation transformation) {
            return new TransformationPayload(
                    VectorPayload.from(transformation.translation()),
                    VectorPayload.from(transformation.rotation()),
                    VectorPayload.from(transformation.scale())
            );
        }

        private TextDisplayTransformation toTransformation() {
            if (this.translation == null || this.rotation == null || this.scale == null) {
                throw new IllegalArgumentException("Incomplete text display transformation");
            }
            return new TextDisplayTransformation(
                    this.translation.toVector(),
                    this.rotation.toVector(),
                    this.scale.toVector()
            );
        }
    }

    private record VectorPayload(float x, float y, float z) {
        private static VectorPayload from(Vector3f vector) {
            return new VectorPayload(vector.x(), vector.y(), vector.z());
        }

        private Vector3f toVector() {
            return new Vector3f(this.x, this.y, this.z);
        }
    }
}
