package _959.server_waypoint.core.network;

import _959.server_waypoint.core.collection.WaypointCollectionKey;
import _959.server_waypoint.core.collection.WaypointScope;
import _959.server_waypoint.core.logging.PlayerActionLog;
import _959.server_waypoint.command.permission.PermissionKeys;
import _959.server_waypoint.command.permission.PermissionManager;
import _959.server_waypoint.config.Config;
import _959.server_waypoint.core.WaypointFileManager;
import _959.server_waypoint.core.WaypointServerCore;
import _959.server_waypoint.core.edit.EditTarget;
import _959.server_waypoint.core.edit.EditResultStatus;
import _959.server_waypoint.core.edit.WaypointEditResult;
import _959.server_waypoint.core.edit.WaypointPatch;
import _959.server_waypoint.core.edit.PatchField;
import _959.server_waypoint.core.waypoint.WaypointList;
import _959.server_waypoint.core.waypoint.WaypointListRevision;
import _959.server_waypoint.util.NamespacedId;
import _959.server_waypoint.core.network.message.WaypointEditRequestMessage;
import _959.server_waypoint.core.network.message.WaypointEditResultMessage;
import _959.server_waypoint.core.network.message.WaypointModificationMessage;
import _959.server_waypoint.core.network.message.ClientUpdateRequestMessage;
import _959.server_waypoint.core.network.buffer.ClientHandshakeBuffer;
import _959.server_waypoint.core.network.buffer.MessageChunkBuffer;
import _959.server_waypoint.core.network.buffer.UploadChunkBuffer;
import _959.server_waypoint.core.network.buffer.UploadRequestBuffer;
import _959.server_waypoint.core.network.codec.ChunkedMessageManager;
import _959.server_waypoint.core.network.codec.ChunkedMessageManager.PreparedMessage;
import _959.server_waypoint.core.network.data.WaypointData;
import _959.server_waypoint.core.network.upload.UploadCoordinator;
import _959.server_waypoint.core.network.upload.UploadConflictPolicy;
import _959.server_waypoint.core.network.upload.UploadScope;
import _959.server_waypoint.core.network.upload.UploadTarget;
import _959.server_waypoint.core.network.upload.UploadStatus;
import _959.server_waypoint.navigation.NavigationPlatform;
import _959.server_waypoint.navigation.NavigationService;
import _959.server_waypoint.navigation.NavigationSession;
import _959.server_waypoint.navigation.NavigationSessionCodec;
import _959.server_waypoint.navigation.NavigationSnapshot;
import _959.server_waypoint.navigation.NavigationTarget;
import _959.server_waypoint.navigation.TextDisplayTransformation;
import _959.server_waypoint.core.waypoint.SimpleWaypoint;
import _959.server_waypoint.core.waypoint.WaypointModificationType;
import _959.server_waypoint.core.waypoint.WaypointPos;
import _959.server_waypoint.text.chat.ChatAssert;
import _959.server_waypoint.text.chat.ChatIcons;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class C2SPacketHandlerTest {
    @TempDir
    private Path tempDir;

    private WaypointListSyncIdentifier recreateHomeList(WaypointServerCore server) {
        String dimension = "minecraft:overworld";
        var first = server.addWaypoint(dimension, "list", new SimpleWaypoint("home", "H",
                new WaypointPos(10, 64, 10), 0, 0, true), ignored -> {});
        var cached = first.waypointList().getIdentifier();
        server.removeWaypoint(dimension, "list", "home", ignored -> {});
        server.removeWaypointList(dimension, "list", ignored -> {});
        var replacement = server.addWaypoint(dimension, "list", new SimpleWaypoint("home", "H",
                new WaypointPos(80, 64, 80), 0, 0, true), ignored -> {});
        assertEquals(first.syncNum(), replacement.syncNum());
        return cached;
    }

    @Test
    void reconnectRefreshesRecreatedListAtSameRevision() {
        var server = new WaypointServerCore(tempDir) {};
        var sender = new TestSender();
        var handler = new C2SPacketHandler<>(sender, server, new TestPermissionManager(true),
                navigationService(), uploadCoordinator(server));
        var cached = recreateHomeList(server);
        var request = new ClientUpdateRequestMessage(WaypointScope.SHARED,
                List.of(new DimensionSyncIdentifier("minecraft:overworld", List.of(cached))));
        for (var frame : frames(request)) handler.onMessageChunk("Alice", frame);

        var data = (WaypointData) sender.packets.get(0);
        assertEquals(1, data.dimensions().size());
        var replacement = data.dimensions().get(0).waypointLists().get(0);
        assertEquals(new WaypointPos(80, 64, 80), replacement.getWaypointByName("home").pos());
        var refreshed = new ClientUpdateRequestMessage(WaypointScope.SHARED,
                List.of(new DimensionSyncIdentifier("minecraft:overworld", List.of(replacement.getIdentifier()))));
        for (var frame : frames(refreshed)) handler.onMessageChunk("Alice", frame);
        assertTrue(((WaypointData) sender.packets.get(1)).dimensions().isEmpty());
    }

    @Test
    void editRejectsRecreatedListAtSameRevision() {
        var server = new WaypointServerCore(tempDir) {};
        var sender = new TestSender();
        var handler = new C2SPacketHandler<>(sender, server, new TestPermissionManager(true),
                navigationService(), uploadCoordinator(server));
        var cached = recreateHomeList(server);
        var patch = new WaypointPatch(PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(),
                PatchField.unchanged(), PatchField.unchanged(), PatchField.set(90), PatchField.unchanged(),
                PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged());
        var request = new WaypointEditRequestMessage(WaypointScope.SHARED, 17L,
                "minecraft:overworld", "list", "home", cached.revision(), patch);
        for (var frame : frames(request)) handler.onMessageChunk("Alice", frame);

        assertEquals(EditResultStatus.STALE_REVISION, sender.lastResult().status());
        var list = server.getWaypointFileManager("minecraft:overworld").getWaypointListByName("list");
        assertEquals(0, list.getWaypointByName("home").yaw());
        assertEquals(cached.revision().syncNum(), list.getSyncNum());

        var fresh = new WaypointEditRequestMessage(WaypointScope.SHARED, 18L,
                "minecraft:overworld", "list", "home", list.revision(), patch);
        for (var frame : frames(fresh)) handler.onMessageChunk("Alice", frame);
        assertEquals(EditResultStatus.SUCCESS, sender.lastResult().status());
        assertEquals(90, list.getWaypointByName("home").yaw());
    }

    @ParameterizedTest
    @ValueSource(strings = {"all", "ops", "off"})
    void sharedGuiEditAnnouncesToEligiblePlayersAfterQueueingTheUpdate(String mode) {
        List<String> events = new ArrayList<>();
        Map<String, Component> messages = new LinkedHashMap<>();
        String dimension = "test:deep_mines";
        NamespacedId bell = NamespacedId.parse("minecraft:bell");
        List<String> online = List.of("Alice", "Pat", "Sam");
        TestSender sender = new TestSender() {
            @Override
            public Iterable<String> getBroadcastPlayersFromPlayer(String player) {
                return online;
            }

            @Override
            public boolean isBroadcastOperator(String player) {
                return !player.equals("Sam");
            }

            @Override
            public Map<String, String> broadcastDimensionTypes(String player) {
                return Map.of(dimension, "minecraft:the_nether");
            }

            @Override
            public ChatIcons broadcastChatIcons() {
                UUID actorId = playerActor("Alice").playerId();
                return new ChatIcons() {
                    @Override
                    public Component playerHead(UUID id) {
                        return actorId.equals(id) ? Component.text("[head]") : null;
                    }

                    @Override
                    public Component item(NamespacedId id) {
                        return bell.equals(id) ? Component.text("[bell]") : null;
                    }
                };
            }

            @Override
            public ChunkedMessageSendResult sendPlayerPreparedChunkedMessage(String player, PreparedMessage message) {
                events.add("update " + player);
                return ChunkedMessageSendResult.DELIVERED;
            }

            @Override
            public void sendPlayerMessage(String player, Component component) {
                events.add("chat " + player);
                assertNull(messages.put(player, component));
            }
        };
        TestPermissionManager permissions = new TestPermissionManager(true);
        permissions.teleportDeniedPlayer = "Sam";
        WaypointServerCore server = new WaypointServerCore(this.tempDir) { };
        server.putWaypointList(dimension, new WaypointList("list", 1, List.of(
                new SimpleWaypoint("old", "Gate", "G", new WaypointPos(0, 64, 0), 0, 0, true, List.of(), "", bell))));
        var handler = new C2SPacketHandler<>(sender, server, permissions, navigationService(), uploadCoordinator(server));
        var patch = new WaypointPatch(PatchField.set("gate"), PatchField.unchanged(), PatchField.unchanged(),
                PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(),
                PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged());
        var request = new WaypointEditRequestMessage(WaypointScope.SHARED, 17L, dimension, "list", "old",
                server.getWaypointFileManager(dimension).getWaypointListByName("list").revision(), patch);

        Config originalConfig = WaypointServerCore.CONFIG;
        try {
            server.loadConfig(new StringReader("{\"Features\":{\"broadcastFeedback\":\"" + mode + "\"}}"));
            handler.onWaypointEditRequest("Alice", request);
        } finally {
            WaypointServerCore.CONFIG = originalConfig;
        }

        assertEquals(EditResultStatus.SUCCESS, sender.lastResult().status());
        assertEquals(List.of("update Alice", "update Pat", "update Sam"), events.subList(0, 3));
        assertEquals(switch (mode) {
            case "all" -> List.of("chat Pat", "chat Sam");
            case "ops" -> List.of("chat Pat");
            default -> List.of();
        }, events.subList(3, events.size()));
        for (var message : messages.entrySet()) {
            Component line = message.getValue();
            assertEquals("[head] Alice updated [bell] [G] Gate", ChatAssert.render(line));
            assertEquals("/wp details waypoint test:deep_mines list gate", ChatAssert.clickOf(line, "Gate"));
            assertEquals(message.getKey().equals("Pat") ? "/wp tp test:deep_mines list gate" : null,
                    ChatAssert.clickOf(line, "[G]"));
            var hover = ChatAssert.find(line, "Gate").style().hoverEvent();
            assertEquals(NamedTextColor.RED, ChatAssert.colorOf((Component) hover.value(), "Deep Mines"));
        }
    }

    @Test
    void sharedGuiEditRefreshesNavigationAndBroadcastsBeforeTheNextListCallback() {
        List<Integer> revisions = new ArrayList<>();
        String dimension = "minecraft:overworld";
        TestSender sender = new TestSender() {
            @Override
            public void broadcastChunkedMessage(Iterable<? extends String> recipients, ChunkedMessage message) {
                revisions.add(((WaypointModificationMessage) message).syncId());
            }
        };
        var waypoint = new SimpleWaypoint("waypoint", "W", new WaypointPos(0, 64, 0), 0, 0, true);
        var list = new WaypointList("list", 1, List.of(waypoint));
        var target = new NavigationTarget(WaypointCollectionKey.shared(), dimension, list, waypoint);
        UUID alice = sender.playerActor("Alice").playerId();
        var session = new NavigationSession(alice, target, Set.of(), TextDisplayTransformation.defaultValue(),
                NavigationSession.DEFAULT_WORLD_MARKER_SIZE, NavigationSession.DEFAULT_WORLD_MARKER_DISTANCE);
        var navigation = navigationService(Map.of("Alice", session));
        WaypointServerCore server = new WaypointServerCore(tempDir) {
            @Override
            public void saveWaypointFile(WaypointFileManager manager) throws IOException {
                super.saveWaypointFile(manager);
                // Queue revision 3 while the GUI edit still owns revision 2's callback turn.
                addWaypoint(dimension, "list", new SimpleWaypoint("next", "N",
                        new WaypointPos(1, 64, 1), 0, 0, true), added -> {
                    revisions.add(added.syncNum());
                    assertEquals("renamed", navigation.findSession(alice).orElseThrow().target().waypointName());
                });
            }
        };
        server.putWaypointList(dimension, list);
        assertTrue(navigation.restorePersistedSession("Alice", key -> server).successful());
        var handler = new C2SPacketHandler<>(sender, server, new TestPermissionManager(true),
                navigation, uploadCoordinator(server));
        var patch = new WaypointPatch(PatchField.set("renamed"), PatchField.unchanged(), PatchField.unchanged(),
                PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(),
                PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged());
        handler.onWaypointEditRequest("Alice", new WaypointEditRequestMessage(WaypointScope.SHARED,
                17L, dimension, "list", "waypoint", list.revision(), patch));

        assertEquals(EditResultStatus.SUCCESS, sender.lastResult().status());
        assertEquals(List.of(2, 3), revisions);
    }

    @Test
    void privateSnapshotsAndEditsResolveOnlyTheAuthenticatedOwner() throws Exception {
        TestSender sender = new TestSender();
        WaypointServerCore server = new WaypointServerCore(this.tempDir) { };
        for (String owner : List.of("Alice", "Bob")) {
            server.withCollection(_959.server_waypoint.core.collection.WaypointCollectionKey.privateFor(
                    sender.playerActor(owner).playerId()), files -> {
                files.putWaypointList("minecraft:overworld", new WaypointList("list", 1, List.of(
                        new SimpleWaypoint("waypoint", owner, "A", new WaypointPos(0, 64, 0), 0, 0, true, List.of(), ""))));
                return null;
            });
        }
        server.putWaypointList("minecraft:overworld", WaypointList.build("shared", 1));
        TestPermissionManager permissions = new TestPermissionManager(true);
        var handler = new C2SPacketHandler<>(sender, server, permissions, navigationService(), uploadCoordinator(server));
        handler.onClientUpdateRequest("Alice", new ClientUpdateRequestMessage(WaypointScope.PRIVATE, List.of()));
        WaypointData snapshot = (WaypointData) sender.packets.get(sender.packets.size() - 1);
        assertEquals(WaypointScope.PRIVATE, snapshot.scope());
        var aliceList = snapshot.dimensions().get(0).waypointLists().get(0);
        assertEquals("Alice", aliceList.getWaypointByName("waypoint").displayName());
        assertEquals(List.of("Alice", "Alice"), sender.directRecipients);
        var privateRequest = new WaypointEditRequestMessage(WaypointScope.PRIVATE, 99, "minecraft:overworld",
                "list", "waypoint", aliceList.revision(), new WaypointPatch(PatchField.unchanged(), PatchField.unchanged(),
                PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(), PatchField.set(90),
                PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged()));
        handler.onWaypointEditRequest("Alice", privateRequest);
        assertEquals(EditResultStatus.SUCCESS, sender.lastResult().status());
        assertEquals(WaypointScope.PRIVATE, sender.lastResult().scope());
        assertTrue(sender.directRecipients.stream().allMatch("Alice"::equals));
        server.withCollection(_959.server_waypoint.core.collection.WaypointCollectionKey.privateFor(
                sender.playerActor("Bob").playerId()), files -> {
            assertEquals(0, files.getWaypointFileManager("minecraft:overworld").getWaypointListByName("list")
                    .getWaypointByName("waypoint").yaw()); return null;
        });
        assertNull(server.getWaypointFileManager("minecraft:overworld").getWaypointListByName("list"));
        permissions.allowed = false;
        sender.packets.clear();
        handler.onClientUpdateRequest("Alice", new ClientUpdateRequestMessage(WaypointScope.PRIVATE, List.of()));
        assertEquals(List.of(new _959.server_waypoint.core.network.message.WaypointCollectionStateMessage(
                WaypointScope.PRIVATE, false)), sender.packets);
        handler.onWaypointEditRequest("Alice", privateRequest);
        assertEquals(EditResultStatus.PERMISSION_DENIED, sender.lastResult().status());
        sender.capable = false;
        int before = sender.packets.size();
        handler.onClientUpdateRequest("Alice", new ClientUpdateRequestMessage(WaypointScope.PRIVATE, List.of()));
        handler.onWaypointEditRequest("Alice", privateRequest);
        assertEquals(before, sender.packets.size());
    }

    @Test
    void failedPrivatePersistenceSendsNoSuccessfulResultOrDelta() throws Exception {
        TestSender sender = new TestSender();
        WaypointServerCore server = new WaypointServerCore(this.tempDir) { };
        var saved = new WaypointList("list", 1, List.of(
                new SimpleWaypoint("waypoint", "W", new WaypointPos(0, 64, 0), 0, 0, true)));
        Path file = server.withCollection(_959.server_waypoint.core.collection.WaypointCollectionKey.privateFor(
                sender.playerActor("Alice").playerId()), files -> {
            var manager = files.putWaypointList("minecraft:overworld", saved);
            return manager.getDimensionFile();
        });
        java.nio.file.Files.delete(file);
        java.nio.file.Files.createDirectory(file);
        var handler = new C2SPacketHandler<>(sender, server, new TestPermissionManager(true), navigationService(), uploadCoordinator(server));
        var patch = new WaypointPatch(PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(),
                PatchField.unchanged(), PatchField.unchanged(), PatchField.set(90), PatchField.unchanged(),
                PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged());
        handler.onWaypointEditRequest("Alice", new WaypointEditRequestMessage(WaypointScope.PRIVATE, 1,
                "minecraft:overworld", "list", "waypoint", saved.revision(), patch));
        assertEquals(EditResultStatus.PERSISTENCE_FAILED, sender.lastResult().status());
        assertEquals(1, sender.packets.size());
    }

    @Test
    void guiEditLogsActorAndPersistenceOutcome() {
        for (boolean failSave : List.of(false, true)) {
            TestSender sender = new TestSender();
            WaypointServerCore server = new WaypointServerCore(this.tempDir) {
                @Override
                public void saveWaypointFile(_959.server_waypoint.core.WaypointFileManager manager) throws java.io.IOException {
                    if (failSave) throw new java.io.IOException("simulated disk failure");
                    super.saveWaypointFile(manager);
                }
            };
            server.putWaypointList("minecraft:overworld", new WaypointList("list", 1, List.of(
                    new SimpleWaypoint("waypoint", "W", new WaypointPos(0, 64, 0), 0, 0, true))));
            var handler = new C2SPacketHandler<>(sender, server, new TestPermissionManager(true),
                    navigationService(), uploadCoordinator(server));
            var patch = new WaypointPatch(PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(),
                    PatchField.unchanged(), PatchField.unchanged(), PatchField.set(90), PatchField.unchanged(),
                    PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged());
            org.slf4j.impl.StaticLoggerBinder.clear();
            handler.onWaypointEditRequest("player", new WaypointEditRequestMessage(WaypointScope.SHARED, 17L, "minecraft:overworld",
                    "list", "waypoint",
                    server.getWaypointFileManager("minecraft:overworld").getWaypointListByName("list").revision(), patch));
            var events = org.slf4j.impl.StaticLoggerBinder.events().stream()
                    .filter(e -> e.startsWith("server_waypoint.actions ")).toList();
            assertEquals(1, events.size());
            assertTrue(events.get(0).contains("player_id=" + UUID.nameUUIDFromBytes("player".getBytes(java.nio.charset.StandardCharsets.UTF_8))));
            assertTrue(events.get(0).contains("via=gui"));
            assertTrue(events.get(0).contains("outcome=" + (failSave ? "save_failed" : "success")));
        }
        org.slf4j.impl.StaticLoggerBinder.clear();
    }

    @Test
    void remoteSynchronizationRequiresCompatibleHandshakeAndCurrentPermission() {
        TestSender sender = new TestSender();
        WaypointServerCore server = new WaypointServerCore(this.tempDir) { };
        var handler = new C2SPacketHandler<>(sender, server, new TestPermissionManager(false),
                navigationService(), uploadCoordinator(server));
        var request = new _959.server_waypoint.core.network.message.RemoteCatalogRequestMessage(UUID.randomUUID());
        handler.onClientHandshake("player", new ClientHandshakeBuffer(_959.server_waypoint.ProtocolVersion.PROTOCOL_VERSION - 1));
        int before = sender.packets.size();
        handler.onRemoteCatalogRequest("player", request);
        assertEquals(before, sender.packets.size());
        handler.onClientHandshake("player", new ClientHandshakeBuffer(_959.server_waypoint.ProtocolVersion.PROTOCOL_VERSION));
        handler.onRemoteCatalogRequest("player", request);
        var response = (_959.server_waypoint.core.network.message.RemoteCatalogMessage) sender.packets.get(sender.packets.size() - 1);
        assertEquals(_959.server_waypoint.crossserver.RemoteCatalogState.UNAUTHORIZED, response.state());
        assertTrue(response.servers().isEmpty());
        before = sender.packets.size(); handler.onRemoteCatalogRequest("player", request);
        assertEquals(before, sender.packets.size());
        assertTrue(server.getFileManagerMap().isEmpty());
    }

    @Test
    void editPermissionDenialDoesNotResolveOrMutateTheTarget() {
        TestSender sender = new TestSender();
        WaypointServerCore server = new WaypointServerCore(this.tempDir) {
        };
        C2SPacketHandler<String, String, String> handler = new C2SPacketHandler<>(
                sender,
                server,
                new TestPermissionManager(false),
                navigationService(),
                uploadCoordinator(server)
        );

        handler.onWaypointEditRequest("player", request());

        assertEquals(EditResultStatus.PERMISSION_DENIED, sender.lastResult().status());
        assertNull(server.getWaypointFileManager("minecraft:overworld"));
    }

    @Test
    void editPacketsRejectUnknownIconsWithoutMutatingOrBroadcasting() {
        TestSender sender = new TestSender();
        WaypointServerCore server = new WaypointServerCore(this.tempDir) { };
        server.putWaypointList("minecraft:overworld", new WaypointList("list", 1, List.of(
                new SimpleWaypoint("waypoint", "W", new WaypointPos(0, 64, 0), 0, 0, true, List.of(), ""))));
        var handler = new C2SPacketHandler<>(sender, server, new TestPermissionManager(true),
                navigationService(), uploadCoordinator(server));
        for (String icon : List.of("minecraft:missing_item", "minecraft:air", "mod:missing_item", "voxelmap:missing_icon")) {
            var patch = new WaypointPatch(PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(),
                    PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(),
                    PatchField.unchanged(), PatchField.unchanged(), PatchField.set(NamespacedId.parse(icon)));
            var request = new WaypointEditRequestMessage(WaypointScope.SHARED, 17L, "minecraft:overworld", "list", "waypoint",
                    server.getWaypointFileManager("minecraft:overworld").getWaypointListByName("list").revision(), patch);
            for (MessageChunkBuffer frame : frames(request)) {
                handler.onMessageChunk("player", frame);
            }
            assertEquals(EditResultStatus.INVALID_VALUE, sender.lastResult().status());
            var list = server.getWaypointFileManager("minecraft:overworld").getWaypointListByName("list");
            assertEquals(1, list.getSyncNum());
            assertNull(list.getWaypointByName("waypoint").icon());
            assertTrue(sender.packets.stream().noneMatch(WaypointModificationMessage.class::isInstance));
        }
    }

    @Test
    void malformedRequestFailureReturnsStructuredStatus() {
        TestSender sender = new TestSender();
        WaypointServerCore server = new WaypointServerCore(this.tempDir) {
            @Override
            public WaypointEditResult updateWaypoint(
                    EditTarget target,
                    WaypointListRevision expectedRevision,
                    WaypointPatch patch,
                    Consumer<WaypointEditResult> preCommitAction,
                    Consumer<WaypointEditResult> resultAction
            ) {
                throw new IllegalArgumentException("malformed target");
            }
        };
        C2SPacketHandler<String, String, String> handler = new C2SPacketHandler<>(
                sender,
                server,
                new TestPermissionManager(true),
                navigationService(),
                uploadCoordinator(server)
        );

        handler.onWaypointEditRequest("player", request());

        assertEquals(EditResultStatus.MALFORMED_REQUEST, sender.lastResult().status());
        assertEquals(17L, sender.lastResult().requestId());
    }

    @Test
    void encodingFailureReturnsStructuredStatusWithoutEscapingTheBoundary() {
        TestSender sender = new TestSender();
        WaypointServerCore server = new WaypointServerCore(this.tempDir) {
            @Override
            public WaypointEditResult updateWaypoint(
                    EditTarget target,
                    WaypointListRevision expectedRevision,
                    WaypointPatch patch,
                    Consumer<WaypointEditResult> preCommitAction,
                    Consumer<WaypointEditResult> resultAction
            ) {
                throw new MessageEncodingException("simulated encoding failure");
            }
        };
        C2SPacketHandler<String, String, String> handler = new C2SPacketHandler<>(
                sender,
                server,
                new TestPermissionManager(true),
                navigationService(),
                uploadCoordinator(server)
        );

        handler.onWaypointEditRequest("player", request());

        assertEquals(EditResultStatus.ENCODING_FAILED, sender.lastResult().status());
        assertEquals(17L, sender.lastResult().requestId());
    }

    @Test
    void oneBroadcastFailureDoesNotStopLaterRecipients() {
        FailingBroadcastSender sender = new FailingBroadcastSender();
        WaypointModificationMessage modification = new WaypointModificationMessage(
                WaypointScope.SHARED, "minecraft:overworld",
                "list",
                "list",
                "waypoint",
                new SimpleWaypoint(
                        "waypoint",
                        "W",
                        new WaypointPos(0, 64, 0),
                        0,
                        0,
                        false
                ),
                WaypointModificationType.ADD,
                WaypointListRevision.fresh(2)
        );

        sender.broadcastChunkedMessage(sender.getBroadcastPlayers("source"), modification);

        assertEquals(List.of("first", "second"), sender.attemptedRecipients);
        assertEquals(1, sender.prepareCalls);
    }

    @Test
    void generalChunksRequireACompatibleHandshake() {
        TestSender sender = new TestSender();
        sender.capable = false;
        C2SPacketHandler<String, String, String> handler = handler(sender);

        for (MessageChunkBuffer frame : frames(new ClientUpdateRequestMessage(WaypointScope.SHARED, List.of()))) {
            handler.onMessageChunk("player", frame);
        }

        assertEquals(0, sender.receivedChunks);
        assertTrue(sender.packets.isEmpty());
    }

    @Test
    void protocolNineCandidateCannotRetainChunkCapability() {
        TestSender sender = new TestSender();
        C2SPacketHandler<String, String, String> handler = handler(sender);
        handler.onClientHandshake("player", new ClientHandshakeBuffer());
        assertTrue(sender.capable);

        handler.onClientHandshake("player", new ClientHandshakeBuffer(9));
        assertFalse(sender.capable);
        for (MessageChunkBuffer frame : frames(new ClientUpdateRequestMessage(WaypointScope.SHARED, List.of()))) {
            handler.onMessageChunk("player", frame);
        }
        assertEquals(0, sender.receivedChunks);
    }

    @Test
    void handshakeCapabilityIsClearedOnDisconnect() {
        TestSender sender = new TestSender();
        sender.capable = false;
        C2SPacketHandler<String, String, String> handler = handler(sender);

        handler.onClientHandshake("player", new ClientHandshakeBuffer());
        assertTrue(sender.capable);

        handler.onDisconnect("player");
        assertFalse(sender.capable);
    }

    @Test
    void outboundChunkedMessagesAreRejectedUntilHandshake() {
        TestSender sender = new TestSender();
        sender.capable = false;

        ChunkedMessageSendResult result = sender.sendPlayerChunkedMessage(
                "player",
                new ClientUpdateRequestMessage(WaypointScope.SHARED, List.of())
        );

        assertEquals(ChunkedMessageSendResult.UNSUPPORTED, result);
        assertTrue(sender.packets.isEmpty());
    }

    @Test
    void generalChannelRejectsClientboundMessageTypesBeforeReassembly() {
        TestSender sender = new TestSender();
        C2SPacketHandler<String, String, String> handler = handler(sender);
        MessageChunkBuffer frame = MessageChunkBuffer.chunk(
                UUID.randomUUID(),
                ChunkedMessageRegistry.WAYPOINT_EDIT_RESULT.id(),
                0,
                1,
                false,
                1,
                0,
                new byte[]{0}
        );

        handler.onMessageChunk("player", frame);

        assertEquals(0, sender.receivedChunks);
        assertTrue(sender.packets.isEmpty());
    }

    @Test
    void updateRequestRejectsDuplicateDimensionsBeforeServerQueries() {
        TestSender sender = new TestSender();
        C2SPacketHandler<String, String, String> handler = handler(sender);
        ClientUpdateRequestMessage request = new ClientUpdateRequestMessage(WaypointScope.SHARED, List.of(
                new DimensionSyncIdentifier("minecraft:overworld", List.of()),
                new DimensionSyncIdentifier("minecraft:overworld", List.of())
        ));

        for (MessageChunkBuffer frame : frames(request)) {
            handler.onMessageChunk("player", frame);
        }

        assertEquals(1, sender.receivedChunks);
        assertTrue(sender.packets.isEmpty());
    }

    @Test
    void malformedGeneralTransferDoesNotEmitAutomaticSnapshot() {
        TestSender sender = new TestSender();
        C2SPacketHandler<String, String, String> handler = handler(sender);
        MessageChunkBuffer original = frames(new ClientUpdateRequestMessage(WaypointScope.SHARED, List.of())).get(0);
        MessageChunkBuffer badChecksum = MessageChunkBuffer.chunk(
                original.transferId(),
                original.messageTypeId(),
                original.sequence(),
                original.chunkCount(),
                original.compressed(),
                original.uncompressedSize(),
                original.checksum() + 1,
                original.data()
        );

        handler.onMessageChunk("player", badChecksum);

        assertEquals(1, sender.receivedChunks);
        assertTrue(sender.packets.isEmpty());
    }

    @Test
    void uploadTransportBindsExactPlayerRequestAndFirstTransfer() {
        TestSender sender = new TestSender();
        HandlerFixture fixture = handlerFixture(sender);
        UploadRequestBuffer request = beginUpload(fixture.coordinator(), "player");
        UUID firstTransfer = UUID.randomUUID();
        UUID secondTransfer = UUID.randomUUID();

        fixture.handler().onUploadChunk(
                "player",
                new UploadChunkBuffer(request.requestId(), partialUploadFrame(firstTransfer))
        );
        fixture.handler().onUploadChunk(
                "other",
                new UploadChunkBuffer(request.requestId(), partialUploadFrame(firstTransfer))
        );
        fixture.handler().onUploadChunk(
                "player",
                new UploadChunkBuffer(request.requestId(), partialUploadFrame(secondTransfer))
        );
        fixture.handler().onUploadTransportFailure(uploadFailure("player", secondTransfer));

        assertTrue(fixture.coordinator().acceptsUploadChunk("player", request.requestId()));

        fixture.handler().onUploadTransportFailure(uploadFailure("player", firstTransfer));
        assertFalse(fixture.coordinator().acceptsUploadChunk("player", request.requestId()));
    }

    @Test
    void staleUploadFailureCannotCancelReplacementSession() {
        TestSender sender = new TestSender();
        HandlerFixture fixture = handlerFixture(sender);
        UploadRequestBuffer oldRequest = beginUpload(fixture.coordinator(), "old-player");
        UUID oldTransfer = UUID.randomUUID();
        fixture.handler().onUploadChunk(
                "old-player",
                new UploadChunkBuffer(oldRequest.requestId(), partialUploadFrame(oldTransfer))
        );
        fixture.handler().onDisconnect("old-player");
        sender.capable = true;

        UploadRequestBuffer replacement = beginUpload(fixture.coordinator(), "new-player");
        UUID replacementTransfer = UUID.randomUUID();
        fixture.handler().onUploadChunk(
                "new-player",
                new UploadChunkBuffer(replacement.requestId(), partialUploadFrame(replacementTransfer))
        );
        fixture.handler().onUploadTransportFailure(uploadFailure("old-player", oldTransfer));

        assertTrue(fixture.coordinator().acceptsUploadChunk("new-player", replacement.requestId()));
        fixture.handler().onUploadTransportFailure(uploadFailure("new-player", replacementTransfer));
    }

    @Test
    void matchingMalformedTransferClearsTransportAndCoordinator() {
        TestSender sender = new TestSender();
        HandlerFixture fixture = handlerFixture(sender);
        UploadRequestBuffer request = beginUpload(fixture.coordinator(), "player");
        UUID transferId = UUID.randomUUID();
        fixture.handler().onUploadChunk(
                "player",
                new UploadChunkBuffer(request.requestId(), partialUploadFrame(transferId))
        );

        fixture.handler().onUploadChunk(
                "player",
                new UploadChunkBuffer(request.requestId(), conflictingUploadFrame(transferId))
        );

        assertFalse(fixture.coordinator().acceptsUploadChunk("player", request.requestId()));
        beginUpload(fixture.coordinator(), "other");
        fixture.handler().resetSession();
    }

    @Test
    void successfulUploadClearsMatchingTransportSession() {
        TestSender sender = new TestSender();
        HandlerFixture fixture = handlerFixture(sender);
        UploadRequestBuffer first = beginUpload(fixture.coordinator(), "first");
        sendCompletedUpload(fixture.handler(), "first", first);

        UploadRequestBuffer second = beginUpload(fixture.coordinator(), "second");
        sendCompletedUpload(fixture.handler(), "second", second);

        assertFalse(fixture.coordinator().acceptsUploadChunk("second", second.requestId()));
    }

    @Test
    void disconnectAndResetClearDedicatedUploadTransport() {
        TestSender sender = new TestSender();
        HandlerFixture fixture = handlerFixture(sender);
        UploadRequestBuffer disconnected = beginUpload(fixture.coordinator(), "first");
        fixture.handler().onUploadChunk(
                "first",
                new UploadChunkBuffer(disconnected.requestId(), partialUploadFrame(UUID.randomUUID()))
        );

        fixture.handler().onDisconnect("first");
        sender.capable = true;
        UploadRequestBuffer replacement = beginUpload(fixture.coordinator(), "second");
        fixture.handler().onUploadChunk(
                "second",
                new UploadChunkBuffer(replacement.requestId(), partialUploadFrame(UUID.randomUUID()))
        );

        fixture.handler().resetSession();
        UploadRequestBuffer afterReset = beginUpload(fixture.coordinator(), "second");
        sendCompletedUpload(fixture.handler(), "second", afterReset);
        assertFalse(fixture.coordinator().acceptsUploadChunk("second", afterReset.requestId()));
    }

    private C2SPacketHandler<String, String, String> handler(TestSender sender) {
        return this.handlerFixture(sender).handler();
    }

    private HandlerFixture handlerFixture(TestSender sender) {
        WaypointServerCore server = new WaypointServerCore(this.tempDir) {
        };
        UploadCoordinator<String> coordinator = uploadCoordinator(server);
        return new HandlerFixture(new C2SPacketHandler<>(
                sender,
                server,
                new TestPermissionManager(true),
                navigationService(),
                coordinator
        ), coordinator);
    }

    private static List<MessageChunkBuffer> frames(ChunkedMessage message) {
        return ChunkedMessageManager.prepare(message, false).frames();
    }

    private static UploadRequestBuffer beginUpload(
            UploadCoordinator<String> coordinator,
            String player
    ) {
        UploadCoordinator.BeginResult result = coordinator.begin(
                player,
                UploadTarget.XAERO,
                UploadScope.DIMENSION,
                UploadConflictPolicy.LOCAL,
                false,
                List.of("minecraft:overworld"),
                null,
                null
        , new PlayerActionLog.Actor(null, "TestSender"));
        assertEquals(UploadCoordinator.BeginStatus.STARTED, result.status());
        return result.request();
    }

    private static MessageChunkBuffer partialUploadFrame(UUID transferId) {
        return MessageChunkBuffer.chunk(
                transferId,
                ChunkedMessageRegistry.WAYPOINT_DATA.id(),
                0,
                2,
                false,
                ChunkedMessageManager.MAX_CHUNK_DATA_SIZE + 1,
                0,
                new byte[ChunkedMessageManager.MAX_CHUNK_DATA_SIZE]
        );
    }

    private static MessageChunkBuffer conflictingUploadFrame(UUID transferId) {
        return MessageChunkBuffer.chunk(
                transferId,
                ChunkedMessageRegistry.WAYPOINT_DATA.id(),
                1,
                2,
                false,
                ChunkedMessageManager.MAX_CHUNK_DATA_SIZE + 1,
                1,
                new byte[]{0}
        );
    }

    private static ChunkedMessageManager.ReceiveFailure<String> uploadFailure(
            String player,
            UUID transferId
    ) {
        return new ChunkedMessageManager.ReceiveFailure<>(
                player,
                ChunkedMessageRegistry.WAYPOINT_DATA.id(),
                ChunkedMessageManager.FailureReason.MALFORMED,
                Optional.of(transferId)
        );
    }

    private static void sendCompletedUpload(
            C2SPacketHandler<String, String, String> handler,
            String player,
            UploadRequestBuffer request
    ) {
        WaypointData data = WaypointData.upload(
                WaypointScope.SHARED, request.requestId(),
                UploadStatus.XAERO_NOT_READY,
                List.of()
        );
        for (MessageChunkBuffer frame : frames(data)) {
            handler.onUploadChunk(player, new UploadChunkBuffer(request.requestId(), frame));
        }
    }

    private static WaypointEditRequestMessage request() {
        return new WaypointEditRequestMessage(
                WaypointScope.SHARED, 17L,
                "minecraft:overworld",
                "list",
                "waypoint",
                WaypointListRevision.fresh(1),
                WaypointPatch.empty()
        );
    }

    private static NavigationService<String> navigationService() {
        return navigationService(Map.of());
    }

    private static NavigationService<String> navigationService(Map<String, NavigationSession> saved) {
        return new NavigationService<>(new NavigationPlatform<>() {
            @Override
            public UUID playerUuid(String player) {
                return UUID.nameUUIDFromBytes(player.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }

            @Override
            public void executePlayer(UUID playerUuid, Consumer<String> action) {
                saved.keySet().stream().filter(player -> playerUuid(player).equals(playerUuid)).findFirst().ifPresent(action);
            }

            @Override
            public Optional<String> loadPersistedSession(String player) {
                return Optional.ofNullable(saved.get(player)).map(NavigationSessionCodec::encode);
            }

            @Override
            public NavigationSnapshot snapshot(String player, NavigationTarget target) {
                return NavigationSnapshot.wrongDimension();
            }
        }, List.of());
    }

    private static UploadCoordinator<String> uploadCoordinator(WaypointServerCore server) {
        return new UploadCoordinator<>(
                server,
                (player, message) -> {
                },
                packet -> {
                },
                player -> true,
                player -> true,
                navigationService(),
                player -> new PlayerActionLog.Actor(UUID.nameUUIDFromBytes(player.getBytes(java.nio.charset.StandardCharsets.UTF_8)), player)
        );
    }

    private static final class TestPermissionManager extends PermissionManager<String, String, String> {
        private boolean allowed;
        private String teleportDeniedPlayer;

        private TestPermissionManager(boolean allowed) {
            super(new TestPermissionKeys());
            this.allowed = allowed;
        }

        @Override
        public boolean hasPermission(String source, PermissionKeys<String>.PermissionKey key, int defaultLevel) {
            return this.allowed;
        }

        @Override
        public boolean checkPlayerPermission(String player, PermissionKeys<String>.PermissionKey key, int defaultLevel) {
            return this.allowed && (key != this.keys.tp() || !player.equals(this.teleportDeniedPlayer));
        }
    }

    private static final class TestPermissionKeys extends PermissionKeys<String> {
        @Override
        protected PermissionKey createPrivatePermissionKey(String action) {
            return new PermissionKey("server_waypoint.command.private." + action);
        }

        @Override
        protected PermissionKey createAddPermissionKey() {
            return new PermissionKey("add");
        }

        @Override
        protected PermissionKey createEditPermissionKey() {
            return new PermissionKey("edit");
        }

        @Override
        protected PermissionKey createRemovePermissionKey() {
            return new PermissionKey("remove");
        }

        @Override
        protected PermissionKey createNavigatePermissionKey() {
            return new PermissionKey("navigate");
        }

        @Override
        protected PermissionKey createTpPermissionKey() {
            return new PermissionKey("tp");
        }

        @Override
        protected PermissionKey createReloadPermissionKey() {
            return new PermissionKey("reload");
        }

        @Override
        protected PermissionKey createUploadPermissionKey() {
            return new PermissionKey("upload");
        }

        @Override
        protected PermissionKey createUploadDeletePermissionKey() {
            return new PermissionKey("upload.delete");
        }

        @Override
        protected PermissionKey createRemoteListPermissionKey() {
            return new PermissionKey("remote.list");
        }

        @Override
        protected PermissionKey createRemoteTpPermissionKey() {
            return new PermissionKey("remote.tp");
        }
    }

    private record HandlerFixture(
            C2SPacketHandler<String, String, String> handler,
            UploadCoordinator<String> coordinator
    ) {
    }

    private static class TestSender implements PlatformMessageSender<String, String> {
        private final List<NetworkMessage> packets = new ArrayList<>();
        private final List<String> directRecipients = new ArrayList<>();
        private boolean capable = true;
        private int receivedChunks;

        private WaypointEditResultMessage lastResult() {
            return (WaypointEditResultMessage) this.packets.get(this.packets.size() - 1);
        }

        @Override
        public void sendMessage(String source, Component component) {
        }

        @Override
        public void sendPlayerMessage(String player, Component component) {
        }

        @Override
        public void sendError(String source, Component component) {
        }

        @Override
        public boolean isPlainTextReceiver(String source) {
            return false;
        }

        @Override
        public void sendPacket(String source, SinglePacketMessage message) {
            this.packets.add(message);
        }

        @Override
        public void sendPlayerPacket(String player, SinglePacketMessage message) {
            this.packets.add(message);
        }

        @Override
        public void broadcastPacket(SinglePacketMessage message) {
        }

        @Override
        public ChunkedMessageDelivery sendChunkedMessage(
                String source,
                ChunkedMessage message
        ) {
            this.packets.add(message);
            return ChunkedMessageDelivery.queued(CompletableFuture.completedFuture(
                    ChunkedMessageSendResult.DELIVERED
            ));
        }

        @Override
        public ChunkedMessageSendResult sendPlayerChunkedMessage(String player, ChunkedMessage message) {
            return this.sendPlayerChunkedMessageTracked(player, message).admissionResult();
        }

        @Override
        public ChunkedMessageDelivery sendPlayerChunkedMessageTracked(
                String player,
                ChunkedMessage message
        ) {
            if (!this.capable) {
                return PlatformMessageSender.super.sendPlayerChunkedMessageTracked(
                        player,
                        message
                );
            }
            this.packets.add(message);
            this.directRecipients.add(player);
            return ChunkedMessageDelivery.queued(CompletableFuture.completedFuture(
                    ChunkedMessageSendResult.DELIVERED
            ));
        }

        @Override
        public ChunkedMessageDelivery sendPlayerChunkedMessageTracked(String player, ChunkedMessage message,
                java.util.function.BooleanSupplier readable) {
            return readable.getAsBoolean() ? this.sendPlayerChunkedMessageTracked(player, message)
                    : ChunkedMessageDelivery.rejected(ChunkedMessageSendResult.UNSUPPORTED);
        }

        @Override
        public void setChunkedMessageCapable(String player, boolean capable) {
            this.capable = capable;
        }

        @Override
        public boolean canSendChunkedMessage(String player) {
            return this.capable;
        }

        @Override
        public void disconnectChunkedMessages(String player) {
            this.capable = false;
            PlatformMessageSender.super.disconnectChunkedMessages(player);
        }

        @Override
        public boolean receiveChunkedMessage(
                String player,
                MessageChunkBuffer packet,
                ChunkedMessageManager.ReceiveLimits limits,
                Consumer<ChunkedMessage> handler
        ) {
            this.receivedChunks++;
            return PlatformMessageSender.super.receiveChunkedMessage(
                    player,
                    packet,
                    limits,
                    handler
            );
        }

        @Override
        public Iterable<? extends String> getBroadcastPlayers(String source) {
            return List.of(source);
        }

        @Override
        public PlayerActionLog.Actor playerActor(String player) {
            return new PlayerActionLog.Actor(UUID.nameUUIDFromBytes(player.getBytes(java.nio.charset.StandardCharsets.UTF_8)), player);
        }

        @Override
        public PlayerActionLog.Actor commandSenderActor(String source) {
            return new PlayerActionLog.Actor(null, source);
        }

        @Override
        public Component getSenderName(String source) {
            return Component.text(source);
        }
    }

    private static final class FailingBroadcastSender extends TestSender {
        private final List<String> attemptedRecipients = new ArrayList<>();
        private int prepareCalls;

        @Override
        public PreparedMessage prepareChunkedMessage(ChunkedMessage message) {
            this.prepareCalls++;
            return super.prepareChunkedMessage(message);
        }

        @Override
        public Iterable<? extends String> getBroadcastPlayers(String source) {
            return List.of("first", "second");
        }

        @Override
        public ChunkedMessageSendResult sendPlayerPreparedChunkedMessage(
                String player,
                PreparedMessage message
        ) {
            this.attemptedRecipients.add(player);
            return player.equals("first")
                    ? ChunkedMessageSendResult.PEER_BUSY
                    : ChunkedMessageSendResult.QUEUED;
        }
    }
}
