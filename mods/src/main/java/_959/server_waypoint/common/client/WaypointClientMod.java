package _959.server_waypoint.common.client;

import _959.server_waypoint.core.collection.WaypointScope;
import _959.server_waypoint.common.client.integrations.IntegratedServerUpload;
import _959.server_waypoint.common.client.local.LocalWaypointProfiles;
import _959.server_waypoint.common.client.local.LocalWaypointFingerprint;
import _959.server_waypoint.ProtocolVersion;
import _959.server_waypoint.common.client.gui.screens.WaypointManagerScreen;
import _959.server_waypoint.common.client.gui.render.WidgetThemeJson;
import _959.server_waypoint.common.client.gui.render.WidgetThemeManager;
import _959.server_waypoint.common.client.handlers.MessageHandler;
import _959.server_waypoint.common.client.integrations.ClientWaypointSyncEvent;
import _959.server_waypoint.common.client.integrations.MapModIntegrations;
import _959.server_waypoint.common.client.render.OptimizedWaypointRenderer;
import _959.server_waypoint.common.network.payload.c2s.ClientHandshakeC2SPayload;
import _959.server_waypoint.common.network.payload.c2s.MessageChunkC2SPayload;
import _959.server_waypoint.common.network.payload.c2s.UploadChunkC2SPayload;
import _959.server_waypoint.common.server.WaypointServerMod;
import _959.server_waypoint.core.WaypointFileManager;
import _959.server_waypoint.core.WaypointFilesManagerCore;
import _959.server_waypoint.core.network.ChunkedMessage;
import _959.server_waypoint.core.network.ChunkedMessageDelivery;
import _959.server_waypoint.core.network.ChunkedMessageRegistry;
import _959.server_waypoint.core.network.ChunkedMessageSendResult;
import _959.server_waypoint.core.network.DimensionSyncIdentifier;
import _959.server_waypoint.core.network.MessageEncodingException;
import _959.server_waypoint.core.network.WaypointListSyncIdentifier;
import _959.server_waypoint.core.network.buffer.*;
import _959.server_waypoint.core.network.codec.ChunkedMessageManager;
import _959.server_waypoint.core.network.codec.ChunkedMessageManager.ReceiveException;
import _959.server_waypoint.core.network.codec.ChunkedMessageManager.ReceiveFailure;
import _959.server_waypoint.core.network.data.DimensionWaypointData;
import _959.server_waypoint.core.network.data.WaypointData;
import _959.server_waypoint.core.network.message.*;
import _959.server_waypoint.core.waypoint.SimpleWaypoint;
import _959.server_waypoint.core.waypoint.WaypointList;
import _959.server_waypoint.core.waypoint.WaypointModificationType;
import _959.server_waypoint.util.VanillaDimensionNames;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.Connection;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import static _959.server_waypoint.ModInfo.MOD_ID;
import static _959.server_waypoint.common.client.util.NetworkHelper.sendPayloadToServer;
import static _959.server_waypoint.util.WaypointFilesDirectoryHelper.asClientFromRemoteServer;

public class WaypointClientMod extends WaypointFilesManagerCore implements MessageHandler {
    public static final Logger LOGGER = LoggerFactory.getLogger("server_waypoint_client");
    public static boolean isXaerosMinimapReady = false;
    private static WaypointClientMod INSTANCE;
    private static ClientNetworkState networkState = ClientNetworkState.NOT_READY;
    private static String currentDimensionName;
    private static ClientConfig clientConfig;
    private final RemoteClientCatalogs remoteCatalogs = new RemoteClientCatalogs();
    public RemoteClientCatalogs remoteCatalogs() { return this.remoteCatalogs; }

    private final ClientHandshakeC2SPayload clientHandshake = new ClientHandshakeC2SPayload(new ClientHandshakeBuffer());
    private final ChunkedMessageManager<String> chunkedMessages = new ChunkedMessageManager<>();
    private final ChunkedMessageManager<String> uploadChunkedMessages = new ChunkedMessageManager<>();
    private final ClientWaypointCollections collections = new ClientWaypointCollections(this);
    private final ClientSynchronizationTracker synchronizationTracker = collections.tracker(ClientWaypointSource.SHARED);

    public ClientWaypointCollections collections() { return this.collections; }
    private boolean compressChunkedMessages;
    private @Nullable Integer incompatibleServerProtocol;
    private final LocalWaypointProfiles localProfiles;
    private final ClientWaypointAccess access;
    private final ClientWaypointScene scene;
    private final Consumer<WaypointUpdateFeedback.Update> waypointUpdateNotification;

    public void refreshCollectionScene(ClientWaypointSource source) {
        if (scene != null) scene.refresh(source, currentDimensionName);
    }

    public void setMarkerVisible(ClientWaypointSelection selection, boolean visible) {
        scene.setVisible(selection, visible);
    }

    public void refreshCurrentCollections() {
        for (var source : ClientWaypointSource.values()) refreshCollectionScene(source);
        WaypointManagerScreen.updateAllWidgets();
    }

    private void clearMarkerScene() {
        if (scene != null) scene.clear();
        OptimizedWaypointRenderer.clearScene();
    }

    public ClientWaypointAccess access() { return this.access; }

    public LocalWaypointProfiles localProfiles() { return this.localProfiles; }
    private final Path gameRoot;
    private final Path configPath;
    private boolean preserveConfigOnSave;
    private final Path widgetThemePath;
    private final Minecraft mc;
    private Connection packConfigurationConnection;
    private String configurationPackHash;
    private long velocityQueryStarted;
    private volatile long connectionGeneration;

    public long connectionGeneration() { return this.connectionGeneration; }

    public static void createInstance(Minecraft mc, Path gameRoot, Path configDir) {
        if (INSTANCE == null) {
            INSTANCE = new WaypointClientMod(mc, gameRoot, configDir);
            INSTANCE.loadConfig();
            INSTANCE.loadWidgetTheme();
            LOGGER.info("server_waypoint client initialized");
        }
    }

    public static WaypointClientMod getInstance() {
        if (INSTANCE == null) throw new IllegalStateException("WaypointClient has not been initialized");
        return INSTANCE;
    }

    /**
     * return false if there is no instance of WaypointClientMod
     * */
    public static boolean ifPresent(Consumer<WaypointClientMod> action) {
        if (INSTANCE == null) return false;
        action.accept(INSTANCE);
        return true;
    }

    public static ClientNetworkState getNetworkState() {
        return networkState;
    }

    public @Nullable Integer incompatibleServerProtocol() {
        return this.incompatibleServerProtocol;
    }

    private WaypointClientMod(Minecraft mc, Path gameRoot, Path configDir) {
        this(mc, gameRoot, configDir, null);
    }

    WaypointClientMod(Minecraft mc, Path gameRoot, Path configDir,
                      Consumer<WaypointUpdateFeedback.Update> waypointUpdateNotification) {
        super();
        this.mc = mc;
        this.gameRoot = gameRoot;
        this.waypointUpdateNotification = waypointUpdateNotification == null
                ? this::showWaypointUpdateNotification : waypointUpdateNotification;
        // Dedicated servers exclude these fields. A standalone client also needs to retain Local
        // visibility/expansion without waiting for integrated-server initialization.
        WaypointList.excludeClientOnlyFields = false;
        this.localProfiles = new LocalWaypointProfiles(gameRoot, this.collections);
        this.access = new ClientWaypointAccess(this.collections, this.localProfiles, new ClientWaypointAccess.Transport() {
            public boolean connected() { return mc.getConnection() != null; }
            public String currentDimension() { return currentDimensionName; }
            public int commandLimit() {
                //? if <1.20.5 {
                /*return 256;
                *///?} else {
                return 32767;
                //?}
            }
            public List<String> dimensions() {
                var connection = mc.getConnection();
                if (connection == null) return List.of();
                return connection.levels().stream().map(key ->
                        //? if >=1.21.11 {
                        key.identifier().toString()
                        //?} else {
                        /*key.location().toString()
                        *///?}
                ).toList();
            }
            public boolean allowed(ClientWaypointSource source, ClientWaypointAccess.Action action) {
                var connection = mc.getConnection();
                if (connection == null) return false;
                //? if >=26.4 {
                /*var root = connection.commandSuggestions().parse("", connection.getSuggestionsProvider())
                        .parseResults().getContext().getRootNode().getChild("wp");
                *///?} else {
                var root = connection.getCommands().getRoot().getChild("wp");
                //?}
                if (root != null && source == ClientWaypointSource.PRIVATE) root = root.getChild("private");
                String name = switch (action) {
                    case READ -> "list";
                    case TELEPORT -> "tp";
                    default -> action.name().toLowerCase(java.util.Locale.ROOT);
                };
                return root != null && root.getChild(name) != null;
            }
            public boolean command(String command) { return _959.server_waypoint.common.client.util.ClientCommandUtils.sendCommand(command); }
            public boolean edit(WaypointEditRequestMessage message) { return sendChunkedMessageToServer(message); }
        });
        this.scene = new ClientWaypointScene(collections, new ClientWaypointScene.Markers() {
            public void add(SimpleWaypoint waypoint) { OptimizedWaypointRenderer.add(waypoint); }
            public void remove(SimpleWaypoint waypoint) { OptimizedWaypointRenderer.remove(waypoint); }
            public void update(SimpleWaypoint waypoint) { OptimizedWaypointRenderer.updateWaypoint(waypoint); }
        });
        this.collections.onChange(source -> {
            refreshCollectionScene(source);
            WaypointManagerScreen.updateAllWidgets();
        });
        this.configPath = configDir.resolve(MOD_ID).resolve("client-config.json");
        this.widgetThemePath = configDir.resolve(MOD_ID).resolve("widget-theme.json");
        INSTANCE = this;
        IntegratedServerUpload.register(mc);
    }

    private void resetNetworkState() {
        networkState = ClientNetworkState.NOT_READY;
        this.synchronizationTracker.clearAll();
    }

    private static final Gson CONFIG_GSON = new GsonBuilder()
            .setPrettyPrinting()
            .excludeFieldsWithoutExposeAnnotation()
            .create();

    public void loadConfig() {
        boolean missing = Files.notExists(configPath);
        preserveConfigOnSave = false;
        ClientConfig loaded = null;
        if (!missing) {
            try (Reader reader = Files.newBufferedReader(configPath)) {
                loaded = CONFIG_GSON.fromJson(reader, ClientConfig.class);
                if (loaded == null) throw new JsonParseException("Expected a client config object");
            } catch (IOException | JsonParseException failure) {
                LOGGER.error("Cannot read {}, using default client settings", configPath, failure);
                preserveConfigOnSave = true;
            }
        }
        clientConfig = loaded == null ? CONFIG_GSON.fromJson("{}", ClientConfig.class) : loaded;
        OptimizedWaypointRenderer.enableRendering(clientConfig.isEnableWaypointRender());
        OptimizedWaypointRenderer.setWaypointScalingFactor(clientConfig.getWaypointScalingFactor());
        OptimizedWaypointRenderer.setWaypointVerticalOffset(clientConfig.getWaypointVerticalOffset());
        OptimizedWaypointRenderer.setWaypointBgAlpha(clientConfig.getWaypointBackgroundAlpha());
        OptimizedWaypointRenderer.setViewDistance(clientConfig.getViewDistance());
        if (missing) saveConfig();
    }

    public void saveConfig() {
        try {
            Files.createDirectories(configPath.getParent());
            Path temporary = Files.createTempFile(configPath.getParent(), "client-config-", ".tmp");
            try {
                Files.writeString(temporary, CONFIG_GSON.toJson(clientConfig));
                if (preserveConfigOnSave && !Files.notExists(configPath)) {
                    Path backup = configPath.resolveSibling("client-config.json.invalid-" + UUID.randomUUID());
                    Files.copy(configPath, backup);
                    LOGGER.warn("Preserved unreadable client config at {}", backup);
                    preserveConfigOnSave = false;
                }
                try {
                    Files.move(temporary, configPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    Files.move(temporary, configPath, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException failure) {
            LOGGER.error("Failed to save client config", failure);
        }
    }

    private void loadWidgetTheme() {
        WidgetThemeManager.resetTheme();
        if (!Files.exists(this.widgetThemePath)) {
            return;
        }
        try {
            WidgetThemeJson.loadAndApply(this.widgetThemePath);
        } catch (IOException | JsonParseException exception) {
            LOGGER.error("Failed to load widget theme from {}", this.widgetThemePath, exception);
            WidgetThemeManager.resetTheme();
        }
    }

    public Path getWidgetThemePath() {
        return this.widgetThemePath;
    }

    public static ClientConfig getClientConfig() {
        return clientConfig;
    }

    public static String getCurrentDimensionName() {
        return currentDimensionName;
    }

    @SuppressWarnings("unused")
    public boolean hasNoWaypoints() {
        if (this.fileManagerMap.isEmpty()) {
            return true;
        }
        for (WaypointFileManager manager : this.fileManagerMap.values()) {
            if (manager != null && !manager.hasNoWaypoints()) {
                return false;
            }
        }
        return true;
    }

    public void forEachWaypointFileManager(@NotNull Consumer<@NotNull WaypointFileManager> consumer) {
        for (WaypointFileManager fileManager : this.fileManagerMap.values()) {
            if (fileManager != null) consumer.accept(fileManager);
        }
    }

    public void removeDimension(String dimensionName) {
        this.removeWaypointFileManager(dimensionName, true);
    }

    public ClientUpdateRequestMessage getClientUpdateRequestMessage() {
        List<DimensionSyncIdentifier> dimensionSyncIds = new ArrayList<>(this.fileManagerMap.size());
        for (WaypointFileManager manager : this.fileManagerMap.values()) {
            if (manager == null) continue;
            String dimensionName = manager.getDimensionName();
            List<WaypointList> waypointLists = manager.getWaypointLists();
            List<WaypointListSyncIdentifier> listSyncIds = new ArrayList<>(waypointLists.size());
            for (WaypointList waypointList : waypointLists) {
                listSyncIds.add(waypointList.getIdentifier());
            }
            dimensionSyncIds.add(new DimensionSyncIdentifier(dimensionName, listSyncIds));
        }
        return new ClientUpdateRequestMessage(WaypointScope.SHARED, dimensionSyncIds);
    }

    /**
     * change the reference of {@link _959.server_waypoint.core.WaypointFilesManagerCore#fileManagerMap fileManagerMap} and release the old one
     * */
    public void changeFileManagerMap(Map<String, WaypointFileManager> fileManagerMap) {
        this.withLifecycleWriteLock(
                () -> this.fileManagerMap = Objects.requireNonNull(fileManagerMap, "fileManagerMap")
        );
    }

    @NotNull
    public @Unmodifiable List<WaypointList> getWaypointListsByDimensionName(String dimensionName) {
        WaypointFileManager fileManager = this.fileManagerMap.get(dimensionName);
        return fileManager == null ? List.of() : fileManager.getWaypointLists();
    }

    /**
     * get an immutable sorted list of dimension names
     * */
    @NotNull
    public @Unmodifiable List<String> getDimensionNames() {
        List<String> dimensionNames = new ArrayList<>(this.fileManagerMap.keySet());
        dimensionNames.sort(VanillaDimensionNames::dimensionNameComparator);
        return Collections.unmodifiableList(dimensionNames);
    }

    @NotNull
    public @Unmodifiable List<WaypointList> getCurrentWaypointLists() {
        WaypointFileManager WaypointFileManager = this.fileManagerMap.get(currentDimensionName);
        if (WaypointFileManager == null) {
            return List.of();
        }
        return WaypointFileManager.getWaypointLists();
    }

    public static void onDimensionChange(String dimensionName) {
        currentDimensionName = dimensionName;
        LOGGER.info("dimensionName: {}, state: {}", dimensionName, networkState);
        // Local persistence has no dependency on a server handshake or Shared rendering readiness.
        if (INSTANCE != null) INSTANCE.saveLocalProfiles();
        if (INSTANCE != null) INSTANCE.refreshCurrentCollections();
    }

    public void onLeaveServer() {
        this.connectionGeneration++;
        this.incompatibleServerProtocol = null;
        this.velocityQueryStarted = 0;
        try {
            this.localProfiles.leave();
        } catch (IOException exception) {
            this.displayLocalStorageError(exception);
        }
        this.collections.disconnect();
        isXaerosMinimapReady = false;
        MapModIntegrations.clearPendingSync();
        this.remoteCatalogs.clear();
        this.chunkedMessages.clearAll();
        this.uploadChunkedMessages.clearAll();
        this.synchronizationTracker.clearAll();
        this.compressChunkedMessages = false;
        clearMarkerScene();
        if (!WaypointServerMod.runsWithClient()) {
            this.saveAllWaypointFiles();
        }
        this.resetNetworkState();
    }

    public void onShutdown() {
        this.onLeaveServer();
    }

    private void saveLocalProfiles() {
        try {
            this.localProfiles.save();
        } catch (IOException exception) {
            this.displayLocalStorageError(exception);
        }
    }

    private void displayLocalStorageError(Exception exception) {
        LOGGER.error("Cannot load or save Local waypoint profiles", exception);
        if (this.mc != null && this.mc.player != null) {
            var message = net.minecraft.network.chat.Component.translatable("waypoint.local.storage_failed");
            //? if >=26
            this.mc.player.sendSystemMessage(message);
            //? if <26
            /*this.mc.player.displayClientMessage(message, false);*/
        }
    }

    public boolean loadCachedWaypointFiles(int serverId) {
        ServerData currentServerEntry = this.mc.getCurrentServer();
        if (currentServerEntry == null) {
            LOGGER.warn("current server entry is null");
            return false;
        }
        changeWaypointFilesDir(asClientFromRemoteServer(this.gameRoot, currentServerEntry.ip, serverId));
        return true;
    }

    /**
     * can only be called when connected to a server
     * */
    public boolean requestUpdates() {
        boolean shared = this.sendChunkedMessageToServer(this.getClientUpdateRequestMessage());
        boolean privateRequested = this.sendChunkedMessageToServer(this.collections.updateRequest(ClientWaypointSource.PRIVATE));
        return shared && privateRequested;
    }

    void beginSingleplayerConnection(UUID account, Path worldSave, String worldName) throws IOException {
        // Integrated servers share the installation's server ID, but each save owns its revisions.
        this.collections.beginConnection(account, "integrated:" + worldSave.toAbsolutePath().normalize());
        this.localProfiles.joinSingleplayer(account, worldSave, worldName);
    }

    public void onJoinServer(LocalWaypointFingerprint fingerprint) {
        this.connectionGeneration++;
        this.incompatibleServerProtocol = null;
        this.velocityQueryStarted = 0;
        var listener = this.mc.getConnection();
        String packHash = listener != null && listener.getConnection() == this.packConfigurationConnection
                ? this.configurationPackHash : null;
        this.packConfigurationConnection = null;
        this.configurationPackHash = null;
        isXaerosMinimapReady = false;
        MapModIntegrations.clearPendingSync();
        LOGGER.info("join server");
        UUID account = this.mc.getUser().getProfileId();
        try {
            var integratedServer = this.mc.getSingleplayerServer();
            if (integratedServer != null) {
                this.beginSingleplayerConnection(account, integratedServer.getWorldPath(LevelResource.ROOT),
                        integratedServer.getWorldData().getLevelName());
            } else {
                ServerData serverEntry = this.mc.getCurrentServer();
                this.collections.beginConnection(account, serverEntry == null ? "" : serverEntry.ip);
                if (serverEntry != null) {
                    this.localProfiles.joinMultiplayer(account, serverEntry.ip, fingerprint);
                    if (packHash != null) this.localProfiles.observeFingerprint("pack", packHash);
                }
            }
        } catch (IOException | IllegalArgumentException exception) {
            // Retain an unsaved outgoing store for retry, but beginConnection has invalidated its
            // selections so it cannot receive new-world edits after a failed transition.
            this.displayLocalStorageError(exception);
        }
        // Switching servers through a proxy (e.g. Velocity) does not trigger the disconnect that normally runs
        // onLeaveServer(), so flush any pending edits from the previous server to its own file before we
        // rebind to the new server. Otherwise edits are only saved at the final real disconnect.
        if (!WaypointServerMod.runsWithClient()) {
            this.saveAllWaypointFiles();
        }
        this.remoteCatalogs.clear();
        this.chunkedMessages.clearAll();
        this.uploadChunkedMessages.clearAll();
        this.synchronizationTracker.clearAll();
        this.compressChunkedMessages = false;
        WaypointManagerScreen.resetSessionWidgetStates();
        networkState = ClientNetworkState.NOT_READY;
        clearMarkerScene();
        if (WaypointServerMod.runsWithClient()) {
            changeFileManagerMap(WaypointServerMod.getInstance().getFileManagerMap());
            collections.markSnapshotApplied(ClientWaypointSource.SHARED);
            this.waypointFilesDir = null;
            networkState = ClientNetworkState.SYNC_FINISHED;
            // Shared waypoint storage still needs transport negotiation for edit requests/results.
            sendPayloadToServer(clientHandshake);
        } else {
            // A server's id is only known after its plugin answers the handshake, so reset the server-local
            // caches now. A server without the plugin never answers, and without this reset it would keep
            // reading from and writing into the previous server's cache directory (cross-server data
            // pollution). The directory and map are bound again once the new server's handshake arrives.
            this.fileManagerMap = new ConcurrentHashMap<>();
            this.waypointFilesDir = null;
            // send handshake to server -> onServerHandShake
            networkState = ClientNetworkState.NO_SERVERSIDE_SUPPORT;
            sendPayloadToServer(clientHandshake);
        }
        refreshCurrentCollections();
    }

    public void observeLocalFingerprint(String signal, String value) {
        try {
            this.localProfiles.observeFingerprint(signal, value);
        } catch (IOException exception) {
            this.displayLocalStorageError(exception);
        }
    }

    public void observeResourcePack(Connection source, boolean configuration, String hash) {
        if (!hash.matches("[a-fA-F0-9]{40}")) return;
        String normalized = hash.toLowerCase(Locale.ROOT);
        if (configuration) {
            if (source != this.packConfigurationConnection) {
                this.packConfigurationConnection = source;
                this.configurationPackHash = normalized;
            }
            return;
        }
        var listener = this.mc.getConnection();
        if (listener != null && listener.getConnection() == source) observeLocalFingerprint("pack", normalized);
    }

    public void onOutgoingFingerprintCommand(String command) {
        if (command.strip().equals("server") && this.localProfiles.canRememberFingerprint()) {
            this.velocityQueryStarted = System.nanoTime();
        }
    }

    public boolean awaitsVelocityServerReply() {
        if (this.velocityQueryStarted == 0) return false;
        if (System.nanoTime() - this.velocityQueryStarted < 5_000_000_000L) return true;
        this.velocityQueryStarted = 0;
        return false;
    }

    public void onVelocityServerReply(String route) {
        this.velocityQueryStarted = 0;
        observeLocalFingerprint("id:velocity", route);
    }

    /** Map integrations call this for an ID received from the current world. */
    public void observeLocalMapId(String protocol, String value) {
        if (value == null || value.isBlank() || value.length() > 255 || !this.localProfiles.canRememberFingerprint()) return;
        long visit = this.connectionGeneration;
        this.mc.execute(() -> {
            var level = this.mc.level;
            if (level == null || visit != this.connectionGeneration) return;
            //? if >= 1.21.11 {
            String dimension = level.dimension().identifier().toString();
            //?} else {
            /*String dimension = level.dimension().location().toString();
            *///?}
            observeLocalWorldFingerprint(dimension, "id:" + protocol, value);
        });
    }

    public void observeLocalWorldFingerprint(String dimension, String signal, String value) {
        try {
            this.localProfiles.observeWorldFingerprint(dimension, signal, value);
        } catch (IOException exception) {
            this.displayLocalStorageError(exception);
        }
    }
    @Override
    public void onServerHandshake(ServerHandshakeBuffer buffer) {
        this.onServerHandshake(buffer, this.collections.generation());
    }

    public void onServerHandshake(ServerHandshakeBuffer buffer, long receivedGeneration) {
        if (receivedGeneration != this.collections.generation()) return;
        this.remoteCatalogs.clear();
        this.compressChunkedMessages = buffer.compressChunkedMessages();
        if (buffer.version() != ProtocolVersion.PROTOCOL_VERSION) {
            this.incompatibleServerProtocol = buffer.version();
            this.collections.serverUnavailable();
            this.chunkedMessages.clearAll();
            networkState = ClientNetworkState.INCOMPATIBLE_PROTOCOL;
            return;
        }
        this.incompatibleServerProtocol = null;
        try {
            this.collections.bindServer(this.gameRoot, buffer.serverId());
        } catch (RuntimeException exception) {
            LOGGER.warn("Cannot bind private client collection", exception);
            networkState = ClientNetworkState.NOT_READY;
            return;
        }
        if (this.collections.ready(ClientWaypointSource.LOCAL) || this.localProfiles.needsFingerprintChoice()) {
            try {
                this.localProfiles.onBackendIdentity(buffer.serverId());
            } catch (IOException exception) {
                this.displayLocalStorageError(exception);
            }
        }
        if (WaypointServerMod.runsWithClient()) {
            // Shared keeps the integrated model. Private always comes through the local player's
            // authenticated connection; never borrow or expose the server's owner-manager registry.
            this.collections.markSnapshotApplied(ClientWaypointSource.SHARED);
            refreshCollectionScene(ClientWaypointSource.SHARED);
            networkState = ClientNetworkState.SYNC_FINISHED;
            this.sendChunkedMessageToServer(this.collections.updateRequest(ClientWaypointSource.PRIVATE));
            return;
        }
        networkState = ClientNetworkState.HANDSHAKE_FINISHED;
        this.saveAllWaypointFiles();
        this.chunkedMessages.clearAll();
        this.uploadChunkedMessages.clearAll();
        refreshCurrentCollections();
        if (this.loadCachedWaypointFiles(buffer.serverId())) this.requestUpdates();
    }

    @Override
    public void onMessageChunk(MessageChunkBuffer buffer) {
        this.onMessageChunk(buffer, this.collections.generation());
    }

    public void onMessageChunk(MessageChunkBuffer buffer, long receivedGeneration) {
        if (receivedGeneration != this.collections.generation()) return;
        if ((networkState != ClientNetworkState.HANDSHAKE_FINISHED
                && networkState != ClientNetworkState.SYNC_FINISHED)
                || !isAllowedClientboundMessageType(buffer.messageTypeId())) {
            return;
        }
        try {
            this.chunkedMessages.receiveAndApply("server", buffer, message -> {
                if (message instanceof WaypointData waypointData
                        && waypointData.type() == WaypointData.Type.UPLOAD) {
                    throw new IllegalArgumentException(
                            "Upload waypoint data is not valid on the clientbound channel"
                    );
                }
                this.applyChunkedMessage(message);
            });
        } catch (ReceiveException exception) {
            this.handleChunkedReceiveFailure(exception.messageTypeId());
            LOGGER.warn(
                    "Rejected clientbound chunked-message type {}: {}",
                    exception.messageTypeId(),
                    exception.reason(),
                    exception
            );
        } catch (IllegalArgumentException | IllegalStateException exception) {
            LOGGER.warn("Rejected decoded clientbound chunked message", exception);
        }
    }

    public boolean sendChunkedMessageToServer(ChunkedMessage message) {
        long generation = this.collections.generation();
        try {
            if (message instanceof WaypointData waypointData
                    && waypointData.type() == WaypointData.Type.UPLOAD) {
                UUID requestId = waypointData.uploadData().requestId();
                ChunkedMessageDelivery delivery = this.uploadChunkedMessages.sendTracked(
                        "server",
                        message,
                        this.compressChunkedMessages,
                        packets -> {
                            if (generation != this.collections.generation()) return CompletableFuture.completedFuture(ChunkedMessageSendResult.UNSUPPORTED);
                            for (MessageChunkBuffer packet : packets) {
                                sendPayloadToServer(new UploadChunkC2SPayload(
                                        new UploadChunkBuffer(requestId, packet)
                                ));
                            }
                            return CompletableFuture.completedFuture(
                                    ChunkedMessageSendResult.DELIVERED
                            );
                        }
                );
                this.trackChunkedSend(message, delivery);
                return this.handleChunkedSendResult(message, delivery.admissionResult());
            }
            ChunkedMessageDelivery delivery = this.chunkedMessages.sendTracked(
                    "server",
                    message,
                    this.compressChunkedMessages,
                    packets -> {
                        if (generation != this.collections.generation()) return CompletableFuture.completedFuture(ChunkedMessageSendResult.UNSUPPORTED);
                        for (MessageChunkBuffer packet : packets) {
                            sendPayloadToServer(new MessageChunkC2SPayload(packet));
                        }
                        return CompletableFuture.completedFuture(
                                ChunkedMessageSendResult.DELIVERED
                        );
                    }
            );
            this.trackChunkedSend(message, delivery);
            return this.handleChunkedSendResult(message, delivery.admissionResult());
        } catch (MessageEncodingException exception) {
            LOGGER.warn(
                    "Failed to encode client chunked message type {}",
                    message.getClass().getSimpleName(),
                    exception
            );
            this.displayNetworkError();
            if (message instanceof WaypointData waypointData
                    && waypointData.type() == WaypointData.Type.UPLOAD
                    && waypointData.uploadData().status()
                    != _959.server_waypoint.core.network.upload.UploadStatus.FAILED) {
                WaypointData.Upload upload = waypointData.uploadData();
                this.sendChunkedMessageToServer(WaypointData.upload(
                        WaypointScope.SHARED, upload.requestId(),
                        _959.server_waypoint.core.network.upload.UploadStatus.FAILED,
                        List.of()
                ));
            }
            return false;
        }
    }

    private void trackChunkedSend(
            ChunkedMessage message,
            ChunkedMessageDelivery delivery
    ) {
        if (!delivery.queued()) {
            return;
        }
        long generation = this.collections.generation();
        delivery.completion().whenComplete((result, exception) -> {
            if (generation != this.collections.generation()) return;
            if (exception == null && result != null && result.delivered()) {
                return;
            }
            LOGGER.warn(
                    "Chunked message type {} failed after admission: {}",
                    message.getClass().getSimpleName(),
                    exception == null ? result : exception.getClass().getSimpleName()
            );
            this.displayNetworkError();
            if (message instanceof WaypointData waypointData
                    && waypointData.type() == WaypointData.Type.UPLOAD
                    && waypointData.uploadData().status()
                    != _959.server_waypoint.core.network.upload.UploadStatus.FAILED) {
                this.mc.execute(() -> {
                    if (generation == this.collections.generation()) this.sendChunkedMessageToServer(WaypointData.upload(
                            WaypointScope.SHARED, waypointData.uploadData().requestId(),
                            _959.server_waypoint.core.network.upload.UploadStatus.FAILED, List.of()));
                });
            }
        });
    }

    public void tickChunkedMessages() {
        MapModIntegrations.tickPendingSync(this);
        if (!WaypointServerMod.runsWithClient() && (networkState == ClientNetworkState.HANDSHAKE_FINISHED
                || networkState == ClientNetworkState.SYNC_FINISHED)) {
            var request = this.remoteCatalogs.poll();
            if (request != null) this.sendChunkedMessageToServer(request);
        }
        for (ReceiveFailure<String> failure : this.chunkedMessages.tick()) {
            this.handleChunkedReceiveFailure(failure.messageTypeId());
            LOGGER.warn(
                    "Discarded incomplete clientbound chunked-message type {}: {} (transfer {})",
                    failure.messageTypeId(),
                    failure.reason(),
                    failure.transferId().map(Object::toString).orElse("unknown")
            );
        }
        this.uploadChunkedMessages.tick();
    }

    private boolean handleChunkedSendResult(
            ChunkedMessage message,
            ChunkedMessageSendResult result
    ) {
        if (result.queued()) {
            return true;
        }
        LOGGER.warn(
                "Chunked message type {} was not queued: {}",
                message.getClass().getSimpleName(),
                result
        );
        this.displayNetworkError();
        return false;
    }

    public static void tickChunkedMessagesIfInitialized() {
        if (INSTANCE != null) {
            INSTANCE.access.tick();
            INSTANCE.tickChunkedMessages();
        }
    }

    private void applyChunkedMessage(ChunkedMessage message) {
        if (message instanceof WaypointEditResultMessage result) {
            this.onWaypointEditResult(result);
            return;
        }
        if (message instanceof _959.server_waypoint.core.network.WaypointScopedMessage scoped
                && (scoped.scope() == WaypointScope.PRIVATE || scoped instanceof WaypointCollectionStateMessage)) {
            this.applyCollectionMessage(scoped);
            return;
        }
        if (message instanceof RemoteCatalogMessage remote) {
            this.remoteCatalogs.apply(remote);
        } else if (message instanceof WaypointData waypointData) {
            this.applyWaypointData(waypointData);
        } else if (message instanceof WaypointModificationMessage modification) {
            this.onWaypointModification(modification);
        } else if (message instanceof WaypointListUpdateMessage update) {
            this.onWaypointListUpdate(update);
        } else {
            LOGGER.warn(
                    "Ignoring clientbound chunked message type {}",
                    message.getClass().getSimpleName()
            );
        }
    }

    private void applyCollectionMessage(_959.server_waypoint.core.network.WaypointScopedMessage message) {
        ClientWaypointCollections.ApplyResult result;
        try {
            result = this.collections.applyWithResult(message, this.collections.generation());
        } catch (IOException | RuntimeException exception) {
            this.collections.tracker(ClientWaypointSource.fromScope(message.scope())).markUncertain();
            LOGGER.warn("Cannot apply client collection message", exception);
            return;
        }
        if (result.notification() != null) {
            this.waypointUpdateNotification.accept(result.notification());
        }
    }

    /**
     * Confirms a Shared change on the host of a singleplayer or LAN world. The host reads the integrated
     * server's model, so it skips the broadcast that {@link #onWaypointModification} applies on other clients.
     */
    public void onIntegratedWaypointModification(String dimensionName, WaypointModificationType type,
                                                 WaypointList list, @Nullable SimpleWaypoint waypoint) {
        this.confirmIntegratedUpdate(new WaypointUpdateFeedback.Update(WaypointScope.SHARED, dimensionName,
                WaypointUpdateFeedback.Action.of(type), list, waypoint));
    }

    /** Confirms a Shared list edit on the host, like {@link #onIntegratedWaypointModification}. */
    public void onIntegratedWaypointListUpdate(String dimensionName, WaypointList list) {
        this.confirmIntegratedUpdate(new WaypointUpdateFeedback.Update(WaypointScope.SHARED, dimensionName,
                WaypointUpdateFeedback.Action.UPDATE_LIST, list, null));
    }

    private void confirmIntegratedUpdate(WaypointUpdateFeedback.Update update) {
        if (networkState == ClientNetworkState.SYNC_FINISHED) {
            this.waypointUpdateNotification.accept(update);
        }
    }

    private void showWaypointUpdateNotification(WaypointUpdateFeedback.Update update) {
        var mode = clientConfig.getWaypointUpdateNotificationMode();
        if (mode == ClientConfig.SyncNotificationMode.OFF || this.mc.player == null) {
            return;
        }
        if (mode == ClientConfig.SyncNotificationMode.TOAST) {
            ClientNotifications.showToast(this.mc, WaypointUpdateFeedback.toast(update), update.waypoint());
            return;
        }
        boolean canTeleport = false;
        if (update.waypoint() != null && update.action() != WaypointUpdateFeedback.Action.REMOVE) {
            var source = ClientWaypointSource.fromScope(update.scope());
            var selection = this.collections.selection(source, update.dimensionName(), update.list().name(), update.waypoint().name());
            canTeleport = this.access.allowed(selection, ClientWaypointAccess.Action.TELEPORT);
        }
        var chat = WaypointUpdateFeedback.chat(update, canTeleport);
        ClientNotifications.show(this.mc, mode, chat, chat);
    }

    private static boolean isAllowedClientboundMessageType(int messageTypeId) {
        return messageTypeId == ChunkedMessageRegistry.WAYPOINT_DATA.id()
                || messageTypeId == ChunkedMessageRegistry.WAYPOINT_EDIT_RESULT.id()
                || messageTypeId == ChunkedMessageRegistry.WAYPOINT_MODIFICATION.id()
                || messageTypeId == ChunkedMessageRegistry.WAYPOINT_LIST_UPDATE.id()
                || messageTypeId == ChunkedMessageRegistry.REMOTE_CATALOG.id()
                || messageTypeId == ChunkedMessageRegistry.WAYPOINT_COLLECTION_STATE.id();
    }

    private void applyWaypointData(WaypointData waypointData) {
        switch (waypointData.type()) {
            case UPDATES -> this.onUpdatesBundle(waypointData.dimensions());
            case DIMENSION -> this.onDimensionWaypoint(waypointData.singleDimension());
            case WAYPOINT_LIST -> this.onWaypointList(waypointData.singleDimension());
            case WORLD -> this.onWorldWaypoint(waypointData.dimensions());
            case WAYPOINT -> this.onWaypointDownload(waypointData.singleDimension());
            case UPLOAD -> LOGGER.warn("Ignoring upload waypoint data received from server");
        }
    }

    private void handleChunkedReceiveFailure(int messageTypeId) {
        // A failed fragment does not expose its decoded scope. Both server trackers need recovery.
        this.synchronizationTracker.markTransportFailure(messageTypeId);
        this.collections.tracker(ClientWaypointSource.PRIVATE).markTransportFailure(messageTypeId);
    }

    private void displayNetworkError() {
        this.mc.execute(() -> {
            if (this.mc.player != null) {
                net.minecraft.network.chat.Component message =
                        net.minecraft.network.chat.Component.translatable(
                                "waypoint.network.encoding_failed"
                        );
                //? if >=26
                this.mc.player.sendSystemMessage(message);
                //? if <26
                /*this.mc.player.displayClientMessage(message, false);*/
            }
        });
    }

    private void onUpdatesBundle(List<DimensionWaypointData> updates) {
        for (DimensionWaypointData dimensionBuffer : updates) {
            String dimensionName = dimensionBuffer.dimensionName();
            WaypointFileManager fileManager = this.getWaypointFileManager(dimensionName);
            List<WaypointList> listsUpdates = dimensionBuffer.waypointLists();
            if (listsUpdates.isEmpty()) {
                // remove dimension
                this.removeDimension(dimensionName);
            } else {
                // update dimension
                if (fileManager == null) {
                    List<WaypointList> replacements = listsUpdates.stream()
                            .filter(waypointList -> waypointList.getSyncNum() != WaypointList.REMOVE_LIST)
                            .toList();
                    if (!replacements.isEmpty()) {
                        fileManager = this.putWaypointLists(dimensionName, replacements);
                    }
                } else {
                    for (WaypointList listOnServer : listsUpdates) {
                        String listName = listOnServer.name();
                        if (listOnServer.getSyncNum() == WaypointList.REMOVE_LIST) {
                            this.removeWaypointListImmediately(dimensionName, listName);
                        } else {
                            this.putWaypointList(dimensionName, listOnServer);
                        }
                    }
                }
                if (fileManager != null) {
                    try {
                        this.saveWaypointFile(fileManager);
                    } catch (IOException e) {
                        LOGGER.error("Failed to save dimension: {} at {}", dimensionName, fileManager.getDimensionFile());
                    }
                }
            }
        }
        networkState = ClientNetworkState.SYNC_FINISHED;
        this.collections.markSnapshotApplied(ClientWaypointSource.SHARED);
        refreshCollectionScene(ClientWaypointSource.SHARED);
        this.synchronizationTracker.clearAll();
        WaypointManagerScreen.updateAllWidgets();
        if (!updates.isEmpty()) {
            MapModIntegrations.onClientWaypointSync(ClientWaypointSyncEvent.allSynced(), this);
        } else {
            MapModIntegrations.onUnchangedClientWaypointSync(this);
        }
    }

    private void onWaypointList(DimensionWaypointData buffer) {
        if (WaypointServerMod.runsWithClient()) {
            MapModIntegrations.onClientWaypointDownload(
                    ClientWaypointSyncEvent.listReplaced(buffer.dimensionName(), buffer.waypointLists().get(0)), this);
            return;
        }
        String dimensionName = buffer.dimensionName();
        WaypointFileManager fileManager = this.getWaypointFileManager(dimensionName);
        boolean dimensionListChanged = fileManager == null;
        if (dimensionListChanged) {
            fileManager = this.addWaypointFileManager(dimensionName);
        }
        WaypointList newList = buffer.waypointLists().get(0);
        fileManager = this.putWaypointList(dimensionName, newList);
        try {
            this.saveWaypointFile(fileManager);
        } catch (IOException e) {
            LOGGER.error("Failed to save dimension: {} at {}", dimensionName, fileManager.getDimensionFile());
            throw new RuntimeException(e);
        }
        this.synchronizationTracker.clearList(dimensionName, newList.name());
        updateWaypointManagerView(dimensionName, dimensionListChanged);
        MapModIntegrations.onClientWaypointDownload(ClientWaypointSyncEvent.listReplaced(dimensionName, newList), this);
    }

    private void onDimensionWaypoint(DimensionWaypointData buffer) {
        if (WaypointServerMod.runsWithClient()) {
            MapModIntegrations.onClientWaypointDownload(
                    ClientWaypointSyncEvent.dimensionReplaced(buffer.dimensionName(), buffer.waypointLists()), this);
            return;
        }
        String dimensionName = buffer.dimensionName();
        WaypointFileManager fileManager = this.fileManagerMap.get(dimensionName);
        boolean dimensionListChanged = fileManager == null;
        for (WaypointList waypointList : buffer.waypointLists()) {
            if (waypointList.getSyncNum() == WaypointList.REMOVE_LIST) {
                if (fileManager != null) {
                    this.removeWaypointListImmediately(dimensionName, waypointList.name());
                }
                continue;
            }
            fileManager = this.putWaypointList(dimensionName, waypointList);
        }
        List<WaypointList> currentLists = fileManager == null
                ? List.of()
                : fileManager.getWaypointLists();
        if (fileManager != null) {
            try {
                this.saveWaypointFile(fileManager);
            } catch (IOException e) {
                LOGGER.error("Failed to save dimension: {} at {}", dimensionName, fileManager.getDimensionFile());
                throw new RuntimeException(e);
            }
        }
        this.synchronizationTracker.clearDimension(dimensionName);
        updateWaypointManagerView(dimensionName, dimensionListChanged && fileManager != null);
        MapModIntegrations.onClientWaypointDownload(
                ClientWaypointSyncEvent.dimensionReplaced(dimensionName, currentLists),
                this
        );
    }

    private void onWorldWaypoint(List<DimensionWaypointData> dimensions) {
        if (WaypointServerMod.runsWithClient()) {
            MapModIntegrations.onClientWaypointDownload(ClientWaypointSyncEvent.worldReplaced(), this);
            return;
        }
        if (this.mc.level == null) {
            LOGGER.error("ClientLevel is null at this time");
            return;
        }
        updateDimensionName();
        Map<String, List<WaypointList>> replacement = new LinkedHashMap<>();
        for (DimensionWaypointData dimensionWaypoint : dimensions) {
            String dimensionName = dimensionWaypoint.dimensionName();
            List<WaypointList> waypointLists = dimensionWaypoint.waypointLists();
            replacement.put(dimensionName, waypointLists);
        }
        this.replaceWaypointData(replacement);
        this.saveAllWaypointFiles();
        networkState = ClientNetworkState.SYNC_FINISHED;
        this.collections.markSnapshotApplied(ClientWaypointSource.SHARED);
        refreshCollectionScene(ClientWaypointSource.SHARED);
        this.synchronizationTracker.clearAll();
        WaypointManagerScreen.updateAllWidgets();
        MapModIntegrations.onClientWaypointDownload(ClientWaypointSyncEvent.worldReplaced(), this);
    }

    private void onWaypointDownload(DimensionWaypointData buffer) {
        String dimensionName = buffer.dimensionName();
        WaypointList snapshot = buffer.waypointLists().get(0);
        SimpleWaypoint waypoint = snapshot.simpleWaypoints().get(0);
        if (!WaypointServerMod.runsWithClient()) {
            WaypointFileManager manager = this.getWaypointFileManager(dimensionName);
            boolean dimensionListChanged = manager == null;
            WaypointList cachedList = manager == null ? null : manager.getWaypointListByName(snapshot.name());
            // One waypoint cannot certify the revision of the rest of its list.
            if (cachedList == null || !cachedList.revision().equals(snapshot.revision())) {
                this.synchronizationTracker.markOutOfSync(dimensionName, snapshot.name());
            }
            var revision = cachedList == null ? snapshot.revision().withSyncNum(WaypointList.SERVER_N - 1) : cachedList.revision();
            this.addWaypointFromRemoteServer(dimensionName, snapshot.name(), snapshot.displayName(), waypoint, revision);
            try {
                this.saveWaypointFile(this.getWaypointFileManager(dimensionName));
            } catch (IOException exception) {
                LOGGER.error("Failed to save downloaded waypoint in dimension {}", dimensionName, exception);
            }
            updateWaypointManagerView(dimensionName, dimensionListChanged);
        }
        MapModIntegrations.onClientWaypointDownload(ClientWaypointSyncEvent.waypointModified(
                dimensionName, snapshot.name(), WaypointModificationType.ADD, waypoint, waypoint.name()), this);
    }

    private void updateDimensionName() {
        if (this.mc.level == null) {
            LOGGER.error("ClientLevel is null at this time");
            return;
        }
        //? if >= 1.21.11 {
        currentDimensionName = this.mc.level.dimension().identifier().toString();
        //?} else {
        /*currentDimensionName = this.mc.level.dimension().location().toString();
         *///?}
    }

    public void onWaypointModification(WaypointModificationMessage buffer) {
        if (buffer.scope() == WaypointScope.PRIVATE) {
            this.applyCollectionMessage(buffer);
            return;
        }
        if (WaypointServerMod.runsWithClient()) return;
        if (networkState != ClientNetworkState.SYNC_FINISHED) return;
        String dimensionName = buffer.dimensionName();
        String listName = buffer.listName();
        String listDisplayName = buffer.listDisplayName();
        WaypointFileManager fileManager = this.getWaypointFileManager(dimensionName);
        boolean dimensionListChanged = fileManager == null;
        WaypointModificationType modificationType = buffer.type();
        WaypointList currentList = fileManager == null
                ? null
                : fileManager.getWaypointListByName(listName);
        if (!this.shouldApplyIncrementalModification(buffer, currentList)) {
            return;
        }

        try {
            final SimpleWaypoint waypoint = buffer.waypoint();
            switch (modificationType) {
                case ADD, RESTORE -> {
                    SimpleWaypoint liveWaypoint = this.addWaypointFromRemoteServer(
                            dimensionName,
                            listName,
                            listDisplayName,
                            waypoint,
                            buffer.revision()
                    );
                    fileManager = this.getWaypointFileManager(dimensionName);
                    this.saveWaypointFile(fileManager);
                    updateWaypointManagerView(dimensionName, dimensionListChanged);
                    var list = fileManager.getWaypointListByName(listName);
                    this.waypointUpdateNotification.accept(WaypointUpdateFeedback.Update.fromDelta(buffer, list, liveWaypoint));
                    MapModIntegrations.onClientWaypointSync(ClientWaypointSyncEvent.waypointModified(
                            dimensionName, listName, WaypointModificationType.ADD, liveWaypoint, liveWaypoint.name()), this);
                }
                case REMOVE -> {
                    if (fileManager == null) {
                        return;
                    }
                    String waypointName = buffer.waypointName();
                    SimpleWaypoint wpToRemove = this.removeWaypointFromRemoteServer(
                            dimensionName,
                            listName,
                            waypointName,
                            buffer.syncId()
                    );
                    if (wpToRemove != null) {
                        this.saveWaypointFile(fileManager);
                        if (dimensionName.equals(currentDimensionName)) {
                            refreshCollectionScene(ClientWaypointSource.SHARED);
                        }
                        WaypointManagerScreen.updateWaypointWidget(dimensionName);
                        this.waypointUpdateNotification.accept(WaypointUpdateFeedback.Update.fromDelta(buffer, currentList, wpToRemove));
                        MapModIntegrations.onClientWaypointSync(ClientWaypointSyncEvent.waypointModified(dimensionName, listName, modificationType, null, waypointName), this);
                    }
                }
                case UPDATE -> {
                    if (fileManager == null) {
                        return;
                    }
                    SimpleWaypoint waypointFound = this.updateWaypointFromRemoteServer(
                            dimensionName,
                            listName,
                            buffer.waypointName(),
                            waypoint,
                            buffer.syncId()
                    );
                    if (waypointFound == null) {
                        return;
                    }
                    if (dimensionName.equals(currentDimensionName)) {
                        refreshCollectionScene(ClientWaypointSource.SHARED);
                    }
                    this.saveWaypointFile(fileManager);
                    WaypointManagerScreen.updateWaypointWidget(dimensionName);
                    this.waypointUpdateNotification.accept(WaypointUpdateFeedback.Update.fromDelta(buffer, currentList, waypointFound));
                    MapModIntegrations.onClientWaypointSync(ClientWaypointSyncEvent.waypointModified(dimensionName, listName, modificationType, waypointFound, buffer.waypointName()), this);
                }
                case ADD_LIST -> {
                    if (currentList != null) {
                        return;
                    }
                    if (fileManager == null) {
                        fileManager = this.addWaypointFileManager(dimensionName);
                    }
                    WaypointList waypointList = new WaypointList(listName, listDisplayName, buffer.revision(), List.of());
                    fileManager = this.putWaypointList(dimensionName, waypointList);
                    updateWaypointManagerView(dimensionName, dimensionListChanged);
                    this.saveWaypointFile(fileManager);
                    this.waypointUpdateNotification.accept(WaypointUpdateFeedback.Update.fromDelta(buffer, waypointList, null));
                    MapModIntegrations.onClientWaypointSync(ClientWaypointSyncEvent.waypointModified(dimensionName, listName, modificationType, null, null), this);
                }
                case REMOVE_LIST -> {
                    if (fileManager == null) {
                        return;
                    }
                    WaypointList waypointList = fileManager.getWaypointListByName(listName);
                    if (waypointList == null) {
                        return;
                    } else {
                        this.removeWaypointListImmediately(dimensionName, listName);
                    }
                    refreshCollectionScene(ClientWaypointSource.SHARED);
                    WaypointManagerScreen.updateWaypointWidget(dimensionName);
                    this.saveWaypointFile(fileManager);
                    this.waypointUpdateNotification.accept(WaypointUpdateFeedback.Update.fromDelta(buffer, waypointList, null));
                    MapModIntegrations.onClientWaypointSync(ClientWaypointSyncEvent.waypointModified(dimensionName, listName, modificationType, null, null), this);
                }
            }
        } catch (IOException e) {
            LOGGER.error("failed to save waypoints for dimension: {}", dimensionName, e);
        }
    }

    private boolean shouldApplyIncrementalModification(
            WaypointModificationMessage message,
            WaypointList currentList
    ) {
        if (this.synchronizationTracker.isOutOfSync(
                message.dimensionName(),
                message.listName()
        )) {
            return false;
        }
        if (currentList == null) {
            boolean completeCreation = message.type() == WaypointModificationType.ADD_LIST
                    && message.syncId() == WaypointList.SERVER_N;
            boolean firstWaypointCreation = message.type() == WaypointModificationType.ADD
                    && message.syncId() == WaypointList.SERVER_N + 1;
            if (completeCreation || firstWaypointCreation) {
                return true;
            }
            if (message.type() == WaypointModificationType.REMOVE_LIST) {
                return false;
            }
            this.synchronizationTracker.markOutOfSync(
                    message.dimensionName(),
                    message.listName()
            );
            return false;
        }

        return this.synchronizationTracker.shouldApplyIncremental(
                message.dimensionName(),
                message.listName(),
                currentList.revision(),
                message.revision()
        );
    }

    public void onWaypointListUpdate(WaypointListUpdateMessage buffer) {
        if (buffer.scope() == WaypointScope.PRIVATE) {
            this.applyCollectionMessage(buffer);
            return;
        }
        if (WaypointServerMod.runsWithClient()) {
            return;
        }
        if (networkState != ClientNetworkState.SYNC_FINISHED) {
            return;
        }
        String dimensionName = buffer.dimensionName();
        WaypointFileManager fileManager = this.getWaypointFileManager(dimensionName);
        WaypointList updated = buffer.waypointList();
        boolean replacesOutOfSyncList = this.synchronizationTracker.isOutOfSync(
                dimensionName,
                buffer.previousListIdentifier()
        ) || this.synchronizationTracker.isOutOfSync(dimensionName, updated.name());
        if (fileManager == null) {
            if (!replacesOutOfSyncList) {
                return;
            }
            fileManager = this.addWaypointFileManager(dimensionName);
        }
        WaypointList previous = fileManager.getWaypointListByName(buffer.previousListIdentifier());
        WaypointList current = previous == null
                ? fileManager.getWaypointListByName(updated.name())
                : previous;
        if (current != null && !current.revision().sameGeneration(updated.revision())) {
            return;
        }
        if (!replacesOutOfSyncList && current != null && updated.getSyncNum() <= current.getSyncNum()) {
            return;
        }
        boolean notify = current != null && updated.getSyncNum() > current.getSyncNum();
        if (previous != null) {
            this.removeWaypointListImmediately(dimensionName, buffer.previousListIdentifier());
        }
        fileManager = this.putWaypointList(dimensionName, updated);
        try {
            this.saveWaypointFile(fileManager);
        } catch (IOException exception) {
            LOGGER.error("Failed to save updated waypoint list in {}", dimensionName, exception);
            notify = false;
        }
        refreshCollectionScene(ClientWaypointSource.SHARED);
        this.synchronizationTracker.clearList(
                dimensionName,
                buffer.previousListIdentifier()
        );
        this.synchronizationTracker.clearList(dimensionName, updated.name());
        WaypointManagerScreen.updateWidgetsForDimensionListChange(dimensionName);
        if (notify) {
            this.waypointUpdateNotification.accept(new WaypointUpdateFeedback.Update(buffer.scope(), dimensionName,
                    WaypointUpdateFeedback.Action.UPDATE_LIST, updated, null));
        }
        MapModIntegrations.onClientWaypointSync(
                ClientWaypointSyncEvent.listReplaced(dimensionName, updated),
                this
        );
    }

    public void onWaypointEditResult(WaypointEditResultMessage buffer) {
        this.access.acceptResult(buffer, this.collections.generation());
    }

    /**
     * Routes a remote-server mutation to the smallest manager refresh that can represent it.
     *
     * @param dimensionName the dimension whose data changed
     * @param dimensionListChanged whether the mutation created a new dimension manager
     */
    private static void updateWaypointManagerView(String dimensionName, boolean dimensionListChanged) {
        if (INSTANCE != null) INSTANCE.refreshCollectionScene(ClientWaypointSource.SHARED);
        if (dimensionListChanged) {
            WaypointManagerScreen.updateWidgetsForDimensionListChange(dimensionName);
        } else {
            WaypointManagerScreen.updateWaypointWidget(dimensionName);
        }
    }

    public static @Unmodifiable List<String> getAllAvailableDimensionNames() {
        if (INSTANCE == null) return List.of();
        return List.copyOf(INSTANCE.fileManagerMap.keySet());
    }

    public static @Unmodifiable List<String> getAllWaypointListNames(String dimensionName) {
        if (INSTANCE == null) return List.of();
        WaypointFileManager fileManager = INSTANCE.fileManagerMap.get(dimensionName);
        if (fileManager == null) return List.of();
        List<WaypointList> lists = fileManager.getWaypointLists();
        List<String> names = new ArrayList<>(lists.size());
        for (WaypointList list : lists) {
            names.add(list.name());
        }
        return Collections.unmodifiableList(names);
    }

    public static @Unmodifiable List<String> getAllWaypointNames(String dimensionName, String listName) {
        if (INSTANCE == null) return List.of();
        WaypointFileManager fileManager = INSTANCE.fileManagerMap.get(dimensionName);
        if (fileManager == null) return List.of();
        WaypointList list = fileManager.getWaypointListByName(listName);
        if (list == null) return List.of();
        List<String> names = new ArrayList<>(list.size());
        for (SimpleWaypoint waypoint : list.simpleWaypoints()) {
            names.add(waypoint.name());
        }
        return Collections.unmodifiableList(names);
    }

    public enum ClientNetworkState {
        NOT_READY, // have not finished joining the server
        HANDSHAKE_FINISHED, // handshake finished, can start syncing waypoints
        SYNC_FINISHED, // syncing finished, allows all functionalities
        NO_SERVERSIDE_SUPPORT, // only loads local stored waypoint
        INCOMPATIBLE_PROTOCOL // can view previously cached waypoints but cannot handle packets from server
    }
}
