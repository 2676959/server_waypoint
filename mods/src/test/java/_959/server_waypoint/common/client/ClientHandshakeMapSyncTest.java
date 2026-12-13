package _959.server_waypoint.common.client;

import _959.server_waypoint.ProtocolVersion;
import _959.server_waypoint.core.collection.WaypointScope;
import _959.server_waypoint.core.network.buffer.ServerHandshakeBuffer;
import _959.server_waypoint.common.client.gui.TestFont;
import _959.server_waypoint.common.client.integrations.ClientWaypointSyncEvent;
import _959.server_waypoint.common.client.integrations.MapModIntegration;
import _959.server_waypoint.common.client.integrations.MapModIntegrations;
import _959.server_waypoint.core.network.buffer.UploadRequestBuffer;
import _959.server_waypoint.core.network.upload.UploadTarget;
import _959.server_waypoint.common.server.LocalWaypointUpload;
import _959.server_waypoint.common.server.WaypointServerMod;
import _959.server_waypoint.core.network.codec.ChunkedMessageManager;
import _959.server_waypoint.core.network.data.DimensionWaypointData;
import _959.server_waypoint.core.network.data.WaypointData;
import _959.server_waypoint.core.network.message.WaypointCollectionStateMessage;
import _959.server_waypoint.core.waypoint.SimpleWaypoint;
import _959.server_waypoint.core.waypoint.WaypointList;
import _959.server_waypoint.core.waypoint.WaypointPos;
import _959.server_waypoint.mixin.xaeros_minimap.MinimapWorldStateUpdaterMixin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientHandshakeMapSyncTest {
    private static final String DIMENSION = "minecraft:overworld";
    private static final String HOMES_DIMENSION = "minecraft:the_nether";
    private final Map<Field, Object> previousValues = new LinkedHashMap<>();
    @TempDir Path directory;
    private WaypointClientMod client;
    private Unsafe unsafe;
    private Field coordinatorField;
    private Object previousCoordinator;
    private Field integrationsField;
    private Object previousIntegrations;
    private final MarkerStorage voxelMap = new MarkerStorage(UploadTarget.VOXELMAP);
    private final MarkerStorage xaero = new MarkerStorage(UploadTarget.XAERO);

    @BeforeEach
    void awaitInitialUpdates() throws ReflectiveOperationException {
        var configConstructor = ClientConfig.class.getDeclaredConstructor();
        configConstructor.setAccessible(true);
        var config = configConstructor.newInstance();
        config.setAutoSyncToXaerosMinimap(true);
        config.setAutoSyncToVoxelMap(true);
        setStatic(WaypointClientMod.class, "clientConfig", config);
        setStatic(WaypointClientMod.class, "INSTANCE", null);
        setStatic(WaypointClientMod.class, "networkState", WaypointClientMod.ClientNetworkState.HANDSHAKE_FINISHED);
        setStatic(WaypointClientMod.class, "currentDimensionName", DIMENSION);
        setStatic(WaypointClientMod.class, "isXaerosMinimapReady", false);
        setStatic(WaypointServerMod.class, "runsWithClient", false);
        setStatic(WaypointList.class, "excludeClientOnlyFields", true);
        setStatic(ClientConfig.class, "isXaerosMinimapLoaded", false);
        setStatic(ClientConfig.class, "isVoxelMapLoaded", false);
        setStatic(LocalWaypointUpload.class, "handler", null);
        Field unsafeField = Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        unsafe = (Unsafe) unsafeField.get(null);
        coordinatorField = MapModIntegrations.class.getDeclaredField("AUTOMATIC_SYNC");
        coordinatorField.setAccessible(true);
        previousCoordinator = coordinatorField.get(null);
        integrationsField = MapModIntegrations.class.getDeclaredField("INTEGRATIONS");
        integrationsField.setAccessible(true);
        previousIntegrations = integrationsField.get(null);
        unsafe.putObject(unsafe.staticFieldBase(integrationsField), unsafe.staticFieldOffset(integrationsField),
                List.of(xaero, voxelMap));
        var coordinatorConstructor = coordinatorField.getType().getDeclaredConstructor(List.class);
        coordinatorConstructor.setAccessible(true);
        unsafe.putObject(unsafe.staticFieldBase(coordinatorField), unsafe.staticFieldOffset(coordinatorField),
                coordinatorConstructor.newInstance(List.of(xaero, voxelMap)));
        Minecraft minecraft = (Minecraft) unsafe.allocateInstance(Minecraft.class);
        Field font = Minecraft.class.getDeclaredField("font");
        font.setAccessible(true);
        font.set(minecraft, new TestFont());
        Field renderer = Minecraft.class.getDeclaredField("gameRenderer");
        renderer.setAccessible(true);
        renderer.set(minecraft, unsafe.allocateInstance(GameRenderer.class));
        setStatic(Minecraft.class, "instance", minecraft);
        var constructor = WaypointClientMod.class.getDeclaredConstructor(Minecraft.class, Path.class, Path.class);
        constructor.setAccessible(true);
        client = constructor.newInstance(null, directory, directory);
        client.changeWaypointFilesDir(directory.resolve("cached"));
        client.putWaypointList(DIMENSION, WaypointList.build("cached", 7));
    }

    @AfterEach
    void restoreState() throws IllegalAccessException {
        unsafe.putObject(unsafe.staticFieldBase(coordinatorField), unsafe.staticFieldOffset(coordinatorField),
                previousCoordinator);
        unsafe.putObject(unsafe.staticFieldBase(integrationsField), unsafe.staticFieldOffset(integrationsField),
                previousIntegrations);
        for (var entry : previousValues.entrySet()) {
            entry.getKey().set(null, entry.getValue());
        }
    }

    @Test
    void singleplayerPrivateRevisionsBelongToTheSaveEvenWithEqualWorldNamesAndServerIds() throws Exception {
        UUID account = UUID.randomUUID();
        Path first = directory.resolve("saves/one");
        Path second = directory.resolve("saves/two");
        var collections = client.collections();
        client.beginSingleplayerConnection(account, first, "World");
        collections.bindServer(directory, 42);
        applyPrivateHomes("Village");
        client.onLeaveServer();

        client.beginSingleplayerConnection(account, second, "World");
        collections.bindServer(directory, 42);
        assertTrue(collections.updateRequest(ClientWaypointSource.PRIVATE).dimensionSyncIds().isEmpty());
        applyPrivateHomes("Monument");
        client.onLeaveServer();

        client.beginSingleplayerConnection(account, first.resolve("."), "Renamed world");
        collections.bindServer(directory, 42);
        assertFalse(collections.ready(ClientWaypointSource.PRIVATE));
        applyUnchangedPrivateSnapshot();
        assertEquals(List.of("Village"), privateHomes().simpleWaypoints().stream().map(SimpleWaypoint::name).toList());
    }

    @ParameterizedTest
    @ValueSource(strings = {"disconnect", "transfer", "protocol rejection"})
    void privateVisibilityAndExpansionSurviveChangingServersWithoutAnotherUpdate(String transition) throws Exception {
        var account = UUID.randomUUID();
        var collections = client.collections();
        collections.beginConnection(account, "example:25565");
        collections.bindServer(directory, 42);
        applyPrivateHomes("Village");
        privateHomes().setShow(false);
        privateHomes().setExpand(false);

        switch (transition) {
            case "disconnect" -> {
                client.onLeaveServer();
                collections.beginConnection(account, "example:25565");
            }
            case "transfer" -> collections.bindServer(directory, 43);
            case "protocol rejection" -> collections.serverUnavailable();
        }
        collections.bindServer(directory, 42);
        applyUnchangedPrivateSnapshot();
        assertFalse(privateHomes().isShow());
        assertFalse(privateHomes().isExpand());
    }

    private void applyPrivateHomes(String name) throws Exception {
        var homes = new WaypointList("Homes", 7, List.of(new SimpleWaypoint(name, "H",
                new WaypointPos(1, 64, 1), 0, 0, true)));
        var collections = client.collections();
        long generation = collections.generation();
        assertTrue(collections.apply(new WaypointCollectionStateMessage(WaypointScope.PRIVATE, true), generation));
        assertTrue(collections.apply(WaypointData.world(WaypointScope.PRIVATE,
                List.of(new DimensionWaypointData(HOMES_DIMENSION, List.of(homes)))), generation));
    }

    private void applyUnchangedPrivateSnapshot() throws Exception {
        var collections = client.collections();
        long generation = collections.generation();
        assertTrue(collections.apply(new WaypointCollectionStateMessage(WaypointScope.PRIVATE, true), generation));
        assertTrue(collections.apply(WaypointData.updates(WaypointScope.PRIVATE, List.of()), generation));
        assertTrue(collections.ready(ClientWaypointSource.PRIVATE));
    }

    private WaypointList privateHomes() {
        return client.collections().files(ClientWaypointSource.PRIVATE).getWaypointFileManager(HOMES_DIMENSION)
                .getWaypointListByName("Homes");
    }

    @Test
    void localVisibilityAndExpansionSurviveClientRestart() throws Exception {
        var account = java.util.UUID.randomUUID();
        client.localProfiles().joinMultiplayer(account, "unsupported:25565");
        var list = WaypointList.build("local", 1);
        list.setShow(false);
        list.setExpand(false);
        client.collections().files(ClientWaypointSource.LOCAL).putWaypointList(DIMENSION, list);
        client.onShutdown();
        client.localProfiles().joinMultiplayer(account, "unsupported:25565");
        var restored = client.collections().files(ClientWaypointSource.LOCAL).getWaypointFileManager(DIMENSION).getWaypointListByName("local");
        assertFalse(restored.isShow());
        assertFalse(restored.isExpand());
    }

    @Test
    void incompatibleHandshakeAndDimensionChangesKeepLocalDurableAndOutOfServerCaches() throws Exception {
        client.collections().beginConnection(java.util.UUID.randomUUID(), "unsupported:25565");
        client.localProfiles().joinMultiplayer(java.util.UUID.randomUUID(), "unsupported:25565");
        var local = client.collections().files(ClientWaypointSource.LOCAL);
        local.putWaypointList(DIMENSION, WaypointList.build("local", 1));
        var buffer = new _959.server_waypoint.core.network.buffer.ServerHandshakeBuffer(-1, 42, false);
        client.onServerHandshake(buffer);
        assertEquals(WaypointClientMod.ClientNetworkState.INCOMPATIBLE_PROTOCOL, WaypointClientMod.getNetworkState());
        org.junit.jupiter.api.Assertions.assertTrue(client.collections().ready(ClientWaypointSource.LOCAL));
        assertSame(local, client.collections().files(ClientWaypointSource.LOCAL));
        WaypointClientMod.onDimensionChange("minecraft:the_nether");
        org.junit.jupiter.api.Assertions.assertTrue(java.nio.file.Files.exists(local.getWaypointFileManager(DIMENSION).getDimensionFile()));
        assertEquals(List.of("cached"), client.getWaypointListsByDimensionName(DIMENSION).stream().map(WaypointList::name).toList());
        assertEquals(0, xaero.rewrites);
        assertEquals(0, voxelMap.rewrites);
        client.onLeaveServer();
        assertFalse(client.collections().ready(ClientWaypointSource.LOCAL));
    }

    @Test
    void reportsOnlyTheCurrentRejectedServerProtocol() throws Exception {
        var account = java.util.UUID.randomUUID();
        client.collections().beginConnection(account, "example:25565");
        client.localProfiles().joinMultiplayer(account, "example:25565");
        long originalGeneration = client.collections().generation();
        int higher = ProtocolVersion.PROTOCOL_VERSION + 1;
        client.onServerHandshake(new ServerHandshakeBuffer(higher, 42, false), originalGeneration);
        assertEquals(higher, client.incompatibleServerProtocol());

        client.onServerHandshake(new ServerHandshakeBuffer(0, 43, false), originalGeneration);
        assertEquals(higher, client.incompatibleServerProtocol());
        client.onServerHandshake(new ServerHandshakeBuffer(0, 43, false));
        assertEquals(0, client.incompatibleServerProtocol());

        Field minecraft = WaypointClientMod.class.getDeclaredField("mc");
        minecraft.setAccessible(true);
        minecraft.set(client, Minecraft.getInstance());
        client.onServerHandshake(new ServerHandshakeBuffer(ProtocolVersion.PROTOCOL_VERSION, 44, false));
        assertNull(client.incompatibleServerProtocol());

        client.onServerHandshake(new ServerHandshakeBuffer(higher, 44, false));
        client.onLeaveServer();
        assertNull(client.incompatibleServerProtocol());
        client.onServerHandshake(new ServerHandshakeBuffer(higher, 44, false), originalGeneration);
        assertNull(client.incompatibleServerProtocol());
    }

    @Test
    void shutdownFlushesLocalWithoutHandshake() throws Exception {
        client.localProfiles().joinMultiplayer(java.util.UUID.randomUUID(), "unsupported:25565");
        var local = client.collections().files(ClientWaypointSource.LOCAL);
        local.putWaypointList(DIMENSION, WaypointList.build("local", 1));
        client.onShutdown();
        org.junit.jupiter.api.Assertions.assertTrue(java.nio.file.Files.exists(local.getWaypointFileManager(DIMENSION).getDimensionFile()));
        assertFalse(client.collections().ready(ClientWaypointSource.LOCAL));
    }

    @Test
    void privateWireTrafficNeverChangesSharedOrMapIntegrationState() throws Exception {
        client.collections().beginConnection(java.util.UUID.randomUUID(), "example:25565");
        client.collections().bindServer(directory, 42);
        long generation = client.collections().generation();
        setStatic(WaypointServerMod.class, "runsWithClient", true);
        receiveScoped(new _959.server_waypoint.core.network.message.WaypointCollectionStateMessage(
                WaypointScope.PRIVATE, true), generation);
        receiveScoped(WaypointData.world(WaypointScope.PRIVATE, List.of(new DimensionWaypointData(DIMENSION,
                List.of(WaypointList.build("private", 7))))), generation);
        assertEquals(List.of("cached"), client.getWaypointListsByDimensionName(DIMENSION).stream().map(WaypointList::name).toList());
        org.junit.jupiter.api.Assertions.assertTrue(client.collections().ready(ClientWaypointSource.PRIVATE));
        assertEquals(0, xaero.rewrites);
        assertEquals(0, voxelMap.rewrites);
        receiveScoped(new _959.server_waypoint.core.network.message.WaypointCollectionStateMessage(
                WaypointScope.PRIVATE, false), generation);
        org.junit.jupiter.api.Assertions.assertTrue(client.collections().files(ClientWaypointSource.PRIVATE).getFileManagerMap().isEmpty());
        assertEquals(1, client.getWaypointListsByDimensionName(DIMENSION).size());
        client.collections().beginConnection(java.util.UUID.randomUUID(), "other:25565");
        client.collections().bindServer(directory, 43);
        Path currentCache = client.collections().files(ClientWaypointSource.PRIVATE).getWaypointFilesDir();
        client.onServerHandshake(new _959.server_waypoint.core.network.buffer.ServerHandshakeBuffer(42, true), generation);
        assertEquals(currentCache, client.collections().files(ClientWaypointSource.PRIVATE).getWaypointFilesDir());
        receiveScoped(WaypointData.world(WaypointScope.PRIVATE, List.of(new DimensionWaypointData(DIMENSION,
                List.of(WaypointList.build("late", 8))))), generation);
        org.junit.jupiter.api.Assertions.assertTrue(client.collections().files(ClientWaypointSource.PRIVATE).getFileManagerMap().isEmpty());
    }

    private void receiveScoped(_959.server_waypoint.core.network.ChunkedMessage message, long generation) {
        for (var frame : ChunkedMessageManager.createTransfer(message, false)) client.onMessageChunk(frame, generation);
    }

    @Test
    void unchangedHandshakeCompletesWithoutAccessingXaeroStorage() throws ReflectiveOperationException {
        setStatic(ClientConfig.class, "isXaerosMinimapLoaded", true);
        assertUnchangedHandshakeCompletes();
    }

    // Xaero tests run on every target, so they tick only the map-sync step: the rest of the
    // client tick sends payloads, which Forge 1.20.1 can't do without its mod loader.
    @Test
    void xaeroReadyBeforeUnchangedHandshakeRestoresMarkers() throws ReflectiveOperationException {
        setStatic(ClientConfig.class, "isXaerosMinimapLoaded", true);
        markXaeroReady();
        receiveUpdates(List.of());
        MapModIntegrations.tickPendingSync(client);

        assertEquals(List.of("personal", "sw:cached"), xaero.markers);
        assertEquals(1, xaero.rewrites);
    }

    @Test
    void xaeroReadyAfterUnchangedHandshakeRestoresMarkersOnlyOnce() throws ReflectiveOperationException {
        setStatic(ClientConfig.class, "isXaerosMinimapLoaded", true);
        receiveUpdates(List.of());
        MapModIntegrations.tickPendingSync(client);
        assertEquals(List.of("personal", "sw:stale"), xaero.markers);
        markXaeroReady();
        MapModIntegrations.tickPendingSync(client);
        assertEquals(List.of("personal", "sw:cached"), xaero.markers);

        markXaeroReady();
        MapModIntegrations.tickPendingSync(client);
        assertEquals(1, xaero.rewrites);
    }

    @Test
    void changedHandshakeAlsoWaitsForXaeroReadiness() throws ReflectiveOperationException {
        setStatic(ClientConfig.class, "isXaerosMinimapLoaded", true);
        receiveUpdates(List.of(new DimensionWaypointData(DIMENSION, List.of(WaypointList.build("latest", 9)))));
        MapModIntegrations.tickPendingSync(client);
        assertEquals(0, xaero.rewrites);
        markXaeroReady();
        MapModIntegrations.tickPendingSync(client);
        assertEquals(List.of("personal", "sw:cached", "sw:latest"), xaero.markers);
        assertEquals(1, xaero.rewrites);
    }

    @Test
    void leavingServerClearsXaeroReadinessAndItsPendingWork() throws ReflectiveOperationException {
        setStatic(ClientConfig.class, "isXaerosMinimapLoaded", true);
        receiveUpdates(List.of());
        markXaeroReady();
        client.onLeaveServer();
        assertFalse(WaypointClientMod.isXaerosMinimapReady);
        setStatic(WaypointClientMod.class, "networkState", WaypointClientMod.ClientNetworkState.SYNC_FINISHED);
        markXaeroReady();
        MapModIntegrations.tickPendingSync(client);
        assertEquals(0, xaero.rewrites);
    }

    @Test
    void integratedUnchangedHandshakeDoesNotQueueXaero() throws ReflectiveOperationException {
        setStatic(ClientConfig.class, "isXaerosMinimapLoaded", true);
        setStatic(WaypointServerMod.class, "runsWithClient", true);
        receiveUpdates(List.of());
        markXaeroReady();
        MapModIntegrations.tickPendingSync(client);
        assertEquals(0, xaero.rewrites);
    }

    private void markXaeroReady() throws ReflectiveOperationException {
        var callback = MinimapWorldStateUpdaterMixin.class.getDeclaredMethod(
                "injectOnServerLevelId", int.class, CallbackInfo.class);
        callback.setAccessible(true);
        callback.invoke(new MinimapWorldStateUpdaterMixin(), 1, new CallbackInfo("onServerLevelId", false));
    }

    //? if voxelmap {
    @Test
    void unchangedHandshakeCompletesWithoutAccessingVoxelMapStorage() throws ReflectiveOperationException {
        setStatic(ClientConfig.class, "isVoxelMapLoaded", true);
        assertUnchangedHandshakeCompletes();
    }

    @Test
    void unchangedHandshakeRestoresVoxelMapAfterItsWorldIsReady() throws ReflectiveOperationException {
        setStatic(ClientConfig.class, "isVoxelMapLoaded", true);
        setStatic(ClientConfig.class, "isXaerosMinimapLoaded", true);
        receiveUpdates(List.of());
        client.tickChunkedMessages();
        assertEquals(List.of("personal", "sw:stale"), voxelMap.markers);

        voxelMap.ready = true;
        client.tickChunkedMessages();

        assertEquals(List.of("personal", "sw:cached"), voxelMap.markers);
        assertEquals(List.of("personal", "sw:stale"), xaero.markers);
    }

    @Test
    void leavingServerCancelsThePendingHandshakeRepair() throws ReflectiveOperationException {
        setStatic(ClientConfig.class, "isVoxelMapLoaded", true);
        receiveUpdates(List.of());
        client.onLeaveServer();
        voxelMap.ready = true;
        // Even after a later connection reaches SYNC_FINISHED, old work must not survive.
        setStatic(WaypointClientMod.class, "networkState", WaypointClientMod.ClientNetworkState.SYNC_FINISHED);
        MapModIntegrations.tickPendingSync(client);

        assertEquals(List.of("personal", "sw:stale"), voxelMap.markers);
    }

    @Test
    void unchangedIntegratedHandshakeDoesNotRebuildVoxelMap() throws ReflectiveOperationException {
        setStatic(ClientConfig.class, "isVoxelMapLoaded", true);
        setStatic(WaypointServerMod.class, "runsWithClient", true);
        voxelMap.ready = true;
        receiveUpdates(List.of());
        MapModIntegrations.tickPendingSync(client);

        assertEquals(List.of("personal", "sw:stale"), voxelMap.markers);
    }

    @Test
    void disablingAutoSyncBeforeReadinessCancelsTheHandshakeRepair() throws ReflectiveOperationException {
        setStatic(ClientConfig.class, "isVoxelMapLoaded", true);
        receiveUpdates(List.of());
        WaypointClientMod.getClientConfig().setAutoSyncToVoxelMap(false);
        client.tickChunkedMessages();
        voxelMap.ready = true;
        WaypointClientMod.getClientConfig().setAutoSyncToVoxelMap(true);
        client.tickChunkedMessages();

        assertEquals(List.of("personal", "sw:stale"), voxelMap.markers);
    }
    //?}

    @Test
    void initialUpdatesStillReplaceCachedLists() {
        receiveUpdates(List.of(new DimensionWaypointData(DIMENSION, List.of(WaypointList.build("cached", 8)))));

        assertEquals(8, client.getWaypointFileManager(DIMENSION).getWaypointListByName("cached").getSyncNum());
        assertEquals(WaypointClientMod.ClientNetworkState.SYNC_FINISHED, WaypointClientMod.getNetworkState());
    }

    @Test
    void initialUpdatesStillRemoveDeletedDimensions() {
        receiveUpdates(List.of(new DimensionWaypointData(DIMENSION, List.of())));

        assertNull(client.getWaypointFileManager(DIMENSION));
        assertEquals(WaypointClientMod.ClientNetworkState.SYNC_FINISHED, WaypointClientMod.getNetworkState());
    }

    private void assertUnchangedHandshakeCompletes() {
        var cachedManager = client.getWaypointFileManager(DIMENSION);
        var cachedList = cachedManager.getWaypointListByName("cached");
        // No map-mod session exists here: unchanged updates must finish without touching
        // their storage, even though automatic map sync is enabled.
        receiveUpdates(List.of());

        assertEquals(WaypointClientMod.ClientNetworkState.SYNC_FINISHED, WaypointClientMod.getNetworkState());
        assertSame(cachedManager, client.getWaypointFileManager(DIMENSION));
        assertSame(cachedList, client.getCurrentWaypointLists().get(0));
        assertEquals(7, cachedList.getSyncNum());
    }

    private void receiveUpdates(List<DimensionWaypointData> updates) {
        for (var frame : ChunkedMessageManager.createTransfer(WaypointData.updates(WaypointScope.SHARED, updates), false)) {
            client.onMessageChunk(frame);
        }
    }

    private void setStatic(Class<?> owner, String name, Object value) throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        if (!previousValues.containsKey(field)) {
            previousValues.put(field, field.get(null));
        }
        field.set(null, value);
    }

    private static final class MarkerStorage implements MapModIntegration {
        private final UploadTarget target;
        private final List<String> markers = new ArrayList<>(List.of("personal", "sw:stale"));
        private boolean ready;
        private int rewrites;

        private MarkerStorage(UploadTarget target) { this.target = target; }
        @Override public UploadTarget uploadTarget() { return target; }
        @Override public WaypointData collectUpload(UploadRequestBuffer request) { throw new AssertionError(); }
        @Override public boolean isInstalled() {
            return target == UploadTarget.VOXELMAP ? ClientConfig.isVoxelMapLoaded : ClientConfig.isXaerosMinimapLoaded;
        }
        @Override public boolean isEnabled(ClientConfig config) {
            return target == UploadTarget.VOXELMAP ? config.isAutoSyncToVoxelMap()
                    : config.isAutoSyncToXaerosMinimap();
        }
        @Override public boolean isReady() {
            return target == UploadTarget.VOXELMAP ? ready : WaypointClientMod.isXaerosMinimapReady;
        }
        @Override public SyncSuccess onClientWaypointSync(ClientWaypointSyncEvent event, WaypointClientMod client) {
            syncAll(client);
            return null;
        }
        @Override public void syncAll(WaypointClientMod client) {
            rewrites++;
            markers.removeIf(marker -> marker.startsWith("sw:"));
            for (String dimension : client.getDimensionNames()) {
                for (WaypointList list : client.getWaypointListsByDimensionName(dimension)) {
                    markers.add("sw:" + list.name());
                }
            }
        }
    }
}
