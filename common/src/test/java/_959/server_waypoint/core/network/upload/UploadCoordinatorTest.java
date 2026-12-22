package _959.server_waypoint.core.network.upload;

import _959.server_waypoint.core.collection.WaypointScope;
import _959.server_waypoint.core.collection.WaypointCollectionKey;
import _959.server_waypoint.config.Config;
import _959.server_waypoint.core.logging.PlayerActionLog;
import _959.server_waypoint.core.WaypointFileManager;
import _959.server_waypoint.core.WaypointFilesManagerCore;
import _959.server_waypoint.core.WaypointServerCore;
import _959.server_waypoint.core.network.MessageEncodingException;
import _959.server_waypoint.core.network.codec.ChunkedMessageManager;
import _959.server_waypoint.core.network.buffer.UploadRequestBuffer;
import _959.server_waypoint.core.network.data.DimensionWaypointData;
import _959.server_waypoint.core.network.data.WaypointData;
import _959.server_waypoint.core.waypoint.SimpleWaypoint;
import _959.server_waypoint.core.waypoint.WaypointList;
import _959.server_waypoint.core.waypoint.WaypointPos;
import _959.server_waypoint.util.NamespacedId;
import _959.server_waypoint.navigation.NavigationPlatform;
import _959.server_waypoint.navigation.NavigationMethod;
import _959.server_waypoint.navigation.NavigationMethodHandler;
import _959.server_waypoint.navigation.NavigationResult;
import _959.server_waypoint.navigation.NavigationService;
import _959.server_waypoint.navigation.NavigationSession;
import _959.server_waypoint.navigation.NavigationSnapshot;
import _959.server_waypoint.navigation.NavigationTarget;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UploadCoordinatorTest {
    @Test
    void removingAPlatformRejectsItsPendingResponseWithoutChangingWaypoints() {
        Config originalConfig = WaypointServerCore.CONFIG;
        WaypointServerCore server = server();
        UploadCoordinator<String> coordinator = coordinator(server);
        var request = begin(coordinator, "player").request();

        try {
            server.loadConfig(new StringReader("""
                    {"Features":{"waypointUploadPlatforms":["voxelmap"]}}
                    """));
            assertFalse(coordinator.acceptsUploadChunk("player", request.requestId()));
            coordinator.onUpload("player", uploadData(request, "minecraft:overworld", "imported", List.of(waypoint("home", 0))));

            assertNull(server.getWaypointFileManager("minecraft:overworld"));
            assertTrue(coordinator.tryBeginEditRequest());
            coordinator.finishEditRequest();
            assertNull(begin(coordinator, "another player").request());
        } finally {
            WaypointServerCore.CONFIG = originalConfig;
        }
    }

    @Test
    void tickReportsTheCancelledRequestAndReleasesEditAdmission() {
        Config originalConfig = WaypointServerCore.CONFIG;
        WaypointServerCore server = server();
        UploadCoordinator<String> coordinator = coordinator(server);
        var request = begin(coordinator, "player").request();

        try {
            server.loadConfig(new StringReader("""
                    {"Features":{"waypointUploadPlatforms":[]}}
                    """));

            assertEquals(Optional.of(request.requestId()), coordinator.tick());
            assertTrue(coordinator.tryBeginEditRequest());
            coordinator.finishEditRequest();
        } finally {
            WaypointServerCore.CONFIG = originalConfig;
        }
    }

    @Test
    void uploadAuditSummarizesChangesWithTheRequestAndPlayerIdentity() {
        UploadCoordinator<String> coordinator = coordinator(server());
        org.slf4j.impl.StaticLoggerBinder.clear();
        var request = coordinator.begin("player", UploadTarget.XAERO, UploadScope.WORLD,
                UploadConflictPolicy.LOCAL, false, List.of("minecraft:overworld"), null, null, new PlayerActionLog.Actor(null, "TestSender")).request();
        coordinator.onUpload("player", WaypointData.upload(WaypointScope.SHARED, request.requestId(), UploadStatus.SUCCESS,
                List.of(new DimensionWaypointData("minecraft:overworld",
                        List.of(new WaypointList("list", 1, List.of(waypoint("home", 0), waypoint("mine", 1))))))));
        var events = org.slf4j.impl.StaticLoggerBinder.events().stream()
                .filter(e -> e.startsWith("server_waypoint.actions ")).toList();
        assertEquals(2, events.size(), "one request and one summary, not an event per uploaded waypoint");
        assertTrue(events.get(0).contains("outcome=requested"));
        assertTrue(events.get(1).contains("outcome=success"));
        assertTrue(events.get(1).contains("added=2"));
        assertTrue(events.get(1).contains("player_id=" + UUID.nameUUIDFromBytes("player".getBytes(StandardCharsets.UTF_8))));
        assertTrue(events.get(1).contains("request=" + request.requestId()));
        assertTrue(events.get(0).contains("sender=TestSender sender_id=non-player"));
        assertTrue(events.get(1).contains("sender=TestSender sender_id=non-player"));
        org.slf4j.impl.StaticLoggerBinder.clear();
    }

    @Test
    void mergePreservesExistingIconUnlessNativeUploadSelectsOne() {
        SimpleWaypoint server = new SimpleWaypoint("home", "home", "H", new WaypointPos(1, 2, 3),
                0xFFFFFF, 0, true, List.of(), "", NamespacedId.parse("minecraft:diamond"));
        SimpleWaypoint xaero = new SimpleWaypoint("home", "H", new WaypointPos(1, 2, 3),
                0xFFFFFF, 0, true);
        SimpleWaypoint voxelmap = new SimpleWaypoint("home", "home", "H", new WaypointPos(1, 2, 3),
                0xFFFFFF, 0, true, List.of(), "", NamespacedId.parse("voxelmap:star"));

        assertEquals(server.icon(), UploadCoordinator.mergeXaeroProperties(server, xaero).icon());
        assertEquals(voxelmap.icon(), UploadCoordinator.mergeXaeroProperties(server, voxelmap).icon());
        assertFalse(UploadCoordinator.hasSameXaeroProperties(server, voxelmap));
    }
    @TempDir
    private Path tempDir;

    @Test
    void oneGlobalLeaseRejectsOtherClientsUntilReleased() {
        UploadCoordinator<String> coordinator = coordinator(server());
        UploadCoordinator.BeginResult first = coordinator.begin(
                "first",
                UploadTarget.XAERO,
                UploadScope.DIMENSION,
                UploadConflictPolicy.LOCAL,
                false,
                List.of("minecraft:overworld"),
                null,
                null
        , new PlayerActionLog.Actor(null, "TestSender"));

        UploadCoordinator.BeginResult second = coordinator.begin(
                "second",
                UploadTarget.XAERO,
                UploadScope.DIMENSION,
                UploadConflictPolicy.LOCAL,
                false,
                List.of("minecraft:overworld"),
                null,
                null
        , new PlayerActionLog.Actor(null, "TestSender"));

        assertEquals(UploadCoordinator.BeginStatus.STARTED, first.status());
        assertEquals(UploadCoordinator.BeginStatus.BUSY, second.status());
        assertTrue(!coordinator.tryBeginEditRequest());
        assertTrue(coordinator.acceptsUploadChunk("first", first.request().requestId()));
        assertTrue(!coordinator.acceptsUploadChunk("second", first.request().requestId()));

        coordinator.onDisconnect("first");
        UploadCoordinator.BeginResult afterRelease = coordinator.begin(
                "second",
                UploadTarget.XAERO,
                UploadScope.DIMENSION,
                UploadConflictPolicy.LOCAL,
                false,
                List.of("minecraft:overworld"),
                null,
                null
        , new PlayerActionLog.Actor(null, "TestSender"));
        assertEquals(UploadCoordinator.BeginStatus.STARTED, afterRelease.status());
        coordinator.onDisconnect("second");
    }

    @Test
    void pairingReturnsBusyWhileAnEditIsAlreadyAdmitted() {
        UploadCoordinator<String> coordinator = coordinator(server());
        assertTrue(coordinator.tryBeginEditRequest());

        UploadCoordinator.BeginResult blocked = coordinator.begin(
                "player",
                UploadTarget.XAERO,
                UploadScope.DIMENSION,
                UploadConflictPolicy.LOCAL,
                false,
                List.of("minecraft:overworld"),
                null,
                null
        , new PlayerActionLog.Actor(null, "TestSender"));
        assertEquals(UploadCoordinator.BeginStatus.BUSY, blocked.status());

        coordinator.finishEditRequest();
        UploadCoordinator.BeginResult started = coordinator.begin(
                "player",
                UploadTarget.XAERO,
                UploadScope.DIMENSION,
                UploadConflictPolicy.LOCAL,
                false,
                List.of("minecraft:overworld"),
                null,
                null
        , new PlayerActionLog.Actor(null, "TestSender"));
        assertEquals(UploadCoordinator.BeginStatus.STARTED, started.status());
        coordinator.onDisconnect("player");
    }

    @Test
    void leaseIsReservedWhileRevisionCaptureIsBlocked() throws Exception {
        CountDownLatch captureEntered = new CountDownLatch(1);
        CountDownLatch releaseCapture = new CountDownLatch(1);
        WaypointServerCore server = new WaypointServerCore(this.tempDir) {
            @Override
            public DimensionRevision captureDimensionRevision(String dimensionName) {
                captureEntered.countDown();
                await(releaseCapture);
                return super.captureDimensionRevision(dimensionName);
            }
        };
        UploadCoordinator<String> coordinator = coordinator(server);
        AtomicReference<UploadCoordinator.BeginResult> result = new AtomicReference<>();
        Thread beginThread = new Thread(() -> result.set(begin(coordinator, "first")));

        beginThread.start();
        assertTrue(captureEntered.await(5, TimeUnit.SECONDS));
        assertEquals(UploadCoordinator.BeginStatus.BUSY, begin(coordinator, "second").status());

        releaseCapture.countDown();
        beginThread.join(5_000L);
        assertEquals(UploadCoordinator.BeginStatus.STARTED, result.get().status());
        coordinator.onDisconnect("first");
    }

    @Test
    void revisionCaptureFailureReleasesExactReservation() {
        java.util.concurrent.atomic.AtomicBoolean failCapture =
                new java.util.concurrent.atomic.AtomicBoolean(true);
        WaypointServerCore server = new WaypointServerCore(this.tempDir) {
            @Override
            public DimensionRevision captureDimensionRevision(String dimensionName) {
                if (failCapture.getAndSet(false)) {
                    throw new IllegalStateException("capture failed");
                }
                return super.captureDimensionRevision(dimensionName);
            }
        };
        UploadCoordinator<String> coordinator = coordinator(server);

        assertThrows(IllegalStateException.class, () -> begin(coordinator, "first"));
        assertEquals(UploadCoordinator.BeginStatus.STARTED, begin(coordinator, "second").status());
        coordinator.onDisconnect("second");
    }

    @Test
    void cancellationRequiresExactPlayerAndRequestAndCannotCancelReplacement() {
        UploadCoordinator<String> coordinator = coordinator(server());
        UploadCoordinator.BeginResult first = begin(coordinator, "first");

        assertFalse(coordinator.cancel("second", first.request().requestId(), "wrong player"));
        assertFalse(coordinator.cancel("first", UUID.randomUUID(), "wrong request"));
        assertTrue(coordinator.acceptsUploadChunk("first", first.request().requestId()));
        assertTrue(coordinator.cancel("first", first.request().requestId(), "matching cancellation"));

        UploadCoordinator.BeginResult replacement = begin(coordinator, "second");
        assertEquals(UploadCoordinator.BeginStatus.STARTED, replacement.status());
        assertFalse(coordinator.cancel("first", first.request().requestId(), "stale cancellation"));
        assertTrue(coordinator.acceptsUploadChunk("second", replacement.request().requestId()));
        coordinator.onDisconnect("second");
    }

    @Test
    void expiryAndDisconnectCannotInterruptApplyingUpload() throws Exception {
        MutableClock clock = new MutableClock(Instant.EPOCH);
        CountDownLatch applying = new CountDownLatch(1);
        CountDownLatch releaseApplication = new CountDownLatch(1);
        Predicate<String> permissionChecker = player -> {
            applying.countDown();
            await(releaseApplication);
            return true;
        };
        UploadCoordinator<String> coordinator = coordinator(
                server(),
                navigationService(),
                clock,
                Duration.ofSeconds(30),
                Duration.ofSeconds(5),
                permissionChecker
        );
        UploadCoordinator.BeginResult request = begin(coordinator, "first");
        Thread uploadThread = new Thread(() -> coordinator.onUpload(
                "first",
                WaypointData.upload(WaypointScope.SHARED, request.request().requestId(), UploadStatus.XAERO_NOT_READY, List.of())
        ));

        uploadThread.start();
        assertTrue(applying.await(5, TimeUnit.SECONDS));
        clock.advance(Duration.ofSeconds(31));
        coordinator.tick();
        coordinator.onDisconnect("first");
        assertEquals(UploadCoordinator.BeginStatus.BUSY, begin(coordinator, "second").status());

        releaseApplication.countDown();
        uploadThread.join(5_000L);
        assertEquals(UploadCoordinator.BeginStatus.STARTED, begin(coordinator, "second").status());
        coordinator.onDisconnect("second");
    }

    @Test
    void disconnectOnlyAffectsMatchingPlayer() {
        UploadCoordinator<String> coordinator = coordinator(server());
        UploadCoordinator.BeginResult request = begin(coordinator, "first");

        coordinator.onDisconnect("second");

        assertTrue(coordinator.acceptsUploadChunk("first", request.request().requestId()));
        coordinator.onDisconnect("first");
    }

    @Test
    void tickExpiresReceivingRequestAndReleasesLease() {
        MutableClock clock = new MutableClock(Instant.EPOCH);
        UploadCoordinator<String> coordinator = coordinator(
                server(),
                navigationService(),
                clock,
                Duration.ofSeconds(30),
                Duration.ofSeconds(5),
                player -> true
        );
        UploadCoordinator.BeginResult expired = begin(coordinator, "first");

        clock.advance(Duration.ofSeconds(30));
        assertEquals(Optional.of(expired.request().requestId()), coordinator.tick());

        assertFalse(coordinator.acceptsUploadChunk("first", expired.request().requestId()));
        assertEquals(UploadCoordinator.BeginStatus.STARTED, begin(coordinator, "second").status());
        coordinator.onDisconnect("second");
    }

    @Test
    void cooldownBlocksOnlyTerminatingPlayerAndExpires() {
        MutableClock clock = new MutableClock(Instant.EPOCH);
        UploadCoordinator<String> coordinator = coordinator(
                server(),
                navigationService(),
                clock,
                Duration.ofSeconds(30),
                Duration.ofSeconds(5),
                player -> true
        );
        UploadCoordinator.BeginResult first = begin(coordinator, "first");
        coordinator.onDisconnect("first");

        UploadCoordinator.BeginResult cooldown = begin(coordinator, "first");
        assertEquals(UploadCoordinator.BeginStatus.COOLDOWN, cooldown.status());
        assertEquals(Duration.ofSeconds(5), cooldown.cooldownRemaining());
        UploadCoordinator.BeginResult otherPlayer = begin(coordinator, "second");
        assertEquals(UploadCoordinator.BeginStatus.STARTED, otherPlayer.status());
        coordinator.onDisconnect("second");

        clock.advance(Duration.ofSeconds(5));
        coordinator.tick();
        assertEquals(UploadCoordinator.BeginStatus.STARTED, begin(coordinator, "first").status());
        coordinator.onDisconnect("first");
    }

    @Test
    void sessionResetClearsActiveRequestAndCooldowns() {
        UploadCoordinator<String> coordinator = coordinator(server());
        UploadCoordinator.BeginResult request = begin(coordinator, "first");
        coordinator.onDisconnect("first");
        assertEquals(UploadCoordinator.BeginStatus.COOLDOWN, begin(coordinator, "first").status());

        coordinator.resetSession();

        assertFalse(coordinator.acceptsUploadChunk("first", request.request().requestId()));
        assertEquals(UploadCoordinator.BeginStatus.STARTED, begin(coordinator, "first").status());
        coordinator.resetSession();
    }

    @Test
    void coordinatorDoesNotOwnAnExpiryExecutor() {
        assertTrue(Arrays.stream(UploadCoordinator.class.getDeclaredFields())
                .noneMatch(field -> ScheduledExecutorService.class.isAssignableFrom(field.getType())));
    }

    @Test
    void beginIncludesRequestedUploadTarget() {
        UploadCoordinator<String> coordinator = coordinator(server());

        UploadCoordinator.BeginResult result = coordinator.begin(
                "player",
                UploadTarget.VOXELMAP,
                UploadScope.DIMENSION,
                UploadConflictPolicy.SERVER,
                false,
                List.of("minecraft:overworld"),
                null,
                null
        , new PlayerActionLog.Actor(null, "TestSender"));

        assertEquals(UploadTarget.VOXELMAP, result.request().target());
        coordinator.onDisconnect("player");
    }

    @Test
    void deleteMissingRequiresLocalConflictPolicyOnTheServer() {
        UploadCoordinator<String> coordinator = coordinator(server());

        assertThrows(IllegalArgumentException.class, () -> coordinator.begin(
                "player",
                UploadTarget.XAERO,
                UploadScope.DIMENSION,
                UploadConflictPolicy.SERVER,
                true,
                List.of("minecraft:overworld"),
                null,
                null
        , new PlayerActionLog.Actor(null, "TestSender")));
    }

    @Test
    void sameXaeroPropertiesIgnoreServerOnlyMetadata() {
        SimpleWaypoint server = new SimpleWaypoint(
                "home", "Main Home", "H", new WaypointPos(10, 64, -20), 0x55AAFF, 90, false,
                List.of("base", "safe"), "The main storage base"
        );
        SimpleWaypoint uploaded = new SimpleWaypoint(
                "home", "H", new WaypointPos(10, 64, -20), 0x55AAFF, 90, false
        );

        assertTrue(UploadCoordinator.hasSameXaeroProperties(server, uploaded));
    }

    @Test
    void mergeXaeroPropertiesPreservesServerOnlyMetadata() {
        SimpleWaypoint server = new SimpleWaypoint(
                "home", "Main Home", "H", new WaypointPos(10, 64, -20), 0x55AAFF, 90, false,
                List.of("base", "safe"), "The main storage base"
        );
        SimpleWaypoint uploaded = new SimpleWaypoint(
                "home", "MH", new WaypointPos(42, 70, 7), 0xFFAA00, -45, true
        );

        SimpleWaypoint merged = UploadCoordinator.mergeXaeroProperties(server, uploaded);

        assertEquals(uploaded.name(), merged.name());
        assertEquals(uploaded.initials(), merged.initials());
        assertEquals(uploaded.pos(), merged.pos());
        assertEquals(uploaded.rgb(), merged.rgb());
        assertEquals(uploaded.yaw(), merged.yaw());
        assertEquals(uploaded.global(), merged.global());
        assertEquals(server.displayName(), merged.displayName());
        assertEquals(server.keywords(), merged.keywords());
        assertEquals(server.description(), merged.description());
    }

    @Test
    void newWaypointAcceptsEmptyIdentifiersAndDropsServerOnlyClientFields() {
        WaypointServerCore server = server();
        UploadCoordinator<String> coordinator = coordinator(server);
        UploadRequestBuffer request = coordinator.begin(
                "player",
                UploadTarget.XAERO,
                UploadScope.WAYPOINT,
                UploadConflictPolicy.LOCAL,
                false,
                List.of("minecraft:overworld"),
                "",
                ""
        , new PlayerActionLog.Actor(null, "TestSender")).request();
        SimpleWaypoint clientWaypoint = new SimpleWaypoint(
                "",
                "Injected display name",
                "",
                new WaypointPos(1, 64, 2),
                0x123456,
                90,
                false,
                List.of("injected"),
                "Injected description"
        );

        coordinator.onUpload(
                "player",
                uploadData(request, "minecraft:overworld", "", List.of(clientWaypoint))
        );

        WaypointFileManager fileManager = server.getWaypointFileManager("minecraft:overworld");
        assertNotNull(fileManager);
        WaypointList list = fileManager.getWaypointListByName("");
        assertNotNull(list);
        SimpleWaypoint stored = list.getWaypointByName("");
        assertNotNull(stored);
        assertEquals("", stored.displayName());
        assertEquals(List.of(), stored.keywords());
        assertEquals("", stored.description());
    }

    @Test
    void invalidClientColorIsNotAdded() {
        WaypointServerCore server = server();
        UploadCoordinator<String> coordinator = coordinator(server);
        UploadRequestBuffer request = coordinator.begin(
                "player",
                UploadTarget.XAERO,
                UploadScope.LIST,
                UploadConflictPolicy.LOCAL,
                false,
                List.of("minecraft:overworld"),
                "list",
                null
        , new PlayerActionLog.Actor(null, "TestSender")).request();

        coordinator.onUpload(
                "player",
                uploadData(request, "minecraft:overworld", "list", List.of(new SimpleWaypoint(
                        "bad",
                        "B",
                        new WaypointPos(0, 64, 0),
                        0x1000000,
                        0,
                        false
                )))
        );

        WaypointFileManager fileManager = server.getWaypointFileManager("minecraft:overworld");
        assertNotNull(fileManager);
        assertNull(fileManager.getWaypointListByName("list"));
    }

    @Test
    void disconnectDiscardsPendingUpload() {
        WaypointServerCore server = server();
        UploadCoordinator<String> coordinator = coordinator(server);
        UploadRequestBuffer request = coordinator.begin(
                "player",
                UploadTarget.XAERO,
                UploadScope.LIST,
                UploadConflictPolicy.LOCAL,
                false,
                List.of("minecraft:overworld"),
                "list",
                null
        , new PlayerActionLog.Actor(null, "TestSender")).request();

        coordinator.onDisconnect("player");
        coordinator.onUpload(
                "player",
                uploadData(request, "minecraft:overworld", "list", List.of(waypoint("ignored", 0)))
        );

        assertNull(server.getWaypointFileManager("minecraft:overworld"));
    }

    @Test
    void destructiveUploadRejectsRecreatedListAtSameRevision() {
        var server = server();
        String dimension = "minecraft:overworld";
        var first = server.addWaypoint(dimension, "list", waypoint("original", 0), ignored -> {});
        var coordinator = coordinator(server);
        var request = coordinator.begin("player", UploadTarget.XAERO, UploadScope.DIMENSION,
                UploadConflictPolicy.LOCAL, true, List.of(dimension), null, null,
                new PlayerActionLog.Actor(null, "TestSender")).request();
        server.removeWaypoint(dimension, "list", "original", ignored -> {});
        server.removeWaypointList(dimension, "list", ignored -> {});
        var replacement = server.addWaypoint(dimension, "list", waypoint("replacement", 1), ignored -> {});
        assertEquals(first.syncNum(), replacement.syncNum());

        org.slf4j.impl.StaticLoggerBinder.clear();
        coordinator.onUpload("player", uploadData(request, dimension, "list", List.of(waypoint("original", 0))));

        assertTrue(org.slf4j.impl.StaticLoggerBinder.events().stream()
                .anyMatch(event -> event.contains("request=" + request.requestId()) && event.contains("stale_dimensions=1")));
        var list = server.getWaypointFileManager(dimension).getWaypointListByName("list");
        assertNotNull(list.getWaypointByName("replacement"));
        assertNull(list.getWaypointByName("original"));
        assertEquals(replacement.syncNum(), list.getSyncNum());
    }

    @Test
    void destructiveUploadRejectsDimensionChangedAfterRequestBegan() {
        WaypointServerCore server = server();
        server.addWaypoint(
                "minecraft:overworld",
                "list",
                waypoint("base", 0),
                ignored -> {
                }
        );
        UploadCoordinator<String> coordinator = coordinator(server);
        UploadRequestBuffer request = coordinator.begin(
                "player",
                UploadTarget.XAERO,
                UploadScope.DIMENSION,
                UploadConflictPolicy.LOCAL,
                true,
                List.of("minecraft:overworld"),
                null,
                null
        , new PlayerActionLog.Actor(null, "TestSender")).request();
        server.addWaypoint(
                "minecraft:overworld",
                "list",
                waypoint("late", 1),
                ignored -> {
                }
        );

        coordinator.onUpload(
                "player",
                uploadData(request, "minecraft:overworld", "list", List.of(waypoint("base", 0)))
        );

        WaypointList list = server.getWaypointFileManager("minecraft:overworld")
                .getWaypointListByName("list");
        assertNotNull(list);
        assertNotNull(list.getWaypointByName("base"));
        assertNotNull(list.getWaypointByName("late"));
    }

    @Test
    void forceLocalReplacementRefreshesActiveNavigationTarget() {
        WaypointServerCore server = server();
        SimpleWaypoint original = waypoint("target", 0);
        server.addWaypoint(
                "minecraft:overworld",
                "list",
                original,
                ignored -> {
                }
        );
        NavigationService<String> navigationService = activeNavigationService();
        WaypointList originalList = server.getWaypointFileManager("minecraft:overworld")
                .getWaypointListByName("list");
        navigationService.navigate(
                "player",
                new NavigationTarget(WaypointCollectionKey.shared(), "minecraft:overworld", originalList, original)
        );
        UploadCoordinator<String> coordinator = coordinator(server, navigationService);
        UploadRequestBuffer request = coordinator.begin(
                "player",
                UploadTarget.XAERO,
                UploadScope.WAYPOINT,
                UploadConflictPolicy.LOCAL,
                false,
                List.of("minecraft:overworld"),
                "list",
                "target"
        , new PlayerActionLog.Actor(null, "TestSender")).request();

        coordinator.onUpload(
                "player",
                uploadData(request, "minecraft:overworld", "list", List.of(waypoint("target", 25)))
        );

        NavigationTarget refreshed = navigationService.findSession(playerUuid())
                .orElseThrow()
                .target();
        assertEquals(new WaypointPos(25, 64, 0), refreshed.position());
    }

    private WaypointServerCore server() {
        return new WaypointServerCore(this.tempDir) {
        };
    }

    @Test
    void oversizedCombinedBroadcastRollsBackOnlyTheDimensionThatExceedsTheLimit() {
        WaypointServerCore server = server();
        List<String> dimensions = List.of("minecraft:overworld", "minecraft:the_nether");
        String description = "x".repeat(33 * 1_024 * 1_024);
        for (String dimension : dimensions) {
            server.addWaypoint(dimension, "list", new SimpleWaypoint(
                    "target", "T", new WaypointPos(0, 64, 0), 0x00FF00, 0, false,
                    List.of(), description
            ), ignored -> { });
        }
        List<WaypointData> broadcasts = new ArrayList<>();
        List<String> feedback = new ArrayList<>();
        UploadCoordinator<String> coordinator = new UploadCoordinator<>(
                server,
                (player, message) -> feedback.add(firstKey(message)),
                update -> {
                    ChunkedMessageManager.validateEncodable(update);
                    broadcasts.add(update);
                },
                player -> true, player -> true, navigationService(), player -> new PlayerActionLog.Actor(playerUuid(), player)
        );
        UploadRequestBuffer request = coordinator.begin(
                "player", UploadTarget.XAERO, UploadScope.WORLD, UploadConflictPolicy.LOCAL,
                false, dimensions, null, null
        , new PlayerActionLog.Actor(null, "TestSender")).request();
        coordinator.onUpload("player", WaypointData.upload(
                WaypointScope.SHARED, request.requestId(), UploadStatus.SUCCESS,
                dimensions.stream().map(dimension -> new DimensionWaypointData(
                        dimension, List.of(new WaypointList("list", WaypointList.SERVER_N, List.of(waypoint("target", 25))))
                )).toList()
        ));

        assertEquals(25, server.getWaypointFileManager("minecraft:overworld")
                .getWaypointListByName("list").getWaypointByName("target").x());
        assertEquals(0, server.getWaypointFileManager("minecraft:the_nether")
                .getWaypointListByName("list").getWaypointByName("target").x());
        assertEquals(1, broadcasts.size());
        assertEquals(List.of("minecraft:overworld"), broadcasts.get(0).dimensions()
                .stream().map(DimensionWaypointData::dimensionName).toList());
        assertTrue(feedback.contains("wp.error.encoding"));
        assertTrue(feedback.contains("wp.upload.partial"));
        assertFalse(feedback.contains("wp.upload.done"));
    }

    @Test
    void laterEncodingFailurePublishesCommittedDimensionAndRefreshesNavigation() {
        assertLaterDimensionFailurePublishesCommittedResult(
                new MessageEncodingException("Injected second-dimension encoding failure")
        );
    }

    @Test
    void laterMutationFailurePublishesCommittedDimensionAndRefreshesNavigation() {
        assertLaterDimensionFailurePublishesCommittedResult(
                new IllegalStateException("Injected second-dimension mutation failure")
        );
    }

    private void assertLaterDimensionFailurePublishesCommittedResult(RuntimeException failure) {
        org.slf4j.impl.StaticLoggerBinder.clear();
        WaypointServerCore server = new WaypointServerCore(this.tempDir) {
            @Override
            public <T> WaypointFilesManagerCore.RevisionedDimensionMutationResult<T> applyDimensionMutationIfRevision(
                    String dimensionName,
                    WaypointFilesManagerCore.DimensionRevision expectedRevision,
                    Function<WaypointFileManager.AtomicMutation, T> action
            ) {
                if (dimensionName.equals("minecraft:the_nether")) {
                    throw failure;
                }
                return super.applyDimensionMutationIfRevision(dimensionName, expectedRevision, action);
            }
        };
        SimpleWaypoint original = waypoint("target", 0);
        server.addWaypoint("minecraft:overworld", "list", original, ignored -> { });
        NavigationService<String> navigation = activeNavigationService();
        navigation.navigate("player", new NavigationTarget(
                WaypointCollectionKey.shared(),
                "minecraft:overworld",
                server.getWaypointFileManager("minecraft:overworld").getWaypointListByName("list"),
                original
        ));
        List<WaypointData> broadcasts = new ArrayList<>();
        List<String> feedback = new ArrayList<>();
        UploadCoordinator<String> coordinator = new UploadCoordinator<>(
                server,
                (player, message) -> feedback.add(firstKey(message)),
                broadcasts::add,
                player -> true,
                player -> true,
                navigation,
                player -> new PlayerActionLog.Actor(playerUuid(), player)
        );
        UploadRequestBuffer request = coordinator.begin(
                "player", UploadTarget.XAERO, UploadScope.WORLD, UploadConflictPolicy.LOCAL, false,
                List.of("minecraft:overworld", "minecraft:the_nether"), null, null
        , new PlayerActionLog.Actor(null, "TestSender")).request();
        coordinator.onUpload("player", WaypointData.upload(
                WaypointScope.SHARED, request.requestId(), UploadStatus.SUCCESS,
                request.dimensionNames().stream().map(dimension -> new DimensionWaypointData(
                        dimension, List.of(new WaypointList("list", WaypointList.SERVER_N, List.of(waypoint("target", 25))))
                )).toList()
        ));

        var audit = org.slf4j.impl.StaticLoggerBinder.events().stream()
                .filter(e -> e.contains("action=upload") && e.contains("outcome=partial")).toList();
        assertEquals(1, audit.size());
        assertTrue(audit.get(0).contains("replaced=1"));

        assertEquals(25, server.getWaypointFileManager("minecraft:overworld")
                .getWaypointListByName("list").getWaypointByName("target").x());
        assertEquals(1, broadcasts.size());
        assertEquals("minecraft:overworld", broadcasts.get(0).dimensions().get(0).dimensionName());
        assertEquals(25, broadcasts.get(0).dimensions().get(0).waypointLists().get(0)
                .getWaypointByName("target").x());
        assertEquals(25, navigation.findSession(playerUuid()).orElseThrow().target().position().x());
        assertTrue(feedback.contains("wp.upload.partial"));
        assertFalse(feedback.contains("wp.upload.done"));
        assertNull(server.getWaypointFileManager("minecraft:the_nether"));
        assertTrue(coordinator.tryBeginEditRequest());
        coordinator.finishEditRequest();
    }

    /** The first wp. translation key of a message, depth first: its result or error line. */
    private static String firstKey(net.kyori.adventure.text.Component message) {
        if (message instanceof net.kyori.adventure.text.TranslatableComponent translatable
                && translatable.key().startsWith("wp.")) {
            return translatable.key();
        }
        for (net.kyori.adventure.text.Component child : message.children()) {
            String key = firstKey(child);
            if (!key.isEmpty()) {
                return key;
            }
        }
        return "";
    }

    private static SimpleWaypoint waypoint(String name, int x) {
        return new SimpleWaypoint(name, name, new WaypointPos(x, 64, 0), 0x00FF00, 0, false);
    }

    private static WaypointData uploadData(
            UploadRequestBuffer request,
            String dimensionName,
            String listName,
            List<SimpleWaypoint> waypoints
    ) {
        return WaypointData.upload(
                WaypointScope.SHARED, request.requestId(),
                UploadStatus.SUCCESS,
                List.of(new DimensionWaypointData(
                        dimensionName,
                        List.of(new WaypointList(listName, WaypointList.SERVER_N, waypoints))
                ))
        );
    }

    private static UploadCoordinator<String> coordinator(WaypointServerCore server) {
        return coordinator(server, navigationService());
    }

    private static UploadCoordinator<String> coordinator(
            WaypointServerCore server,
            NavigationService<String> navigationService
    ) {
        return coordinator(
                server,
                navigationService,
                Clock.systemUTC(),
                Duration.ofSeconds(30),
                Duration.ofSeconds(5),
                player -> true
        );
    }

    private static UploadCoordinator<String> coordinator(
            WaypointServerCore server,
            NavigationService<String> navigationService,
            Clock clock,
            Duration requestTimeout,
            Duration cooldown,
            Predicate<String> permissionChecker
    ) {
        return new UploadCoordinator<>(
                server,
                (player, message) -> {
                },
                packet -> {
                },
                permissionChecker,
                player -> true,
                navigationService,
                player -> new PlayerActionLog.Actor(UUID.nameUUIDFromBytes(player.getBytes(StandardCharsets.UTF_8)), player),
                clock,
                requestTimeout,
                cooldown
        );
    }

    private static UploadCoordinator.BeginResult begin(
            UploadCoordinator<String> coordinator,
            String player
    ) {
        return coordinator.begin(
                player,
                UploadTarget.XAERO,
                UploadScope.DIMENSION,
                UploadConflictPolicy.LOCAL,
                false,
                List.of("minecraft:overworld"),
                null,
                null
        , new PlayerActionLog.Actor(null, "TestSender"));
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting for test latch");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for test latch", exception);
        }
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        private void advance(Duration duration) {
            this.instant = this.instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return this.instant;
        }
    }

    private static NavigationService<String> navigationService() {
        return new NavigationService<>(new NavigationPlatform<>() {
            @Override
            public UUID playerUuid(String player) {
                return UploadCoordinatorTest.playerUuid();
            }

            @Override
            public void executePlayer(UUID playerUuid, Consumer<String> action) {
            }

            @Override
            public NavigationSnapshot snapshot(String player, NavigationTarget target) {
                return NavigationSnapshot.wrongDimension();
            }
        }, List.of());
    }

    private static NavigationService<String> activeNavigationService() {
        NavigationPlatform<String> platform = new NavigationPlatform<>() {
            @Override
            public UUID playerUuid(String player) {
                return UploadCoordinatorTest.playerUuid();
            }

            @Override
            public void executePlayer(UUID playerUuid, Consumer<String> action) {
                action.accept("player");
            }

            @Override
            public NavigationSnapshot snapshot(String player, NavigationTarget target) {
                return NavigationSnapshot.wrongDimension();
            }
        };
        NavigationMethodHandler<String> handler = new NavigationMethodHandler<>() {
            @Override
            public NavigationMethod method() {
                return NavigationMethod.ACTIONBAR;
            }

            @Override
            public NavigationResult enable(
                    String player,
                    NavigationSession session,
                    NavigationSnapshot snapshot
            ) {
                return NavigationResult.success();
            }

            @Override
            public void update(
                    String player,
                    NavigationSession session,
                    NavigationSnapshot snapshot
            ) {
            }

            @Override
            public void disable(String player, NavigationSession session) {
            }
        };
        return new NavigationService<>(
                platform,
                List.of(handler),
                Set.of(NavigationMethod.ACTIONBAR)
        );
    }

    private static UUID playerUuid() {
        return UUID.nameUUIDFromBytes("player".getBytes(StandardCharsets.UTF_8));
    }
}
