package _959.server_waypoint.command;

import _959.server_waypoint.command.CoreWaypointCommandListTest.TestMessageSender;
import _959.server_waypoint.command.CoreWaypointCommandListTest.TestSource;
import _959.server_waypoint.command.CoreWaypointCommandListTest.TestWaypointCommand;
import _959.server_waypoint.command.permission.PermissionManager;
import _959.server_waypoint.command.permission.PermissionKeys;
import _959.server_waypoint.command.permission.PermissionStringKeys;
import _959.server_waypoint.config.Config;
import _959.server_waypoint.crossserver.CatalogExportPolicy;
import _959.server_waypoint.crossserver.RemoteCatalogSnapshot;
import _959.server_waypoint.crossserver.RemoteCatalogState;
import _959.server_waypoint.crossserver.RemoteListSnapshot;
import _959.server_waypoint.crossserver.RemoteRevision;
import _959.server_waypoint.crossserver.RemoteServerId;
import _959.server_waypoint.crossserver.RemoteWaypointSnapshot;
import _959.server_waypoint.crossserver.catalog.CatalogCacheLimits;
import _959.server_waypoint.crossserver.catalog.CatalogIndex;
import _959.server_waypoint.crossserver.catalog.CatalogReceiver;
import _959.server_waypoint.crossserver.catalog.RemoteCatalogStore;
import _959.server_waypoint.crossserver.handoff.RemoteTeleportInitiator;
import _959.server_waypoint.crossserver.protocol.ApplicationCodec;
import _959.server_waypoint.crossserver.protocol.ApplicationEnvelope;
import _959.server_waypoint.crossserver.protocol.ApplicationMessage;
import _959.server_waypoint.crossserver.protocol.ProtocolLimits;
import _959.server_waypoint.crossserver.transport.TcpChannel;
import _959.server_waypoint.crossserver.transport.TransportMode;
import _959.server_waypoint.dialog.RemoteBrowser;
import _959.server_waypoint.dialog.WaypointDialogs;
import _959.server_waypoint.dialog.WaypointDraft.Field;
import _959.server_waypoint.dialog.WaypointDialogs.Action;
import _959.server_waypoint.text.chat.ChatAssert;
import _959.server_waypoint.text.chat.ChatIcons;
import _959.server_waypoint.util.NamespacedId;
import _959.server_waypoint.core.WaypointServerCore;
import _959.server_waypoint.core.collection.WaypointCollectionKey;
import _959.server_waypoint.core.logging.PlayerActionLog;
import _959.server_waypoint.core.network.message.WaypointModificationMessage;
import _959.server_waypoint.core.network.upload.UploadConflictPolicy;
import _959.server_waypoint.core.network.upload.UploadCoordinator;
import _959.server_waypoint.core.network.upload.UploadScope;
import _959.server_waypoint.core.network.upload.UploadTarget;
import _959.server_waypoint.core.waypoint.SimpleWaypoint;
import _959.server_waypoint.core.waypoint.WaypointList;
import _959.server_waypoint.core.waypoint.WaypointPos;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import _959.server_waypoint.navigation.*;
import com.google.gson.Gson;

import static org.junit.jupiter.api.Assertions.*;

class CoreWaypointCommandPrivateTest {
    private static final NamespacedId DIAMOND = NamespacedId.parse("minecraft:diamond");
    private static final ChatIcons SPRITES = new ChatIcons() {
        @Override public Component item(NamespacedId id) {
            return DIAMOND.equals(id) ? Component.text("diamond-sprite") : null;
        }
    };
    private ChatIcons icons = ChatIcons.NONE;
    @TempDir Path root;
    private final UUID alice = UUID.randomUUID();
    private final UUID bob = UUID.randomUUID();
    private final TestSource source = new TestSource("overworld", new WaypointPos(10, 64, 20));
    private final Map<String, Boolean> grants = new HashMap<>();
    private final Map<String, Integer> permissionChecks = new HashMap<>();
    private final List<Component> messages = new ArrayList<>();
    private final List<Component> errors = new ArrayList<>();
    private final List<Runnable> queued = new ArrayList<>();
    private UUID executor;
    private boolean queue;
    private boolean reopenDuringDimensionLookup;
    private Config previous;
    private WaypointServerCore server;
    private CommandDispatcher<TestSource> dispatcher;
    private NavigationService<Object> navigation;
    private final List<RemoteTeleportInitiator.Selection> requests = new ArrayList<>();
    private final CatalogIndex index = new CatalogIndex(CatalogCacheLimits.DEFAULT);
    private final RemoteServerId remote = new RemoteServerId("survival");
    private int teleports;
    private CompletableFuture<Boolean> arrival = CompletableFuture.completedFuture(true);
    private WaypointPos destination;
    private int heading;
    private String arrivalDimension;
    private final Map<Object, WaypointDialogs.Screen> screens = new HashMap<>();
    private WaypointDialogs<Object> dialogs;
    private UploadCoordinator<Object> uploads;
    private final List<_959.server_waypoint.core.network.WaypointScopedMessage> privateUpdates = new ArrayList<>();
    private final List<Object> privateRecipients = new ArrayList<>();
    private final List<WaypointModificationMessage> sharedUpdates = new ArrayList<>();
    private final List<Component> bobChat = new ArrayList<>();

    @BeforeEach void setUp() {
        previous = WaypointServerCore.CONFIG;
        WaypointServerCore.CONFIG = new Config();
        server = new WaypointServerCore(root) {
            @Override protected boolean isRegisteredIconItem(_959.server_waypoint.util.NamespacedId icon) {
                return icon.toString().equals("minecraft:diamond");
            }
        };
        executor = alice;
        var sender = new TestMessageSender() {
            @Override public void sendMessage(TestSource s, Component message) {
                assertSame(source, s, "Preserve the platform's executing-source and commander feedback routing");
                messages.add(message);
            }
            @Override public void sendError(TestSource s, Component message) { errors.add(message); }
            @Override public void sendPlayerMessage(Object player, Component message) {
                if (bob.equals(player)) bobChat.add(message);
                messages.add(message);
            }
            @Override public Iterable<?> getBroadcastPlayers(TestSource s) { return List.of(alice, bob); }
            @Override public PlayerActionLog.Actor playerActor(Object player) {
                return new PlayerActionLog.Actor((UUID) player, "same-name");
            }
            @Override public PlayerActionLog.Actor commandSenderActor(TestSource s) {
                return new PlayerActionLog.Actor(bob, "commander");
            }
            @Override public _959.server_waypoint.core.network.ChunkedMessageDelivery sendPlayerChunkedMessageTracked(
                    Object player, _959.server_waypoint.core.network.ChunkedMessage message) {
                privateRecipients.add(player);
                privateUpdates.add((_959.server_waypoint.core.network.WaypointScopedMessage) message);
                return _959.server_waypoint.core.network.ChunkedMessageDelivery.queued(
                        java.util.concurrent.CompletableFuture.completedFuture(_959.server_waypoint.core.network.ChunkedMessageSendResult.DELIVERED));
            }
            @Override public _959.server_waypoint.core.network.ChunkedMessageDelivery sendPlayerChunkedMessageTracked(
                    Object player, _959.server_waypoint.core.network.ChunkedMessage message, java.util.function.BooleanSupplier readable) {
                return readable.getAsBoolean() ? sendPlayerChunkedMessageTracked(player, message)
                        : _959.server_waypoint.core.network.ChunkedMessageDelivery.rejected(_959.server_waypoint.core.network.ChunkedMessageSendResult.UNSUPPORTED);
            }
            @Override public void broadcastChunkedMessage(Iterable<?> players,
                    _959.server_waypoint.core.network.ChunkedMessage message) {
                var update = assertInstanceOf(WaypointModificationMessage.class, message);
                assertEquals(_959.server_waypoint.core.collection.WaypointScope.SHARED, update.scope());
                assertEquals(List.of(alice, bob), players);
                sharedUpdates.add(update);
            }
        };
        var permissions = new PermissionManager<TestSource, String, Object>(new PermissionStringKeys()) {
            @Override public boolean hasPermission(TestSource s, PermissionKeys<String>.PermissionKey key, int level) {
                permissionChecks.merge(key.getKey(), 1, Integer::sum);
                return grants.getOrDefault(key.getKey(), level == 0);
            }
            @Override public boolean checkPlayerPermission(Object p, PermissionKeys<String>.PermissionKey key, int level) {
                return grants.getOrDefault(key.getKey(), level == 0);
            }
        };
        navigation = new NavigationService<>(new NavigationPlatform<>() {
            @Override public UUID playerUuid(Object player) { return (UUID) player; }
            @Override public void executePlayer(UUID id, java.util.function.Consumer<Object> action) { action.accept(id); }
            @Override public NavigationSnapshot snapshot(Object player, NavigationTarget target) {
                return NavigationMath.snapshot("overworld", 0, 64, 0, 0, target);
            }
        }, List.of(new NavigationMethodHandler<Object>() {
            @Override public NavigationMethod method() { return NavigationMethod.BOSSBAR; }
            @Override public NavigationResult enable(Object player, NavigationSession session, NavigationSnapshot snapshot) {
                return NavigationResult.success();
            }
            @Override public void update(Object player, NavigationSession session, NavigationSnapshot snapshot) {}
            @Override public void disable(Object player, NavigationSession session) {}
        }));
        var command = new TestWaypointCommand(server, sender, permissions, navigation) {
            @Override protected ChatIcons chatIcons() { return icons; }
            @Override protected Object getPlayer(TestSource s) { return executor; }
            @Override protected Map<String, String> getDimensionTypes(TestSource s) {
                if (reopenDuringDimensionLookup) {
                    reopenDuringDimensionLookup = false;
                    dialogs.open(executor);
                }
                return Map.of("overworld", "minecraft:overworld", "end", "minecraft:the_end",
                        "other:overworld", "minecraft:overworld");
            }
            @Override protected java.util.concurrent.CompletionStage<Boolean> teleportPlayer(TestSource s, Object player,
                    String dimension, WaypointPos pos, int yaw) {
                teleports++;
                assertEquals(executor, player);
                arrivalDimension = dimension;
                destination = pos;
                heading = yaw;
                return arrival;
            }
            @Override protected void executeByServer(TestSource s, Runnable task) {
                if (queue) queued.add(task); else task.run();
            }
        };
        dispatcher = new CommandDispatcher<>();
        uploads = command.uploads;
        dialogs = command.enableDialogs(player -> source, screens::put);
        command.setRemoteTeleportInitiator((actor, target, callback) -> requests.add(target));
        command.register(dispatcher);
    }

    private List<Action> choices() {
        return screens.get(executor).buttons().stream().map(WaypointDialogs.Button::action).toList();
    }

    private String id(Action action) {
        return screens.get(executor).buttons().stream().filter(button -> button.action() == action)
                .findFirst().orElseThrow().id();
    }

    private void reply(Object player, String id, String search) {
        dialogs.respond(player, id, search == null ? Map.of() : Map.of(Field.SEARCH, search));
    }

    private void click(Action action) {
        reply(executor, id(action), null);
    }

    private String body() {
        return screens.get(executor).body().stream().map(ChatAssert::render).toList().toString();
    }

    private List<String> labels() {
        return screens.get(executor).buttons().stream().map(button -> ChatAssert.render(button.label())).toList();
    }

    private void grantOnly(String grant) {
        for (String action : List.of("list", "add", "edit", "remove", "navigate", "tp")) {
            grants.put("server_waypoint.command.private." + action, action.equals(grant));
        }
    }

    @Test void dialogAndMenuAgreeOnPrivateAccessAndDoNotShareScreens() throws Exception {
        grantOnly("add");
        run("");
        assertTrue(clicks(messages.get(0)).containsAll(List.of("/wp ui", "/wp private")));
        run("ui");
        assertEquals(List.of(Action.SHARED, Action.PRIVATE), choices());
        String select = id(Action.PRIVATE);
        executor = bob;
        grantOnly("");
        run("ui");
        assertEquals(List.of(Action.SHARED), choices());
        var original = screens.get(bob);
        reply(bob, select, null);
        assertSame(original, screens.get(bob));
        executor = alice;
        grantOnly("add");
        click(Action.PRIVATE);
        assertEquals(List.of(Action.ADD, Action.NEW_LIST, Action.BACK), choices());
        click(Action.NEW_LIST);
        submit(Action.SAVE, Map.of(Field.ID, "Homes", Field.DISPLAY, "Secret"));
        assertEquals(List.of(Action.ADD, Action.NEW_LIST, Action.BACK), choices());
        click(Action.ADD);
        assertFalse(body().contains("Secret"));
        submit(Action.CONTINUE, Map.of(Field.LIST, "Homes"));
        submit(Action.SAVE, Map.of(Field.ID, "Base"));
        assertEquals(source.position(), waypoint(alice, "Base").pos());
        assertEquals(List.of(Action.ADD, Action.NEW_LIST, Action.BACK), choices());
        assertEquals(0, teleports);
        assertTrue(privateRecipients.stream().allMatch(alice::equals));
        assertTrue(privateUpdates.stream().allMatch(update ->
                update instanceof _959.server_waypoint.core.network.message.WaypointCollectionStateMessage state
                        && !state.readable()));
    }

    @Test void revocationRebuildsOnlyPermittedChoicesAndOldScreensCannotBeReused() throws Exception {
        grantOnly("list");
        run("ui");
        String old = id(Action.PRIVATE);
        click(Action.PRIVATE);
        assertEquals(List.of(Action.BROWSE, Action.SEARCH, Action.BACK), choices());
        String search = id(Action.SEARCH);
        grantOnly("edit");
        reply(alice, search, "Secret");
        assertEquals(List.of(Action.BACK), choices());
        assertFalse(screens.get(alice).searchable());
        grantOnly("list");
        var current = screens.get(alice);
        reply(alice, old, null);
        reply(alice, search, "Secret");
        assertSame(current, screens.get(alice));
        click(Action.BACK);
        grantOnly("");
        click(Action.PRIVATE);
        assertEquals(List.of(Action.SHARED), choices());
        assertTrue(messages.isEmpty());
        assertTrue(errors.isEmpty());
    }

    @Test void dialogSearchIsLiteralSingleUseAndBoundToTheCurrentVisit() throws Exception {
        run("ui");
        click(Action.SHARED);
        String submit = id(Action.SEARCH);
        reply(bob, submit, "wrong player");
        reply(alice, submit, "x".repeat(129));
        reply(alice, submit, null);
        assertTrue(messages.isEmpty());
        reply(alice, submit, "/wp add");
        reply(alice, submit, "duplicate");
        assertTrue(messages.isEmpty());
        assertTrue(body().contains("Nothing matches"));
        assertTrue(body().contains("/wp add"));
        run("ui");
        click(Action.SHARED);
        submit = id(Action.SEARCH);
        reply(alice, screens.get(alice).exit().id(), "");
        reply(alice, submit, "cancelled");
        run("ui");
        click(Action.SHARED);
        submit = id(Action.SEARCH);
        dialogs.disconnect(alice);
        reply(alice, submit, "after reconnect");
        run("ui");
        reply(alice, submit, "previous visit");
        assertTrue(messages.isEmpty());
        assertEquals(0, teleports);
        assertTrue(privateUpdates.isEmpty());
    }

    @Test void revokingAddWhileOpenDoesNotProduceCreationControls() throws Exception {
        grantOnly("add");
        run("ui");
        click(Action.PRIVATE);
        grantOnly("list");
        click(Action.ADD);
        assertEquals(List.of(Action.BROWSE, Action.SEARCH, Action.BACK), choices());
        assertTrue(messages.isEmpty());
        assertTrue(privateUpdates.isEmpty());
    }

    @Test void privateSearchUsesOnlyTheRespondingPlayersCollection() throws Exception {
        add();
        messages.clear();
        run("ui");
        click(Action.PRIVATE);
        reply(alice, id(Action.SEARCH), "Base");
        assertTrue(labels().stream().anyMatch(label -> label.contains("Base")));
        executor = bob;
        run("ui");
        click(Action.PRIVATE);
        reply(bob, id(Action.SEARCH), "Base");
        assertTrue(body().contains("Nothing matches"));
        assertFalse(labels().stream().anyMatch(label -> label.contains("Base")));
        assertNull(waypoint(bob, "Base"));
    }

    private void clickLabel(String label) {
        var button = screens.get(executor).buttons().stream()
                .filter(candidate -> ChatAssert.render(candidate.label()).equals(label))
                .findFirst().orElseThrow(() -> new AssertionError(labels()));
        reply(executor, button.id(), null);
    }

    @Test void nativeBrowserPreservesSearchSortAndPageAcrossDetailsAndPickers() throws Exception {
        WaypointServerCore.CONFIG = new Gson().fromJson("{\"defaultPageLimit\":1}", Config.class);
        add();
        run("private add overworld Homes position Arena A red 0 false \"home\" \"Arena gate\"");
        run("private add overworld Empty");
        messages.clear();
        run("ui");
        click(Action.PRIVATE);
        click(Action.BROWSE);
        click(Action.DIMENSION);
        if (!labels().contains("Homes (2)")) click(Action.NEXT);
        var lists = labels();
        clickLabel("Homes (2)");
        reply(alice, id(Action.SEARCH), "home");
        click(Action.SORT);
        assertTrue(labels().containsAll(List.of("Nearest first", "Farthest first", "By hue", "Hue reversed")));
        clickLabel("A to Z");
        assertEquals("Arena", labels().get(0));
        assertTrue(body().contains("Page 1 of 2"));
        click(Action.NEXT);
        var second = labels();
        assertEquals("Base", second.get(0));
        assertFalse(choices().contains(Action.NEXT));
        click(Action.DETAILS);
        assertTrue(body().contains("10, 64, 20"));
        assertTrue(body().contains("My home"));
        assertTrue(body().contains("FFAA00"));
        click(Action.BACK);
        assertEquals(second, labels());
        assertTrue(body().contains("Page 2 of 2"));
        assertTrue(body().contains("A to Z"));
        assertTrue(body().contains("home"));
        assertEquals("home", screens.get(alice).search());
        click(Action.SORT);
        click(Action.BACK);
        assertEquals(second, labels());
        click(Action.PREVIOUS);
        assertEquals("Arena", labels().get(0));
        reply(alice, id(Action.SEARCH), "unmatched");
        assertTrue(body().contains("Nothing matches"));
        assertFalse(choices().contains(Action.DETAILS));
        click(Action.CLEAR);
        assertEquals("Arena", labels().get(0));
        click(Action.BACK);
        assertEquals(lists, labels());
        click(choices().contains(Action.NEXT) ? Action.NEXT : Action.PREVIOUS);
        clickLabel("Empty (0)");
        assertTrue(body().contains("No waypoints yet"));
        assertFalse(choices().contains(Action.DETAILS));
        click(Action.BACK);
        click(Action.BACK);
        click(Action.BACK);
        assertEquals(WaypointDialogs.Page.PRIVATE, screens.get(alice).page());
        assertNull(screens.get(alice).view());
        assertTrue(messages.isEmpty());
    }

    @Test void oldAndForeignResultButtonsCannotReadPrivateDetails() throws Exception {
        add();
        run("ui");
        click(Action.PRIVATE);
        reply(alice, id(Action.SEARCH), "Base");
        String details = id(Action.DETAILS);
        executor = bob;
        run("ui");
        click(Action.PRIVATE);
        click(Action.BROWSE);
        var other = screens.get(bob);
        reply(bob, details, null);
        assertSame(other, screens.get(bob));
        executor = alice;
        grantOnly("add");
        reply(alice, details, null);
        assertEquals(List.of(Action.ADD, Action.NEW_LIST, Action.BACK), choices());
        assertFalse(body().contains("Base"));
        grantOnly("list");
        reply(alice, details, null);
        assertFalse(body().contains("Base"));
    }

    private void openBase(Action collection) throws Exception {
        run("ui");
        click(collection);
        reply(executor, id(Action.SEARCH), "Base");
        click(Action.DETAILS);
    }

    private void sharedBase(int x) {
        server.putWaypointList("overworld", new WaypointList("Homes", 1, List.of(
                new SimpleWaypoint("Base", "B", new WaypointPos(x, 72, 80), 0x88AA00, 45, true))));
    }

    @Test void dialogIconsKeepTheWaypointNameAndFallBackToText() throws Exception {
        var base = new SimpleWaypoint("Base", "Camp", "B", source.position(), 0, 0, true, List.of(), "", DIAMOND);
        var home = new SimpleWaypoint("Home", "Home", "H", source.position(), 0, 0, true, List.of(), "",
                NamespacedId.parse("voxelmap:house"));
        server.putWaypointList("overworld", new WaypointList("Homes", 1, List.of(base, home)));
        run("ui");
        click(Action.SHARED);
        click(Action.BROWSE);
        click(Action.ALL);
        var plain = labels();
        assertTrue(plain.get(0).startsWith("Camp (Base) · Homes"));
        icons = SPRITES;
        click(Action.DETAILS);
        assertTrue(body().contains("diamond-sprite Camp (Base)"), body());
        assertTrue(body().contains("minecraft:diamond"));
        click(Action.BACK);
        assertEquals("diamond-sprite " + plain.get(0), labels().get(0));
        assertEquals(plain.get(1), labels().get(1));
        var label = screens.get(alice).buttons().get(0).label();
        assertEquals(NamedTextColor.WHITE, ChatAssert.colorOf(label, "diamond-sprite"));
        assertNull(ChatAssert.clickOf(label, "diamond-sprite"));
    }

    @Test void privateEditorPreviewsSubmittedIconsWithoutSavingOrRejectingIncompleteDrafts() throws Exception {
        icons = SPRITES;
        add();
        openBase(Action.PRIVATE);
        click(Action.EDIT);
        submit(Action.ADVANCED, Map.of());
        escape(Map.of(Field.ICON, "bad id"));
        assertEquals("Edit waypoint", ChatAssert.render(screens.get(alice).title()));
        submit(Action.ADVANCED, Map.of());
        assertEquals("bad id", fields().get(Field.ICON));
        escape(Map.of(Field.ICON, "diamond"));
        assertEquals("diamond-sprite Edit waypoint", ChatAssert.render(screens.get(alice).title()));
        assertNull(waypoint(alice, "Base").icon());
        submit(Action.SAVE, Map.of());
        assertTrue(labels().get(0).startsWith("diamond-sprite Base"));
        click(Action.DETAILS);
        assertTrue(body().contains("diamond-sprite Base"));
        click(Action.EDIT);
        submit(Action.ADVANCED, Map.of());
        escape(Map.of(Field.ICON, ""));
        assertEquals("Edit waypoint", ChatAssert.render(screens.get(alice).title()));
    }

    @Test void dialogTravelUsesTheSelectedCollectionEvenForIdenticalNames() throws Exception {
        WaypointServerCore.CONFIG = new Gson().fromJson("{\"defaultNavigationMethods\":[\"bossbar\"]}", Config.class);
        add();
        sharedBase(57);
        grants.put("server_waypoint.command.tp", true);
        grants.put("server_waypoint.command.private.tp", true);
        openBase(Action.SHARED);
        clickLabel("Navigate");
        var shared = navigation.status(alice).session().target();
        assertEquals(WaypointCollectionKey.shared(), shared.collectionKey());
        assertEquals(new WaypointPos(57, 72, 80), shared.position());
        openBase(Action.PRIVATE);
        clickLabel("Navigate");
        var personal = navigation.status(alice).session().target();
        assertEquals(WaypointCollectionKey.privateFor(alice), personal.collectionKey());
        assertEquals(source.position(), personal.position());
        assertEquals(NavigationResult.Code.NO_ACTIVE_SESSION, navigation.status(bob).code());

        openBase(Action.PRIVATE);
        clickLabel("Teleport");
        assertEquals(source.position(), destination);
        assertEquals(90, heading);
        openBase(Action.SHARED);
        clickLabel("Teleport");
        assertEquals(new WaypointPos(57, 72, 80), destination);
        assertEquals("overworld", arrivalDimension);
        assertEquals(45, heading);
        assertEquals(2, teleports);
    }

    @Test void teleportAfterEditingFarAwayTargetsTheExactBlockCenter() throws Exception {
        add();
        grants.put("server_waypoint.command.private.tp", true);
        openBase(Action.PRIVATE);
        click(Action.EDIT);
        submit(Action.SAVE, Map.of(Field.X, "16777219", Field.Z, "-16777219"));
        openBase(Action.PRIVATE);
        click(Action.TELEPORT);
        assertEquals(1, teleports);
        assertEquals(16_777_219.5D, destination.X());
        assertEquals(-16_777_218.5D, destination.Z());
    }

    @Test void selectingAnotherDimensionScopesListsSortsAndTeleport() throws Exception {
        sharedBase(57);
        server.putWaypointList("end", new WaypointList("Homes", 1, List.of(
                new SimpleWaypoint("Base", "B", new WaypointPos(11, 70, 40), 0, 30, false))));
        grants.put("server_waypoint.command.tp", true);
        run("ui");
        click(Action.SHARED);
        click(Action.BROWSE);
        clickLabel("end");
        click(Action.LIST);
        click(Action.SORT);
        assertFalse(labels().contains("Nearest first"));
        assertTrue(body().contains("Distance needs"));
        click(Action.BACK);
        click(Action.DETAILS);
        assertTrue(body().contains("11, 70, 40"));
        String travel = id(Action.TELEPORT);
        reply(alice, travel, null);
        reply(alice, travel, null);
        assertEquals(1, teleports);
        assertEquals("end", arrivalDimension);
        assertEquals(new WaypointPos(11, 70, 40), destination);
    }

    @Test void revokedOrForeignTravelDoesNotMoveEitherPlayerOrCreateNavigation() throws Exception {
        add();
        grants.put("server_waypoint.command.tp", true);
        grants.put("server_waypoint.command.private.tp", true);
        openBase(Action.PRIVATE);
        String teleport = screens.get(alice).buttons().stream()
                .filter(button -> ChatAssert.render(button.label()).equals("Teleport")).findFirst().orElseThrow().id();
        reply(bob, teleport, null);
        grants.put("server_waypoint.command.private.tp", false);
        reply(alice, teleport, null);
        assertFalse(labels().contains("Teleport"));
        grants.put("server_waypoint.command.private.navigate", false);
        clickLabel("Navigate");
        assertEquals(List.of(Action.EDIT, Action.REMOVE, Action.COPY, Action.BACK), choices());
        grants.put("server_waypoint.command.private.tp", true);
        reply(alice, teleport, null);
        openBase(Action.PRIVATE);
        grantOnly("tp");
        clickLabel("Teleport");
        assertFalse(body().contains("Base"));
        assertEquals(0, teleports);
        assertEquals(NavigationResult.Code.NO_ACTIVE_SESSION, navigation.status(alice).code());
        assertEquals(NavigationResult.Code.NO_ACTIVE_SESSION, navigation.status(bob).code());
    }

    @Test void replacedListRequiresReviewBeforeTravelAndUnloadedTargetsExplainBlockedActions() throws Exception {
        sharedBase(57);
        grants.put("server_waypoint.command.tp", true);
        openBase(Action.SHARED);
        sharedBase(100);
        clickLabel("Teleport");
        assertEquals(0, teleports);
        assertTrue(body().contains("100, 72, 80"));
        assertTrue(body().contains("changed"));
        clickLabel("Teleport");
        assertEquals(new WaypointPos(100, 72, 80), destination);

        server.putWaypointList("gone", new WaypointList("Other", 1, List.of(
                new SimpleWaypoint("Missing", "M", source.position(), 0, 0, false))));
        run("ui");
        click(Action.SHARED);
        reply(alice, id(Action.SEARCH), "Missing");
        click(Action.DETAILS);
        assertEquals(List.of(Action.BACK), choices());
        assertTrue(body().contains("Not loaded"));
        grants.put("server_waypoint.command.tp", false);
        grants.put("server_waypoint.command.navigate", false);
        grants.put("server_waypoint.command.edit", false);
        grants.put("server_waypoint.command.remove", false);
        click(Action.BACK);
        click(Action.DETAILS);
        assertTrue(body().contains("Not loaded"));
        grants.put("server_waypoint.command.private.add", false);
        click(Action.BACK);
        click(Action.DETAILS);
        assertFalse(body().contains("Not loaded"));
    }

    @Test void unloadedListExplainsOnlyActionsThePlayerCouldOtherwiseUse() throws Exception {
        server.putWaypointList("gone", new WaypointList("Homes", 1, List.of()));
        for (String grant : List.of("add", "edit", "remove", "none")) {
            for (String action : List.of("add", "edit", "remove")) {
                grants.put("server_waypoint.command." + action, grant.equals(action));
            }
            run("ui");
            click(Action.SHARED);
            click(Action.BROWSE);
            clickLabel("gone");
            assertFalse(choices().contains(Action.NEW_LIST));
            assertEquals(grant.equals("add"), body().contains("Not loaded"), body());
            click(Action.LIST);
            assertEquals(List.of(Action.SEARCH, Action.SORT, Action.BACK), choices());
            assertEquals(!grant.equals("none"), body().contains("Not loaded"), body());
        }
    }

    @Test void sortAppliesAcrossAllListsBeforePaging() throws Exception {
        WaypointServerCore.CONFIG = new Gson().fromJson("{\"defaultPageLimit\":1}", Config.class);
        server.putWaypointList("overworld", new WaypointList("First", 1, List.of(
                new SimpleWaypoint("Zulu", "Z", new WaypointPos(600, 64, 200), 0, 0, false))));
        server.putWaypointList("overworld", new WaypointList("Second", 1, List.of(
                new SimpleWaypoint("Alpha", "A", source.position(), 0, 0, false))));
        run("ui");
        click(Action.SHARED);
        click(Action.BROWSE);
        click(Action.ALL);
        click(Action.SORT);
        clickLabel("A to Z");
        assertTrue(labels().get(0).startsWith("Alpha · Second"));
        click(Action.NEXT);
        assertTrue(labels().get(0).startsWith("Zulu · First"));
        click(Action.SORT);
        clickLabel("Nearest first");
        assertTrue(labels().get(0).startsWith("Alpha · Second"));
        click(Action.SORT);
        clickLabel("Farthest first");
        assertTrue(labels().get(0).startsWith("Zulu · First"));
    }

    @Test void blankIdentifiersAreVisibleInRowsPathsAndDetails() throws Exception {
        server.putWaypointList("overworld", new WaypointList("", 1, List.of(
                new SimpleWaypoint(" ", "B", source.position(), 0, 0, false))));
        run("ui");
        click(Action.SHARED);
        click(Action.BROWSE);
        click(Action.DIMENSION);
        clickLabel("\"\" (1)");
        assertTrue(body().contains(" / \"\""));
        clickLabel("\" \"");
        assertTrue(body().contains(" / \"\""));
        assertTrue(body().contains("\" \""));
    }

    @Test void feedbackWaitsForTheActualTeleportResult() throws Exception {
        add();
        grants.put("server_waypoint.command.private.tp", true);
        for (int result = 0; result < 3; result++) {
            messages.clear();
            arrival = new CompletableFuture<>();
            openBase(Action.PRIVATE);
            click(Action.TELEPORT);
            assertTrue(messages.isEmpty());
            if (result == 0) arrival.complete(false);
            if (result == 1) arrival.completeExceptionally(new IllegalStateException("cancelled"));
            if (result == 2) arrival.complete(true);
            assertEquals(1, messages.size());
            String feedback = ChatAssert.render(messages.get(0));
            assertEquals(result == 2, feedback.contains("Teleported"));
            assertEquals(result != 2, feedback.contains("Teleport failed"));
        }
    }

    private Map<Field, String> fields() {
        Map<Field, String> values = new HashMap<>();
        screens.get(executor).inputs().forEach(input -> values.put(input.field(), input.initial()));
        return values;
    }

    private void submit(Action action, Map<Field, String> edits) {
        var values = fields();
        values.putAll(edits);
        var screen = screens.get(executor);
        dialogs.respond(executor, action == screen.exit().action() ? screen.exit().id() : id(action), values);
    }

    private void escape(Map<Field, String> edits) {
        submit(screens.get(executor).exit().action(), edits);
    }

    private Runnable queuePrivateEdit() throws Exception {
        add();
        openBase(Action.PRIVATE);
        click(Action.EDIT);
        privateUpdates.clear();
        queue = true;
        submit(Action.SAVE, Map.of(Field.X, "55"));
        queue = false;
        assertEquals(1, queued.size());
        return queued.remove(0);
    }

    @Test void disconnectCancelsQueuedEditEvenWithoutReopening() throws Exception {
        Runnable save = queuePrivateEdit();
        var editor = screens.get(alice);
        dialogs.disconnect(alice);
        save.run();
        assertEquals(10, waypoint(alice, "Base").x());
        assertTrue(privateUpdates.isEmpty());
        assertSame(editor, screens.get(alice));
    }

    @Test void queuedEditCannotReplaceThePickerAfterReconnect() throws Exception {
        Runnable save = queuePrivateEdit();
        dialogs.disconnect(alice);
        run("ui");
        var picker = screens.get(alice);
        save.run();
        assertSame(picker, screens.get(alice));
        click(Action.SHARED);
        assertEquals(WaypointDialogs.Page.SHARED, screens.get(alice).page());
        assertEquals(10, waypoint(alice, "Base").x());
        assertTrue(privateUpdates.isEmpty());
    }

    @Test void reopeningCancelsQueuedCopyToPrivateWithoutDisconnect() throws Exception {
        sharedBase(57);
        openBase(Action.SHARED);
        clickLabel("Copy to Private");
        submit(Action.CONTINUE, Map.of());
        queue = true;
        submit(Action.SAVE, Map.of());
        run("ui");
        var picker = screens.get(alice);
        queued.remove(0).run();
        assertNull(waypoint(alice, "Base"));
        assertSame(picker, screens.get(alice));
        click(Action.PRIVATE);
        assertEquals(WaypointDialogs.Page.PRIVATE, screens.get(alice).page());
    }

    @Test void anotherPlayersVisitDoesNotCancelQueuedEdit() throws Exception {
        Runnable save = queuePrivateEdit();
        dialogs.open(bob);
        save.run();
        assertEquals(55, waypoint(alice, "Base").x());
        assertEquals(1, privateUpdates.size());
        assertEquals(WaypointDialogs.Page.PICKER, screens.get(bob).page());
    }

    @Test void pendingBrowserCannotPublishOverPickerOpenedDuringLookup() throws Exception {
        run("ui");
        click(Action.PRIVATE);
        queue = true;
        click(Action.BROWSE);
        reopenDuringDimensionLookup = true;
        queued.remove(0).run();
        assertEquals(WaypointDialogs.Page.PICKER, screens.get(alice).page());
        click(Action.SHARED);
        assertEquals(WaypointDialogs.Page.SHARED, screens.get(alice).page());
    }

    @Test void reopeningDuringLookupCancelsThePendingCommit() throws Exception {
        Runnable save = queuePrivateEdit();
        reopenDuringDimensionLookup = true;
        save.run();
        assertEquals(10, waypoint(alice, "Base").x());
        assertTrue(privateUpdates.isEmpty());
        assertEquals(WaypointDialogs.Page.PICKER, screens.get(alice).page());
    }

    @Test void reopeningDuringLookupCancelsThePendingTeleport() throws Exception {
        add();
        grants.put("server_waypoint.command.private.tp", true);
        openBase(Action.PRIVATE);
        queue = true;
        click(Action.TELEPORT);
        reopenDuringDimensionLookup = true;
        queued.remove(0).run();
        assertEquals(0, teleports);
        assertEquals(WaypointDialogs.Page.PICKER, screens.get(alice).page());
    }

    @Test void advancedEscapeKeepsAllValuesAndRevertingAvoidsDiscard() throws Exception {
        add();
        openBase(Action.PRIVATE);
        click(Action.EDIT);
        submit(Action.ADVANCED, Map.of());
        assertEquals(Action.BACK, screens.get(alice).exit().action());
        escape(Map.of(Field.DESCRIPTION, "Changed"));
        assertEquals(Action.CANCEL, screens.get(alice).exit().action());
        escape(Map.of());
        assertTrue(choices().contains(Action.DISCARD));
        submit(Action.KEEP, Map.of());
        submit(Action.ADVANCED, Map.of());
        assertEquals("Changed", fields().get(Field.DESCRIPTION));
        escape(Map.of(Field.DESCRIPTION, "My home"));
        escape(Map.of());
        assertFalse(choices().contains(Action.DISCARD));
        assertTrue(choices().contains(Action.DETAILS));
        assertEquals("My home", waypoint(alice, "Base").description());
    }

    @Test void editRechecksAccessAndKeepsValuesOnInvalidInputAndConflict() throws Exception {
        add();
        openBase(Action.PRIVATE);
        click(Action.EDIT);
        submit(Action.ADVANCED, Map.of(Field.X, "-12", Field.ID, "Farm"));
        escape(Map.of(Field.COLOR, "bad input", Field.DESCRIPTION, "Green"));
        submit(Action.SAVE, Map.of());
        assertEquals("bad input", fields().get(Field.COLOR));
        escape(Map.of(Field.COLOR, "123456"));
        assertEquals("-12", fields().get(Field.X));
        run("private add overworld Homes position Other O red 0 false");
        submit(Action.SAVE, Map.of());
        assertEquals(List.of(Action.RELOAD), choices());
        assertEquals(Action.BACK_LIST, screens.get(alice).exit().action());
        assertEquals("Farm", fields().get(Field.ID));
        assertTrue(body().contains("not saved"));
        assertNull(waypoint(alice, "Farm"));
        assertNotNull(waypoint(alice, "Other"));
        submit(Action.RELOAD, Map.of());
        assertEquals("Base", fields().get(Field.ID));
        grantOnly("list");
        submit(Action.SAVE, Map.of(Field.ID, "Forbidden"));
        assertNull(waypoint(alice, "Forbidden"));
        assertFalse(choices().contains(Action.SAVE));
    }

    @Test void uploadBlocksSaveUntilRetryAndNavigationTracksOnlyCommittedChanges() throws Exception {
        add();
        run("private navigate overworld Homes Base bossbar");
        openBase(Action.PRIVATE);
        click(Action.EDIT);
        var begin = uploads.begin(bob, UploadTarget.XAERO, UploadScope.WORLD, UploadConflictPolicy.SERVER,
                false, List.of("overworld"), null, null, new PlayerActionLog.Actor(bob, "Bob"));
        assertEquals(UploadCoordinator.BeginStatus.STARTED, begin.status());
        privateUpdates.clear();
        submit(Action.SAVE, Map.of(Field.X, "55"));
        assertTrue(body().contains("paused"), body());
        assertEquals("55", fields().get(Field.X));
        assertEquals(source.position(), waypoint(alice, "Base").pos());
        assertEquals(source.position(), navigation.status(alice).session().target().position());
        assertTrue(privateUpdates.isEmpty());
        uploads.onDisconnect(bob);
        submit(Action.SAVE, Map.of());
        assertEquals(55, waypoint(alice, "Base").x());
        assertEquals(waypoint(alice, "Base").pos(), navigation.status(alice).session().target().position());
        assertEquals(1, privateUpdates.size());
        openBase(Action.PRIVATE);
        click(Action.REMOVE);
        click(Action.CONFIRM);
        assertEquals(NavigationResult.Code.NO_ACTIVE_SESSION, navigation.status(alice).code());
    }

    @Test void copyToPrivateUsesAnIndependentEditableDraftAndOnlySendsToOwner() throws Exception {
        sharedBase(57);
        grants.put("server_waypoint.command.add", false);
        openBase(Action.SHARED);
        clickLabel("Copy to Private");
        assertEquals("Homes", fields().get(Field.LIST));
        submit(Action.CONTINUE, Map.of());
        assertEquals("Base", fields().get(Field.ID));
        assertEquals("57", fields().get(Field.X));
        submit(Action.ADVANCED, Map.of(Field.X, "77", Field.DISPLAY, "Mine"));
        assertEquals("45", fields().get(Field.YAW));
        assertEquals("B", fields().get(Field.INITIALS));
        escape(Map.of(Field.DESCRIPTION, "Private description", Field.ICON, "minecraft:diamond"));
        assertNull(waypoint(alice, "Base"));
        submit(Action.SAVE, Map.of());
        assertEquals(WaypointDialogs.Page.SHARED, screens.get(alice).page());
        assertEquals("Base", screens.get(alice).search());
        SimpleWaypoint copy = waypoint(alice, "Base");
        assertEquals(new WaypointPos(77, 72, 80), copy.pos());
        assertEquals("Mine", copy.displayName());
        assertEquals("Private description", copy.description());
        assertEquals("minecraft:diamond", copy.icon().toString());
        assertEquals(0x88AA00, copy.rgb());
        assertTrue(copy.global());
        assertNull(waypoint(bob, "Base"));
        var original = server.getWaypointFileManager("overworld").getWaypointListByName("Homes").getWaypointByName("Base");
        assertEquals(57, original.x());
        assertEquals("", original.description());
        assertNull(original.icon());
        assertEquals(List.of(alice), privateRecipients);
        assertTrue(sharedUpdates.isEmpty());
        assertTrue(bobChat.isEmpty());
    }

    @Test void sharingPreservesAnExplicitlyEmptyDisplayNameEvenAfterRenaming() throws Exception {
        add();
        run("private edit waypoint overworld Homes Base set display-name \"\"");
        assertEquals("", waypoint(alice, "Base").displayNameOverride());
        grants.put("server_waypoint.command.add", true);
        openBase(Action.PRIVATE);
        click(Action.COPY);
        submit(Action.CONTINUE, Map.of());
        submit(Action.ADVANCED, Map.of(Field.ID, "Farm"));
        escape(Map.of());
        submit(Action.SAVE, Map.of());
        click(Action.SHARE);
        var copy = server.getWaypointFileManager("overworld").getWaypointListByName("Homes").getWaypointByName("Farm");
        assertEquals("", copy.displayNameOverride());
        assertEquals("", waypoint(alice, "Base").displayNameOverride());
        assertEquals(1, sharedUpdates.size());
        sharedUpdates.clear();
    }

    @Test void copyPreservesUneditedKeywordsContainingCommas() throws Exception {
        var original = new SimpleWaypoint("Base", "B", source.position(), 0, 0, true,
                List.of("red,blue", "red"), "");
        server.putWaypointList("overworld", new WaypointList("Homes", 1, List.of(original)));
        openBase(Action.SHARED);
        click(Action.COPY);
        submit(Action.CONTINUE, Map.of());
        submit(Action.ADVANCED, Map.of());
        escape(Map.of(Field.DESCRIPTION, "Changed"));
        submit(Action.SAVE, Map.of());
        assertNotNull(waypoint(alice, "Base"), body());
        assertEquals(List.of("red,blue", "red"), waypoint(alice, "Base").keywords());
    }

    @Test void namingABlankCopyKeepsItsEmptyInitials() throws Exception {
        var original = new SimpleWaypoint("", "Base", "", source.position(), 0, 0, true, List.of(), "");
        server.putWaypointList("overworld", new WaypointList("Homes", 1, List.of(original)));
        run("ui");
        click(Action.SHARED);
        click(Action.BROWSE);
        click(Action.ALL);
        click(Action.DETAILS);
        click(Action.COPY);
        submit(Action.CONTINUE, Map.of());
        submit(Action.SAVE, Map.of(Field.ID, "New"));
        assertEquals("", waypoint(alice, "New").initials());
    }

    @Test void editingAndRemovingShowTheCollectionAndFullCustomDimension() throws Exception {
        grants.put("server_waypoint.command.edit", true);
        grants.put("server_waypoint.command.remove", true);
        server.putWaypointList("other:overworld", new WaypointList("Homes", 1, List.of(
                new SimpleWaypoint("Base", "B", source.position(), 0, 0, true))));
        add();
        openBase(Action.SHARED);
        click(Action.EDIT);
        assertTrue(body().contains("Shared / other:overworld / Homes"), body());
        submit(Action.ADVANCED, Map.of());
        assertTrue(body().contains("Shared / other:overworld / Homes"), body());
        openBase(Action.SHARED);
        click(Action.REMOVE);
        assertTrue(body().contains("Shared / other:overworld / Homes"), body());
        openBase(Action.PRIVATE);
        click(Action.EDIT);
        assertTrue(body().contains("Private / overworld / Homes"), body());
        openBase(Action.PRIVATE);
        click(Action.COPY);
        submit(Action.CONTINUE, Map.of());
        assertTrue(body().contains("Shared / overworld / Homes"), body());
    }

    @Test void copyIdentifiesTheExactDimensionEvenWhenItsPathMatchesOverworld() throws Exception {
        server.withCollection(WaypointCollectionKey.privateFor(alice), files -> {
            var original = new SimpleWaypoint("Base", "B", source.position(), 0, 0, true);
            files.putWaypointList("other:overworld", new WaypointList("Homes", 1, List.of(original)));
            return null;
        });
        openBase(Action.PRIVATE);
        click(Action.COPY);
        submit(Action.CONTINUE, Map.of());
        assertTrue(body().contains("other:overworld"), body());
        submit(Action.SAVE, Map.of());
        assertTrue(body().contains("other:overworld"), body());
        assertTrue(choices().contains(Action.SHARE));
    }

    @Test void copyToPrivateAllowsAddWithoutBrowseAndRechecksItOnSave() throws Exception {
        sharedBase(57);
        grantOnly("list");
        openBase(Action.SHARED);
        assertFalse(labels().contains("Copy to Private"));
        grantOnly("add");
        openBase(Action.SHARED);
        clickLabel("Copy to Private");
        submit(Action.CONTINUE, Map.of());
        grantOnly("list");
        submit(Action.SAVE, Map.of());
        assertNull(waypoint(alice, "Base"));
        assertFalse(choices().contains(Action.SAVE));
        grantOnly("add");
        openBase(Action.SHARED);
        clickLabel("Copy to Private");
        submit(Action.CONTINUE, Map.of());
        submit(Action.SAVE, Map.of());
        assertEquals(57, waypoint(alice, "Base").x());
        assertEquals(WaypointDialogs.Page.SHARED, screens.get(alice).page());
        assertTrue(privateUpdates.stream().noneMatch(WaypointModificationMessage.class::isInstance));
    }

    @Test void copyCollisionQuotaAndStaleSourceNeverOverwritePrivateData() throws Exception {
        add();
        sharedBase(57);
        privateUpdates.clear();
        openBase(Action.SHARED);
        clickLabel("Copy to Private");
        submit(Action.CONTINUE, Map.of());
        submit(Action.SAVE, Map.of());
        assertTrue(body().contains("already in use"), body());
        assertEquals(10, waypoint(alice, "Base").x());
        WaypointServerCore.CONFIG = new Gson().fromJson("{\"privateWaypoints\":{\"maxWaypointsPerPlayer\":1}}", Config.class);
        submit(Action.SAVE, Map.of(Field.ID, "Other"));
        assertTrue(body().contains("limit"), body());
        assertEquals("Other", fields().get(Field.ID));
        WaypointServerCore.CONFIG = new Config();
        sharedBase(66);
        submit(Action.SAVE, Map.of());
        assertEquals(List.of(Action.RELOAD), choices());
        assertEquals("Other", fields().get(Field.ID));
        assertNull(waypoint(alice, "Other"));
        assertTrue(privateUpdates.isEmpty());
        submit(Action.RELOAD, Map.of());
        assertEquals("66", fields().get(Field.X));
    }

    private void prepareShare(String list) throws Exception {
        openBase(Action.PRIVATE);
        clickLabel("Copy to Shared");
        submit(Action.CONTINUE, Map.of(Field.LIST, list));
        submit(Action.ADVANCED, Map.of(Field.ID, "Farm", Field.DISPLAY, "Slime Farm", Field.X, "-13"));
        assertEquals("My home", fields().get(Field.DESCRIPTION));
        escape(Map.of(Field.DESCRIPTION, "Final description"));
        submit(Action.SAVE, Map.of(Field.Z, "82"));
    }

    @Test void sharingRequiresTheOwnersExactSingleUseConfirmationAndOnlyThenBroadcasts() throws Exception {
        add();
        grantOnly("list");
        prepareShare("Farms");
        assertTrue(fields().isEmpty());
        for (String token : List.of("Shared", "Farms", "Slime Farm", "(Farm)", "-13, 64, 82", "other players")) {
            assertTrue(body().contains(token), body());
        }
        String old = id(Action.SHARE);
        escape(Map.of());
        assertEquals("Farm", fields().get(Field.ID));
        submit(Action.SAVE, Map.of(Field.X, "91"));
        assertTrue(body().contains("91, 64, 82"), body());
        String current = id(Action.SHARE);
        reply(alice, old, null);
        reply(bob, current, null);
        assertNull(server.getWaypointFileManager("overworld"));
        assertTrue(sharedUpdates.isEmpty());
        assertTrue(bobChat.isEmpty());
        dialogs.respond(alice, current, Map.of(Field.X, "900", Field.ID, "Injected", Field.LIST, "Other"));
        reply(alice, current, null);
        var farms = server.getWaypointFileManager("overworld").getWaypointListByName("Farms");
        assertEquals(1, farms.size());
        SimpleWaypoint copy = farms.getWaypointByName("Farm");
        assertEquals("Slime Farm", copy.displayName());
        assertEquals(new WaypointPos(91, 64, 82), copy.pos());
        assertEquals("Final description", copy.description());
        assertEquals(List.of("home", "base"), copy.keywords());
        assertFalse(copy.global());
        assertEquals(90, copy.yaw());
        assertEquals("My home", waypoint(alice, "Base").description());
        assertEquals(10, waypoint(alice, "Base").x());
        assertNull(waypoint(alice, "Farm"));
        assertEquals(1, sharedUpdates.size());
        var published = sharedUpdates.remove(0);
        assertEquals("Farm", published.waypointName());
        assertEquals("Final description", published.waypoint().description());
        assertEquals(1, bobChat.size());
        assertTrue(ChatAssert.render(bobChat.get(0)).contains("Slime Farm"));
        assertEquals(WaypointDialogs.Page.PRIVATE, screens.get(alice).page());
    }

    @Test void cancelledOrRevokedSharingLeavesNoSharedListOrAnnouncements() throws Exception {
        add();
        grants.put("server_waypoint.command.add", false);
        openBase(Action.PRIVATE);
        assertFalse(labels().contains("Copy to Shared"));
        grants.put("server_waypoint.command.add", true);
        prepareShare("Farms");
        escape(Map.of());
        escape(Map.of());
        click(Action.DISCARD);
        assertEquals("Base", screens.get(alice).search());
        prepareShare("Farms");
        grants.put("server_waypoint.command.add", false);
        click(Action.SHARE);
        assertFalse(choices().contains(Action.SHARE));
        grants.put("server_waypoint.command.add", true);
        prepareShare("Farms");
        grantOnly("add");
        click(Action.SHARE);
        assertFalse(choices().contains(Action.SHARE));
        assertFalse(body().contains("Farm"));
        assertTrue(fields().isEmpty());
        assertNull(server.getWaypointFileManager("overworld"));
        assertTrue(sharedUpdates.isEmpty());
        assertTrue(bobChat.isEmpty());
    }

    @Test void sharingRechecksBothListRevisionsAndRequiresNewConfirmationAfterFailure() throws Exception {
        add();
        sharedBase(57);
        prepareShare("Homes");
        sharedBase(61);
        click(Action.SHARE);
        assertEquals(List.of(Action.RELOAD), choices());
        assertEquals("Farm", fields().get(Field.ID));
        submit(Action.RELOAD, Map.of());
        submit(Action.SAVE, Map.of());
        click(Action.SHARE);
        assertTrue(body().contains("already in use"), body());
        assertEquals("Base", fields().get(Field.ID));
        submit(Action.SAVE, Map.of(Field.ID, "Retry"));
        run("private edit waypoint overworld Homes Base set yaw 10");
        click(Action.SHARE);
        assertEquals(List.of(Action.RELOAD), choices());
        assertEquals("Retry", fields().get(Field.ID));
        var homes = server.getWaypointFileManager("overworld").getWaypointListByName("Homes");
        assertEquals(1, homes.size());
        assertEquals(61, homes.getWaypointByName("Base").x());
        assertTrue(sharedUpdates.isEmpty());
        assertTrue(bobChat.isEmpty());
    }

    @Test void stalePrivateAddTakesPrecedenceOverQuotaUntilReload() throws Exception {
        WaypointServerCore.CONFIG = new Gson().fromJson("{\"privateWaypoints\":{\"maxWaypointsPerPlayer\":2}}", Config.class);
        add();
        openPrivateList();
        click(Action.ADD);
        run("private add overworld Homes position Other O red 0 false");
        privateUpdates.clear();
        submit(Action.SAVE, Map.of(Field.ID, "Third"));
        assertEquals(List.of(Action.RELOAD), choices());
        assertEquals(Action.BACK_LIST, screens.get(alice).exit().action());
        assertEquals("Third", fields().get(Field.ID));
        submit(Action.RELOAD, Map.of());
        submit(Action.SAVE, Map.of(Field.ID, "Third"));
        assertTrue(body().contains("limit"), body());
        assertNull(waypoint(alice, "Third"));
        assertTrue(privateUpdates.isEmpty());
    }

    @Test void privateQuotaKeepsDraftAndDiscardLeavesStorageUntouched() throws Exception {
        add();
        WaypointServerCore.CONFIG = new Gson().fromJson("{\"privateWaypoints\":{\"maxWaypointsPerPlayer\":1}}", Config.class);
        privateUpdates.clear();
        run("ui");
        click(Action.PRIVATE);
        click(Action.ADD);
        submit(Action.CONTINUE, Map.of(Field.LIST, "Homes"));
        submit(Action.ADVANCED, Map.of(Field.ID, "Other"));
        escape(Map.of(Field.DESCRIPTION, "Still here"));
        submit(Action.SAVE, Map.of());
        assertTrue(body().contains("limit"), body());
        assertEquals("Other", fields().get(Field.ID));
        submit(Action.ADVANCED, Map.of());
        assertEquals("Still here", fields().get(Field.DESCRIPTION));
        escape(Map.of());
        escape(Map.of());
        click(Action.DISCARD);
        assertNull(waypoint(alice, "Other"));
        assertTrue(privateUpdates.isEmpty());
    }

    @Test void failedPersistenceKeepsDraftAndPublishesOnlyAfterRetry() throws Exception {
        add();
        openBase(Action.PRIVATE);
        click(Action.EDIT);
        privateUpdates.clear();
        Path path = server.withCollection(WaypointCollectionKey.privateFor(alice),
                files -> files.getWaypointFileManager("overworld").getDimensionFile());
        Path backup = Files.move(path, path.resolveSibling("backup"));
        Files.createDirectory(path);
        submit(Action.SAVE, Map.of(Field.X, "42"));
        assertTrue(body().contains("Could not save"), body());
        assertEquals("42", fields().get(Field.X));
        assertEquals(source.position(), waypoint(alice, "Base").pos());
        assertTrue(privateUpdates.isEmpty());
        Files.delete(path);
        Files.move(backup, path);
        submit(Action.SAVE, Map.of());
        assertEquals(42, waypoint(alice, "Base").x());
        assertEquals(1, privateUpdates.size());
    }

    private void openPrivateList() throws Exception {
        run("ui");
        click(Action.PRIVATE);
        click(Action.BROWSE);
        click(Action.DIMENSION);
        click(Action.LIST);
    }

    @Test void listAddRejectsDeletionButIndependentAddCanCreateTheList() throws Exception {
        run("private add overworld Homes");
        openPrivateList();
        run("private remove overworld Homes");
        privateUpdates.clear();
        click(Action.ADD);
        assertFalse(choices().contains(Action.SAVE));
        assertTrue(body().contains("No list called Homes"), body());
        assertTrue(privateUpdates.isEmpty());

        run("ui");
        click(Action.PRIVATE);
        click(Action.ADD);
        submit(Action.CONTINUE, Map.of(Field.LIST, "Homes"));
        submit(Action.SAVE, Map.of(Field.ID, "Base"));
        assertEquals(source.position(), waypoint(alice, "Base").pos());
    }

    @ParameterizedTest
    @EnumSource(value = Action.class, names = {"ADD", "EDIT_LIST", "EDIT"})
    void listActionsRejectReplacementBeforeOpeningTheEditor(Action action) throws Exception {
        add();
        openPrivateList();
        if (action == Action.EDIT) click(Action.DETAILS);
        run("private remove overworld Homes Base");
        run("private remove overworld Homes");
        add();
        privateUpdates.clear();
        click(action);
        assertFalse(choices().contains(Action.SAVE));
        assertTrue(body().contains("changed"), body());
        assertTrue(privateUpdates.isEmpty());
    }

    @Test void listAddRequiresTheDisplayedRevisionAndCanRetryFromRefreshedResults() throws Exception {
        add();
        openPrivateList();
        run("private edit waypoint overworld Homes Base set yaw 10");
        click(Action.ADD);
        assertFalse(choices().contains(Action.SAVE));
        assertTrue(body().contains("changed"), body());
        click(Action.ADD);
        submit(Action.SAVE, Map.of(Field.ID, "Other"));
        assertEquals(source.position(), waypoint(alice, "Other").pos());
    }

    @Test void reloadingAConflictedListAddCannotRecreateADeletedList() throws Exception {
        run("private add overworld Homes");
        openPrivateList();
        click(Action.ADD);
        run("private remove overworld Homes");
        submit(Action.SAVE, Map.of(Field.ID, "Base"));
        assertEquals(List.of(Action.RELOAD), choices());
        submit(Action.RELOAD, Map.of());
        assertFalse(choices().contains(Action.SAVE));
        assertTrue(body().contains("No list called Homes"), body());
        assertNull(waypoint(alice, "Base"));
    }

    @Test void removalRequiresTheSameListFromDetailsThroughConfirmation() throws Exception {
        for (boolean beforeConfirm : List.of(true, false)) {
            add();
            openBase(Action.PRIVATE);
            if (beforeConfirm) click(Action.REMOVE);
            run("private remove overworld Homes Base");
            run("private remove overworld Homes");
            add();
            click(beforeConfirm ? Action.CONFIRM : Action.REMOVE);
            assertFalse(choices().contains(Action.CONFIRM));
            assertTrue(body().contains("changed"), body());
            assertNotNull(waypoint(alice, "Base"));
            openBase(Action.PRIVATE);
            click(Action.REMOVE);
            click(Action.CONFIRM);
            assertNull(waypoint(alice, "Base"));
            run("private remove overworld Homes");
        }
    }

    @Test void existingLongIdentifiersSurviveFormSwitches() throws Exception {
        String name = "Base" + "a".repeat(253);
        run("private add overworld Homes position " + name + " B red 0 false");
        openBase(Action.PRIVATE);
        click(Action.EDIT);
        assertEquals(name, fields().get(Field.ID));
        submit(Action.ADVANCED, Map.of());
        assertTrue(fields().containsKey(Field.COLOR));
        escape(Map.of());
        submit(Action.SAVE, Map.of(Field.X, "42"));
        assertEquals(42, waypoint(alice, name).x());
    }

    @Test void cancellingOrDiscardingListEditsRestoresFilteredPage() throws Exception {
        WaypointServerCore.CONFIG = new Gson().fromJson("{\"defaultPageLimit\":1}", Config.class);
        add();
        run("private add overworld Homes position Arena A red 0 false");
        openPrivateList();
        reply(alice, id(Action.SEARCH), "Homes");
        click(Action.SORT);
        clickLabel("Z to A");
        click(Action.NEXT);
        String results = body();
        var buttons = labels();
        assertTrue(results.contains("Page 2 of 2"), results);
        click(Action.EDIT_LIST);
        escape(Map.of());
        assertEquals(results, body());
        assertEquals(buttons, labels());
        click(Action.EDIT_LIST);
        escape(Map.of(Field.ID, "Other"));
        click(Action.DISCARD);
        assertEquals(results, body());
        assertEquals("Homes", screens.get(alice).search());
        assertEquals(buttons, labels());
    }

    @Test void cancellingListRemovalReturnsToResultsAndConfirmingReturnsToPicker() throws Exception {
        run("private add overworld Homes");
        openPrivateList();
        reply(alice, id(Action.SEARCH), "missing");
        var before = body();
        click(Action.REMOVE_LIST);
        escape(Map.of());
        assertEquals(before, body());
        assertEquals("missing", screens.get(alice).search());
        click(Action.REMOVE_LIST);
        click(Action.CONFIRM);
        assertTrue(choices().contains(Action.NEW_LIST));
        assertFalse(choices().contains(Action.SEARCH));
    }

    @Test void listEditorRenamesAndRemovesOnlyEmptyLists() throws Exception {
        run("ui");
        click(Action.PRIVATE);
        click(Action.NEW_LIST);
        submit(Action.SAVE, Map.of(Field.ID, "Homes", Field.DISPLAY, "Houses"));
        openPrivateList();
        click(Action.EDIT_LIST);
        submit(Action.SAVE, Map.of(Field.ID, "Bases", Field.DISPLAY, "Farms"));
        assertTrue(choices().contains(Action.LIST));
        var key = WaypointCollectionKey.privateFor(alice);
        assertEquals("Farms", server.withCollection(key, files -> files.getWaypointFileManager("overworld")
                .getWaypointListByName("Bases").displayName()));
        openPrivateList();
        click(Action.REMOVE_LIST);
        submit(Action.CONFIRM, Map.of());
        assertNull(server.withCollection(key, files -> files.getWaypointFileManager("overworld").getWaypointListByName("Bases")));
        add();
        openPrivateList();
        assertFalse(choices().contains(Action.REMOVE_LIST));
        assertTrue(body().contains("Only empty lists"));
    }

    private void publishRemote(int catalog, int listRevision, int x) throws Exception {
        publishRemote(index, remote, catalog, listRevision, x);
    }

    private void publishRemote(CatalogIndex index, RemoteServerId remote, int catalog, int listRevision, int x) throws Exception {
        var revision = new RemoteRevision(catalog);
        var base = new RemoteWaypointSnapshot("Camp", "C", new WaypointPos(x, 70, 12), 0xFFAA00,
                45, true, List.of("home"), "Mountain", DIAMOND);
        var list = new RemoteListSnapshot("Houses", new RemoteRevision(listRevision), Map.of("Base", base, "Arena", base));
        var snapshot = new RemoteCatalogSnapshot(remote, revision, Map.of("custom:world", Map.of("Homes", list)),
                java.time.Instant.EPOCH);
        byte[] bytes = new ApplicationCodec(ProtocolLimits.DEFAULT).encodeCatalog(snapshot);
        var request = UUID.randomUUID();
        index.connected(remote, this, TransportMode.NOISE_KK, ProtocolLimits.DEFAULT);
        index.receive(remote, this, new TcpChannel.Received(new ApplicationEnvelope(0, request,
                new ApplicationMessage.CatalogMetadata(remote, "Survival", revision, CatalogExportPolicy.PUBLIC,
                        "minecraft:compass")), null));
        index.receive(remote, this, new TcpChannel.Received(new ApplicationEnvelope(0, request,
                new ApplicationMessage.CatalogSnapshot(remote, revision, UUID.randomUUID(), 0, bytes.length,
                        new ApplicationMessage.Bytes(bytes))), snapshot));
        server.setRemoteCatalogStore(new RemoteCatalogStore(index));
    }

    private void remoteDetails() throws Exception {
        grants.put("server_waypoint.command.remote.tp", true);
        publishRemote(3, 1, 42);
        run("ui");
        click(Action.REMOTE);
        click(Action.SERVER);
        click(Action.DETAILS);
    }

    @Test void remoteDialogsRenderPublishedWaypointIcons() throws Exception {
        icons = SPRITES;
        publishRemote(3, 1, 42);
        run("ui");
        click(Action.REMOTE);
        click(Action.SERVER);
        assertEquals("diamond-sprite Camp (Arena) · Homes · custom:world", labels().get(0));
        click(Action.DETAILS);
        assertTrue(body().contains("diamond-sprite Camp (Arena)"), body());
    }

    @Test void remotePickerFiltersUnavailableServersAndRestoresSearchSortAndPage() throws Exception {
        WaypointServerCore.CONFIG = new Gson().fromJson("{\"defaultPageLimit\":1}", Config.class);
        index.connected(new RemoteServerId("offline"), this, TransportMode.NOISE_KK, ProtocolLimits.DEFAULT);
        server.setRemoteCatalogStore(new RemoteCatalogStore(index));
        run("ui");
        assertFalse(choices().contains(Action.REMOTE));
        publishRemote(3, 1, 42);
        run("ui");
        click(Action.REMOTE);
        assertEquals(List.of(Action.SERVER, Action.BACK), choices());
        clickLabel("Survival (survival)");
        reply(alice, id(Action.SEARCH), "home");
        click(Action.SORT);
        assertEquals(List.of("Published order", "A to Z", "Z to A", "By hue", "Hue reversed", "Back"), labels());
        clickLabel("Z to A");
        assertTrue(labels().get(0).contains("Base"));
        click(Action.NEXT);
        var second = labels();
        assertTrue(second.get(0).contains("Arena"));
        click(Action.DETAILS);
        assertTrue(body().contains("42, 70, 12") && body().contains("Mountain") && body().contains("custom:world"));
        assertEquals(List.of(Action.BACK), choices());
        click(Action.BACK);
        assertEquals(second, labels());
        assertEquals("home", screens.get(alice).search());
        assertTrue(body().contains("Page 2 of 2"));
        click(Action.BACK);
        click(Action.BACK);
        assertEquals(WaypointDialogs.Page.PICKER, screens.get(alice).page());
        assertTrue(messages.isEmpty());
    }

    @Test void remoteRechecksCatalogAndListBeforeOneExactHandoff() throws Exception {
        remoteDetails();
        assertEquals(List.of(Action.TELEPORT, Action.BACK), choices());
        publishRemote(4, 1, 42);
        click(Action.TELEPORT);
        assertTrue(requests.isEmpty());
        assertTrue(body().contains("Review"));
        publishRemote(5, 2, 87);
        click(Action.TELEPORT);
        assertTrue(requests.isEmpty());
        assertTrue(body().contains("87, 70, 12"));
        String travel = id(Action.TELEPORT);
        reply(bob, travel, null);
        assertTrue(requests.isEmpty());
        reply(alice, travel, null);
        reply(alice, travel, null);
        assertEquals(1, requests.size());
        var target = requests.get(0);
        assertEquals(remote, target.key().serverId());
        assertEquals("custom:world", target.key().dimensionName());
        assertEquals("Homes", target.key().listName());
        assertEquals("Arena", target.key().waypointName());
        assertEquals(new RemoteRevision(5), target.catalogRevision());
        assertEquals(new RemoteRevision(2), target.listRevision());
        assertEquals(0, teleports);
    }

    @Test void remoteRejectsDifferentListRevisionEvenAtSameCatalogRevision() throws Exception {
        remoteDetails();
        publishRemote(new CatalogIndex(CatalogCacheLimits.DEFAULT), remote, 3, 2, 91);
        click(Action.TELEPORT);
        assertTrue(requests.isEmpty());
        assertTrue(body().contains("91, 70, 12"));
        assertTrue(body().contains("Waypoints on Survival (survival) changed"));
    }

    @Test void remotePickerPagesDistinguishMatchingServersAndDropExpiredSelections() throws Exception {
        WaypointServerCore.CONFIG = new Gson().fromJson("{\"defaultPageLimit\":1}", Config.class);
        var other = new RemoteServerId("creative");
        publishRemote(index, other, 3, 1, 20);
        publishRemote(3, 1, 42);
        var snapshot = server.remoteCatalogStore().snapshot().get(remote).snapshot();
        var denied = new CatalogReceiver.View(snapshot, RemoteCatalogState.UNAUTHORIZED, "Denied",
                TransportMode.NOISE_KK, "minecraft:compass");
        assertFalse(RemoteBrowser.readable(denied));
        run("ui");
        click(Action.REMOTE);
        assertEquals("Survival (creative)", labels().get(0));
        click(Action.NEXT);
        clickLabel("Survival (survival)");
        reply(alice, id(Action.SEARCH), "absent");
        assertTrue(body().contains("Nothing matches"));
        click(Action.CLEAR);
        click(Action.DETAILS);
        assertTrue(body().contains("42, 70, 12"));
        click(Action.BACK);
        click(Action.BACK);
        assertEquals("Survival (survival)", labels().get(0));
        click(Action.SERVER);
        index.expire(remote);
        click(Action.DETAILS);
        assertEquals(List.of(Action.SERVER, Action.BACK), choices());
        assertEquals("Survival (creative)", labels().get(0));
        assertFalse(body().contains("Mountain"));
    }

    @Test void remoteStaleRemainsReadableUntilExpiryAndDenialsHideTravel() throws Exception {
        remoteDetails();
        index.disconnected(remote, this);
        click(Action.TELEPORT);
        assertTrue(body().contains("Mountain") && body().contains("Teleport is unavailable"));
        assertEquals(List.of(Action.BACK), choices());
        grants.put("server_waypoint.command.remote.tp", false);
        click(Action.BACK);
        click(Action.DETAILS);
        assertFalse(body().contains("Teleport"));
        assertEquals(List.of(Action.BACK), choices());
        index.expire(remote);
        click(Action.BACK);
        assertFalse(choices().contains(Action.REMOTE));
        assertFalse(body().contains("Mountain"));
        assertTrue(requests.isEmpty());
    }

    @Test void remoteRevocationWhileDetailsAreOpenNeverInitiatesTravel() throws Exception {
        remoteDetails();
        grants.put("server_waypoint.command.remote.tp", false);
        click(Action.TELEPORT);
        assertEquals(List.of(Action.BACK), choices());
        assertFalse(body().contains("Teleport"));
        grants.put("server_waypoint.command.remote.tp", true);
        click(Action.BACK);
        click(Action.DETAILS);
        grants.put("server_waypoint.command.remote.list", false);
        click(Action.TELEPORT);
        assertFalse(choices().contains(Action.REMOTE));
        assertFalse(body().contains("Mountain"));
        assertTrue(requests.isEmpty());
    }

    @AfterEach void tearDown() {
        WaypointServerCore.CONFIG = previous;
        assertTrue(sharedUpdates.isEmpty(), "Unexpected broadcast from a private operation");
    }

    @Test void copyAdditionRejectsQuotaInvalidDisplayAndRevokedPermissionsWithoutCreatingAList() throws Exception {
        add();
        WaypointServerCore.CONFIG = new Gson().fromJson("{\"privateWaypoints\":{\"maxWaypointsPerPlayer\":1}}", Config.class);
        run("private add overworld Other position Copy C red 0 false \"\" \"\" display_name Pretty");
        assertNull(waypoint(alice,"Copy"));
        server.withCollection(WaypointCollectionKey.privateFor(alice), files -> {
            assertNull(files.getWaypointFileManager("overworld").getWaypointListByName("Other")); return null;
        });
        WaypointServerCore.CONFIG = new Config();
        run("private add overworld Other position Copy C red 0 false \"\" \"\" display_name \"{invalid json}\"");
        server.withCollection(WaypointCollectionKey.privateFor(alice), files -> {
            assertNull(files.getWaypointFileManager("overworld").getWaypointListByName("Other")); return null;
        });
        grants.put("server_waypoint.command.private.add",false);
        assertThrows(CommandSyntaxException.class, () -> run("private add overworld Other position Copy C red 0 false \"\" \"\" display_name Pretty"));
        assertNotNull(waypoint(alice,"Base"));
    }

    @Test void copiedDisplayNameIsAddedAtomicallyWithAllMetadata() throws Exception {
        dispatcher.execute("wp private add overworld Homes position Base H red 90 false \"mine, home\" \"<blue>description\" icon minecraft:diamond display_name \"<gold>Home\"", source);
        server.withCollection(WaypointCollectionKey.privateFor(alice), files -> {
            SimpleWaypoint copied = files.getWaypointFileManager("overworld").getWaypointListByName("Homes").getWaypointByName("Base");
            assertEquals("<gold>Home", copied.displayName());
            assertEquals("<blue>description", copied.description());
            assertEquals(List.of("mine", "home"), copied.keywords());
            return null;
        });
    }

    @Test
    void privateCommandSendsOnlyOwnerDataAndRechecksReadPermissionForEverySend() throws Exception {
        add();
        assertFalse(privateUpdates.isEmpty());
        assertTrue(privateRecipients.stream().allMatch(alice::equals));
        assertTrue(privateUpdates.stream().allMatch(update -> update.scope() == _959.server_waypoint.core.collection.WaypointScope.PRIVATE));
        privateUpdates.clear();
        grants.put("server_waypoint.command.private.list", false);
        run("private edit waypoint overworld Homes Base set yaw 10");
        assertFalse(privateUpdates.isEmpty());
        assertTrue(privateUpdates.stream().allMatch(update -> update instanceof _959.server_waypoint.core.network.message.WaypointCollectionStateMessage state
                && !state.readable()));
        assertEquals(10, waypoint(alice, "Base").yaw());
    }

    private void run(String command) throws Exception { dispatcher.execute(command.isEmpty() ? "wp" : "wp " + command, source); }
    private SimpleWaypoint waypoint(UUID owner, String name) throws Exception {
        return server.withCollection(WaypointCollectionKey.privateFor(owner), files -> {
            var dimension = files.getWaypointFileManager("overworld");
            var list = dimension == null ? null : dimension.getWaypointListByName("Homes");
            return list == null ? null : list.getWaypointByName(name);
        });
    }
    private void add() throws Exception { run("private add overworld Homes position Base B FFAA00 90 false \"home, base\" \"My home\""); }
    private static List<String> clicks(Component component) {
        List<String> result = new ArrayList<>();
        if (component.clickEvent() != null) result.add(component.clickEvent().value());
        for (Component child : component.children()) result.addAll(clicks(child));
        if (component instanceof TranslatableComponent text) {
            for (var argument : text.arguments()) if (argument.value() instanceof Component value) result.addAll(clicks(value));
        }
        return result;
    }

    @Test void invalidListOptionsFailAtTheArgumentBeforeStorageOrScheduling() {
        queue = true;
        for (String prefix : List.of("wp private list", "wp private list all", "wp private list overworld",
                "wp private list overworld Homes")) {
            for (String suffix : List.of("sort invalid", "sort NAME", "sort name order invalid",
                    "sort default order descending", "view invalid", "page 0", "limit 101")) {
                String input = prefix + " " + suffix;
                CommandSyntaxException failure = assertThrows(CommandSyntaxException.class,
                        () -> dispatcher.execute(input, source), input);
                String invalid = suffix.substring(suffix.lastIndexOf(' ') + 1);
                assertEquals(input.lastIndexOf(invalid), failure.getCursor(), input);
                assertTrue(queued.isEmpty(), "Invalid options must not schedule an owner operation");
                assertFalse(Files.exists(root.resolve("private-waypoints")), input);
                assertTrue(messages.isEmpty());
                assertTrue(errors.isEmpty(), "Brigadier must receive the original syntax error");
            }
        }
    }

    @Test void boundedOptionSuggestionsDoNotLoadAnOwnerStore() {
        String input = "wp private list all sort na";
        assertEquals(List.of("name"), dispatcher.getCompletionSuggestions(dispatcher.parse(input, source))
                .join().getList().stream().map(s -> s.getText()).toList());
        assertFalse(Files.exists(root.resolve("private-waypoints")));
    }

    @Test void commandTreeCopyChecksPrivateListPermissionOnceForTheBranch() {
        var list = dispatcher.getRoot().getChild("wp").getChild("private").getChild("list");
        permissionChecks.clear();
        assertTrue(usableNodes(list) > 1000);
        assertEquals(1, permissionChecks.get("server_waypoint.command.private.list"));
        grants.put("server_waypoint.command.private.list", false);
        permissionChecks.clear();
        assertEquals(0, usableNodes(list));
        assertEquals(1, permissionChecks.get("server_waypoint.command.private.list"));
    }

    private int usableNodes(com.mojang.brigadier.tree.CommandNode<TestSource> node) {
        if (!node.canUse(source)) return 0;
        return 1 + node.getChildren().stream().mapToInt(this::usableNodes).sum();
    }

    @Test void privateOptionsAndOwnerSuggestionsWorkThroughNestedRedirects() throws Exception {
        dispatcher.register(com.mojang.brigadier.builder.LiteralArgumentBuilder.<TestSource>literal("run")
                .redirect(dispatcher.getRoot()));
        add();
        for (String prefix : List.of("", "run ", "run run ")) {
            String input = prefix + "wp private list all sort invalid";
            var failure = assertThrows(CommandSyntaxException.class, () -> dispatcher.execute(input, source));
            assertEquals(input.indexOf("invalid"), failure.getCursor());
            String completion = prefix + "wp private list all sort di";
            var suggestions = dispatcher.getCompletionSuggestions(dispatcher.parse(completion, source)).join().getList();
            assertEquals(List.of("distance"), suggestions.stream().map(s -> s.getText()).toList());
            assertEquals(completion.length() - 2, suggestions.get(0).getRange().getStart());
            assertEquals(1, dispatcher.execute(prefix + "wp private list all sort name order descending limit 3 view tree page 1", source));
            assertTrue(errors.isEmpty());
            String ownerCompletion = prefix + "wp private remove overworld ";
            assertEquals(List.of("Homes"), dispatcher.getCompletionSuggestions(dispatcher.parse(ownerCompletion, source))
                    .join().getList().stream().map(s -> s.getText()).toList());
        }
    }

    @Test void isolatesIdenticalNamesAndPersistsFullProperties() throws Exception {
        server.putWaypointList("overworld", new WaypointList("Homes", 1, List.of(
                new SimpleWaypoint("Base", "B", new WaypointPos(1, 2, 3), 0x123456, 0, true))));
        add();
        executor = bob;
        add();
        run("private edit waypoint overworld Homes Base set identifier Mine");
        assertNotNull(waypoint(alice, "Base"));
        assertNull(waypoint(bob, "Base"));
        assertNotNull(waypoint(bob, "Mine"));
        assertEquals(new WaypointPos(1, 2, 3), server.getWaypointFileManager("overworld")
                .getWaypointListByName("Homes").getWaypointByName("Base").pos());
        assertEquals("My home", waypoint(alice, "Base").description());
        assertEquals(90, waypoint(alice, "Base").yaw());
        assertTrue(Files.exists(root.resolve("private-waypoints").resolve(alice.toString())));
    }

    @Test void menuHelpDetailsAndActionsKeepPrivatePrefix() throws Exception {
        add();
        for (String command : List.of("private", "private help", "private help add", "private list all",
                "private details waypoint overworld Homes Base", "private details list overworld Homes")) run(command);
        var commands = messages.stream().flatMap(message -> clicks(message).stream()).toList();
        assertFalse(commands.isEmpty());
        assertTrue(commands.stream().allMatch(command -> command.startsWith("/wp private")), commands.toString());
        assertFalse(commands.stream().anyMatch(command -> command.contains("upload") || command.contains("download")));
    }

    @Test void noPlayerFailsBeforeStorageAndPrivateTeleportUsesDedicatedGrant() throws Exception {
        executor = null;
        run("private list");
        assertFalse(errors.isEmpty());
        assertFalse(Files.exists(root.resolve("private-waypoints")));
        executor = alice;
        add();
        grants.put("server_waypoint.command.tp", true);
        assertThrows(CommandSyntaxException.class, () -> run("private tp overworld Homes Base"));
        grants.put("server_waypoint.command.private.tp", true);
        assertDoesNotThrow(() -> run("private tp overworld Homes Base"));
        assertEquals(source.position(), destination);
    }

    @Test void restoreIsOwnerAndCollectionBoundAndSingleUse() throws Exception {
        add();
        messages.clear();
        run("private remove overworld Homes Base");
        String restore = messages.stream().flatMap(message -> clicks(message).stream())
                .filter(command -> command.startsWith("/wp private restore ")).findFirst().orElseThrow();
        executor = bob;
        dispatcher.execute(restore.substring(1), source);
        assertNull(waypoint(bob, "Base"));
        executor = alice;
        run(restore.substring("/wp private ".length()));
        assertNull(waypoint(alice, "Base"));
        dispatcher.execute(restore.substring(1), source);
        assertNotNull(waypoint(alice, "Base"));
        run("private remove overworld Homes Base");
        dispatcher.execute(restore.substring(1), source);
        assertNull(waypoint(alice, "Base"));
    }

    @Test void suggestionsUseOnlyExecutingOwner() throws Exception {
        add();
        executor = bob;
        var suggestions = dispatcher.getCompletionSuggestions(dispatcher.parse("wp private remove overworld ", source)).join();
        assertTrue(suggestions.isEmpty());
        executor = alice;
        suggestions = dispatcher.getCompletionSuggestions(dispatcher.parse("wp private remove overworld ", source)).join();
        assertEquals(List.of("Homes"), suggestions.getList().stream().map(s -> s.getText()).toList());
    }

    @Test void executeAsUsesExecutingPlayerInsteadOfTheOriginalCommander() throws Exception {
        add();
        assertNotNull(waypoint(alice, "Base"));
        assertNull(waypoint(bob, "Base"));
        assertFalse(messages.isEmpty());
    }

    @Test void queuedWorkRetainsAuthenticatedOwnerAndRechecksPermission() throws Exception {
        queue = true;
        add();
        executor = bob;
        queued.remove(0).run();
        assertNotNull(waypoint(alice, "Base"));
        assertNull(waypoint(bob, "Base"));
        add();
        grants.put("server_waypoint.command.private.add", false);
        queued.remove(0).run();
        assertNull(waypoint(bob, "Base"));
    }

    @Test void privateNavigationRefreshAndRemovalKeepCollectionIdentity() throws Exception {
        add();
        run("private navigate overworld Homes Base bossbar");
        assertEquals(WaypointCollectionKey.privateFor(alice), navigation.status(alice).session().target().collectionKey());
        executor = bob;
        add();
        run("private edit waypoint overworld Homes Base set identifier BobBase");
        assertEquals("Base", navigation.status(alice).session().target().waypointName());
        executor = alice;
        run("private edit list overworld Homes set identifier Renamed");
        assertEquals("Renamed", navigation.status(alice).session().target().listName());
        run("private remove overworld Renamed Base");
        assertEquals(NavigationResult.Code.NO_ACTIVE_SESSION, navigation.status(alice).code());
    }

    @Test void sharedMenuAndNavigationUseThePrivateTargetsTeleportPermission() throws Exception {
        add();
        run("private navigate overworld Homes Base bossbar");
        grants.put("server_waypoint.command.tp", true);
        messages.clear();
        run("navigate");
        run("");
        assertTrue(messages.stream().flatMap(message -> clicks(message).stream())
                .noneMatch(command -> command.startsWith("/wp private tp")));
        grants.put("server_waypoint.command.private.tp", true);
        messages.clear();
        run("navigate");
        assertTrue(messages.stream().flatMap(message -> clicks(message).stream())
                .anyMatch(command -> command.startsWith("/wp private tp")));
    }

    @Test void quotaAndCollisionFailuresDoNotConsumeRestore() throws Exception {
        add();
        messages.clear();
        run("private remove overworld Homes Base");
        String restore = messages.stream().flatMap(message -> clicks(message).stream())
                .filter(command -> command.startsWith("/wp private restore ")).findFirst().orElseThrow().substring(1);
        add();
        dispatcher.execute(restore, source);
        assertFalse(errors.isEmpty());
        run("private edit waypoint overworld Homes Base set identifier Occupied");
        WaypointServerCore.CONFIG = new Gson().fromJson("{\"privateWaypoints\":{\"maxWaypointsPerPlayer\":1}}", Config.class);
        dispatcher.execute(restore, source);
        assertNull(waypoint(alice, "Base"));
        run("private remove overworld Homes Occupied");
        dispatcher.execute(restore, source);
        assertNotNull(waypoint(alice, "Base"));
    }

    @Test void emptyListLifecycleAndQuotaFailureDoNotLeakLists() throws Exception {
        run("private add overworld Empty");
        run("private details list overworld Empty");
        run("private edit list overworld Empty set display-name Pretty");
        run("private remove overworld Empty");
        add();
        WaypointServerCore.CONFIG = new Gson().fromJson("{\"privateWaypoints\":{\"maxListsPerPlayer\":1}}", Config.class);
        run("private add overworld Rejected position Extra");
        assertEquals(Integer.valueOf(1), server.withCollection(WaypointCollectionKey.privateFor(alice), files ->
                files.getWaypointFileManager("overworld").getWaypointLists().size()));
        assertFalse(errors.isEmpty());
    }

    @Test void failedPersistenceSuppressesSuccessAndPreservesRestoreToken() throws Exception {
        add();
        run("private remove overworld Homes Base");
        String restore = messages.stream().flatMap(message -> clicks(message).stream())
                .filter(command -> command.startsWith("/wp private restore ")).findFirst().orElseThrow().substring(1);
        Path file = server.withCollection(WaypointCollectionKey.privateFor(alice), files ->
                files.getWaypointFileManager("overworld").getDimensionFile());
        Files.delete(file);
        Files.createDirectory(file);
        Files.writeString(file.resolve("block-save"), "blocked");
        messages.clear();
        dispatcher.execute(restore, source);
        assertTrue(messages.isEmpty(), "No durable success before save");
        assertFalse(errors.isEmpty());
        Files.delete(file.resolve("block-save"));
        Files.delete(file);
        run("private remove overworld Homes Base");
        dispatcher.execute(restore, source);
        assertNotNull(waypoint(alice, "Base"));
    }

    @Test void privateListDenialHidesBrowseAndHelpAndSharedMenuExposesPrivate() throws Exception {
        run("");
        assertTrue(messages.stream().flatMap(message -> clicks(message).stream()).anyMatch("/wp private"::equals));
        grants.put("server_waypoint.command.private.list", false);
        assertThrows(CommandSyntaxException.class, () -> run("private list"));
        messages.clear();
        run("private");
        run("private help");
        assertTrue(messages.stream().flatMap(message -> clicks(message).stream())
                .noneMatch(command -> command.startsWith("/wp private list") || command.contains("help list")
                        || command.contains("help details")));
    }

    @Test void propertyEditsAndClearOperationsUseThePrivateStore() throws Exception {
        add();
        for (String tail : List.of("set display-name Pretty", "set initials P", "set position position",
                "set color 123456", "set yaw 45", "set visibility global", "set keywords \"mine, home\"",
                "set description Updated", "set icon minecraft:diamond")) {
            run("private edit waypoint overworld Homes Base " + tail);
        }
        SimpleWaypoint updated = waypoint(alice, "Base");
        assertEquals("Pretty", updated.displayName());
        assertEquals("P", updated.initials());
        assertEquals(0x123456, updated.rgb());
        assertEquals(45, updated.yaw());
        assertTrue(updated.global());
        assertEquals("Updated", updated.description());
        assertEquals("minecraft:diamond", updated.icon().toString());
        for (String property : List.of("display-name", "keywords", "description", "icon")) {
            run("private edit waypoint overworld Homes Base clear " + property);
        }
        updated = waypoint(alice, "Base");
        assertEquals("Base", updated.displayName());
        assertTrue(updated.keywords().isEmpty());
        assertTrue(updated.description().isEmpty());
        assertNull(updated.icon());
        assertTrue(server.getFileManagerMap().isEmpty());
    }

    @Test void scopedClickGuardMeasuresThePrivatePrefix() {
        var viewer = new _959.server_waypoint.text.chat.Viewer(java.util.Set.of(), false, false,
                null, null, 0).withScope(_959.server_waypoint.core.collection.WaypointScope.PRIVATE);
        Component link = _959.server_waypoint.text.chat.Chat.link(viewer, Component.text("Long command"),
                net.kyori.adventure.text.format.NamedTextColor.AQUA,
                _959.server_waypoint.text.chat.Click.run("/wp " + "a".repeat(252)), null);
        assertNull(link.clickEvent());
    }
}
