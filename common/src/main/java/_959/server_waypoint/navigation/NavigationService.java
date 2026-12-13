package _959.server_waypoint.navigation;

import _959.server_waypoint.core.WaypointFilesManagerCore;
import _959.server_waypoint.core.collection.WaypointCollectionKey;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * Owns concurrent, per-player navigation sessions and delegates all platform
 * effects to method handlers. Callers must invoke player operations from the
 * platform thread which owns that player. Different players may be processed
 * concurrently.
 */
public final class NavigationService<P> {
    public static final int DEFAULT_UPDATE_INTERVAL_TICKS = 5;

    private final NavigationPlatform<P> platform;
    private final Map<NavigationMethod, NavigationMethodHandler<P>> handlers;
    private final Set<NavigationMethod> supportedNavigationMethods;
    private final Map<UUID, NavigationSession> sessions = new ConcurrentHashMap<>();
    private final Map<TargetIdentity, Set<UUID>> sessionPlayerUuidsByTarget =
            new ConcurrentHashMap<>();
    private final Map<UUID, Integer> tickCounters = new ConcurrentHashMap<>();
    private final Set<NavigationMethod> defaultNavigationMethods;
    private final int updateIntervalTicks;

    public NavigationService(
            NavigationPlatform<P> platform,
            Collection<? extends NavigationMethodHandler<P>> handlers
    ) {
        this(
                platform,
                handlers,
                NavigationMethod.builtInDefaultMethods(),
                DEFAULT_UPDATE_INTERVAL_TICKS
        );
    }

    public NavigationService(
            NavigationPlatform<P> platform,
            Collection<? extends NavigationMethodHandler<P>> handlers,
            Set<NavigationMethod> defaultNavigationMethods
    ) {
        this(platform, handlers, defaultNavigationMethods, DEFAULT_UPDATE_INTERVAL_TICKS);
    }

    public NavigationService(
            NavigationPlatform<P> platform,
            Collection<? extends NavigationMethodHandler<P>> handlers,
            Set<NavigationMethod> defaultNavigationMethods,
            int updateIntervalTicks
    ) {
        this.platform = Objects.requireNonNull(platform, "platform");
        Objects.requireNonNull(handlers, "handlers");
        Objects.requireNonNull(defaultNavigationMethods, "defaultNavigationMethods");
        if (defaultNavigationMethods.isEmpty()) {
            throw new IllegalArgumentException("At least one default navigation method is required");
        }
        if (updateIntervalTicks < 1) {
            throw new IllegalArgumentException("Update interval must be at least one tick");
        }

        this.handlers = new EnumMap<>(NavigationMethod.class);
        for (NavigationMethodHandler<P> handler : handlers) {
            Objects.requireNonNull(handler, "handler");
            NavigationMethod method = Objects.requireNonNull(handler.method(), "handler.method()");
            if (this.handlers.putIfAbsent(method, handler) != null) {
                throw new IllegalArgumentException("Duplicate handler for navigation method " + method.id());
            }
        }
        this.supportedNavigationMethods = NavigationMethod.immutableSet(this.handlers.keySet());
        this.defaultNavigationMethods = NavigationMethod.immutableSet(defaultNavigationMethods);
        this.updateIntervalTicks = updateIntervalTicks;
    }

    public Set<NavigationMethod> supportedNavigationMethods() {
        return this.supportedNavigationMethods;
    }

    /**
     * Starts navigation with the configured default methods, or retargets an
     * existing session without changing its enabled methods.
     */
    public NavigationResult navigate(P player, NavigationTarget target) {
        Objects.requireNonNull(player, "player");
        this.platform.assertPlayerThread(player);
        Objects.requireNonNull(target, "target");
        UUID playerUuid = this.platform.playerUuid(player);
        if (this.sessions.containsKey(playerUuid)) {
            return this.retargetInternal(player, playerUuid, target);
        }
        return this.replaceSelection(player, playerUuid, target, this.defaultNavigationMethods);
    }

    public NavigationResult navigate(P player, NavigationTarget target, NavigationMethod method) {
        Objects.requireNonNull(player, "player");
        this.platform.assertPlayerThread(player);
        return this.replaceSelection(player, this.platform.playerUuid(player), target, Set.of(method));
    }

    /**
     * Starts or retargets navigation while replacing the complete method
     * selection atomically.
     */
    public NavigationResult navigate(
            P player,
            NavigationTarget target,
            Set<NavigationMethod> selection
    ) {
        Objects.requireNonNull(player, "player");
        this.platform.assertPlayerThread(player);
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(selection, "selection");
        return this.replaceSelection(
                player,
                this.platform.playerUuid(player),
                target,
                NavigationMethod.immutableSet(selection)
        );
    }

    public NavigationResult retarget(P player, NavigationTarget target) {
        Objects.requireNonNull(player, "player");
        this.platform.assertPlayerThread(player);
        Objects.requireNonNull(target, "target");
        return this.retargetInternal(player, this.platform.playerUuid(player), target);
    }

    /**
     * Refreshes every active session targeting the previous waypoint identity.
     * This is used after a waypoint edit so renamed targets, navigation items,
     * and live displays all receive the current waypoint properties.
     */
    public void refreshTarget(
            NavigationTarget previousTarget,
            NavigationTarget updatedTarget
    ) {
        Objects.requireNonNull(previousTarget, "previousTarget");
        Objects.requireNonNull(updatedTarget, "updatedTarget");

        if (!previousTarget.collectionKey().equals(updatedTarget.collectionKey())) {
            throw new IllegalArgumentException("A refresh cannot move a target between collections");
        }
        Set<UUID> playerUuids = this.sessionPlayerUuidsByTarget.get(
                TargetIdentity.from(previousTarget)
        );
        if (playerUuids == null) {
            return;
        }
        TargetIdentity previousIdentity = TargetIdentity.from(previousTarget);
        for (UUID playerUuid : List.copyOf(playerUuids)) {
            this.platform.executePlayer(
                    playerUuid,
                    player -> this.refreshPlayerTarget(
                            player,
                            playerUuid,
                            previousIdentity,
                            updatedTarget
                    )
            );
        }
    }

    /** Stops exactly the sessions targeting a removed waypoint, including their saved resume state. */
    public void removeTarget(NavigationTarget removedTarget) {
        TargetIdentity identity = TargetIdentity.from(Objects.requireNonNull(removedTarget, "removedTarget"));
        Set<UUID> players = this.sessionPlayerUuidsByTarget.get(identity);
        if (players == null) {
            return;
        }
        for (UUID playerUuid : List.copyOf(players)) {
            this.platform.executePlayer(playerUuid, player -> {
                this.platform.assertPlayerThread(player);
                NavigationSession current = this.sessions.get(playerUuid);
                if (current != null && identity.equals(TargetIdentity.from(current.target()))) {
                    this.cleanupSession(player, current);
                    this.clearPersistedSession(player);
                }
            });
        }
    }

    /**
     * Refreshes all active targets owned by a renamed or redisplayed waypoint list.
     * Persisted sessions are rewritten by the normal per-player refresh path.
     */
    public void refreshListIdentity(
            WaypointCollectionKey collectionKey,
            String dimensionName,
            String previousListName,
            String updatedListName,
            String updatedListDisplayName
    ) {
        Objects.requireNonNull(collectionKey, "collectionKey");
        Objects.requireNonNull(dimensionName, "dimensionName");
        Objects.requireNonNull(previousListName, "previousListName");
        Objects.requireNonNull(updatedListName, "updatedListName");
        Objects.requireNonNull(updatedListDisplayName, "updatedListDisplayName");
        for (Map.Entry<UUID, NavigationSession> entry : List.copyOf(this.sessions.entrySet())) {
            NavigationTarget currentTarget = entry.getValue().target();
            if (!collectionKey.equals(currentTarget.collectionKey())
                    || !dimensionName.equals(currentTarget.dimensionName())
                    || !previousListName.equals(currentTarget.listName())) {
                continue;
            }
            UUID playerUuid = entry.getKey();
            TargetIdentity previousIdentity = TargetIdentity.from(currentTarget);
            NavigationTarget updatedTarget = currentTarget.withListIdentity(
                    updatedListName,
                    updatedListDisplayName
            );
            this.platform.executePlayer(
                    playerUuid,
                    player -> this.refreshPlayerTarget(
                            player,
                            playerUuid,
                            previousIdentity,
                            updatedTarget
                    )
            );
        }
    }

    public NavigationResult enableMethod(P player, NavigationMethod method) {
        Objects.requireNonNull(player, "player");
        this.platform.assertPlayerThread(player);
        Objects.requireNonNull(method, "method");
        UUID playerUuid = this.platform.playerUuid(player);
        NavigationSession currentSession = this.sessions.get(playerUuid);
        if (currentSession == null) {
            return NavigationResult.result(NavigationResult.Code.NO_ACTIVE_SESSION, null, method);
        }
        if (currentSession.isEnabled(method)) {
            return NavigationResult.result(
                    NavigationResult.Code.METHOD_ALREADY_ENABLED,
                    currentSession,
                    method
            );
        }

        NavigationMethodHandler<P> handler = this.handlers.get(method);
        if (handler == null) {
            return NavigationResult.result(
                    NavigationResult.Code.METHOD_UNAVAILABLE,
                    currentSession,
                    method
            );
        }

        EnumSet<NavigationMethod> proposedMethods = copyMethods(currentSession.enabledMethods());
        proposedMethods.add(method);
        NavigationSession proposedSession = currentSession.withEnabledMethods(proposedMethods);
        NavigationResult preflight = this.preflight(player, currentSession, proposedSession);
        if (!preflight.successful()) {
            return preflight.withSession(currentSession).withMethod(method);
        }

        NavigationSnapshot snapshot = this.platform.snapshot(player, currentSession.target());
        NavigationResult enableResult = this.enableHandler(player, proposedSession, snapshot, handler);
        if (!enableResult.successful()) {
            this.tryDisable(player, proposedSession, handler);
            return enableResult.withSession(currentSession).withMethod(method);
        }

        this.putSession(proposedSession);
        this.persistSession(player, proposedSession);
        return NavigationResult.result(
                NavigationResult.Code.METHOD_ENABLED,
                proposedSession,
                method
        );
    }

    public NavigationResult disableMethod(P player, NavigationMethod method) {
        Objects.requireNonNull(player, "player");
        this.platform.assertPlayerThread(player);
        Objects.requireNonNull(method, "method");
        UUID playerUuid = this.platform.playerUuid(player);
        NavigationSession currentSession = this.sessions.get(playerUuid);
        if (currentSession == null) {
            return NavigationResult.result(NavigationResult.Code.NO_ACTIVE_SESSION, null, method);
        }
        if (!currentSession.isEnabled(method)) {
            return NavigationResult.result(
                    NavigationResult.Code.METHOD_ALREADY_DISABLED,
                    currentSession,
                    method
            );
        }

        NavigationMethodHandler<P> handler = this.handlers.get(method);
        if (handler == null) {
            return NavigationResult.result(
                    NavigationResult.Code.METHOD_UNAVAILABLE,
                    currentSession,
                    method
            );
        }
        NavigationSnapshot currentSnapshot = this.platform.snapshot(player, currentSession.target());
        if (!this.tryDisable(player, currentSession, handler)) {
            this.restoreHandler(player, currentSession, currentSnapshot, handler);
            return handlerFailure(currentSession, method);
        }
        EnumSet<NavigationMethod> enabledMethods = copyMethods(currentSession.enabledMethods());
        enabledMethods.remove(method);
        NavigationSession updatedSession = currentSession.withEnabledMethods(enabledMethods);
        this.putSession(updatedSession);
        this.persistSession(player, updatedSession);
        return NavigationResult.result(
                NavigationResult.Code.METHOD_DISABLED,
                updatedSession,
                method
        );
    }

    public NavigationResult disableAll(P player) {
        Objects.requireNonNull(player, "player");
        this.platform.assertPlayerThread(player);
        UUID playerUuid = this.platform.playerUuid(player);
        NavigationSession session = this.sessions.get(playerUuid);
        if (session == null) {
            return NavigationResult.result(NavigationResult.Code.NO_ACTIVE_SESSION, null, null);
        }
        NavigationSnapshot snapshot = session.enabledMethods().isEmpty()
                ? null
                : this.platform.snapshot(player, session.target());
        List<NavigationMethodHandler<P>> disabledHandlers = new ArrayList<>();
        for (NavigationMethod method : session.enabledMethods()) {
            NavigationMethodHandler<P> handler = this.handlers.get(method);
            if (handler == null) {
                this.restoreDisabledHandlers(player, session, snapshot, disabledHandlers);
                return NavigationResult.result(
                        NavigationResult.Code.METHOD_UNAVAILABLE,
                        session,
                        method
                );
            }
            if (!this.tryDisable(player, session, handler)) {
                this.restoreHandler(player, session, snapshot, handler);
                this.restoreDisabledHandlers(player, session, snapshot, disabledHandlers);
                return handlerFailure(session, method);
            }
            disabledHandlers.add(handler);
        }
        this.removeSession(playerUuid);
        this.clearPersistedSession(player);
        return NavigationResult.result(NavigationResult.Code.NAVIGATION_DISABLED, null, null);
    }

    /**
     * Restores a saved session after resolving its waypoint identity against
     * the currently loaded waypoint files. Invalid or stale identities are
     * removed so they cannot fail on every future login.
     */
    @FunctionalInterface
    public interface SessionResolver {
        Optional<NavigationTarget> resolve(UUID playerUuid, StoredNavigationSession session) throws IOException;
    }

    public NavigationResult restorePersistedSession(
            P player,
            Function<WaypointCollectionKey, WaypointFilesManagerCore> collectionResolver
    ) {
        Objects.requireNonNull(collectionResolver, "collectionResolver");
        return this.restorePersistedSession(player, (playerUuid, stored) -> stored.resolve(playerUuid, collectionResolver));
    }

    /** Resolves under the collection owner's lifecycle gate when backed by persistent owner stores. */
    public NavigationResult restorePersistedSession(P player, SessionResolver resolver) {
        Objects.requireNonNull(player, "player");
        this.platform.assertPlayerThread(player);
        Objects.requireNonNull(resolver, "resolver");

        Optional<String> encodedSession;
        try {
            encodedSession = Objects.requireNonNull(
                    this.platform.loadPersistedSession(player),
                    "NavigationPlatform.loadPersistedSession returned null"
            );
        } catch (RuntimeException exception) {
            this.reportPersistenceException(player, "load", exception);
            return NavigationResult.result(NavigationResult.Code.NO_ACTIVE_SESSION, null, null);
        }
        if (encodedSession.isEmpty()) {
            return NavigationResult.result(NavigationResult.Code.NO_ACTIVE_SESSION, null, null);
        }

        Optional<StoredNavigationSession> storedSession = NavigationSessionCodec.decode(
                encodedSession.get()
        );
        if (storedSession.isEmpty()) {
            this.clearPersistedSession(player);
            return NavigationResult.failure(NavigationResult.Code.TARGET_UNAVAILABLE);
        }
        Optional<NavigationTarget> target;
        try {
            UUID playerUuid = this.platform.playerUuid(player);
            target = storedSession.get().collectionKey().accessibleBy(playerUuid)
                    ? resolver.resolve(playerUuid, storedSession.get()) : Optional.empty();
        } catch (IOException | RuntimeException exception) {
            this.reportPersistenceException(player, "resolve", exception instanceof RuntimeException runtime
                    ? runtime : new java.io.UncheckedIOException((IOException) exception));
            return NavigationResult.failure(NavigationResult.Code.TARGET_UNAVAILABLE);
        }
        if (target.isEmpty()) {
            this.clearPersistedSession(player);
            return NavigationResult.failure(NavigationResult.Code.TARGET_UNAVAILABLE);
        }
        return this.replaceSelection(
                player,
                this.platform.playerUuid(player),
                target.get(),
                storedSession.get().enabledMethods(),
                storedSession.get()
        );
    }

    public NavigationResult updateWorldMarkerSize(P player, float size) {
        return this.updateWorldMarker(player, session -> session.withWorldMarkerSize(size));
    }

    public NavigationResult updateWorldMarkerDistance(P player, float distance) {
        return this.updateWorldMarker(player, session -> session.withWorldMarkerDistance(distance));
    }

    private NavigationResult updateWorldMarker(P player, UnaryOperator<NavigationSession> update) {
        Objects.requireNonNull(player, "player");
        this.platform.assertPlayerThread(player);
        NavigationMethod method = NavigationMethod.WORLD_MARKER;
        NavigationSession session = this.sessions.get(this.platform.playerUuid(player));
        if (session == null) {
            return NavigationResult.result(NavigationResult.Code.NO_ACTIVE_SESSION, null, method);
        }
        if (!this.handlers.containsKey(method)) {
            return NavigationResult.result(NavigationResult.Code.METHOD_UNAVAILABLE, session, method);
        }

        NavigationSession updatedSession = update.apply(session);
        this.putSession(updatedSession);
        this.persistSession(player, updatedSession);
        return NavigationResult.result(NavigationResult.Code.SUCCESS, updatedSession, method);
    }

    public NavigationResult updateTextDisplayTranslation(P player, Vector3f translation) {
        Objects.requireNonNull(translation, "translation");
        Vector3f value = new Vector3f(translation);
        return this.updateTextDisplayTransformation(
                player,
                transformation -> transformation.withTranslation(value)
        );
    }

    public NavigationResult updateTextDisplayRotation(P player, Vector3f rotation) {
        Objects.requireNonNull(rotation, "rotation");
        Vector3f value = new Vector3f(rotation);
        return this.updateTextDisplayTransformation(
                player,
                transformation -> transformation.withRotation(value)
        );
    }

    public NavigationResult updateTextDisplayScale(P player, Vector3f scale) {
        Objects.requireNonNull(scale, "scale");
        Vector3f value = new Vector3f(scale);
        return this.updateTextDisplayTransformation(
                player,
                transformation -> transformation.withScale(value)
        );
    }

    public NavigationResult resetTextDisplayTransformation(P player) {
        return this.updateTextDisplayTransformation(
                player,
                transformation -> TextDisplayTransformation.defaultValue()
        );
    }

    private NavigationResult updateTextDisplayTransformation(
            P player,
            UnaryOperator<TextDisplayTransformation> update
    ) {
        Objects.requireNonNull(player, "player");
        this.platform.assertPlayerThread(player);
        Objects.requireNonNull(update, "update");
        UUID playerUuid = this.platform.playerUuid(player);
        NavigationSession currentSession = this.sessions.get(playerUuid);
        if (currentSession == null) {
            return NavigationResult.result(
                    NavigationResult.Code.NO_ACTIVE_SESSION,
                    null,
                    NavigationMethod.TEXT_DISPLAY
            );
        }
        NavigationMethodHandler<P> handler = this.handlers.get(NavigationMethod.TEXT_DISPLAY);
        if (handler == null) {
            return NavigationResult.result(
                    NavigationResult.Code.METHOD_UNAVAILABLE,
                    currentSession,
                    NavigationMethod.TEXT_DISPLAY
            );
        }
        if (!(handler instanceof TextDisplayTransformationHandler<?>)) {
            return NavigationResult.result(
                    NavigationResult.Code.METHOD_UNAVAILABLE,
                    currentSession,
                    NavigationMethod.TEXT_DISPLAY
            );
        }

        TextDisplayTransformation updatedTransformation = Objects.requireNonNull(
                update.apply(currentSession.textDisplayTransformation()),
                "Text display transformation update returned null"
        );
        NavigationSession updatedSession = currentSession.withTextDisplayTransformation(
                updatedTransformation
        );
        if (currentSession.isEnabled(NavigationMethod.TEXT_DISPLAY)) {
            try {
                this.applyTextDisplayTransformation(
                        handler,
                        player,
                        updatedTransformation
                );
            } catch (RuntimeException exception) {
                this.platform.onHandlerException(
                        currentSession.playerUuid(),
                        NavigationMethod.TEXT_DISPLAY,
                        exception
                );
                return handlerFailure(currentSession, NavigationMethod.TEXT_DISPLAY);
            }
        }
        this.putSession(updatedSession);
        this.persistSession(player, updatedSession);
        return NavigationResult.result(
                NavigationResult.Code.TEXT_DISPLAY_TRANSFORMATION_UPDATED,
                updatedSession,
                NavigationMethod.TEXT_DISPLAY
        );
    }

    @SuppressWarnings("unchecked")
    private void applyTextDisplayTransformation(
            NavigationMethodHandler<P> handler,
            P player,
            TextDisplayTransformation transformation
    ) {
        ((TextDisplayTransformationHandler<P>) handler).applyTransformation(
                player,
                transformation.resolvedTranslation(),
                transformation.rotationQuaternion(),
                transformation.resolvedScale()
        );
    }

    public NavigationResult status(@NotNull P player) {
        Objects.requireNonNull(player, "player");
        this.platform.assertPlayerThread(player);
        NavigationSession session = this.sessions.get(this.platform.playerUuid(player));
        if (session == null) {
            return NavigationResult.result(NavigationResult.Code.NO_ACTIVE_SESSION, null, null);
        }
        return NavigationResult.result(NavigationResult.Code.STATUS, session, null);
    }

    public Optional<NavigationSession> findSession(UUID playerUuid) {
        return Optional.ofNullable(this.sessions.get(Objects.requireNonNull(playerUuid, "playerUuid")));
    }

    /** Returns diagnostics for the independent world marker handler. */
    public Optional<WorldMarkerStatistics> worldMarkerStatistics(P player) {
        this.platform.assertPlayerThread(player);
        NavigationMethodHandler<P> handler = this.handlers.get(NavigationMethod.WORLD_MARKER);
        if (handler instanceof AbstractWorldMarkerNavigationHandler<?, ?> displayHandler) {
            return displayHandler.markerStatistics(this.platform.playerUuid(player));
        }
        return Optional.empty();
    }

    /** Ticks the live displays owned by one player. */
    public void tickPlayer(P player) {
        Objects.requireNonNull(player, "player");
        this.platform.assertPlayerThread(player);
        UUID playerUuid = this.platform.playerUuid(player);
        NavigationSession session = this.sessions.get(playerUuid);
        if (session == null) {
            return;
        }
        boolean hasLiveDisplay = false;
        for (NavigationMethod method : session.enabledMethods()) {
            if (method.isLiveDisplay()) {
                hasLiveDisplay = true;
                break;
            }
        }
        if (!hasLiveDisplay) {
            return;
        }

        int tickCounter = this.tickCounters.merge(playerUuid, 1, Integer::sum);
        boolean updateOtherDisplays = tickCounter >= this.updateIntervalTicks;
        if (updateOtherDisplays) {
            this.tickCounters.remove(playerUuid);
        } else if (!session.isEnabled(NavigationMethod.WORLD_MARKER)) {
            return;
        }

        NavigationSnapshot snapshot = this.platform.snapshot(player, session.target());
        for (NavigationMethod method : session.enabledMethods()) {
            if (!method.isLiveDisplay()
                    || (!updateOtherDisplays && method != NavigationMethod.WORLD_MARKER)) {
                continue;
            }
            NavigationMethodHandler<P> handler = this.handlers.get(method);
            if (handler == null) {
                continue;
            }
            try {
                handler.update(player, session, snapshot);
            } catch (RuntimeException exception) {
                this.platform.onHandlerException(session.playerUuid(), method, exception);
            }
        }
    }

    public void removePlayer(UUID playerUuid) {
        Objects.requireNonNull(playerUuid, "playerUuid");
        NavigationSession session = this.sessions.get(playerUuid);
        if (session == null) {
            return;
        }
        this.cleanupSession(null, session);
    }

    /**
     * Removes a session while the platform still has the disconnecting player
     * object, ensuring every handler can clean up immediately.
     */
    public void removePlayer(P player) {
        Objects.requireNonNull(player, "player");
        this.platform.assertPlayerThread(player);
        UUID playerUuid = this.platform.playerUuid(player);
        NavigationSession session = this.sessions.get(playerUuid);
        if (session == null) {
            return;
        }
        this.cleanupSession(player, session);
    }

    public void shutdown() {
        for (NavigationSession session : List.copyOf(this.sessions.values())) {
            this.cleanupSession(null, session);
        }
        this.sessions.clear();
        this.sessionPlayerUuidsByTarget.clear();
        this.tickCounters.clear();
    }

    public int sessionCount() {
        return this.sessions.size();
    }

    public Set<NavigationMethod> defaultNavigationMethods() {
        return this.defaultNavigationMethods;
    }

    private NavigationResult retargetInternal(P player, UUID playerUuid, NavigationTarget target) {
        NavigationSession currentSession = this.sessions.get(playerUuid);
        if (!target.collectionKey().accessibleBy(playerUuid)) {
            return NavigationResult.failure(NavigationResult.Code.TARGET_UNAVAILABLE).withSession(currentSession);
        }
        if (currentSession == null) {
            return NavigationResult.result(NavigationResult.Code.NO_ACTIVE_SESSION, null, null);
        }
        NavigationSession retargetedSession = currentSession.withTarget(target);
        NavigationResult preflight = this.preflight(player, currentSession, retargetedSession);
        if (!preflight.successful()) {
            return preflight.withSession(currentSession);
        }
        if (!retargetedSession.enabledMethods().isEmpty()) {
            NavigationSnapshot currentSnapshot = this.platform.snapshot(player, currentSession.target());
            NavigationSnapshot retargetedSnapshot = this.platform.snapshot(player, target);
            List<NavigationMethodHandler<P>> updatedHandlers = new ArrayList<>();
            for (NavigationMethod method : retargetedSession.enabledMethods()) {
                NavigationMethodHandler<P> handler = this.handlers.get(method);
                if (handler == null) {
                    this.restoreUpdatedHandlers(
                            player,
                            currentSession,
                            currentSnapshot,
                            updatedHandlers,
                            null
                    );
                    return NavigationResult.result(
                            NavigationResult.Code.METHOD_UNAVAILABLE,
                            currentSession,
                            method
                    );
                }
                if (!this.tryUpdate(player, retargetedSession, retargetedSnapshot, handler)) {
                    this.restoreUpdatedHandlers(
                            player,
                            currentSession,
                            currentSnapshot,
                            updatedHandlers,
                            handler
                    );
                    return handlerFailure(currentSession, method);
                }
                updatedHandlers.add(handler);
            }
        }
        this.putSession(retargetedSession);
        this.persistSession(player, retargetedSession);
        return NavigationResult.result(
                NavigationResult.Code.TARGET_CHANGED,
                retargetedSession,
                null
        );
    }

    private void refreshPlayerTarget(
            P player,
            UUID playerUuid,
            TargetIdentity previousIdentity,
            NavigationTarget updatedTarget
    ) {
        this.platform.assertPlayerThread(player);
        NavigationSession currentSession = this.sessions.get(playerUuid);
        if (currentSession == null
                || !TargetIdentity.from(currentSession.target()).equals(previousIdentity)) {
            return;
        }
        this.retargetInternal(player, playerUuid, updatedTarget);
    }

    private NavigationResult replaceSelection(
            P player,
            UUID playerUuid,
            NavigationTarget target,
            Set<NavigationMethod> selection
    ) {
        return this.replaceSelection(player, playerUuid, target, selection, null);
    }

    private NavigationResult replaceSelection(
            P player,
            UUID playerUuid,
            NavigationTarget target,
            Set<NavigationMethod> selection,
            @Nullable StoredNavigationSession storedSession
    ) {
        NavigationSession currentSession = this.sessions.get(playerUuid);
        if (!target.collectionKey().accessibleBy(playerUuid)) {
            return NavigationResult.failure(NavigationResult.Code.TARGET_UNAVAILABLE).withSession(currentSession);
        }
        if (selection.isEmpty() && storedSession == null) {
            return NavigationResult.result(
                    NavigationResult.Code.INVALID_SELECTION,
                    currentSession,
                    null
            );
        }

        for (NavigationMethod method : selection) {
            if (!this.handlers.containsKey(method)) {
                return NavigationResult.result(
                        NavigationResult.Code.METHOD_UNAVAILABLE,
                        currentSession,
                        method
                );
            }
        }

        TextDisplayTransformation transformation = storedSession != null
                ? storedSession.textDisplayTransformation()
                : currentSession == null
                        ? TextDisplayTransformation.defaultValue()
                        : currentSession.textDisplayTransformation();
        float worldMarkerSize = storedSession != null
                ? storedSession.worldMarkerSize()
                : currentSession == null
                        ? NavigationSession.DEFAULT_WORLD_MARKER_SIZE
                        : currentSession.worldMarkerSize();
        float worldMarkerDistance = storedSession != null
                ? storedSession.worldMarkerDistance()
                : currentSession == null
                        ? NavigationSession.DEFAULT_WORLD_MARKER_DISTANCE
                        : currentSession.worldMarkerDistance();
        NavigationSession proposedSession = new NavigationSession(
                playerUuid,
                target,
                selection,
                transformation,
                worldMarkerSize,
                worldMarkerDistance
        );
        NavigationResult preflight = this.preflight(player, currentSession, proposedSession);
        if (!preflight.successful()) {
            return preflight.withSession(currentSession);
        }

        EnumSet<NavigationMethod> currentMethods = currentSession == null
                ? EnumSet.noneOf(NavigationMethod.class)
                : copyMethods(currentSession.enabledMethods());
        EnumSet<NavigationMethod> addedMethods = copyMethods(selection);
        addedMethods.removeAll(currentMethods);
        EnumSet<NavigationMethod> removedMethods = copyMethods(currentMethods);
        removedMethods.removeAll(selection);
        EnumSet<NavigationMethod> retainedMethods = copyMethods(selection);
        retainedMethods.retainAll(currentMethods);

        NavigationSnapshot snapshot = this.platform.snapshot(player, target);
        NavigationSnapshot currentSnapshot = currentSession == null
                ? null
                : this.platform.snapshot(player, currentSession.target());
        List<NavigationMethodHandler<P>> enabledHandlers = new ArrayList<>();
        for (NavigationMethod method : addedMethods) {
            NavigationMethodHandler<P> handler = this.handlers.get(method);
            NavigationResult enableResult = this.enableHandler(player, proposedSession, snapshot, handler);
            if (!enableResult.successful()) {
                this.tryDisable(player, proposedSession, handler);
                this.rollbackEnabledHandlers(player, proposedSession, enabledHandlers);
                return enableResult.withSession(currentSession).withMethod(method);
            }
            enabledHandlers.add(handler);
        }

        List<NavigationMethodHandler<P>> updatedHandlers = new ArrayList<>();
        if (currentSession != null) {
            for (NavigationMethod method : retainedMethods) {
                NavigationMethodHandler<P> handler = this.handlers.get(method);
                if (!this.tryUpdate(player, proposedSession, snapshot, handler)) {
                    this.restoreUpdatedHandlers(
                            player,
                            currentSession,
                            currentSnapshot,
                            updatedHandlers,
                            handler
                    );
                    this.rollbackEnabledHandlers(player, proposedSession, enabledHandlers);
                    return handlerFailure(currentSession, method);
                }
                updatedHandlers.add(handler);
            }
        }

        List<NavigationMethodHandler<P>> disabledHandlers = new ArrayList<>();
        if (currentSession != null) {
            for (NavigationMethod method : removedMethods) {
                NavigationMethodHandler<P> handler = this.handlers.get(method);
                if (!this.tryDisable(player, currentSession, handler)) {
                    this.restoreHandler(player, currentSession, currentSnapshot, handler);
                    this.restoreDisabledHandlers(
                            player,
                            currentSession,
                            currentSnapshot,
                            disabledHandlers
                    );
                    this.restoreUpdatedHandlers(
                            player,
                            currentSession,
                            currentSnapshot,
                            updatedHandlers,
                            null
                    );
                    this.rollbackEnabledHandlers(player, proposedSession, enabledHandlers);
                    return handlerFailure(currentSession, method);
                }
                disabledHandlers.add(handler);
            }
        }

        this.putSession(proposedSession);
        this.persistSession(player, proposedSession);
        NavigationResult.Code resultCode = currentSession == null
                ? NavigationResult.Code.NAVIGATION_STARTED
                : NavigationResult.Code.SELECTION_REPLACED;
        return NavigationResult.result(resultCode, proposedSession, null);
    }

    private NavigationResult preflight(
            P player,
            @Nullable NavigationSession currentSession,
            NavigationSession proposedSession
    ) {
        if (!NavigationSessionCodec.canPersist(proposedSession.target())) {
            return NavigationResult.failure(NavigationResult.Code.TARGET_UNAVAILABLE).withSession(currentSession);
        }
        NavigationResult result = Objects.requireNonNull(
                this.platform.preflight(player, currentSession, proposedSession),
                "NavigationPlatform.preflight returned null"
        );
        return result.withSession(result.successful() ? proposedSession : currentSession);
    }

    private NavigationResult enableHandler(
            P player,
            NavigationSession session,
            NavigationSnapshot snapshot,
            NavigationMethodHandler<P> handler
    ) {
        try {
            return Objects.requireNonNull(
                    handler.enable(player, session, snapshot),
                    "NavigationMethodHandler.enable returned null"
            );
        } catch (RuntimeException exception) {
            this.platform.onHandlerException(session.playerUuid(), handler.method(), exception);
            return NavigationResult.failure(NavigationResult.Code.HANDLER_FAILED)
                    .withSession(session)
                    .withMethod(handler.method());
        }
    }

    private void rollbackEnabledHandlers(
            P player,
            NavigationSession proposedSession,
            List<NavigationMethodHandler<P>> enabledHandlers
    ) {
        for (int index = enabledHandlers.size() - 1; index >= 0; index--) {
            this.tryDisable(player, proposedSession, enabledHandlers.get(index));
        }
    }

    private void restoreUpdatedHandlers(
            P player,
            NavigationSession currentSession,
            NavigationSnapshot currentSnapshot,
            List<NavigationMethodHandler<P>> updatedHandlers,
            @Nullable NavigationMethodHandler<P> failedHandler
    ) {
        if (failedHandler != null) {
            this.tryUpdate(player, currentSession, currentSnapshot, failedHandler);
        }
        for (int index = updatedHandlers.size() - 1; index >= 0; index--) {
            this.tryUpdate(player, currentSession, currentSnapshot, updatedHandlers.get(index));
        }
    }

    private void restoreDisabledHandlers(
            P player,
            NavigationSession currentSession,
            @Nullable NavigationSnapshot currentSnapshot,
            List<NavigationMethodHandler<P>> disabledHandlers
    ) {
        for (int index = disabledHandlers.size() - 1; index >= 0; index--) {
            this.restoreHandler(player, currentSession, currentSnapshot, disabledHandlers.get(index));
        }
    }

    private void restoreHandler(
            P player,
            NavigationSession currentSession,
            @Nullable NavigationSnapshot currentSnapshot,
            NavigationMethodHandler<P> handler
    ) {
        if (currentSnapshot == null) {
            return;
        }
        NavigationResult result = this.enableHandler(player, currentSession, currentSnapshot, handler);
        if (!result.successful()) {
            this.platform.onHandlerException(
                    currentSession.playerUuid(),
                    handler.method(),
                    new IllegalStateException(
                            "Could not restore navigation handler after rollback: " + result.code()
                    )
            );
        }
    }

    private boolean tryUpdate(
            P player,
            NavigationSession session,
            NavigationSnapshot snapshot,
            NavigationMethodHandler<P> handler
    ) {
        try {
            handler.update(player, session, snapshot);
            return true;
        } catch (RuntimeException exception) {
            this.platform.onHandlerException(session.playerUuid(), handler.method(), exception);
            return false;
        }
    }

    private boolean tryDisable(
            P player,
            NavigationSession session,
            NavigationMethodHandler<P> handler
    ) {
        try {
            handler.disable(player, session);
            return true;
        } catch (RuntimeException exception) {
            this.platform.onHandlerException(session.playerUuid(), handler.method(), exception);
            return false;
        }
    }

    private void cleanupSession(@Nullable P player, NavigationSession session) {
        try {
            for (NavigationMethod method : session.enabledMethods()) {
                NavigationMethodHandler<P> handler = this.handlers.get(method);
                if (handler == null) {
                    continue;
                }
                if (player != null) {
                    this.tryDisable(player, session, handler);
                }
                this.tryCleanupPlayer(session, handler);
            }
        } finally {
            this.removeSession(session.playerUuid());
        }
    }

    private void tryCleanupPlayer(
            NavigationSession session,
            NavigationMethodHandler<P> handler
    ) {
        try {
            handler.cleanupPlayer(session.playerUuid(), session);
        } catch (RuntimeException exception) {
            this.platform.onHandlerException(session.playerUuid(), handler.method(), exception);
        }
    }

    private static NavigationResult handlerFailure(
            NavigationSession currentSession,
            NavigationMethod method
    ) {
        return NavigationResult.result(
                NavigationResult.Code.HANDLER_FAILED,
                currentSession,
                method
        );
    }

    private void persistSession(P player, NavigationSession session) {
        try {
            this.platform.savePersistedSession(player, NavigationSessionCodec.encode(session));
        } catch (RuntimeException exception) {
            this.reportPersistenceException(player, "save", exception);
        }
    }

    private void clearPersistedSession(P player) {
        try {
            this.platform.clearPersistedSession(player);
        } catch (RuntimeException exception) {
            this.reportPersistenceException(player, "clear", exception);
        }
    }

    private void reportPersistenceException(
            P player,
            String operation,
            RuntimeException exception
    ) {
        try {
            this.platform.onPersistenceException(
                    this.platform.playerUuid(player),
                    operation,
                    exception
            );
        } catch (RuntimeException ignored) {
        }
    }

    private static EnumSet<NavigationMethod> copyMethods(Set<NavigationMethod> methods) {
        return methods.isEmpty()
                ? EnumSet.noneOf(NavigationMethod.class)
                : EnumSet.copyOf(methods);
    }

    private void putSession(NavigationSession session) {
        UUID playerUuid = session.playerUuid();
        NavigationSession previousSession = this.sessions.put(playerUuid, session);
        TargetIdentity targetIdentity = TargetIdentity.from(session.target());
        if (previousSession != null) {
            TargetIdentity previousTargetIdentity = TargetIdentity.from(previousSession.target());
            if (previousTargetIdentity.equals(targetIdentity)) {
                return;
            }
            this.removeFromTargetIndex(previousTargetIdentity, playerUuid);
        }
        this.sessionPlayerUuidsByTarget
                .computeIfAbsent(targetIdentity, ignored -> ConcurrentHashMap.newKeySet())
                .add(playerUuid);
    }

    private void removeSession(UUID playerUuid) {
        NavigationSession removedSession = this.sessions.remove(playerUuid);
        this.tickCounters.remove(playerUuid);
        if (removedSession != null) {
            this.removeFromTargetIndex(
                    TargetIdentity.from(removedSession.target()),
                    playerUuid
            );
        }
    }

    private void removeFromTargetIndex(TargetIdentity targetIdentity, UUID playerUuid) {
        this.sessionPlayerUuidsByTarget.computeIfPresent(
                targetIdentity,
                (ignored, playerUuids) -> {
                    playerUuids.remove(playerUuid);
                    return playerUuids.isEmpty() ? null : playerUuids;
                }
        );
    }

    private record TargetIdentity(
            WaypointCollectionKey collectionKey,
            String dimensionName,
            String listName,
            String waypointName
    ) {
        private static TargetIdentity from(NavigationTarget target) {
            return new TargetIdentity(
                    target.collectionKey(),
                    target.dimensionName(),
                    target.listName(),
                    target.waypointName()
            );
        }
    }
}
