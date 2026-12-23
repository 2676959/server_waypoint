package _959.server_waypoint.command;

import _959.server_waypoint.core.collection.WaypointCollectionKey;
import _959.server_waypoint.core.collection.WaypointScope;
import _959.server_waypoint.core.collection.PrivateWaypointStore;
import _959.server_waypoint.core.WaypointFilesManagerCore;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import _959.server_waypoint.text.chat.ChatIcons;
import _959.server_waypoint.core.logging.PlayerActionLog;
import _959.server_waypoint.crossserver.authorization.RemotePermissions;
import _959.server_waypoint.crossserver.handoff.RemoteTeleportInitiator;
import _959.server_waypoint.crossserver.handoff.TeleportCoordinatorLog;
import _959.server_waypoint.crossserver.protocol.ApplicationMessage.Result;
import _959.server_waypoint.crossserver.pairing.StaticKeyGenerator;

import _959.server_waypoint.command.permission.PermissionKeys;
import _959.server_waypoint.command.permission.PermissionManager;
import _959.server_waypoint.config.Config;
import _959.server_waypoint.core.WaypointFileManager;
import _959.server_waypoint.core.WaypointServerCore;
import _959.server_waypoint.core.edit.EditResultStatus;
import _959.server_waypoint.core.edit.EditTarget;
import _959.server_waypoint.core.edit.PatchField;
import _959.server_waypoint.core.edit.WaypointListPatch;
import _959.server_waypoint.core.edit.WaypointPatch;
import _959.server_waypoint.core.network.ChunkedMessage;
import _959.server_waypoint.core.network.WaypointBroadcast;
import _959.server_waypoint.core.network.WaypointScopedMessage;
import _959.server_waypoint.core.network.WaypointCollectionDelivery;
import _959.server_waypoint.core.network.ChunkedMessageSendResult;
import _959.server_waypoint.core.network.PlatformMessageSender;
import _959.server_waypoint.core.network.MessageEncodingException;
import _959.server_waypoint.core.network.buffer.UploadRequestBuffer;
import _959.server_waypoint.core.network.codec.ChunkedMessageManager;
import _959.server_waypoint.core.network.message.WaypointModificationMessage;
import _959.server_waypoint.core.network.message.WaypointListUpdateMessage;
import _959.server_waypoint.core.network.data.WaypointData;
import _959.server_waypoint.core.waypoint.SimpleWaypoint;
import _959.server_waypoint.core.waypoint.WaypointList;
import _959.server_waypoint.core.waypoint.WaypointModificationType;
import _959.server_waypoint.core.waypoint.WaypointPos;
import _959.server_waypoint.core.network.upload.UploadConflictPolicy;
import _959.server_waypoint.core.network.upload.UploadCoordinator;
import _959.server_waypoint.core.network.upload.UploadScope;
import _959.server_waypoint.core.network.upload.UploadTarget;
import _959.server_waypoint.core.waypoint.WaypointQueryEngine;
import _959.server_waypoint.core.waypoint.WaypointSorting;
import _959.server_waypoint.navigation.NavigationMethod;
import _959.server_waypoint.navigation.NavigationResult;
import _959.server_waypoint.navigation.NavigationService;
import _959.server_waypoint.navigation.NavigationSession;
import _959.server_waypoint.navigation.NavigationTarget;
import _959.server_waypoint.navigation.TextDisplayTransformation;
import _959.server_waypoint.core.restore.WaypointRestoreRegistry;
import _959.server_waypoint.text.chat.ChatLines;
import _959.server_waypoint.text.chat.DimensionStyle;
import _959.server_waypoint.text.chat.ListQuery;
import _959.server_waypoint.text.chat.ListView;
import _959.server_waypoint.text.chat.Viewer;
import _959.server_waypoint.text.feedback.DimensionScreens;
import _959.server_waypoint.text.feedback.Errors;
import _959.server_waypoint.text.feedback.Broadcasts;
import _959.server_waypoint.text.feedback.DetailsScreen;
import _959.server_waypoint.text.feedback.NavigationScreens;
import _959.server_waypoint.text.feedback.UploadScreens;
import _959.server_waypoint.text.feedback.WaypointRefs;
import _959.server_waypoint.text.feedback.Results;
import _959.server_waypoint.text.feedback.ListScreen;
import _959.server_waypoint.text.feedback.PickerScreens;
import _959.server_waypoint.text.feedback.HelpScreen;
import _959.server_waypoint.text.feedback.HelpTopics;
import _959.server_waypoint.dialog.RemoteBrowser;
import _959.server_waypoint.dialog.WaypointBrowser;
import _959.server_waypoint.dialog.WaypointDialogs;
import _959.server_waypoint.core.WaypointChange;
import _959.server_waypoint.dialog.WaypointEditor;
import _959.server_waypoint.text.feedback.MenuScreen;
import _959.server_waypoint.text.feedback.PlacedWaypoint;
import _959.server_waypoint.util.TriConsumer;
import _959.server_waypoint.util.WaypointInitials;
import _959.server_waypoint.util.NamespacedId;
import _959.server_waypoint.core.waypoint.WaypointIconPolicy;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.Message;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.*;

import static _959.server_waypoint.core.WaypointServerCore.CONFIG;
import static _959.server_waypoint.core.waypoint.WaypointModificationType.ADD_LIST;
import static _959.server_waypoint.core.waypoint.WaypointModificationType.REMOVE_LIST;
import static _959.server_waypoint.text.FormattedTextHelper.*;
import static _959.server_waypoint.translation.LanguageFilesManager.getExternalLoadedLanguages;
import static _959.server_waypoint.util.ColorUtils.*;
import static _959.server_waypoint.util.StringCommandBuilder.escapeListName;
import static _959.server_waypoint.util.WaypointInitials.SINGLE_WORD_REGEX;
import static com.mojang.brigadier.arguments.BoolArgumentType.bool;
import static com.mojang.brigadier.arguments.BoolArgumentType.getBool;
import static com.mojang.brigadier.arguments.FloatArgumentType.floatArg;
import static com.mojang.brigadier.arguments.FloatArgumentType.getFloat;
import static com.mojang.brigadier.arguments.IntegerArgumentType.getInteger;
import static com.mojang.brigadier.arguments.IntegerArgumentType.integer;
import static com.mojang.brigadier.arguments.StringArgumentType.getString;
import static com.mojang.brigadier.arguments.StringArgumentType.string;
import static com.mojang.brigadier.builder.LiteralArgumentBuilder.literal;
import static com.mojang.brigadier.builder.RequiredArgumentBuilder.argument;
import static net.kyori.adventure.text.Component.*;
import static net.kyori.adventure.text.Component.translatable;

public abstract class CoreWaypointCommand<S, K, P, D, B, I> {
    protected final PlatformMessageSender<S, P> sender;
    private final WaypointBroadcast<S, K, P> waypointBroadcast;
    private final WaypointServerCore waypointServer;
    // Brigadier handlers are synchronous. These bindings bridge the shared registration helpers;
    // queued commands capture their authenticated collection before scheduling and borrow on execution.
    // No binding or borrowed manager escapes the callback, including suggestion construction.
    private final ThreadLocal<WaypointScope> commandMode = ThreadLocal.withInitial(() -> WaypointScope.SHARED);
    private final ThreadLocal<PrivateInvocation> privateInvocation = new ThreadLocal<>();

    private final RemoteWaypointCommand<S> remoteCommand;
    private @Nullable WaypointDialogs<P> dialogs;
    private volatile RemoteTeleportInitiator<S> remoteTeleport = (source, selection, feedback) -> feedback.accept(new RemoteTeleportInitiator.Feedback(Result.UNSUPPORTED));

    private final PermissionKeys<K> permissionKeys;
    private final PermissionManager<S, K, P> permissionManager;
    private final NavigationService<P> navigationService;
    private final WaypointRestoreRegistry<String> restoreRegistry;
    private final Supplier<ArgumentType<D>> dimensionArgumentProvider;
    private final Supplier<ArgumentType<B>> blockPosArgumentProvider;
    private final Supplier<ArgumentType<I>> iconArgumentProvider;
    private final UploadCoordinator<P> uploadCoordinator;
    private final SuggestionProvider<S> WAYPOINT_NAME_SUGGESTION = new WaypointNameSuggestion();
    private final SuggestionProvider<S> WAYPOINT_LIST_SUGGESTION = new WaypointListSuggestion();
    private final SuggestionProvider<S> NAME_INITIALS_SUGGESTION = new NameInitialsSuggestion();
    private final SuggestionProvider<S> PLAYER_YAW_SUGGESTION = new PlayerYawSuggestion();
    private final SuggestionProvider<S> HEX_COLOR_CODE_SUGGESTION = new HexColorCodeSuggestion();
    private final SuggestionProvider<S> ICON_SUGGESTION = this::suggestIconIds;
    public static final String WAYPOINT_COMMAND = "wp";
    public static final String HELP_COMMAND = "help";
    public static final String ADD_COMMAND = "add";
    public static final String EDIT_COMMAND = "edit";
    public static final String DETAILS_COMMAND = "details";
    public static final String RESTORE_COMMAND = "restore";
    public static final String SET_COMMAND = "set";
    public static final String CLEAR_COMMAND = "clear";
    public static final String LIST_TARGET = "list";
    public static final String WAYPOINT_TARGET = "waypoint";
    public static final String REMOVE_COMMAND = "remove";
    public static final String LIST_COMMAND = "list";
    public static final String DOWNLOAD_COMMAND = "download";
    public static final String UPLOAD_COMMAND = "upload";
    public static final String UPLOAD_FORCE_COMMAND = "force";
    public static final String UPLOAD_SERVER_COMMAND = "server";
    public static final String UPLOAD_LOCAL_COMMAND = "local";
    public static final String UPLOAD_DELETE_COMMAND = "delete";
    public static final String UPLOAD_SOURCE_ARG = "source";
    public static final String TP_COMMAND = "tp";
    public static final String RELOAD_COMMAND = "reload";
    public static final String GENERATE_KEY_COMMAND = "sw-cross-server-keygen";
    public static final String NAVIGATE_COMMAND = "navigate";
    public static final String USE_COMMAND = "use";
    public static final String DISABLE_COMMAND = "disable";
    public static final String TRANSFORMATION_COMMAND = "transformation";
    public static final String RESET_COMMAND = "reset";
    public static final String SEARCH_COMMAND = "search";
    public static final String SORT_COMMAND = "sort";
    public static final String ORDER_COMMAND = "order";
    public static final String PAGE_COMMAND = "page";
    public static final String LIMIT_COMMAND = "limit";
    public static final String VIEW_COMMAND = "view";
    public static final String TREE_VIEW = "tree";
    public static final String FLAT_VIEW = "flat";
    public static final String CONFIG_LITERAL_NODE = "config";
    public static final String DIMENSION_ARG = "dimension";
    public static final String LIST_NAME_ARG = "list identifier";
    public static final String WAYPOINT_NAME_ARG = "waypoint identifier";
    public static final String VALUE_ARG = "value";
    public static final String TOKEN_ARG = "token";
    public static final String INITIALS_ARG = "initials";
    public static final String POS_ARG = "position";
    public static final String YAW_ARG = "yaw";
    public static final String COLOR_ARG = "color";
    public static final String VISIBILITY_ARG = "global";
    public static final String KEYWORDS_ARG = "keywords";
    public static final String DESCRIPTION_ARG = "description";
    public static final String ICON_ARG = "icon";
    private static final String ADD_DISPLAY_NAME_ARG = "add display name";
    public static final String SEARCH_QUERY_ARG = "search query";
    public static final String PAGE_NUMBER_ARG = "page number";
    public static final String PAGE_LIMIT_ARG = "page limit";
    public static final String TRANSLATION_X_ARG = "translation x";
    public static final String TRANSLATION_Y_ARG = "translation y";
    public static final String TRANSLATION_Z_ARG = "translation z";
    public static final String ROTATION_X_ARG = "rotation x";
    public static final String ROTATION_Y_ARG = "rotation y";
    public static final String ROTATION_Z_ARG = "rotation z";
    public static final String SCALE_X_ARG = "scale x";
    public static final String SCALE_Y_ARG = "scale y";
    public static final String SCALE_Z_ARG = "scale z";
    public static final String RANDOM_COLOR = "random";
    public static final int MAX_PAGE_LIMIT = Config.MAX_PAGE_LIMIT;

    public CoreWaypointCommand(
            WaypointServerCore waypointServer,
            PlatformMessageSender<S, P> sender,
            PermissionManager<S, K, P> permissionManager,
            NavigationService<P> navigationService,
            UploadCoordinator<P> uploadCoordinator,
            Supplier<ArgumentType<D>> dimensionArgument,
            Supplier<ArgumentType<B>> blockPositionArgument,
            Supplier<ArgumentType<I>> iconArgument
    ) {
        this.waypointServer = waypointServer;
        this.sender = sender;
        this.waypointBroadcast = new WaypointBroadcast<>(sender, permissionManager);
        var remotePermissions = new RemotePermissions<>(permissionManager, () -> CONFIG.CommandPermission(), this::getPlayer);
        this.remoteCommand = new RemoteWaypointCommand<>(waypointServer::remoteCatalogStore, sender::sendMessage,
                sender::sendError, () -> CONFIG.defaultPageLimit(),
                remotePermissions::canList, remotePermissions::canRequestTeleport,
                (source, selection, feedback) -> {
                    PlayerActionLog.Context actor = actor(source);
                    var key = selection.key();
                    PlayerActionLog.log(actor, "remote_tp", "requested", "server", key.serverId().value(),
                            "dimension", key.dimensionName(), "list", key.listName(), "waypoint", key.waypointName());
                    remoteTeleport.initiate(source, selection, result -> {
                        PlayerActionLog.log(actor, "remote_tp", result.result().name().toLowerCase(Locale.ROOT),
                                "server", key.serverId().value(), "dimension", key.dimensionName(),
                                "list", key.listName(), "waypoint", key.waypointName(),
                                "reason", result.permissions() == null ? null :
                                        TeleportCoordinatorLog.permissionFailure(result.permissionServer(), result.permissions()));
                        feedback.accept(result);
                    });
                },
                source -> HelpScreen.topic(this.viewer(source), HelpTopics.Topic.REMOTE, false, Set.of()),
                this::viewer, iconArgument,
                context -> getArgument(context, RemoteWaypointCommand.DIMENSION).toString());
        this.permissionManager = permissionManager;
        this.navigationService = Objects.requireNonNull(navigationService, "navigationService");
        this.restoreRegistry = new WaypointRestoreRegistry<>();
        this.uploadCoordinator = Objects.requireNonNull(uploadCoordinator, "uploadCoordinator");
        this.dimensionArgumentProvider = dimensionArgument;
        this.blockPosArgumentProvider = blockPositionArgument;
        this.iconArgumentProvider = iconArgument;
        this.permissionKeys = permissionManager.keys;
    }

    private final class PrivateInvocation {
        private final WaypointCommandScope scope;
        private final P player;
        private final List<Runnable> afterPersistence;
        private final List<Runnable> onPersisted;

        private PrivateInvocation(WaypointCommandScope scope, P player, List<Runnable> afterPersistence,
                                  List<Runnable> onPersisted) {
            this.scope = scope;
            this.player = player;
            this.afterPersistence = afterPersistence;
            this.onPersisted = onPersisted;
        }
    }

    private boolean isPrivate() {
        return commandMode.get() == WaypointScope.PRIVATE;
    }

    private WaypointFilesManagerCore files() {
        return isPrivate() ? Objects.requireNonNull(privateInvocation.get(), "Private invocation").scope.files() : waypointServer;
    }

    private WaypointCollectionKey collectionKey() {
        return isPrivate() ? Objects.requireNonNull(privateInvocation.get(), "Private invocation").scope.collection()
                : WaypointCollectionKey.shared();
    }

    private WaypointQueryEngine queryEngine() {
        return new WaypointQueryEngine(files());
    }

    private P executingPlayer(S source) {
        PrivateInvocation invocation = privateInvocation.get();
        return invocation == null ? getPlayer(source) : invocation.player;
    }

    private <T> T inPrivateMode(Supplier<T> action) {
        return inMode(WaypointScope.PRIVATE, action);
    }

    private <T> T inMode(WaypointScope scope, Supplier<T> action) {
        WaypointScope previous = commandMode.get();
        commandMode.set(scope);
        try {
            return action.get();
        } finally {
            if (previous == WaypointScope.SHARED) commandMode.remove();
            else commandMode.set(previous);
        }
    }

    private void afterPersistence(Runnable action) {
        PrivateInvocation invocation = privateInvocation.get();
        if (invocation == null) action.run();
        else invocation.afterPersistence.add(action);
    }

    private void onPersisted(Runnable action) {
        PrivateInvocation invocation = privateInvocation.get();
        if (invocation == null) action.run();
        else invocation.onPersisted.add(action);
    }

    private void sendMessage(S source, Component message) {
        afterPersistence(() -> sender.sendMessage(source, message));
    }

    private void sendError(S source, Component message) {
        afterPersistence(() -> sender.sendError(source, message));
    }

    private void sendPlayerMessage(P player, Component message) {
        afterPersistence(() -> sender.sendPlayerMessage(player, message));
    }

    /** Install the connection-scoped source service; the lifecycle owner must close it before replacement. */
    public final void setRemoteTeleportInitiator(RemoteTeleportInitiator<S> initiator) {
        this.remoteTeleport = Objects.requireNonNull(initiator, "initiator");
    }

    protected abstract String toDimensionName(D dimensionArgument);
    protected abstract NamespacedId toIconId(I iconArgument);
    protected abstract CompletableFuture<Suggestions> suggestIconIds(CommandContext<S> context, SuggestionsBuilder builder);
    protected abstract WaypointPos toWaypointPos(S source, B blockPositionArgument);
    protected abstract boolean isDimensionValid(S source, D dimensionArgument);
    protected abstract void executeByServer(S source, Runnable task);

    /** Source-aware command work. Platforms may distinguish this from delayed background persistence. */
    protected void executeCollectionCommand(S source, Runnable task) {
        executeByServer(source, task);
    }
    protected abstract D getSourceDimension(S source);
    protected abstract WaypointPos getSourcePosition(S source);
    protected abstract float getSourceYaw(S source);
    protected abstract @Nullable P getPlayer(S source);
    protected abstract boolean isOperator(S source, P player);
    protected abstract boolean isServerConsoleWithHighestPermission(S source);
    protected abstract String getPlayerName(P player);
    /** The player's display name, such as a nickname or team prefix; {@link #getPlayerName} is the account name. */
    protected abstract Component getPlayerDisplayName(P player);
    protected abstract CompletionStage<Boolean> teleportPlayer(S source, P player, D dimensionArgument, WaypointPos pos, int yaw);
    protected abstract Message getMessageFromComponent(Component component);
    protected abstract List<String> getAvailableDimensionNames(S source);
    /** Each loaded dimension and its dimension type ID, such as minecraft:the_nether. */
    protected abstract Map<String, String> getDimensionTypes(S source);

    protected ChatIcons chatIcons() {
        return ChatIcons.NONE;
    }

    /** The name after the player's head where the platform draws heads; the space belongs to the head. */
    private Component playerName(P player, Component name) {
        return WaypointBroadcast.playerName(chatIcons(), this.sender.playerActor(player).playerId(), name);
    }

    /** Who made a change, as broadcasts name them: the player by account name, otherwise the sender. */
    private Component actorName(S source) {
        P player = executingPlayer(source);
        return player == null ? this.sender.getSenderName(source) : playerName(player, text(getPlayerName(player)));
    }

    private boolean hasAddPermission(S source) {
        return this.permissionManager.hasPermission(source, isPrivate() ? this.permissionKeys.privateAdd() : this.permissionKeys.add(),
                isPrivate() ? CONFIG.CommandPermission().privateAdd() : CONFIG.CommandPermission().add());
    }

    private boolean hasEditPermission(S source) {
        return this.permissionManager.hasPermission(source, isPrivate() ? this.permissionKeys.privateEdit() : this.permissionKeys.edit(),
                isPrivate() ? CONFIG.CommandPermission().privateEdit() : CONFIG.CommandPermission().edit());
    }

    private boolean hasRemovePermission(S source) {
        return this.permissionManager.hasPermission(source, isPrivate() ? this.permissionKeys.privateRemove() : this.permissionKeys.remove(),
                isPrivate() ? CONFIG.CommandPermission().privateRemove() : CONFIG.CommandPermission().remove());
    }

    private boolean hasTpPermission(S source) {
        return this.permissionManager.hasPermission(source, isPrivate() ? this.permissionKeys.privateTp() : this.permissionKeys.tp(),
                isPrivate() ? CONFIG.CommandPermission().privateTp() : CONFIG.CommandPermission().tp());
    }

    private boolean hasReloadPermission(S source) {
        return !isPrivate() && this.permissionManager.hasPermission(source, this.permissionKeys.reload(), CONFIG.CommandPermission().reload());
    }

    private boolean hasNavigatePermission(S source) {
        return this.permissionManager.hasPermission(
                source,
                isPrivate() ? this.permissionKeys.privateNavigate() : this.permissionKeys.navigate(),
                isPrivate() ? CONFIG.CommandPermission().privateNavigate() : CONFIG.CommandPermission().navigate()
        );
    }

    private boolean hasUploadPermission(S source) {
        var config = CONFIG;
        return !isPrivate() && !config.Features().waypointUploadPlatforms().isEmpty()
                && this.permissionManager.hasPermission(source, this.permissionKeys.upload(), config.CommandPermission().upload());
    }

    private boolean hasUploadDeletePermission(S source) {
        return !isPrivate() && this.permissionManager.hasPermission(source, this.permissionKeys.uploadDelete(), CONFIG.CommandPermission().uploadDelete());
    }

    /**
     * Whoever reads this source's feedback, built once per command source (spec 17). What the viewer
     * may do comes from the source the feedback is viewed from; where the command runs, from the
     * source itself.
     */
    protected final Viewer viewer(S source) {
        Set<Viewer.Permission> permissions = permissions(this.sender.viewingSource(source));
        P player = executingPlayer(source);
        boolean hasMod = !isPrivate() && player != null
                && (this.sender.canSendChunkedMessage(player) || usesLocalUpload(source, player));
        return new Viewer(permissions, hasMod, this.sender.isPlainTextReceiver(source),
                toDimensionName(getSourceDimension(source)), getSourcePosition(source), getSourceYaw(source), chatIcons(), commandMode.get());
    }

    /**
     * What this source may do, without reading where it is: requirement checks run for sources
     * that have no level, such as the one Paper's help map uses at startup.
     */
    private Set<Viewer.Permission> permissions(S source) {
        Set<Viewer.Permission> permissions = EnumSet.noneOf(Viewer.Permission.class);
        if (isPrivate() && privateAllowed(source, LIST_COMMAND)) permissions.add(Viewer.Permission.LIST);
        if (hasAddPermission(source)) permissions.add(Viewer.Permission.ADD);
        if (hasEditPermission(source)) permissions.add(Viewer.Permission.EDIT);
        if (hasRemovePermission(source)) permissions.add(Viewer.Permission.REMOVE);
        if (hasTpPermission(source)) permissions.add(Viewer.Permission.TP);
        if (hasNavigatePermission(source)) permissions.add(Viewer.Permission.NAVIGATE);
        if (hasReloadPermission(source)) permissions.add(Viewer.Permission.RELOAD);
        if (hasUploadPermission(source)) permissions.add(Viewer.Permission.UPLOAD);
        if (hasUploadDeletePermission(source)) permissions.add(Viewer.Permission.UPLOAD_DELETE);
        if (!isPrivate() && this.remoteCommand.canList(source)) permissions.add(Viewer.Permission.REMOTE_LIST);
        if (!isPrivate() && this.remoteCommand.canTeleport(source)) permissions.add(Viewer.Permission.REMOTE_TP);
        if (!isPrivate() && privateAvailable(source)) permissions.add(Viewer.Permission.PRIVATE);
        return permissions;
    }

    protected final DimensionStyle dimensions(S source, Viewer viewer) {
        return DimensionStyle.local(viewer, getDimensionTypes(source));
    }

    @SuppressWarnings("unchecked")
    private <T> T getArgument(CommandContext<S> context, String name) {
        return context.getArgument(name, (Class<T>) Object.class);
    }

    private boolean hasArgument(CommandContext<S> context, String name) {
        try {
            getArgument(context, name);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private CommandNode<S> selectorArguments(Command<S> command) {
        return dimensionNode()
                .then(listNameNode()
                        .then(waypointNameNode()
                                .executes(command)
                        )
                ).build();
    }

    private CommandNode<S> selectorArguments(CommandNode<S> node) {
        return dimensionNode()
                .then(listNameNode()
                        .then(waypointNameNode()
                                .then(node)
                        )
                ).build();
    }

    private RequiredArgumentBuilder<Object, Boolean> extraInfoArguments(Command<Object> command) {
        RequiredArgumentBuilder<Object, Boolean> visibilityNode = argument(VISIBILITY_ARG, bool());
        visibilityNode.executes(command);
        RequiredArgumentBuilder<Object, String> keywordsNode = argument(KEYWORDS_ARG, string());
        keywordsNode.executes(command);
        RequiredArgumentBuilder<Object, String> descriptionNode = argument(DESCRIPTION_ARG, string());
        descriptionNode.executes(command);
        LiteralArgumentBuilder<Object> iconNode = literal("icon");
        iconNode.then(RequiredArgumentBuilder.<Object, I>argument(ICON_ARG, iconArgumentProvider.get())
                .suggests((SuggestionProvider<Object>) ICON_SUGGESTION)
                .executes(command).then(displayNameTail(command)));
        visibilityNode.then(iconNode);
        keywordsNode.then(literal("icon").then(RequiredArgumentBuilder.<Object, I>argument(
                ICON_ARG, iconArgumentProvider.get())
                .suggests((SuggestionProvider<Object>) ICON_SUGGESTION).executes(command).then(displayNameTail(command))));
        descriptionNode.then(literal("icon").then(RequiredArgumentBuilder.<Object, I>argument(
                ICON_ARG, iconArgumentProvider.get())
                .suggests((SuggestionProvider<Object>) ICON_SUGGESTION).executes(command).then(displayNameTail(command))));
        descriptionNode.then(displayNameTail(command));
        keywordsNode.then(descriptionNode);
        visibilityNode.then(keywordsNode);
        return visibilityNode;
    }

    private LiteralArgumentBuilder<Object> displayNameTail(Command<Object> command) {
        return literal("display_name").then(argument(ADD_DISPLAY_NAME_ARG, string()).executes(command));
    }

    private ArgumentBuilder<S, ?> dimensionNode() {
        return argument(DIMENSION_ARG, this.dimensionArgumentProvider.get());
    }

    private RequiredArgumentBuilder<S, String> sourceNode() {
        return RequiredArgumentBuilder.<S, String>argument(UPLOAD_SOURCE_ARG, StringArgumentType.word())
                .suggests((context, builder) -> {
                    for (UploadTarget target : CONFIG.Features().waypointUploadPlatforms()) {
                        if (target.id().startsWith(builder.getRemainingLowerCase())) {
                            builder.suggest(target.id());
                        }
                    }
                    return builder.buildFuture();
                });
    }

    @SuppressWarnings("unchecked")
    private ArgumentBuilder<S, ?> listNameNode() {
        return (ArgumentBuilder<S, ?>) argument(LIST_NAME_ARG, string()).suggests((SuggestionProvider<Object>) WAYPOINT_LIST_SUGGESTION);
    }

    @SuppressWarnings("unchecked")
    private ArgumentBuilder<S, ?> waypointNameNode() {
        return (ArgumentBuilder<S, ?>) argument(WAYPOINT_NAME_ARG, string()).suggests((SuggestionProvider<Object>) WAYPOINT_NAME_SUGGESTION);
    }

    private LiteralArgumentBuilder<S> detailsCommandNode() {
        LiteralArgumentBuilder<S> root = literal(DETAILS_COMMAND);
        root.executes(context -> executeTargetHint(context.getSource(), "wp.hint_line.details", HelpTopics.Topic.DETAILS));
        RequiredArgumentBuilder<S, D> listDimension = argument(
                DIMENSION_ARG,
                this.dimensionArgumentProvider.get()
        );
        listDimension.then(this.stringArgument(LIST_NAME_ARG, this.WAYPOINT_LIST_SUGGESTION)
                .executes(context -> {
                    this.executeListDetails(
                            context.getSource(),
                            this.getArgument(context, DIMENSION_ARG),
                            getString(context, LIST_NAME_ARG)
                    );
                    return Command.SINGLE_SUCCESS;
                }));
        root.then(LiteralArgumentBuilder.<S>literal(LIST_TARGET).then(listDimension));

        RequiredArgumentBuilder<S, D> waypointDimension = argument(
                DIMENSION_ARG,
                this.dimensionArgumentProvider.get()
        );
        RequiredArgumentBuilder<S, String> list = this.stringArgument(
                LIST_NAME_ARG,
                this.WAYPOINT_LIST_SUGGESTION
        );
        list.then(this.stringArgument(WAYPOINT_NAME_ARG, this.WAYPOINT_NAME_SUGGESTION)
                .executes(context -> {
                    this.executeWaypointDetails(
                            context.getSource(),
                            this.getArgument(context, DIMENSION_ARG),
                            getString(context, LIST_NAME_ARG),
                            getString(context, WAYPOINT_NAME_ARG)
                    );
                    return Command.SINGLE_SUCCESS;
                }));
        waypointDimension.then(list);
        root.then(LiteralArgumentBuilder.<S>literal(WAYPOINT_TARGET).then(waypointDimension));
        return root;
    }

    private LiteralArgumentBuilder<S> editCommandNode() {
        LiteralArgumentBuilder<S> root = literal(EDIT_COMMAND);
        root.requires(this::hasEditPermission);
        root.executes(context -> executeTargetHint(context.getSource(), "wp.hint_line.edit", HelpTopics.Topic.EDIT));
        root.then(this.listEditTargetNode());
        root.then(this.waypointEditTargetNode());
        return root;
    }

    private LiteralArgumentBuilder<S> listEditTargetNode() {
        LiteralArgumentBuilder<S> target = literal(LIST_TARGET);
        RequiredArgumentBuilder<S, D> dimension = argument(
                DIMENSION_ARG,
                this.dimensionArgumentProvider.get()
        );
        RequiredArgumentBuilder<S, String> list = this.stringArgument(
                LIST_NAME_ARG,
                this.WAYPOINT_LIST_SUGGESTION
        );
        LiteralArgumentBuilder<S> set = literal(SET_COMMAND);
        set.then(this.listStringPatchNode("identifier", false));
        set.then(this.listStringPatchNode("display-name", true));
        LiteralArgumentBuilder<S> clear = literal(CLEAR_COMMAND);
        clear.then(LiteralArgumentBuilder.<S>literal("display-name").executes(context -> {
            this.executeListPatch(
                    context.getSource(),
                    this.getArgument(context, DIMENSION_ARG),
                    getString(context, LIST_NAME_ARG),
                    new WaypointListPatch(PatchField.unchanged(), PatchField.clear())
            );
            return Command.SINGLE_SUCCESS;
        }));
        list.then(set).then(clear);
        dimension.then(list);
        target.then(dimension);
        return target;
    }

    private LiteralArgumentBuilder<S> listStringPatchNode(String property, boolean displayName) {
        LiteralArgumentBuilder<S> propertyNode = literal(property);
        propertyNode.then(RequiredArgumentBuilder.<S, String>argument(VALUE_ARG, string()).executes(context -> {
            PatchField<String> value = PatchField.set(getString(context, VALUE_ARG));
            this.executeListPatch(
                    context.getSource(),
                    this.getArgument(context, DIMENSION_ARG),
                    getString(context, LIST_NAME_ARG),
                    displayName
                            ? new WaypointListPatch(PatchField.unchanged(), value)
                            : new WaypointListPatch(value, PatchField.unchanged())
            );
            return Command.SINGLE_SUCCESS;
        }));
        return propertyNode;
    }

    private LiteralArgumentBuilder<S> waypointEditTargetNode() {
        LiteralArgumentBuilder<S> target = literal(WAYPOINT_TARGET);
        RequiredArgumentBuilder<S, D> dimension = argument(
                DIMENSION_ARG,
                this.dimensionArgumentProvider.get()
        );
        RequiredArgumentBuilder<S, String> list = this.stringArgument(
                LIST_NAME_ARG,
                this.WAYPOINT_LIST_SUGGESTION
        );
        RequiredArgumentBuilder<S, String> waypoint = this.stringArgument(
                WAYPOINT_NAME_ARG,
                this.WAYPOINT_NAME_SUGGESTION
        );
        LiteralArgumentBuilder<S> set = literal(SET_COMMAND);
        set.then(this.waypointStringPatchNode("identifier", WaypointPatchProperty.IDENTIFIER));
        set.then(this.waypointStringPatchNode("display-name", WaypointPatchProperty.DISPLAY_NAME));
        set.then(this.waypointStringPatchNode("initials", WaypointPatchProperty.INITIALS));
        set.then(LiteralArgumentBuilder.<S>literal("position")
                .then(RequiredArgumentBuilder.<S, B>argument(POS_ARG, this.blockPosArgumentProvider.get())
                        .executes(context -> {
                            WaypointPos position = this.toWaypointPos(
                                    context.getSource(),
                                    this.getArgument(context, POS_ARG)
                            );
                            if (position == null) {
                                this.sendPosArgumentError(context.getSource());
                            } else {
                                this.executeWaypointPatch(
                                        context.getSource(),
                                        this.getArgument(context, DIMENSION_ARG),
                                        getString(context, LIST_NAME_ARG),
                                        getString(context, WAYPOINT_NAME_ARG),
                                        patchWithPosition(position)
                                );
                            }
                            return Command.SINGLE_SUCCESS;
                        })));
        set.then(LiteralArgumentBuilder.<S>literal("color")
                .executes(context -> executePicker(context, true))
                .then(RequiredArgumentBuilder.<S, String>argument(COLOR_ARG, string())
                        .suggests(this.HEX_COLOR_CODE_SUGGESTION)
                        .executes(context -> {
                            String input = getString(context, COLOR_ARG);
                            int color = RANDOM_COLOR.equals(input) ? randomColor() : colorNameOrHexCodeToRgb(input, false);
                            if (color < 0) {
                                this.sendHexColorCodeError(context.getSource(), input);
                            } else {
                                this.executeWaypointPatch(
                                        context.getSource(),
                                        this.getArgument(context, DIMENSION_ARG),
                                        getString(context, LIST_NAME_ARG),
                                        getString(context, WAYPOINT_NAME_ARG),
                                        patchWithColor(color)
                                );
                            }
                            return Command.SINGLE_SUCCESS;
                        })));
        set.then(LiteralArgumentBuilder.<S>literal("yaw")
                .executes(context -> executePicker(context, false))
                .then(RequiredArgumentBuilder.<S, Integer>argument(YAW_ARG, integer()).executes(context -> {
                    this.executeWaypointPatch(
                            context.getSource(),
                            this.getArgument(context, DIMENSION_ARG),
                            getString(context, LIST_NAME_ARG),
                            getString(context, WAYPOINT_NAME_ARG),
                            patchWithYaw(getInteger(context, YAW_ARG))
                    );
                    return Command.SINGLE_SUCCESS;
                })));
        LiteralArgumentBuilder<S> visibility = literal("visibility");
        visibility.then(LiteralArgumentBuilder.<S>literal("global").executes(context -> this.executeVisibilityPatch(context, true)));
        visibility.then(LiteralArgumentBuilder.<S>literal("local").executes(context -> this.executeVisibilityPatch(context, false)));
        set.then(visibility);
        set.then(this.waypointStringPatchNode("keywords", WaypointPatchProperty.KEYWORDS));
        set.then(this.waypointStringPatchNode("description", WaypointPatchProperty.DESCRIPTION));
        set.then(LiteralArgumentBuilder.<S>literal("icon")
                .then(RequiredArgumentBuilder.<S, I>argument(VALUE_ARG, iconArgumentProvider.get())
                        .suggests(ICON_SUGGESTION)
                        .executes(context -> {
                            NamespacedId icon = validateIcon(context.getSource(), getArgument(context, VALUE_ARG));
                            if (icon != null) {
                                this.executeWaypointPatch(context.getSource(), this.getArgument(context, DIMENSION_ARG),
                                        getString(context, LIST_NAME_ARG), getString(context, WAYPOINT_NAME_ARG),
                                        patchWithIcon(PatchField.set(icon)));
                            }
                            return Command.SINGLE_SUCCESS;
                        })));

        LiteralArgumentBuilder<S> clear = literal(CLEAR_COMMAND);
        clear.then(this.waypointClearPatchNode("display-name", WaypointPatchProperty.DISPLAY_NAME));
        clear.then(this.waypointClearPatchNode("keywords", WaypointPatchProperty.KEYWORDS));
        clear.then(this.waypointClearPatchNode("description", WaypointPatchProperty.DESCRIPTION));
        clear.then(LiteralArgumentBuilder.<S>literal("icon").executes(context -> {
            this.executeWaypointPatch(context.getSource(), this.getArgument(context, DIMENSION_ARG),
                    getString(context, LIST_NAME_ARG), getString(context, WAYPOINT_NAME_ARG),
                    patchWithIcon(PatchField.clear()));
            return Command.SINGLE_SUCCESS;
        }));
        waypoint.then(set).then(clear);
        list.then(waypoint);
        dimension.then(list);
        target.then(dimension);
        return target;
    }

    /** set color or set yaw without a value: the colour or facing picker. */
    private int executePicker(CommandContext<S> context, boolean color) {
        S source = context.getSource();
        runWithSelectorTarget(source, getArgument(context, DIMENSION_ARG), getString(context, LIST_NAME_ARG),
                getString(context, WAYPOINT_NAME_ARG), (fileManager, list, waypoint) -> {
                    Viewer viewer = viewer(source);
                    DimensionStyle dims = dimensions(source, viewer);
                    sendMessage(source, color
                            ? PickerScreens.color(dims, fileManager.getDimensionName(), list, waypoint)
                            : PickerScreens.facing(dims, fileManager.getDimensionName(), list, waypoint));
                });
        return Command.SINGLE_SUCCESS;
    }

    /** /wp add without arguments: the lists of the player's dimension to add a waypoint where they stand. */
    private int executeAddPicker(S source, int page) {
        if (getPlayer(source) == null) {
            sendError(source, Errors.playerOnly());
            return 0;
        }
        Viewer viewer = viewer(source);
        String dimension = toDimensionName(getSourceDimension(source));
        WaypointFileManager fileManager = files().getWaypointFileManager(dimension);
        sendMessage(source, PickerScreens.add(dimensions(source, viewer), dimension,
                fileManager == null ? List.of() : fileManager.getWaypointLists(), page, CONFIG.defaultPageLimit()));
        return Command.SINGLE_SUCCESS;
    }

    private int executeVisibilityPatch(CommandContext<S> context, boolean global) {
        this.executeWaypointPatch(
                context.getSource(),
                this.getArgument(context, DIMENSION_ARG),
                getString(context, LIST_NAME_ARG),
                getString(context, WAYPOINT_NAME_ARG),
                patchWithVisibility(global)
        );
        return Command.SINGLE_SUCCESS;
    }

    private LiteralArgumentBuilder<S> waypointStringPatchNode(
            String property,
            WaypointPatchProperty patchProperty
    ) {
        LiteralArgumentBuilder<S> propertyNode = literal(property);
        propertyNode.then(RequiredArgumentBuilder.<S, String>argument(VALUE_ARG, string()).executes(context -> {
            this.executeWaypointPatch(
                    context.getSource(),
                    this.getArgument(context, DIMENSION_ARG),
                    getString(context, LIST_NAME_ARG),
                    getString(context, WAYPOINT_NAME_ARG),
                    patchWithString(patchProperty, getString(context, VALUE_ARG), false)
            );
            return Command.SINGLE_SUCCESS;
        }));
        return propertyNode;
    }

    private LiteralArgumentBuilder<S> waypointClearPatchNode(
            String property,
            WaypointPatchProperty patchProperty
    ) {
        return LiteralArgumentBuilder.<S>literal(property).executes(context -> {
            this.executeWaypointPatch(
                    context.getSource(),
                    this.getArgument(context, DIMENSION_ARG),
                    getString(context, LIST_NAME_ARG),
                    getString(context, WAYPOINT_NAME_ARG),
                    patchWithString(patchProperty, "", true)
            );
            return Command.SINGLE_SUCCESS;
        });
    }

    private RequiredArgumentBuilder<S, String> stringArgument(
            String name,
            SuggestionProvider<S> suggestions
    ) {
        return RequiredArgumentBuilder.<S, String>argument(name, string()).suggests(suggestions);
    }

    /** Recreate the player's own source on every response, including after permission changes. */
    public final WaypointDialogs<P> enableDialogs(Function<P, S> source, BiConsumer<P, WaypointDialogs.Screen> show) {
        dialogs = new WaypointDialogs<>(player -> sender.playerActor(player).playerId(), show,
                player -> dialogAccess(source.apply(player)),
                (visit, selection) -> executeDialog(source.apply(visit.player()), visit, selection));
        return dialogs;
    }

    private WaypointDialogs.Access dialogAccess(S source) {
        boolean remote = remoteCommand.canList(source)
                && waypointServer.remoteCatalogStore().snapshot().values().stream().anyMatch(RemoteBrowser::readable);
        boolean list = inPrivateMode(() -> privateAllowed(source, LIST_COMMAND));
        boolean add = inPrivateMode(() -> privateAllowed(source, ADD_COMMAND));
        return new WaypointDialogs.Access(hasAddPermission(source), list || add || privateAvailable(source),
                list, add, remote);
    }

    /** Enter the same collection scope as the matching command before resolving any dialog target. */
    private void executeDialog(S source, WaypointDialogs<P>.Visit visit, WaypointDialogs.Selection selection) {
        P player = visit.player();
        if (selection.page() == WaypointDialogs.Page.REMOTE) {
            if (!remoteCommand.canList(source)) {
                visit.display(dialogs.collection(player, WaypointDialogs.Page.PICKER));
                return;
            }
            var target = RemoteBrowser.travelTarget(selection);
            if (target != null && remoteCommand.travel(source, target)) return;
            var browser = new RemoteBrowser(waypointServer.remoteCatalogStore().snapshot(),
                    remoteCommand.canTeleport(source), CONFIG.defaultPageLimit(), chatIcons());
            var screen = browser.open(selection);
            if (screen == null) visit.display(dialogs.collection(player, WaypointDialogs.Page.PICKER));
            else visit.display(screen);
            return;
        }
        boolean create = selection.creating();
        // Copy screens stay bound to the source browser. Borrow the owner's Private store
        // for either direction, then enter the destination scope only for the editor.
        if (selection.copying() && selection.page() == WaypointDialogs.Page.SHARED) {
            executePrivate(source, player, ADD_COMMAND, visit::isCurrent, () ->
                    inMode(WaypointScope.SHARED, () -> dialogFeedback(source, visit, selection)));
        } else if (selection.page() == WaypointDialogs.Page.PRIVATE) {
            executePrivate(source, player, create ? ADD_COMMAND : LIST_COMMAND, visit::isCurrent,
                    () -> dialogFeedback(source, visit, selection));
        } else if (!create || hasAddPermission(source)) {
            dialogFeedback(source, visit, selection);
        }
    }

    private int dialogFeedback(S source, WaypointDialogs<P>.Visit visit, WaypointDialogs.Selection selection) {
        P player = visit.player();
        Viewer viewer = viewer(source);
        var loaded = getDimensionTypes(source);
        WaypointScope other = isPrivate() ? WaypointScope.SHARED : WaypointScope.PRIVATE;
        boolean canCopy = (!isPrivate() || viewer.can(Viewer.Permission.LIST))
                && inMode(other, () -> hasAddPermission(source));
        var sourceFiles = files();
        var browser = new WaypointBrowser(sourceFiles, viewer, loaded, CONFIG.defaultPageLimit(), canCopy);
        if (selection.creating() || selection.destination() instanceof WaypointEditor.Route) {
            if (selection.copying() && !canCopy) {
                visit.display(dialogs.collection(player, selection.page()));
                return 0;
            }
            Function<WaypointBrowser.View, WaypointDialogs.Screen> back = view ->
                    view == null || selection.page() == WaypointDialogs.Page.PRIVATE && !viewer.can(Viewer.Permission.LIST)
                            ? dialogs.collection(player, selection.page())
                            : browser.open(new WaypointDialogs.Selection(selection.page(), WaypointDialogs.Action.BACK,
                                    Map.of(), view));
            var screen = inMode(selection.copying() ? other : commandMode.get(), () ->
                    new WaypointEditor(selection.page(), selection.copying() ? viewer(source) : viewer, files(),
                            sourceFiles, waypointServer::isWaypointIconValid,
                            change -> commitDialogChange(source, visit, change), back).open(selection));
            visit.display(screen);
            return Command.SINGLE_SUCCESS;
        }
        WaypointBrowser.Target target = browser.travelTarget(selection);
        if (target == null) {
            visit.display(browser.open(selection));
            return Command.SINGLE_SUCCESS;
        }
        D dimension = resolveDialogDimension(source, target.dimension());
        if (dimension == null || !isDimensionValid(source, dimension)) {
            sendDimensionError(source, target.dimension());
            return 0;
        }
        if (!visit.isCurrent()) return 0;
        if (selection.action() == WaypointDialogs.Action.TELEPORT) {
            teleportToWaypoint(source, player, dimension, target.list(), target.waypoint());
        } else {
            navigateToWaypoint(source, player, target.dimension(), target.list(), target.waypoint(), null);
        }
        return Command.SINGLE_SUCCESS;
    }

    private EditResultStatus commitDialogChange(S source, WaypointDialogs<P>.Visit visit, WaypointChange change) {
        boolean creating = change.operation() instanceof WaypointChange.Add
                || change.operation() instanceof WaypointChange.CreateList;
        boolean allowed = creating ? hasAddPermission(source)
                : (change.operation() instanceof WaypointChange.Remove ? hasRemovePermission(source) : hasEditPermission(source))
                && (!isPrivate() || privateAllowed(source, LIST_COMMAND));
        if (!allowed) return EditResultStatus.PERMISSION_DENIED;
        D dimension = resolveDialogDimension(source, change.target().dimensionName());
        if (dimension == null || !isDimensionValid(source, dimension)) return EditResultStatus.DIMENSION_NOT_FOUND;
        if (!visit.isCurrent()) return EditResultStatus.PERMISSION_DENIED;
        if (!uploadCoordinator.tryBeginEditRequest()) return EditResultStatus.UPLOAD_BUSY;
        try {
            return files().commitChange(change,
                    result -> ChunkedMessageManager.validateEncodable(dialogUpdate(change, result)),
                    result -> publishDialogChange(source, change, result)).status();
        } finally {
            uploadCoordinator.finishEditRequest();
        }
    }

    private WaypointScopedMessage dialogUpdate(WaypointChange change, WaypointChange.Result result) {
        var target = change.target();
        WaypointList list = Objects.requireNonNull(result.list());
        if (change.operation() instanceof WaypointChange.EditList) {
            return new WaypointListUpdateMessage(commandMode.get(), target.dimensionName(), target.listIdentifier(), list);
        }
        WaypointModificationType type;
        if (change.operation() instanceof WaypointChange.CreateList) type = ADD_LIST;
        else if (change.operation() instanceof WaypointChange.Add) type = WaypointModificationType.ADD;
        else if (change.operation() instanceof WaypointChange.Edit) type = WaypointModificationType.UPDATE;
        else type = target.type() == EditTarget.Type.LIST ? REMOVE_LIST : WaypointModificationType.REMOVE;
        return new WaypointModificationMessage(commandMode.get(), target.dimensionName(), list.name(), list.displayName(),
                target.waypointIdentifier(), result.after() == null ? result.before() : result.after(), type,
                type == REMOVE_LIST ? list.revision().withSyncNum(list.getSyncNum() + 1) : list.revision());
    }

    private void publishDialogChange(S source, WaypointChange change, WaypointChange.Result result) {
        String dimension = change.target().dimensionName();
        WaypointList list = Objects.requireNonNull(result.list());
        Component actor = actorName(source);
        String action;
        Function<DimensionStyle, Component> line;
        if (change.operation() instanceof WaypointChange.EditList) {
            action = "list_edit";
            navigationService.refreshListIdentity(collectionKey(), dimension, change.target().listIdentifier(),
                    list.name(), list.displayName());
            line = dims -> Broadcasts.updatedList(dims, actor, dimension, list);
        } else if (change.operation() instanceof WaypointChange.Edit) {
            action = "edit";
            navigationService.refreshTarget(new NavigationTarget(collectionKey(), dimension, list, result.before()),
                    new NavigationTarget(collectionKey(), dimension, list, result.after()));
            line = dims -> Broadcasts.updated(dims, actor, dimension, list, result.after());
        } else if (change.operation() instanceof WaypointChange.Add) {
            action = "add";
            line = dims -> Broadcasts.added(dims, actor, dimension, list, result.after());
        } else if (change.operation() instanceof WaypointChange.CreateList) {
            action = "list_add";
            line = dims -> Broadcasts.createdList(dims, actor, dimension, list);
        } else if (result.before() != null) {
            action = "remove";
            navigationService.removeTarget(new NavigationTarget(collectionKey(), dimension, list, result.before()));
            line = dims -> Broadcasts.removed(dims, actor, dimension, list, result.before());
        } else {
            action = "list_remove";
            line = dims -> Broadcasts.removedList(dims, actor, dimension, list);
        }
        PlayerActionLog.log(actor(source), action, "success", "via", "dialog", "dimension", dimension,
                "list", list.name(), "waypoint", change.target().waypointIdentifier());
        broadcast(source, dialogUpdate(change, result), line);
    }

    /** Parse only a canonical dimension ID obtained from the player's collection. */
    protected @Nullable D resolveDialogDimension(S source, String id) {
        StringReader reader = new StringReader(id);
        try {
            D dimension = dimensionArgumentProvider.get().parse(reader);
            return !reader.canRead() && id.equals(toDimensionName(dimension)) ? dimension : null;
        } catch (CommandSyntaxException ignored) {
            return null;
        }
    }

    public @NotNull LiteralCommandNode<S> build() {
        LiteralCommandNode<S> shared = buildShared();
        LiteralArgumentBuilder<S> privateRoot = LiteralArgumentBuilder.<S>literal("private")
                .executes(context -> executePrivate(context, "", shared.getCommand()));
        for (CommandNode<S> child : shared.getChildren()) {
            if (Set.of(HELP_COMMAND, ADD_COMMAND, LIST_COMMAND, DETAILS_COMMAND, EDIT_COMMAND,
                    RESTORE_COMMAND, REMOVE_COMMAND, NAVIGATE_COMMAND, TP_COMMAND).contains(child.getName())) {
                privateRoot.then(privateNode(child, child.getName(), true));
            }
        }
        shared.addChild(privateRoot.build());
        if (dialogs != null) {
            shared.addChild(LiteralArgumentBuilder.<S>literal("ui")
                    .requires(source -> getPlayer(source) != null)
                    .executes(context -> {
                        P player = getPlayer(context.getSource());
                        if (player == null) return 0;
                        dialogs.open(player);
                        return Command.SINGLE_SUCCESS;
                    }).build());
        }
        return shared;
    }

    /** Reuses the grammar and its handlers; the wrapper resolves ownership before any lookup. */
    private CommandNode<S> privateNode(CommandNode<S> original, String action, boolean actionRoot) {
        ArgumentBuilder<S, ?> copy = original.createBuilder();
        // Brigadier prunes a denied action root before walking its descendants. Rechecking the
        // same permission at every argument node adds provider calls during login/tree refresh.
        copy.requires(source -> inPrivateMode(() -> original.canUse(source)
                && (!actionRoot || privateAllowed(source, action))));
        if (original.getCommand() != null) {
            copy.executes(context -> executePrivate(context, action, original.getCommand()));
        }
        if (original instanceof ArgumentCommandNode<S, ?> argument && argument.getCustomSuggestions() != null) {
            @SuppressWarnings("unchecked")
            RequiredArgumentBuilder<S, Object> argumentCopy = (RequiredArgumentBuilder<S, Object>) copy;
            argumentCopy.suggests((context, builder) -> {
                S source = context.getLastChild().getSource();
                P player = getPlayer(source);
                if (player == null || !inPrivateMode(() -> privateAllowed(source, action))) return Suggestions.empty();
                // Enum/format/player suggestions use parsed arguments or live source state only.
                // Only collection identity providers need to open the owner's files.
                if (!(argument.getCustomSuggestions() instanceof CollectionSuggestions<?>)) {
                    return argument.getCustomSuggestions().getSuggestions(context, builder);
                }
                WaypointCollectionKey key = WaypointCollectionKey.privateFor(sender.playerActor(player).playerId());
                try {
                    return withPrivateCollection(key, player, new java.util.ArrayList<>(), () ->
                            argument.getCustomSuggestions().getSuggestions(context, builder));
                } catch (IOException | PrivateWaypointStore.QuotaExceededException exception) {
                    return Suggestions.empty();
                }
            });
        }
        for (CommandNode<S> child : original.getChildren()) {
            if (action.equals(HELP_COMMAND) && Set.of(UPLOAD_COMMAND, DOWNLOAD_COMMAND, "remote", RELOAD_COMMAND, "private")
                    .contains(child.getName())) continue;
            copy.then(privateNode(child, action, false));
        }
        return copy.build();
    }

    private boolean privateAvailable(S source) {
        return inPrivateMode(() -> List.of(LIST_COMMAND, ADD_COMMAND, EDIT_COMMAND, REMOVE_COMMAND,
                NAVIGATE_COMMAND, TP_COMMAND).stream().anyMatch(action -> privateAllowed(source, action)));
    }

    private boolean privateAllowed(S source, String action) {
        return switch (action) {
            case ADD_COMMAND, RESTORE_COMMAND -> hasAddPermission(source);
            case EDIT_COMMAND -> hasEditPermission(source);
            case REMOVE_COMMAND -> hasRemovePermission(source);
            case NAVIGATE_COMMAND -> hasNavigatePermission(source);
            case TP_COMMAND -> hasTpPermission(source);
            case LIST_COMMAND, DETAILS_COMMAND -> permissionManager.hasPermission(source, permissionKeys.privateList(),
                    CONFIG.CommandPermission().privateList());
            default -> true;
        };
    }

    private int executePrivate(CommandContext<S> context, String action, Command<S> command) throws CommandSyntaxException {
        // Keep syntax rejection on Brigadier's dispatch path, before UUID resolution, storage,
        // or an asynchronous platform executor. The prepared handler captures validated values.
        Command<S> executable = PreparableCommand.prepare(command, context);
        S source = context.getSource();
        P player = getPlayer(source);
        if (player == null) {
            sender.sendError(source, Errors.playerOnly());
            return 0;
        }
        return executePrivate(source, player, action, () -> true, () -> executable.run(context));
    }

    private int executePrivate(S source, P player, String action, BooleanSupplier current,
                               ScopedAction<Integer> operation) {
        WaypointCollectionKey key = WaypointCollectionKey.privateFor(sender.playerActor(player).playerId());
        executeCollectionCommand(source, () -> {
            if (!current.getAsBoolean()) return;
            if (!inPrivateMode(() -> privateAllowed(source, action))) {
                sender.sendError(source, Errors.of("wp.error.private.permission"));
                return;
            }
            List<Runnable> afterPersistence = new java.util.ArrayList<>();
            try {
                withPrivateCollection(key, player, afterPersistence, operation);
            } catch (PrivateWaypointStore.QuotaExceededException exception) {
                sender.sendError(source, Errors.of(exception.quota() == PrivateWaypointStore.Quota.LISTS
                        ? "wp.error.private.list_quota" : "wp.error.private.waypoint_quota"));
                return;
            } catch (IOException exception) {
                WaypointServerCore.LOGGER.warn("Private command storage failed for {}", key.ownerUuid(), exception);
                sender.sendError(source, Errors.of("wp.error.private.storage"));
                return;
            } catch (CommandSyntaxException exception) {
                sender.sendError(source, Errors.of("wp.error.private.command"));
                return;
            }
            afterPersistence.forEach(Runnable::run);
        });
        return Command.SINGLE_SUCCESS;
    }

    @FunctionalInterface
    private interface ScopedAction<T> {
        T run() throws CommandSyntaxException;
    }

    private <T> T withPrivateCollection(WaypointCollectionKey key, P player, List<Runnable> afterPersistence,
                                        ScopedAction<T> action) throws IOException, CommandSyntaxException {
        // Bridge Brigadier's checked exception through the storage operation without losing its type.
        CommandSyntaxException[] syntaxFailure = new CommandSyntaxException[1];
        List<Runnable> onPersisted = new java.util.ArrayList<>();
        T result = waypointServer.withCollection(key, files -> {
            PrivateInvocation previous = privateInvocation.get();
            privateInvocation.set(new PrivateInvocation(new WaypointCommandScope(key, files), player, afterPersistence, onPersisted));
            try {
                return inPrivateMode(() -> {
                    try {
                        return action.run();
                    } catch (CommandSyntaxException exception) {
                        syntaxFailure[0] = exception;
                        return null;
                    }
                });
            } finally {
                if (previous == null) privateInvocation.remove();
                else privateInvocation.set(previous);
            }
        }, () -> onPersisted.forEach(Runnable::run));
        if (syntaxFailure[0] != null) throw syntaxFailure[0];
        return result;
    }

    @SuppressWarnings("unchecked")
    private @NotNull LiteralCommandNode<S> buildShared() {
        return (LiteralCommandNode<S>) literal(WAYPOINT_COMMAND)
                .executes(context -> {
                    executeMenu((S) context.getSource());
                    return Command.SINGLE_SUCCESS;
                })
                .then((ArgumentBuilder<Object, ?>) helpCommandNode())
                .then(literal(ADD_COMMAND)
                        .requires(source -> hasAddPermission((S) source))
                        .executes(context -> executeAddPicker((S) context.getSource(), 1))
                        .then(literal(PAGE_COMMAND)
                                .then(argument(PAGE_NUMBER_ARG, integer(1))
                                        .executes(context -> executeAddPicker((S) context.getSource(),
                                                getInteger(context, PAGE_NUMBER_ARG)))))
                        .then(argument(DIMENSION_ARG, this.dimensionArgumentProvider.get())
                                .then(argument(LIST_NAME_ARG, string())
                                        .suggests((SuggestionProvider<Object>) WAYPOINT_LIST_SUGGESTION)
                                        .executes(cxt -> {
                                            CommandContext<S> context = (CommandContext<S>) cxt;
                                            executeAddWaypointList(
                                                    context.getSource(),
                                                    getArgument(context, DIMENSION_ARG),
                                                    getString(context, LIST_NAME_ARG)
                                            );
                                            return Command.SINGLE_SUCCESS;
                                        })
                                        .then(argument(POS_ARG, blockPosArgumentProvider.get())
                                                .then(argument(WAYPOINT_NAME_ARG, string())
                                                        .suggests((SuggestionProvider<Object>) WAYPOINT_NAME_SUGGESTION)
                                                        .executes(cxt -> {
                                                            CommandContext<S> context = (CommandContext<S>) cxt;
                                                            executeQuickAddWaypoint(
                                                                    context.getSource(),
                                                                    getArgument(context, DIMENSION_ARG),
                                                                    getArgument(context, POS_ARG),
                                                                    getString(context, LIST_NAME_ARG),
                                                                    getString(context, WAYPOINT_NAME_ARG)
                                                            );
                                                            return Command.SINGLE_SUCCESS;
                                                        })
                                                        .then(argument(INITIALS_ARG, string())
                                                                .suggests((SuggestionProvider<Object>) NAME_INITIALS_SUGGESTION)
                                                                .then(argument(COLOR_ARG, string())
                                                                        .suggests((SuggestionProvider<Object>) HEX_COLOR_CODE_SUGGESTION)
                                                                        .then(argument(YAW_ARG, integer())
                                                                                .suggests((SuggestionProvider<Object>) PLAYER_YAW_SUGGESTION)
                                                                                .then(extraInfoArguments(
                                                                                        cxt -> {
                                                                                            CommandContext<S> context = (CommandContext<S>) cxt;
                                                                                            executeAddWaypoint(
                                                                                                    context.getSource(),
                                                                                                    getArgument(context, DIMENSION_ARG),
                                                                                                    getString(context, LIST_NAME_ARG),
                                                                                                    getString(context, WAYPOINT_NAME_ARG),
                                                                                                    getString(context, INITIALS_ARG),
                                                                                                    getArgument(context, POS_ARG),
                                                                                                    getInteger(context, YAW_ARG),
                                                                                                    getArgument(context, COLOR_ARG),
                                                                                                    getBool(context, VISIBILITY_ARG),
                                                                                                    parseKeywords(getOptionalString(context, KEYWORDS_ARG, "")),
                                                                                                    getOptionalString(context, DESCRIPTION_ARG, ""),
                                                                                                    hasArgument(context, ICON_ARG) ? getArgument(context, ICON_ARG) : null,
                                                                                                    hasArgument(context, ADD_DISPLAY_NAME_ARG) ? getString(context, ADD_DISPLAY_NAME_ARG) : null
                                                                                            );
                                                                                            return Command.SINGLE_SUCCESS;
                                                                                        }
                                                                                ))
                                                                                )
                                                                        )
                                                                )
                                                        )
                                                )
                                        )
                                )
                        .then(argument(POS_ARG, blockPosArgumentProvider.get())
                                .then(argument(LIST_NAME_ARG, string())
                                        .suggests((SuggestionProvider<Object>) WAYPOINT_LIST_SUGGESTION)
                                        .then(argument(WAYPOINT_NAME_ARG, string())
                                                .suggests((SuggestionProvider<Object>) WAYPOINT_NAME_SUGGESTION)
                                                .executes(
                                                        cxt -> {
                                                            CommandContext<S> context = (CommandContext<S>) cxt;
                                                            S source = context.getSource();
                                                            executeQuickAddWaypoint(
                                                                    source,
                                                                    getArgument(context, POS_ARG),
                                                                    getString(context, LIST_NAME_ARG),
                                                                    getString(context, WAYPOINT_NAME_ARG)
                                                            );
                                                            return Command.SINGLE_SUCCESS;
                                                        }
                                                )
                                                .then(argument(INITIALS_ARG, string())
                                                        .suggests((SuggestionProvider<Object>) NAME_INITIALS_SUGGESTION)
                                                        .then(argument(COLOR_ARG, string())
                                                                .suggests((SuggestionProvider<Object>) HEX_COLOR_CODE_SUGGESTION)
                                                                .then(argument(YAW_ARG, integer())
                                                                        .suggests((SuggestionProvider<Object>) PLAYER_YAW_SUGGESTION)
                                                                        .then(extraInfoArguments(
                                                                                cxt -> {
                                                                                            CommandContext<S> context = (CommandContext<S>) cxt;
                                                                                            S source = context.getSource();
                                                                                            executeAddWaypoint(
                                                                                                    source,
                                                                                                    getSourceDimension(source),
                                                                                                    getString(context, LIST_NAME_ARG),
                                                                                                    getString(context, WAYPOINT_NAME_ARG),
                                                                                                    getString(context, INITIALS_ARG),
                                                                                                    getArgument(context, POS_ARG),
                                                                                                    getInteger(context, YAW_ARG),
                                                                                                    getString(context, COLOR_ARG),
                                                                                                    getBool(context, VISIBILITY_ARG),
                                                                                                    parseKeywords(getOptionalString(context, KEYWORDS_ARG, "")),
                                                                                                    getOptionalString(context, DESCRIPTION_ARG, ""),
                                                                                                    hasArgument(context, ICON_ARG) ? getArgument(context, ICON_ARG) : null,
                                                                                                    hasArgument(context, ADD_DISPLAY_NAME_ARG) ? getString(context, ADD_DISPLAY_NAME_ARG) : null
                                                                                            );
                                                                                            return Command.SINGLE_SUCCESS;
                                                                                        }
                                                                        ))
                                                                        )
                                                                )
                                                        )
                                                )
                                        )
                                )
                )
                .then((ArgumentBuilder<Object, ?>) editCommandNode())
                .then((ArgumentBuilder<Object, ?>) detailsCommandNode())
                .then(literal(RESTORE_COMMAND)
                        .requires(source -> hasAddPermission((S) source))
                        .then(argument(TOKEN_ARG, string())
                                .executes(context -> {
                                    executeRestore((S) context.getSource(), getString(context, TOKEN_ARG));
                                    return Command.SINGLE_SUCCESS;
                                })
                        )
                )
                .then(literal(REMOVE_COMMAND)
                        .requires(source -> hasRemovePermission((S) source))
                        .executes(context -> executeTargetHint((S) context.getSource(), "wp.hint_line.remove",
                                HelpTopics.Topic.REMOVE))
                        .then((ArgumentBuilder<Object, ?>) dimensionNode()
                                .then(listNameNode()
                                        .executes(
                                                context -> {
                                                    executeRemoveList(
                                                            context.getSource(),
                                                            getArgument(context, DIMENSION_ARG),
                                                            getString(context, LIST_NAME_ARG)
                                                            );
                                                    return Command.SINGLE_SUCCESS;
                                                }
                                        )
                                        .then(waypointNameNode()
                                                .executes(
                                                        context -> {
                                                            executeRemoveWaypoint(
                                                                    context.getSource(),
                                                                    getArgument(context, DIMENSION_ARG),
                                                                    getString(context, LIST_NAME_ARG),
                                                                    getString(context, WAYPOINT_NAME_ARG)
                                                            );
                                                            return Command.SINGLE_SUCCESS;
                                                        }
                                                )
                                        )
                                )
                        )
                )
                .then(literal(TP_COMMAND)
                        .requires(source -> hasTpPermission((S) source))
                        .executes(context -> executeTargetHint((S) context.getSource(), "wp.hint_line.tp",
                                HelpTopics.Topic.TP))
                        .then((CommandNode<Object>)
                                selectorArguments(
                                        context -> {
                                            executeTp(
                                                    context.getSource(),
                                                    getArgument(context, DIMENSION_ARG),
                                                    getString(context, LIST_NAME_ARG),
                                                    getString(context, WAYPOINT_NAME_ARG)
                                            );
                                            return Command.SINGLE_SUCCESS;
                                        }
                                )
                        )
                )
                .then(literal(DOWNLOAD_COMMAND)
                        .executes(
                                context -> {
                                    executeDownload((S) context.getSource());
                                    return Command.SINGLE_SUCCESS;
                                }
                        )
                        .then((ArgumentBuilder<Object, ?>) dimensionNode()
                                .executes(
                                        context -> {
                                            executeDownload(context.getSource(), getArgument(context, DIMENSION_ARG));
                                            return Command.SINGLE_SUCCESS;
                                        }
                                )
                                .then(listNameNode()
                                        .executes(
                                                context -> {
                                                    executeDownload(
                                                            context.getSource(),
                                                            getArgument(context, DIMENSION_ARG),
                                                            getString(context, LIST_NAME_ARG)
                                                    );
                                                    return Command.SINGLE_SUCCESS;
                                                }
                                        )
                                        .then(waypointNameNode()
                                                .executes(
                                                        context -> {
                                                            executeDownload(
                                                                    context.getSource(),
                                                                    getArgument(context, DIMENSION_ARG),
                                                                    getString(context, LIST_NAME_ARG),
                                                                    getString(context, WAYPOINT_NAME_ARG)
                                                            );
                                                            return Command.SINGLE_SUCCESS;
                                                        }
                                                )
                                        )
                                )
                        )
                )
                .then((ArgumentBuilder<Object, ?>) (ArgumentBuilder<?, ?>) uploadCommandNode())
                .then((ArgumentBuilder<Object, ?>) remoteCommand.build())
                .then((ArgumentBuilder<Object, ?>) listCommandNode())
                .then((ArgumentBuilder<Object, ?>) navigationCommandNode())
                .then(literal(RELOAD_COMMAND)
                        .requires(source -> hasReloadPermission((S) source))
                        .executes(
                                context -> {
                                    executeReload((S) context.getSource());
                                    return Command.SINGLE_SUCCESS;
                                }
                        )
                )
                .build();
    }

    private LiteralArgumentBuilder<S> uploadCommandNode() {
        LiteralArgumentBuilder<S> upload = literal(UPLOAD_COMMAND);
        upload.requires(this::hasUploadPermission);
        upload.executes(context -> executeUploadPanel(context.getSource()));
        RequiredArgumentBuilder<S, String> source = sourceNode();
        source.executes(context -> executeUploadAndReturn(
                context.getSource(), getString(context, UPLOAD_SOURCE_ARG),
                UploadConflictPolicy.SERVER, false, UploadScope.WORLD, null, null, null
        ));
        source.then(uploadSelectorArguments(UploadConflictPolicy.SERVER, false));

        LiteralArgumentBuilder<S> force = literal(UPLOAD_FORCE_COMMAND);
        LiteralArgumentBuilder<S> server = literal(UPLOAD_SERVER_COMMAND);
        server.executes(context -> executeUploadAndReturn(
                context.getSource(), getString(context, UPLOAD_SOURCE_ARG),
                UploadConflictPolicy.SERVER, false, UploadScope.WORLD, null, null, null
        ));
        server.then(uploadSelectorArguments(UploadConflictPolicy.SERVER, false));
        force.then(server);

        LiteralArgumentBuilder<S> local = literal(UPLOAD_LOCAL_COMMAND);
        local.executes(context -> executeUploadAndReturn(
                context.getSource(), getString(context, UPLOAD_SOURCE_ARG),
                UploadConflictPolicy.LOCAL, false, UploadScope.WORLD, null, null, null
        ));
        local.then(uploadSelectorArguments(UploadConflictPolicy.LOCAL, false));

        LiteralArgumentBuilder<S> delete = literal(UPLOAD_DELETE_COMMAND);
        delete.requires(this::hasUploadDeletePermission);
        delete.executes(context -> executeUploadAndReturn(
                context.getSource(), getString(context, UPLOAD_SOURCE_ARG),
                UploadConflictPolicy.LOCAL, true, UploadScope.WORLD, null, null, null
        ));
        delete.then(uploadSelectorArguments(UploadConflictPolicy.LOCAL, true));
        local.then(delete);
        force.then(local);
        source.then(force);
        upload.then(source);
        return upload;
    }

    private int executeUploadAndReturn(
            S source,
            String uploadSource,
            UploadConflictPolicy conflictPolicy,
            boolean deleteMissing,
            UploadScope scope,
            @Nullable D dimensionArgument,
            @Nullable String listName,
            @Nullable String waypointName
    ) {
        executeUpload(
                source, uploadSource, conflictPolicy, deleteMissing,
                scope, dimensionArgument, listName, waypointName
        );
        return Command.SINGLE_SUCCESS;
    }

    /** /wp upload: the map mods and their modes, for a player whose client has the mod. */
    private int executeUploadPanel(S source) {
        Set<UploadTarget> platforms = CONFIG.Features().waypointUploadPlatforms();
        if (platforms.isEmpty()) {
            return 0;
        }
        if (getPlayer(source) == null) {
            sendError(source, Errors.playerOnly());
            return 0;
        }
        Viewer viewer = viewer(source);
        if (!viewer.hasMod()) {
            sendError(source, Errors.of("wp.error.upload.no_mod"));
            return 0;
        }
        sendMessage(source, UploadScreens.panel(viewer, platforms));
        return Command.SINGLE_SUCCESS;
    }

    /** The menu for players; the help index for plain-text viewers, since the menu is all links. */
    private void executeMenu(S source) {
        Viewer viewer = viewer(source);
        if (viewer.plainText()) {
            sendMessage(source, HelpScreen.index(viewer));
            return;
        }
        boolean remoteAvailable = viewer.can(Viewer.Permission.REMOTE_LIST)
                && !this.waypointServer.remoteCatalogStore().snapshot().isEmpty();
        PlacedWaypoint navigation = navigationTarget(source);
        Component reference = navigation == null ? null : navigation.reference(
                dimensions(source, navigation.collectionKey().scope()));
        sendMessage(source, MenuScreen.menu(viewer, dimensions(source, viewer),
                navigation, remoteAvailable, reference, dialogs != null && getPlayer(source) != null));
    }

    private LiteralArgumentBuilder<S> helpCommandNode() {
        LiteralArgumentBuilder<S> help = literal(HELP_COMMAND);
        help.executes(context -> {
            sendMessage(context.getSource(), HelpScreen.index(viewer(context.getSource())));
            return Command.SINGLE_SUCCESS;
        });
        for (HelpTopics.Topic topic : HelpTopics.Topic.values()) {
            help.then(LiteralArgumentBuilder.<S>literal(topic.id())
                    .requires(source -> topic.readableBy(new Viewer(permissions(source), false, false, null, null, 0F, ChatIcons.NONE, commandMode.get())))
                    .executes(context -> {
                        sendMessage(context.getSource(), HelpScreen.topic(viewer(context.getSource()), topic,
                                this.isNavigationMethodSupported(NavigationMethod.TEXT_DISPLAY),
                                CONFIG.Features().waypointUploadPlatforms()));
                        return Command.SINGLE_SUCCESS;
                    }));
        }
        return help;
    }

    /** The player's navigation target, if they may navigate and are navigating. */
    private @Nullable PlacedWaypoint navigationTarget(S source) {
        P player = executingPlayer(source);
        if (player == null || !hasNavigatePermission(source)) {
            return null;
        }
        NavigationSession session = this.navigationService.status(player).session();
        return session == null ? null : place(session.target());
    }

    /** The live waypoint behind a navigation target, or a stand-in made from the target when it is gone. */
    private PlacedWaypoint place(NavigationTarget target) {
        WaypointFileManager fileManager = target.collectionKey().equals(collectionKey())
                ? files().getWaypointFileManager(target.dimensionName()) : null;
        WaypointList list = fileManager == null ? null : fileManager.getWaypointListByName(target.listName());
        SimpleWaypoint waypoint = list == null ? null : list.getWaypointByName(target.waypointName());
        if (list == null || waypoint == null) {
            list = new WaypointList(target.listName(), target.listDisplayName(), 0, List.of());
            waypoint = new SimpleWaypoint(target.waypointName(), target.waypointDisplayName(),
                    WaypointInitials.getDefaultInitials(plainText(target.waypointDisplayName())), target.position(),
                    target.rgb(), 0, true, target.waypointKeywords(), target.waypointDescription());
        }
        return new PlacedWaypoint(target.collectionKey(), target.dimensionName(), list, waypoint);
    }

    private void runIfPlayerExists(S source, Consumer<P> playerAction) {
        P player = executingPlayer(source);
        if (player != null) {
            playerAction.accept(player);
        }
    }

    /**
     * pass a non-empty not null WaypointFileManager
     */
    private void runWithSelectorTarget(S source, D dimensionArgument, Consumer<@NotNull WaypointFileManager> foundAction) {
        String dimensionName = toDimensionName(dimensionArgument);
        if (isDimensionValid(source, dimensionArgument)) {
            WaypointFileManager fileManager = files().getWaypointFileManager(dimensionName);
            if (fileManager == null) {
                sendError(source, Errors.noLists(dimensions(source), dimensionName));
            } else {
                foundAction.accept(fileManager);
            }
        } else {
            sendDimensionError(source, dimensionName);
        }
    }

    private void runWithSelectorTarget(S source, D dimensionArgument, String listName, BiConsumer<@NotNull WaypointFileManager, @NotNull WaypointList> foundAction, BiConsumer<@NotNull WaypointFileManager, @NotNull WaypointList> foundEmptyAction) {
        runWithSelectorTarget(source, dimensionArgument, (fileManager) -> {
            WaypointList waypointList = fileManager.getWaypointListByName(listName);
            if (waypointList == null) {
                sendError(source, Errors.noList(dimensions(source), fileManager.getDimensionName(), listName));
            } else if (waypointList.isEmpty()) {
                foundEmptyAction.accept(fileManager, waypointList);
            } else {
                foundAction.accept(fileManager, waypointList);
            }
        });
    }

    private void runWithSelectorTarget(S source, D dimensionArgument, String listName, String name, TriConsumer<@NotNull WaypointFileManager, @NotNull WaypointList, @NotNull SimpleWaypoint> action) {
        BiConsumer<WaypointFileManager, WaypointList> missing = (fileManager, waypointList) -> sendError(source,
                Errors.noWaypoint(dimensions(source), fileManager.getDimensionName(), listName, name));
        runWithSelectorTarget(source, dimensionArgument, listName, (fileManager, waypointList) -> {
            SimpleWaypoint waypoint = waypointList.getWaypointByName(name);
            if (waypoint == null) {
                missing.accept(fileManager, waypointList);
            } else {
                action.accept(fileManager, waypointList, waypoint);
            }
        }, missing);
    }

    private void sendDimensionError(S source, String dimensionName) {
        sendError(source, Errors.noDimension(dimensions(source), dimensionName));
    }

    private void sendPosArgumentError(S source) {
        sendError(source, Errors.of("wp.error.position"));
    }

    private void sendHexColorCodeError(S source, String hexColorCode) {
        sendError(source, Errors.of("wp.error.color", text(hexColorCode)));
    }

    private DimensionStyle dimensions(S source) {
        return dimensions(source, viewer(source));
    }

    /** Navigation can be viewed through either prefix; its target selects the action permissions. */
    private DimensionStyle dimensions(S source, WaypointScope scope) {
        return inMode(scope, () -> dimensions(source));
    }

    /** A player who reads a broadcast: whether they may teleport is known, where they stand isn't. */
    private Viewer recipientViewer(P player) {
        return this.waypointBroadcast.recipientViewer(player, commandMode.get(), chatIcons());
    }

    /**
     * Syncs the change to clients and sends chat feedback to other players according to the server setting.
     * Each chat line is built for its reader.
     */
    private void broadcast(S source, WaypointScopedMessage update, Function<DimensionStyle, Component> line) {
        if (isPrivate()) {
            P owner = Objects.requireNonNull(privateInvocation.get()).player;
            afterPersistence(() -> new WaypointCollectionDelivery<>(sender, permissionManager)
                    .sendPrivate(owner, update));
            return;
        }
        this.waypointBroadcast.send(this.sender.getBroadcastPlayers(source), getPlayer(source), update,
                player -> isOperator(source, player), () -> getDimensionTypes(source), chatIcons(), line);
    }

    private boolean validateTextInputs(
            S source,
            String listName,
            @Nullable String waypointName,
            @Nullable List<String> keywords,
            @Nullable String description
    ) {
        if (description != null
                && !validateLength(source, DESCRIPTION_ARG, description, MAX_DESCRIPTION_LENGTH)) {
            return false;
        }
        if (description != null && !isValidInput(description)) {
            sendError(source, Errors.of("wp.error.formatted_text"));
            return false;
        }
        if (keywords != null) {
            if (keywords.size() > MAX_KEYWORDS) {
                sendError(source, Errors.of("wp.error.keywords.too_many", text(MAX_KEYWORDS)));
                return false;
            }
            if (hasDuplicateKeywords(keywords)) {
                sendError(source, Errors.of("wp.error.keywords.duplicate"));
                return false;
            }
            for (String keyword : keywords) {
                if (!validateLength(source, KEYWORDS_ARG, keyword, MAX_KEYWORD_LENGTH)) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean validateLength(S source, String argument, String value, int maximum) {
        if (value.length() <= maximum) {
            return true;
        }
        sendError(source, Errors.of("wp.error.too_long", text(argument), text(maximum)));
        return false;
    }

    private static WaypointPatch patchWithString(
            WaypointPatchProperty property,
            String value,
            boolean clear
    ) {
        PatchField<String> field = clear ? PatchField.clear() : PatchField.set(value);
        return new WaypointPatch(
                property == WaypointPatchProperty.IDENTIFIER ? field : PatchField.unchanged(),
                property == WaypointPatchProperty.DISPLAY_NAME ? field : PatchField.unchanged(),
                property == WaypointPatchProperty.INITIALS ? field : PatchField.unchanged(),
                PatchField.unchanged(),
                PatchField.unchanged(),
                PatchField.unchanged(),
                PatchField.unchanged(),
                property == WaypointPatchProperty.KEYWORDS
                        ? (clear ? PatchField.clear() : PatchField.set(parseKeywords(value)))
                        : PatchField.unchanged(),
                property == WaypointPatchProperty.DESCRIPTION ? field : PatchField.unchanged(), PatchField.unchanged());
    }

    private static WaypointPatch patchWithPosition(WaypointPos position) {
        return new WaypointPatch(
                PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(),
                PatchField.set(position), PatchField.unchanged(), PatchField.unchanged(),
                PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged());
    }

    private static WaypointPatch patchWithColor(int color) {
        return new WaypointPatch(
                PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(),
                PatchField.unchanged(), PatchField.set(color), PatchField.unchanged(),
                PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged());
    }

    private static WaypointPatch patchWithYaw(int yaw) {
        return new WaypointPatch(
                PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(),
                PatchField.unchanged(), PatchField.unchanged(), PatchField.set(yaw),
                PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged());
    }

    private static WaypointPatch patchWithVisibility(boolean global) {
        return new WaypointPatch(
                PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(),
                PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(),
                PatchField.set(global), PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged());
    }

    private static WaypointPatch patchWithIcon(PatchField<NamespacedId> icon) {
        return new WaypointPatch(
                PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(),
                PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(),
                PatchField.unchanged(), PatchField.unchanged(), PatchField.unchanged(), icon
        );
    }

    private @Nullable NamespacedId validateIcon(S source, I value) {
        try {
            NamespacedId icon = WaypointIconPolicy.validate(toIconId(value));
            if (!this.waypointServer.isWaypointIconValid(icon)) {
                throw new IllegalArgumentException("Unknown waypoint icon");
            }
            return icon;
        } catch (IllegalArgumentException invalid) {
            sendError(source, Errors.of("wp.error.icon", text(value.toString())));
            return null;
        }
    }

    private void executeListPatch(
            S source,
            D dimensionArgument,
            String listIdentifier,
            WaypointListPatch patch
    ) {
        String dimensionName = toDimensionName(dimensionArgument);
        if (!isDimensionValid(source, dimensionArgument)) {
            sendDimensionError(source, dimensionName);
            return;
        }
        try {
            files().updateWaypointList(
                    EditTarget.list(dimensionName, listIdentifier),
                    null,
                    patch,
                    result -> {
                        if (result.status() == EditResultStatus.SUCCESS) {
                            ChunkedMessageManager.validateEncodable(new WaypointListUpdateMessage(
                                    commandMode.get(), dimensionName,
                                    Objects.requireNonNull(result.beforeSnapshot()).name(),
                                    Objects.requireNonNull(result.afterSnapshot())
                            ));
                        }
                    },
                    result -> {
                        if (result.status() != EditResultStatus.SUCCESS) {
                            this.sendEditError(source, result.status(), dimensionName, listIdentifier, null);
                            return;
                        }
                        WaypointFileManager fileManager = Objects.requireNonNull(result.fileManager());
                        WaypointList before = Objects.requireNonNull(result.beforeSnapshot());
                        WaypointList after = Objects.requireNonNull(result.afterSnapshot());
                        saveChanges(source, fileManager, "list_edit", "dimension", dimensionName, "list", before.name(), "new_list", after.name());
                        this.navigationService.refreshListIdentity(
                                collectionKey(), dimensionName,
                                before.name(),
                                after.name(),
                                after.displayName()
                        );
                        WaypointListUpdateMessage update = new WaypointListUpdateMessage(
                                commandMode.get(), dimensionName,
                                before.name(),
                                after
                        );
                        Component actor = actorName(source);
                        this.broadcast(source, update, dims -> Broadcasts.updatedList(dims, actor, dimensionName, after));
                        sendMessage(source, DetailsScreen.list(dimensions(source), dimensionName,
                                after, DetailsScreen.updated(patch)));
                    }
            );
        } catch (MessageEncodingException exception) {
            this.reportEncodingFailure(source, WaypointListUpdateMessage.class, exception);
        }
    }

    private void executeWaypointPatch(
            S source,
            D dimensionArgument,
            String listIdentifier,
            String waypointIdentifier,
            WaypointPatch patch
    ) {
        String dimensionName = toDimensionName(dimensionArgument);
        if (!isDimensionValid(source, dimensionArgument)) {
            sendDimensionError(source, dimensionName);
            return;
        }
        try {
            files().updateWaypoint(
                    EditTarget.waypoint(dimensionName, listIdentifier, waypointIdentifier),
                    null,
                    patch,
                    result -> {
                        if (result.status() == EditResultStatus.SUCCESS) {
                            WaypointList list = Objects.requireNonNull(result.listSnapshot());
                            ChunkedMessageManager.validateEncodable(new WaypointModificationMessage(
                                    commandMode.get(), dimensionName,
                                    list.name(),
                                    list.displayName(),
                                    Objects.requireNonNull(result.beforeSnapshot()).name(),
                                    Objects.requireNonNull(result.afterSnapshot()),
                                    WaypointModificationType.UPDATE,
                                    list.revision()
                            ));
                        }
                    },
                    result -> {
                        if (result.status() != EditResultStatus.SUCCESS) {
                            this.sendEditError(source, result.status(), dimensionName, listIdentifier, waypointIdentifier);
                            return;
                        }
                        WaypointFileManager fileManager = Objects.requireNonNull(result.fileManager());
                        WaypointList list = Objects.requireNonNull(result.listSnapshot());
                        SimpleWaypoint before = Objects.requireNonNull(result.beforeSnapshot());
                        SimpleWaypoint after = Objects.requireNonNull(result.afterSnapshot());
                        saveChanges(source, fileManager, "edit", "dimension", dimensionName, "list", list.name(), "waypoint", before.name(), "new_waypoint", after.name());
                        this.navigationService.refreshTarget(
                                new NavigationTarget(collectionKey(), dimensionName, list, before),
                                new NavigationTarget(collectionKey(), dimensionName, list, after)
                        );
                        WaypointModificationMessage update = new WaypointModificationMessage(
                                commandMode.get(), dimensionName,
                                list.name(),
                                list.displayName(),
                                before.name(),
                                after,
                                WaypointModificationType.UPDATE,
                                list.revision()
                        );
                        Component actor = actorName(source);
                        this.broadcast(source, update, dims -> Broadcasts.updated(dims, actor, dimensionName, list, after));
                        sendMessage(source, DetailsScreen.waypoint(dimensions(source), dimensionName,
                                list, after, DetailsScreen.updated(patch)));
                    }
            );
        } catch (MessageEncodingException exception) {
            this.reportEncodingFailure(source, WaypointModificationMessage.class, exception);
        }
    }

    private void reportEncodingFailure(
            S source,
            Class<?> messageType,
            MessageEncodingException exception
    ) {
        WaypointServerCore.LOGGER.warn(
                "Rejected waypoint mutation because {} could not be encoded within its {}-byte logical-message budget",
                messageType.getSimpleName(),
                ChunkedMessageManager.MAX_MESSAGE_BYTES,
                exception
        );
        sendError(source, Errors.of("wp.error.encoding"));
    }

    private void executeListDetails(S source, D dimensionArgument, String listIdentifier) {
        BiConsumer<WaypointFileManager, WaypointList> action = (fileManager, waypointList) -> {
            Viewer viewer = viewer(source);
            sendMessage(source, DetailsScreen.list(dimensions(source, viewer), fileManager.getDimensionName(),
                    waypointList, null));
        };
        runWithSelectorTarget(source, dimensionArgument, listIdentifier, action, action);
    }

    private void executeWaypointDetails(
            S source,
            D dimensionArgument,
            String listIdentifier,
            String waypointIdentifier
    ) {
        runWithSelectorTarget(source, dimensionArgument, listIdentifier, waypointIdentifier,
                (fileManager, waypointList, waypoint) -> {
                    Viewer viewer = viewer(source);
                    sendMessage(source, DetailsScreen.waypoint(dimensions(source, viewer),
                            fileManager.getDimensionName(), waypointList, waypoint, null));
                });
    }

    private void sendEditError(S source, EditResultStatus status, String dimension, String list, @Nullable String waypoint) {
        sendError(source, Errors.edit(dimensions(source), status, dimension, list, waypoint));
    }

    private String restoreOwner(S source) {
        P player = executingPlayer(source);
        return collectionKey() + ":" + (player == null ? this.sender.getSenderName(source).toString()
                : this.sender.playerActor(player).playerId());
    }

    private void executeRestore(S source, String token) {
        String owner = this.restoreOwner(source);
        this.restoreRegistry.lookup(owner, token).ifPresentOrElse(entry ->
                files().restoreWaypoint(
                        entry.dimensionName(),
                        entry.listIdentifier(),
                        entry.waypoint(),
                        result -> {
                            switch (result.status()) {
                                case RESTORED -> {
                                    onPersisted(() -> this.restoreRegistry.consume(owner, token));
                                    WaypointFileManager fileManager = Objects.requireNonNull(result.fileManager());
                                    WaypointList list = Objects.requireNonNull(result.waypointList());
                                    SimpleWaypoint waypoint = Objects.requireNonNull(result.waypointSnapshot());
                                    saveChanges(source, fileManager, "restore", "dimension", entry.dimensionName(), "list", list.name(), "waypoint", waypoint.name());
                                    Component actor = actorName(source);
                                    this.broadcast(source, new WaypointModificationMessage(
                                            commandMode.get(), entry.dimensionName(),
                                            list.name(),
                                            list.displayName(),
                                            waypoint.name(),
                                            waypoint,
                                            WaypointModificationType.RESTORE,
                                            list.revision().withSyncNum(result.syncNum())
                                    ), dims -> Broadcasts.restored(dims, actor, entry.dimensionName(), list, waypoint));
                                    sendMessage(source, Results.restored(dimensions(source),
                                            entry.dimensionName(), list, waypoint));
                                }
                                case DIMENSION_NOT_FOUND, LIST_NOT_FOUND -> sendError(source,
                                        Errors.of("wp.error.restore.list_missing"));
                                case IDENTIFIER_COLLISION -> sendError(source,
                                        Errors.of("wp.error.restore.collision"));
                            }
                        }
                ),
                () -> sendError(source, Errors.of("wp.error.restore.invalid"))
        );
    }

    private enum WaypointPatchProperty {
        IDENTIFIER,
        DISPLAY_NAME,
        INITIALS,
        KEYWORDS,
        DESCRIPTION
    }

    private void executeAddWaypointList(S source, D dimensionArgument, String listName) {
        String dimensionName = toDimensionName(dimensionArgument);
        if (!validateTextInputs(source, listName, null, null, null)) {
            return;
        }
        if (isDimensionValid(source, dimensionArgument)) {
            files().addWaypointList(
                    dimensionName,
                    listName,
                    listName,
                    result -> {
                switch (result.status()) {
                    case ADDED -> {
                        WaypointList created = result.waypointList();
                        Component actor = actorName(source);
                        this.broadcast(source, new WaypointModificationMessage(
                                commandMode.get(), dimensionName, listName, listName, null, null,
                                ADD_LIST, created.revision().withSyncNum(WaypointList.SERVER_N)),
                                dims -> Broadcasts.createdList(dims, actor, dimensionName, created));
                        sendMessage(source, Results.createdList(dimensions(source), dimensionName, created));
                        saveChanges(source, result.fileManager(), "list_add", "dimension", dimensionName, "list", listName);
                    }
                    case EXISTS -> sendError(source,
                            Errors.listExists(dimensions(source), dimensionName, result.waypointList()));
                }
            });
        }
    }

    private void addWaypointDirectly(S source, String dimensionName, String listName, String name, String initials, WaypointPos waypointPos, int yaw, int rgb, boolean global, List<String> keywords, String description, @Nullable NamespacedId icon, @Nullable String displayName) {
        if (displayName != null && !validateLength(source, ADD_DISPLAY_NAME_ARG, displayName, MAX_NAME_LENGTH)) return;
        if (displayName != null && !isValidInput(displayName)) {
            sendError(source, Errors.of("wp.error.formatted_text"));
            return;
        }
        if (!validateTextInputs(source, listName, name, keywords, description)) {
            return;
        }
        SimpleWaypoint newWaypoint = new SimpleWaypoint(
                name,
                displayName == null ? name : displayName,
                initials,
                waypointPos,
                rgb,
                yaw,
                global,
                keywords,
                description,
                icon
        );
        files().addWaypoint(dimensionName, listName, listName, newWaypoint, result -> {
            switch (result.status()) {
                case ADDED -> {
                    saveChanges(source, result.fileManager(), "add", "dimension", dimensionName, "list", listName, "waypoint", name);
                    WaypointList list = result.waypointList();
                    SimpleWaypoint added = result.waypointSnapshot();
                    Component actor = actorName(source);
                    this.broadcast(source, new WaypointModificationMessage(
                            commandMode.get(), dimensionName,
                            list.name(),
                            list.displayName(),
                            added.name(),
                            added,
                            WaypointModificationType.ADD,
                            list.revision().withSyncNum(result.syncNum())
                    ), dims -> Broadcasts.added(dims, actor, dimensionName, list, added));
                    sendMessage(source, Results.added(dimensions(source), dimensionName, list, added));
                }
                case DUPLICATE -> sendError(source, Errors.waypointExists(dimensions(source), dimensionName,
                        result.waypointList(), result.waypointSnapshot()));
            }
        });
    }

    private void executeAddWaypoint(S source, D dimensionArgument, String listName, String name, String initials, B blockPosArgument, int yaw, String hexCode, boolean global, List<String> keywords, String description, @Nullable I rawIcon, @Nullable String displayName) {
        NamespacedId icon = rawIcon == null ? null : validateIcon(source, rawIcon);
        if (rawIcon != null && icon == null) {
            return;
        }
        String dimensionName = toDimensionName(dimensionArgument);
        if  (isDimensionValid(source, dimensionArgument)) {
            WaypointPos waypointPos = toWaypointPos(source, blockPosArgument);
            if (waypointPos == null) {
                sendPosArgumentError(source);
                return;
            }
            int rgb;
            if (RANDOM_COLOR.equals(hexCode)) {
                rgb = randomColor();
            } else {
                rgb = colorNameOrHexCodeToRgb(hexCode, false);
            }
            if (rgb < 0) {
                sendHexColorCodeError(source, hexCode);
                return;
            }
            addWaypointDirectly(source, dimensionName, listName, name, initials, waypointPos, yaw, rgb, global, keywords, description, icon, displayName);
        } else {
            sendDimensionError(source, dimensionName);
        }
    }

    private void executeQuickAddWaypoint(S source, B blockPosArgument, String listName, String name) {
        executeQuickAddWaypoint(source, getSourceDimension(source), blockPosArgument, listName, name);
    }

    /** Adds with the defaults: initials from the name, a random colour and the source's facing. */
    private void executeQuickAddWaypoint(S source, D dimensionArgument, B blockPosArgument, String listName, String name) {
        String dimensionName = toDimensionName(dimensionArgument);
        if (!isDimensionValid(source, dimensionArgument)) {
            sendDimensionError(source, dimensionName);
            return;
        }
        WaypointPos position = toWaypointPos(source, blockPosArgument);
        if (position == null) {
            sendPosArgumentError(source);
            return;
        }
        addWaypointDirectly(source, dimensionName, listName, name, WaypointInitials.getDefaultInitials(plainText(name)),
                position, Math.round(getSourceYaw(source)), randomColor(), true, List.of(), "", null, null);
    }

    private void executeRemoveList(S source, D dimensionArgument, String listName) {
//        runWithSelectorTarget(source, dimensionArgument, listName,
//                (fileManager, waypointList) ->
//                        sendError(source, translatable("waypoint.remove.list.nonempty", text(listName))),
//                (fileManager, waypointList) -> {
//                    fileManager.removeWaypointListByName(listName);
//                    String dimensionName = fileManager.getDimensionName();
//                    this.sender.broadcastWaypointModification(source, new WaypointModificationMessage(commandMode.get(), dimensionName, listName, null, null, REMOVE_LIST, WaypointList.REMOVE_LIST));
//                    sendMessage(source, translatable("waypoint.remove.list.success", text(listName)));
//                    saveChanges(source, fileManager);
//                });
        String dimensionName = toDimensionName(dimensionArgument);
        if (!isDimensionValid(source, dimensionArgument)) {
            sendDimensionError(source, dimensionName);
            return;
        }
        files().removeWaypointList(dimensionName, listName, result -> {
            switch (result.status()) {
                case REMOVED -> {
                    WaypointFileManager fileManager = Objects.requireNonNull(result.fileManager());
                    WaypointList waypointList = Objects.requireNonNull(result.waypointList());
                    Component actor = actorName(source);
                    this.broadcast(source, new WaypointModificationMessage(
                            commandMode.get(), dimensionName, listName, waypointList.displayName(), null, null,
                            REMOVE_LIST, waypointList.revision().withSyncNum(waypointList.getSyncNum() + 1)),
                            dims -> Broadcasts.removedList(dims, actor, dimensionName, waypointList));
                    sendMessage(source, Results.removedList(dimensions(source), dimensionName, waypointList));
                    saveChanges(source, fileManager, "list_remove", "dimension", dimensionName, "list", listName);
                }
                case DIMENSION_NOT_FOUND -> sendError(source, Errors.noLists(dimensions(source), dimensionName));
                case LIST_NOT_FOUND -> sendError(source, Errors.noList(dimensions(source), dimensionName, listName));
                case NON_EMPTY -> sendError(source, Errors.listNotEmpty(dimensions(source), dimensionName,
                        Objects.requireNonNull(result.waypointList())));
            }
        });
    }

    private void executeRemoveWaypoint(S source, D dimensionArgument, String listName, String name) {
        String dimensionName = toDimensionName(dimensionArgument);
        if (!isDimensionValid(source, dimensionArgument)) {
            sendDimensionError(source, dimensionName);
            return;
        }
        files().removeWaypoint(dimensionName, listName, name, result -> {
            switch (result.status()) {
                case REMOVED -> {
                    WaypointFileManager fileManager = Objects.requireNonNull(result.fileManager());
                    SimpleWaypoint waypoint = Objects.requireNonNull(result.waypointSnapshot());
                    saveChanges(source, fileManager, "remove", "dimension", dimensionName, "list", listName, "waypoint", name);
                    WaypointList list = Objects.requireNonNull(result.waypointList());
                    WaypointModificationMessage buffer = new WaypointModificationMessage(
                            commandMode.get(), dimensionName,
                            listName,
                            list.displayName(),
                            name,
                            waypoint,
                            WaypointModificationType.REMOVE,
                            list.revision().withSyncNum(result.syncNum())
                    );
                    this.navigationService.removeTarget(new NavigationTarget(
                            collectionKey(), dimensionName, list, waypoint));
                    Component actor = actorName(source);
                    this.broadcast(source, buffer, dims -> Broadcasts.removed(dims, actor, dimensionName, list, waypoint));
                    String token = this.restoreRegistry.register(
                            this.restoreOwner(source),
                            dimensionName,
                            listName,
                            waypoint
                    );
                    sendMessage(source, Results.removed(dimensions(source), dimensionName, list, waypoint, token));
                }
                case DIMENSION_NOT_FOUND -> sendError(source, Errors.noLists(dimensions(source), dimensionName));
                case LIST_NOT_FOUND -> sendError(source, Errors.noList(dimensions(source), dimensionName, listName));
                case LIST_EMPTY, WAYPOINT_NOT_FOUND -> sendError(source,
                        Errors.noWaypoint(dimensions(source), dimensionName, listName, name));
            }
        });
    }

    private void executeTp(S source, D dimensionArgument, String listName, String name) {
        runWithSelectorTarget(source, dimensionArgument, listName, name, (fileManager, waypointList, waypoint) ->
                runIfPlayerExists(source, player -> teleportToWaypoint(source, player, dimensionArgument, waypointList, waypoint)));
    }

    private void teleportToWaypoint(S source, P player, D dimensionArgument, WaypointList list, SimpleWaypoint waypoint) {
        String dimension = toDimensionName(dimensionArgument);
        String listName = list.name();
        String name = waypoint.name();
        PlayerActionLog.Context actor = actor(source);
        CompletionStage<Boolean> arrival;
        try {
            arrival = teleportPlayer(source, player, dimensionArgument, waypoint.pos(), waypoint.yaw());
        } catch (RuntimeException exception) {
            PlayerActionLog.log(actor, "tp", "failed", "dimension", dimension, "list", listName, "waypoint", name);
            throw exception;
        }
        // Build the scoped message on the player's thread. Paper can finish the teleport later.
        Component confirmation = Results.teleported(
                DimensionStyle.local(recipientViewer(player), getDimensionTypes(source)),
                playerName(player, getPlayerDisplayName(player)), dimension, list, waypoint);
        afterPersistence(() -> arrival.whenComplete((success, error) -> {
            boolean arrived = error == null && Boolean.TRUE.equals(success);
            PlayerActionLog.log(actor, "tp", arrived ? "success" : "failed",
                    "dimension", dimension, "list", listName, "waypoint", name);
            sender.sendPlayerMessage(player, arrived ? confirmation : Errors.of("wp.error.teleport.failed"));
        }));
    }

    private void executeNavigate(
            S source,
            D dimensionArgument,
            String listName,
            String waypointName,
            @Nullable NavigationMethod method
    ) {
        P player = getNavigationPlayer(source);
        if (player == null) {
            return;
        }
        runWithSelectorTarget(source, dimensionArgument, listName, waypointName, (fileManager, list, waypoint) ->
                navigateToWaypoint(source, player, fileManager.getDimensionName(), list, waypoint, method));
    }

    private void navigateToWaypoint(S source, P player, String dimension, WaypointList list,
                                    SimpleWaypoint waypoint, @Nullable NavigationMethod method) {
        NavigationTarget target = new NavigationTarget(collectionKey(), dimension, list, waypoint);
        NavigationResult result;
        if (method != null) {
            result = navigationService.navigate(player, target, method);
        } else if (navigationService.status(player).code() == NavigationResult.Code.NO_ACTIVE_SESSION) {
            result = navigationService.navigate(player, target, CONFIG.defaultNavigationMethods());
        } else {
            result = navigationService.retarget(player, target);
        }
        sendNavigationResult(source, result);
    }

    private void executeNavigate(
            S source,
            D dimensionArgument,
            String listName,
            String waypointName,
            Set<NavigationMethod> methods
    ) {
        P player = getNavigationPlayer(source);
        if (player == null) {
            return;
        }
        runWithSelectorTarget(
                source,
                dimensionArgument,
                listName,
                waypointName,
                (fileManager, waypointList, waypoint) -> {
                    NavigationTarget target = new NavigationTarget(
                            collectionKey(),
                            fileManager.getDimensionName(),
                            waypointList,
                            waypoint
                    );
                    NavigationResult result;
                    result = this.navigationService.navigate(
                            player,
                            target,
                            methods
                    );
                    sendNavigationResult(source, result);
                }
        );
    }

    private void executeNavigateUse(S source, NavigationMethod method) {
        P player = getNavigationPlayer(source);
        if (player != null) {
            sendNavigationResult(source, this.navigationService.enableMethod(player, method));
        }
    }

    private void executeNavigateDisable(S source) {
        P player = getNavigationPlayer(source);
        if (player == null) {
            return;
        }
        NavigationSession previous = this.navigationService.status(player).session();
        NavigationResult result = this.navigationService.disableAll(player);
        if (result.code() == NavigationResult.Code.NAVIGATION_DISABLED) {
            PlayerActionLog.log(actor(source), "navigation_stop", "success",
                    "dimension", previous == null ? null : previous.target().dimensionName(),
                    "list", previous == null ? null : previous.target().listName(),
                    "waypoint", previous == null ? null : previous.target().waypointName());
            sendMessage(source, NavigationScreens.stopped(previous == null ? dimensions(source)
                    : dimensions(source, previous.target().collectionKey().scope()),
                    previous == null ? null : place(previous.target())));
        } else {
            sendNavigationResult(source, result);
        }
    }

    private void executeNavigateDisable(S source, NavigationMethod method) {
        P player = getNavigationPlayer(source);
        if (player != null) {
            sendNavigationResult(source, this.navigationService.disableMethod(player, method));
        }
    }

    /** /wp navigate: the panel while navigating, otherwise where to start. */
    private void executeNavigationPanel(S source) {
        P player = getNavigationPlayer(source);
        if (player == null) {
            return;
        }
        NavigationResult status = this.navigationService.status(player);
        if (status.session() == null) {
            sendMessage(source, NavigationScreens.idle(dimensions(source)));
        } else {
            sendNavigationResult(source, status);
        }
    }

    /** /wp navigate config text_display */
    private void executeTextDisplayPanel(S source) {
        P player = getNavigationPlayer(source);
        if (player == null) {
            return;
        }
        NavigationSession session = this.navigationService.status(player).session();
        if (session == null) {
            sendError(source, NavigationScreens.notNavigating(viewer(source)));
        } else {
            sendMessage(source, NavigationScreens.textDisplay(viewer(source),
                    session.textDisplayTransformation(), null));
        }
    }

    private void executeTextDisplayTransformationReset(S source) {
        P player = getNavigationPlayer(source);
        if (player == null) {
            return;
        }
        sendTextDisplayTransformation(source, this.navigationService.resetTextDisplayTransformation(player),
                translatable("wp.text_display.reset"));
    }

    private void executeTextDisplayTranslation(S source, Vector3f translation) {
        P player = getNavigationPlayer(source);
        if (player == null) {
            return;
        }
        NavigationResult result = this.navigationService.updateTextDisplayTranslation(
                player,
                translation
        );
        this.sendTextDisplayTransformationUpdate(source, result);
    }

    private void executeTextDisplayRotation(S source, Vector3f rotation) {
        P player = getNavigationPlayer(source);
        if (player == null) {
            return;
        }
        NavigationResult result = this.navigationService.updateTextDisplayRotation(
                player,
                rotation
        );
        this.sendTextDisplayTransformationUpdate(source, result);
    }

    private void executeTextDisplayScale(S source, Vector3f scale) {
        P player = getNavigationPlayer(source);
        if (player == null) {
            return;
        }
        NavigationResult result = this.navigationService.updateTextDisplayScale(player, scale);
        this.sendTextDisplayTransformationUpdate(source, result);
    }

    private void sendTextDisplayTransformationUpdate(S source, NavigationResult result) {
        sendTextDisplayTransformation(source, result, translatable("wp.text_display.updated"));
    }

    private int executeWorldMarkerSize(S source, @Nullable Float size) {
        P player = getNavigationPlayer(source);
        if (player == null) {
            return Command.SINGLE_SUCCESS;
        }
        NavigationResult result = size == null ? this.navigationService.status(player)
                : this.navigationService.updateWorldMarkerSize(player, size);
        if (result.successful() && result.session() != null) {
            sendMessage(source, translatable("wp.world_marker.size",
                    text(Float.toString(result.session().worldMarkerSize()))));
        } else {
            sendNavigationResult(source, result);
        }
        return Command.SINGLE_SUCCESS;
    }

    private int executeWorldMarkerDistance(S source, @Nullable Float distance) {
        P player = getNavigationPlayer(source);
        if (player == null) {
            return Command.SINGLE_SUCCESS;
        }
        NavigationResult result = distance == null ? this.navigationService.status(player)
                : this.navigationService.updateWorldMarkerDistance(player, distance);
        if (result.successful() && result.session() != null) {
            sendMessage(source, translatable("wp.world_marker.distance",
                    text(Float.toString(result.session().worldMarkerDistance()))));
        } else {
            sendNavigationResult(source, result);
        }
        return Command.SINGLE_SUCCESS;
    }

    /** The text display panel with the change on top, or why the change failed. */
    private void sendTextDisplayTransformation(S source, NavigationResult result, Component updated) {
        if (result.code() != NavigationResult.Code.TEXT_DISPLAY_TRANSFORMATION_UPDATED || result.session() == null) {
            sendNavigationResult(source, result);
            return;
        }
        sendMessage(source, NavigationScreens.textDisplay(viewer(source),
                result.session().textDisplayTransformation(), updated));
    }

    private @Nullable P getNavigationPlayer(S source) {
        P player = executingPlayer(source);
        if (player == null) {
            sendError(source, Errors.playerOnly());
        }
        return player;
    }

    private boolean isNavigationMethodSupported(NavigationMethod method) {
        return this.navigationService.supportedNavigationMethods().contains(method);
    }

    private Set<NavigationMethod> supportedNavigationMethods() {
        return this.navigationService.supportedNavigationMethods();
    }

    /** The navigation panel with what changed on top, or the error a failed result calls for (spec 10). */
    private void sendNavigationResult(S source, NavigationResult result) {
        NavigationSession session = result.session();
        switch (result.code()) {
            case NAVIGATION_STARTED, TARGET_CHANGED, SELECTION_REPLACED, METHOD_ENABLED, METHOD_DISABLED, NAVIGATION_DISABLED ->
                    PlayerActionLog.log(actor(source), "navigation", result.code().name().toLowerCase(Locale.ROOT),
                            "dimension", session == null ? null : session.target().dimensionName(),
                            "list", session == null ? null : session.target().listName(),
                            "waypoint", session == null ? null : session.target().waypointName(), "method", result.method());
            default -> { }
        }
        if (result.code() == NavigationResult.Code.NO_ACTIVE_SESSION) {
            sendError(source, NavigationScreens.notNavigating(viewer(source)));
            return;
        }
        if (!result.successful()) {
            sendError(source, NavigationScreens.failure(result));
            return;
        }
        if (session == null) {
            return;
        }
        Component updated = switch (result.code()) {
            case NAVIGATION_STARTED -> translatable("wp.navigation.started");
            case TARGET_CHANGED -> translatable("wp.navigation.target_changed");
            case SELECTION_REPLACED -> translatable("wp.navigation.selection_replaced");
            case METHOD_ENABLED, METHOD_ALREADY_ENABLED -> translatable("wp.navigation.turned_on",
                    NavigationScreens.methodName(Objects.requireNonNull(result.method())));
            case METHOD_DISABLED, METHOD_ALREADY_DISABLED -> translatable("wp.navigation.turned_off",
                    NavigationScreens.methodName(Objects.requireNonNull(result.method())));
            default -> null;
        };
        sendMessage(source, NavigationScreens.panel(dimensions(source, session.target().collectionKey().scope()), place(session.target()),
                session.enabledMethods(), supportedNavigationMethods(), updated));
    }

    private void executeDownload(S source) {
        WaypointData waypointData = this.waypointServer.toWorldWaypointData();
        if (waypointData == null) {
            sendError(source, Errors.of("wp.error.download.nothing"));
            return;
        }
        this.sendDownload(source, waypointData, waypointCount(waypointData));
    }

    private void executeDownload(S source, D dimensionArgument) {
        runWithSelectorTarget(source, dimensionArgument, (fileManager) -> {
            String dimensionName = fileManager.getDimensionName();
            if (fileManager.hasNoWaypoints()) {
                sendError(source, Errors.of("wp.error.download.empty", dimensions(source).name(dimensionName)));
                return;
            }
            WaypointData waypointData = WaypointData.dimension(commandMode.get(), fileManager.toDimensionWaypointData());
            this.sendDownload(source, waypointData, waypointCount(waypointData));
        });
    }

    private void executeDownload(S source, D dimensionArgument, String listName) {
        runWithSelectorTarget(source, dimensionArgument, listName,
                (fileManager, waypointList) -> this.sendDownload(source,
                        WaypointData.waypointList(commandMode.get(), fileManager.getDimensionName(), waypointList), waypointList.size()),
                (fileManager, waypointList) -> sendError(source, Errors.of("wp.error.download.empty",
                        WaypointRefs.label(waypointList.displayName(), waypointList.name()))));
    }

    private void executeDownload(S source, D dimensionArgument, String listName, String name) {
        runWithSelectorTarget(source, dimensionArgument, listName, name, (fileManager, waypointList, waypoint) ->
                this.sendDownload(source, WaypointData.waypoint(
                        commandMode.get(), fileManager.getDimensionName(), waypointList, waypoint
                ), 1));
    }

    private static int waypointCount(WaypointData waypointData) {
        return waypointData.dimensions().stream()
                .flatMap(dimension -> dimension.waypointLists().stream())
                .mapToInt(WaypointList::size)
                .sum();
    }

    /** ✔ Sent 12 waypoints to your map mod, once the client has received every chunk. */
    private void sendDownload(S source, ChunkedMessage message, int waypoints) {
        PlayerActionLog.Context actor = actor(source);
        _959.server_waypoint.core.network.ChunkedMessageDelivery delivery =
                this.sender.sendChunkedMessage(source, message);
        if (!delivery.queued()) {
            PlayerActionLog.log(actor, "download", "rejected", "waypoints", waypoints);
            sendError(source, Errors.of("wp.error.delivery"));
            return;
        }
        delivery.completion().whenComplete((result, exception) -> {
            if (exception == null && result != null && result.delivered()) {
                PlayerActionLog.log(actor, "download", "success", "waypoints", waypoints);
                sendMessage(source, Results.sent(waypoints));
            } else {
                PlayerActionLog.log(actor, "download", "failed", "waypoints", waypoints);
                sendError(source, Errors.of("wp.error.delivery"));
            }
        });
    }

    private ArgumentBuilder<S, ?> uploadSelectorArguments(UploadConflictPolicy conflictPolicy, boolean deleteMissing) {
        return dimensionNode()
                .executes(context -> executeUploadAndReturn(
                        context.getSource(), getString(context, UPLOAD_SOURCE_ARG), conflictPolicy, deleteMissing,
                        UploadScope.DIMENSION, getArgument(context, DIMENSION_ARG), null, null
                ))
                .then(listNameNode()
                        .executes(context -> executeUploadAndReturn(
                                context.getSource(), getString(context, UPLOAD_SOURCE_ARG), conflictPolicy, deleteMissing,
                                UploadScope.LIST, getArgument(context, DIMENSION_ARG),
                                getString(context, LIST_NAME_ARG), null
                        ))
                        .then(waypointNameNode()
                                .executes(context -> executeUploadAndReturn(
                                        context.getSource(), getString(context, UPLOAD_SOURCE_ARG), conflictPolicy, deleteMissing,
                                        UploadScope.WAYPOINT, getArgument(context, DIMENSION_ARG),
                                        getString(context, LIST_NAME_ARG), getString(context, WAYPOINT_NAME_ARG)
                                ))
                        )
                );
    }

    /** Whether this player can upload without negotiated network transport. */
    protected boolean usesLocalUpload(S source, P player) {
        return false;
    }

    /** Local implementations must invoke the receiver on the owning server thread. */
    protected CompletionStage<ChunkedMessageSendResult> dispatchUpload(
            S source, P player, UploadRequestBuffer request, Consumer<WaypointData> receiver
    ) {
        return this.sender.sendPlayerPacketTracked(player, request);
    }

    private void executeUpload(
            S source,
            String uploadSource,
            UploadConflictPolicy conflictPolicy,
            boolean deleteMissing,
            UploadScope scope,
            @Nullable D dimensionArgument,
            @Nullable String listName,
            @Nullable String waypointName
    ) {
        UploadTarget target = UploadTarget.fromId(uploadSource).orElse(null);
        if (target == null) {
            sendError(source, Errors.of("wp.error.upload.source", text(uploadSource)));
            return;
        }
        if (!CONFIG.Features().waypointUploadPlatforms().contains(target)) {
            sendError(source, UploadScreens.platformDisabled(target));
            return;
        }
        P player = executingPlayer(source);
        if (player == null) {
            sendError(source, Errors.playerOnly());
            return;
        }
        if (!usesLocalUpload(source, player) && !this.sender.canSendChunkedMessage(player)) {
            sendError(source, Errors.of("wp.error.upload.no_mod"));
            return;
        }

        List<String> dimensions;
        if (scope == UploadScope.WORLD) {
            dimensions = getAvailableDimensionNames(source);
        } else {
            String dimensionName = toDimensionName(Objects.requireNonNull(dimensionArgument));
            if (!isDimensionValid(source, dimensionArgument)) {
                sendDimensionError(source, dimensionName);
                return;
            }
            dimensions = List.of(dimensionName);
        }
        if (dimensions.isEmpty()) {
            sendError(source, Errors.of("wp.error.upload.request"));
            return;
        }

        UploadCoordinator.BeginResult beginResult = this.uploadCoordinator.begin(
                player, target, scope, conflictPolicy, deleteMissing, dimensions, listName, waypointName,
                this.sender.commandSenderActor(source)
        );
        if (beginResult.status() == UploadCoordinator.BeginStatus.PLATFORM_DISABLED) {
            sendError(source, UploadScreens.platformDisabled(target));
            return;
        }
        if (beginResult.status() == UploadCoordinator.BeginStatus.BUSY) {
            sendError(source, Errors.of("wp.error.upload.busy"));
            return;
        }
        if (beginResult.status() == UploadCoordinator.BeginStatus.COOLDOWN) {
            long remainingSeconds = Math.max(
                    1L,
                    (beginResult.cooldownRemaining().toMillis() + 999L) / 1_000L
            );
            sendError(source, Errors.of("wp.error.upload.cooldown", text(remainingSeconds)));
            return;
        }
        UploadRequestBuffer request = Objects.requireNonNull(beginResult.request());
        dispatchUpload(source, player, request, data -> this.uploadCoordinator.onUpload(player, data))
                .whenComplete((result, exception) -> {
            if (exception == null && result != null && result.delivered()) {
                return;
            }
            if (this.uploadCoordinator.cancel(
                    player,
                    request.requestId(),
                    "upload request delivery failed"
            )) {
                sendPlayerMessage(player, Errors.of("wp.error.upload.delivery"));
            }
        });
        sendMessage(source, UploadScreens.requested(deleteMissing));
    }

    private LiteralArgumentBuilder<S> navigationCommandNode() {
        LiteralArgumentBuilder<S> navigateNode = literal(NAVIGATE_COMMAND);
        navigateNode.requires(this::hasNavigatePermission);
        navigateNode.executes(context -> {
            executeNavigationPanel(context.getSource());
            return Command.SINGLE_SUCCESS;
        });

        LiteralArgumentBuilder<S> useNode = literal(USE_COMMAND);
        for (NavigationMethod method : this.supportedNavigationMethods()) {
            LiteralArgumentBuilder<S> methodNode = literal(method.id());
            methodNode.executes(context -> {
                executeNavigateUse(context.getSource(), method);
                return Command.SINGLE_SUCCESS;
            });
            useNode.then(methodNode);
        }
        navigateNode.then(useNode);

        LiteralArgumentBuilder<S> disableNode = literal(DISABLE_COMMAND);
        disableNode.executes(context -> {
            executeNavigateDisable(context.getSource());
            return Command.SINGLE_SUCCESS;
        });
        for (NavigationMethod method : this.supportedNavigationMethods()) {
            LiteralArgumentBuilder<S> methodNode = literal(method.id());
            methodNode.executes(context -> {
                executeNavigateDisable(context.getSource(), method);
                return Command.SINGLE_SUCCESS;
            });
            disableNode.then(methodNode);
        }
        navigateNode.then(disableNode);

        LiteralArgumentBuilder<S> configNode = literal(CONFIG_LITERAL_NODE);

        if (this.isNavigationMethodSupported(NavigationMethod.TEXT_DISPLAY)) {
            configNode.then(this.textDisplayTransformationCommandNode());
        }
        if (this.isNavigationMethodSupported(NavigationMethod.WORLD_MARKER)) {
            LiteralArgumentBuilder<S> markerNode = literal(NavigationMethod.WORLD_MARKER.id());
            markerNode.executes(context -> {
                S source = context.getSource();
                P player = getNavigationPlayer(source);
                if (player != null) {
                    this.navigationService.worldMarkerStatistics(player).ifPresentOrElse(stats -> {
                        sendMessage(source, translatable("wp.world_marker.stats",
                                text(stats.updates()), text(stats.spawns()), text(stats.moves()),
                                text(stats.metadata()), text(stats.removals()),
                                text(stats.updates() == 0 ? 0 : stats.updateNanos() / stats.updates() / 1000)));
                    }, () -> sendMessage(source, translatable("wp.world_marker.inactive")));
                }
                return Command.SINGLE_SUCCESS;
            });
            LiteralArgumentBuilder<S> sizeNode = literal("size");
            sizeNode.executes(context -> executeWorldMarkerSize(context.getSource(), null));
            RequiredArgumentBuilder<S, Float> multiplierNode = argument("multiplier",
                    floatArg(NavigationSession.MIN_WORLD_MARKER_SIZE, NavigationSession.MAX_WORLD_MARKER_SIZE));
            multiplierNode.executes(context -> executeWorldMarkerSize(
                    context.getSource(), getFloat(context, "multiplier")));
            sizeNode.then(multiplierNode);
            markerNode.then(sizeNode);
            LiteralArgumentBuilder<S> distanceNode = literal("distance");
            distanceNode.executes(context -> executeWorldMarkerDistance(context.getSource(), null));
            RequiredArgumentBuilder<S, Float> blocksNode = argument("blocks",
                    floatArg(NavigationSession.MIN_WORLD_MARKER_DISTANCE, NavigationSession.MAX_WORLD_MARKER_DISTANCE));
            blocksNode.executes(context -> executeWorldMarkerDistance(context.getSource(), getFloat(context, "blocks")));
            distanceNode.then(blocksNode);
            markerNode.then(distanceNode);
            configNode.then(markerNode);
        }
        navigateNode.then(configNode);

        RequiredArgumentBuilder<S, D> dimensionNode = argument(
                DIMENSION_ARG,
                this.dimensionArgumentProvider.get()
        );
        RequiredArgumentBuilder<S, String> listNode = argument(LIST_NAME_ARG, string());
        listNode.suggests(this.WAYPOINT_LIST_SUGGESTION);
        RequiredArgumentBuilder<S, String> waypointNode = argument(WAYPOINT_NAME_ARG, string());
        waypointNode.suggests(this.WAYPOINT_NAME_SUGGESTION);
        waypointNode.executes(navigateTargetCommand(null));

        LiteralArgumentBuilder<S> defaultNode = literal("default");
        defaultNode.executes(navigateTargetWithDefaultCommand());
        waypointNode.then(defaultNode);
        LiteralArgumentBuilder<S> allNode = literal("all");
        allNode.executes(navigateTargetWithAllCommand());
        waypointNode.then(allNode);
        for (NavigationMethod method : this.supportedNavigationMethods()) {
            LiteralArgumentBuilder<S> methodNode = literal(method.id());
            methodNode.executes(navigateTargetCommand(method));
            waypointNode.then(methodNode);
        }
        listNode.then(waypointNode);
        dimensionNode.then(listNode);
        navigateNode.then(dimensionNode);
        return navigateNode;
    }

    private LiteralArgumentBuilder<S> textDisplayTransformationCommandNode() {
        LiteralArgumentBuilder<S> textDisplayNode = literal(NavigationMethod.TEXT_DISPLAY.id());
        textDisplayNode.executes(context -> {
            executeTextDisplayPanel(context.getSource());
            return Command.SINGLE_SUCCESS;
        });
        LiteralArgumentBuilder<S> transformationNode = literal(TRANSFORMATION_COMMAND);
        LiteralArgumentBuilder<S> resetNode = literal(RESET_COMMAND);
        resetNode.executes(context -> {
            executeTextDisplayTransformationReset(context.getSource());
            return Command.SINGLE_SUCCESS;
        });
        transformationNode.then(resetNode);
        transformationNode.then(this.textDisplayTransformationVectorNode(
                "translation",
                TRANSLATION_X_ARG,
                TRANSLATION_Y_ARG,
                TRANSLATION_Z_ARG,
                TextDisplayTransformation.MAX_TRANSLATION,
                this::executeTextDisplayTranslation
        ));
        transformationNode.then(this.textDisplayTransformationVectorNode(
                "rotation",
                ROTATION_X_ARG,
                ROTATION_Y_ARG,
                ROTATION_Z_ARG,
                TextDisplayTransformation.MAX_ROTATION_DEGREES,
                this::executeTextDisplayRotation
        ));
        transformationNode.then(this.textDisplayTransformationVectorNode(
                "scale",
                SCALE_X_ARG,
                SCALE_Y_ARG,
                SCALE_Z_ARG,
                TextDisplayTransformation.MAX_SCALE_MULTIPLIER,
                this::executeTextDisplayScale
        ));
        textDisplayNode.then(transformationNode);
        return textDisplayNode;
    }

    private LiteralArgumentBuilder<S> textDisplayTransformationVectorNode(
            String name,
            String xArgument,
            String yArgument,
            String zArgument,
            float maximum,
            BiConsumer<S, Vector3f> operation
    ) {
        RequiredArgumentBuilder<S, Float> zNode = argument(
                zArgument,
                floatArg(-maximum, maximum)
        );
        zNode.suggests(singleFloatSuggestion((context, builder) -> this.getTextDisplayTransformationZSuggestion(context, zArgument)));
        zNode.executes(context -> {
            operation.accept(
                    context.getSource(),
                    new Vector3f(
                            getFloat(context, xArgument),
                            getFloat(context, yArgument),
                            getFloat(context, zArgument)
                    )
            );
            return Command.SINGLE_SUCCESS;
        });
        RequiredArgumentBuilder<S, Float> yNode = argument(
                yArgument,
                floatArg(-maximum, maximum)
        );
        yNode.suggests(singleFloatSuggestion((context, builder) -> this.getTextDisplayTransformationYSuggestion(context, yArgument)));
        yNode.then(zNode);
        RequiredArgumentBuilder<S, Float> xNode = argument(
                xArgument,
                floatArg(-maximum, maximum)
        );
        xNode.suggests(singleFloatSuggestion((context, builder) -> this.getTextDisplayTransformationXSuggestion(context, xArgument)));
        xNode.then(yNode);
        LiteralArgumentBuilder<S> componentNode = literal(name);
        componentNode.then(xNode);
        return componentNode;
    }

    private Command<S> navigateTargetCommand(NavigationMethod method) {
        return context -> {
            executeNavigate(
                    context.getSource(),
                    getArgument(context, DIMENSION_ARG),
                    getString(context, LIST_NAME_ARG),
                    getString(context, WAYPOINT_NAME_ARG),
                    method
            );
            return Command.SINGLE_SUCCESS;
        };
    }

    private Command<S> navigateTargetWithAllCommand() {
        return context -> {
            executeNavigate(
                    context.getSource(),
                    getArgument(context, DIMENSION_ARG),
                    getString(context, LIST_NAME_ARG),
                    getString(context, WAYPOINT_NAME_ARG),
                    this.navigationService.supportedNavigationMethods()
            );
            return Command.SINGLE_SUCCESS;
        };
    }

    private Command<S> navigateTargetWithDefaultCommand() {
        return context -> {
            executeNavigate(
                    context.getSource(),
                    getArgument(context, DIMENSION_ARG),
                    getString(context, LIST_NAME_ARG),
                    getString(context, WAYPOINT_NAME_ARG),
                    CONFIG.defaultNavigationMethods()
            );
            return Command.SINGLE_SUCCESS;
        };
    }

    private LiteralArgumentBuilder<S> listCommandNode() {
        LiteralArgumentBuilder<S> listNode = literal(LIST_COMMAND);
        configureListTarget(listNode, ListScope.CURRENT_DIMENSION);

        LiteralArgumentBuilder<S> dimensionsNode = literal("dimensions");
        dimensionsNode.executes(context -> executeDimensionList(context.getSource(), 1));
        dimensionsNode.then(LiteralArgumentBuilder.<S>literal(PAGE_COMMAND)
                .then(RequiredArgumentBuilder.<S, Integer>argument(PAGE_NUMBER_ARG, integer(1))
                        .executes(context -> executeDimensionList(context.getSource(), getInteger(context, PAGE_NUMBER_ARG)))));
        listNode.then(dimensionsNode);

        LiteralArgumentBuilder<S> allNode = literal("all");
        configureListTarget(allNode, ListScope.ALL_DIMENSIONS);
        listNode.then(allNode);

        RequiredArgumentBuilder<S, D> dimensionNode = argument(DIMENSION_ARG, this.dimensionArgumentProvider.get());
        configureListTarget(dimensionNode, ListScope.DIMENSION);

        RequiredArgumentBuilder<S, String> listNameNode = argument(LIST_NAME_ARG, string());
        listNameNode.suggests(this.WAYPOINT_LIST_SUGGESTION);
        configureListTarget(listNameNode, ListScope.WAYPOINT_LIST);
        dimensionNode.then(listNameNode);
        listNode.then(dimensionNode);
        return listNode;
    }

    private void configureListTarget(ArgumentBuilder<S, ?> targetNode, ListScope scope) {
        new ListCommandOptions<S>((mode, reversed, view) -> listCommand(scope, mode, reversed, view),
                scope == ListScope.DIMENSION ? this::reservedListCommand : null).configure(targetNode);
    }

    private Command<S> listCommand(
            ListScope scope,
            WaypointSorting.SortMode sortMode,
            boolean reversed,
            ListView view
    ) {
        return context -> {
            executeList(context, scope, sortMode, reversed, view, null);
            return Command.SINGLE_SUCCESS;
        };
    }

    private Command<S> reservedListCommand(String listName) {
        return context -> {
            executeList(context, ListScope.WAYPOINT_LIST, WaypointSorting.SortMode.DEFAULT, false,
                    ListView.DEFAULT, listName);
            return Command.SINGLE_SUCCESS;
        };
    }

    private enum ListScope {
        CURRENT_DIMENSION,
        ALL_DIMENSIONS,
        DIMENSION,
        WAYPOINT_LIST
    }

    private void executeList(
            CommandContext<S> context,
            ListScope scope,
            WaypointSorting.SortMode sortMode,
            boolean reversed,
            ListView view,
            @Nullable String fixedListName
    ) {
        S source = context.getSource();
        ListQuery query = new ListQuery(getOptionalString(context, SEARCH_QUERY_ARG, ""), sortMode, reversed, view,
                getOptionalInteger(context, PAGE_NUMBER_ARG, 1), optionalLimit(context));
        if (scope == ListScope.ALL_DIMENSIONS) {
            showAllDimensions(source, query);
            return;
        }
        D dimensionArgument = scope == ListScope.CURRENT_DIMENSION
                ? getSourceDimension(source)
                : getArgument(context, DIMENSION_ARG);
        String listName = fixedListName != null
                ? fixedListName
                : scope == ListScope.WAYPOINT_LIST ? getString(context, LIST_NAME_ARG) : null;
        sendMessage(source, listScreen(source, dimensionArgument, listName, query));
    }

    private void showAllDimensions(S source, ListQuery query) {
        Viewer viewer = viewer(source);
        DimensionStyle dims = dimensions(source, viewer);
        int pageLimit = query.pageLimit(CONFIG.defaultPageLimit());
        sendMessage(source, query.searching()
                ? DimensionScreens.allSearch(dims, queryEngine().queryAll(engineQuery(source, query)),
                query, pageLimit)
                : DimensionScreens.all(dims, knownDimensions(source), query, pageLimit));
    }

    private int executeDimensionList(S source, int page) {
        Viewer viewer = viewer(source);
        sendMessage(source, DimensionScreens.dimensionList(dimensions(source, viewer),
                knownDimensions(source), page, CONFIG.defaultPageLimit()));
        return Command.SINGLE_SUCCESS;
    }

    /** The loaded dimensions and those with waypoint files, each with its lists. */
    private List<DimensionScreens.DimensionLists> knownDimensions(S source) {
        Set<String> ids = new java.util.LinkedHashSet<>(getDimensionTypes(source).keySet());
        ids.addAll(files().getFileManagerMap().keySet());
        List<DimensionScreens.DimensionLists> dimensions = new java.util.ArrayList<>();
        for (String id : ids) {
            WaypointFileManager fileManager = files().getWaypointFileManager(id);
            dimensions.add(new DimensionScreens.DimensionLists(id,
                    fileManager == null ? List.of() : fileManager.getWaypointLists()));
        }
        return dimensions;
    }

    private @Nullable Integer optionalLimit(CommandContext<S> context) {
        try {
            return getInteger(context, PAGE_LIMIT_ARG);
        } catch (IllegalArgumentException missing) {
            return null;
        }
    }

    /** A dimension's or a list's screen, or the error that explains why there is none. */
    private Component listScreen(S source, D dimensionArgument, @Nullable String listName, ListQuery query) {
        Viewer viewer = viewer(source);
        DimensionStyle dims = dimensions(source, viewer);
        String dimension = toDimensionName(dimensionArgument);
        if (!isDimensionValid(source, dimensionArgument)) {
            return Errors.noDimension(dims, dimension);
        }
        int pageLimit = query.pageLimit(CONFIG.defaultPageLimit());
        WaypointFileManager fileManager = files().getWaypointFileManager(dimension);
        WaypointQueryEngine.Query engineQuery = engineQuery(source, query);
        if (listName == null) {
            List<WaypointList> lists = fileManager == null ? List.of() : fileManager.getWaypointLists();
            ListScreen.Totals totals = new ListScreen.Totals(lists.size(),
                    lists.stream().mapToInt(WaypointList::size).sum());
            return ListScreen.dimension(dims, dimension, totals,
                    queryEngine().queryDimension(dimension, engineQuery), query, pageLimit);
        }
        WaypointList list = fileManager == null ? null : fileManager.getWaypointListByName(listName);
        if (list == null) {
            return Errors.noList(dims, dimension, listName);
        }
        return ListScreen.list(dims, dimension, list,
                queryEngine().queryList(dimension, listName, engineQuery), query, pageLimit);
    }

    /** The search and sort of a list query, measured from the source's position. */
    private WaypointQueryEngine.Query engineQuery(S source, ListQuery query) {
        return new WaypointQueryEngine.Query(query.search(), query.sort(), getSourcePosition(source),
                toDimensionName(getSourceDimension(source)), query.descending());
    }

    /** /wp tp, remove, edit and details without a target: this dimension's list and what to click in it. */
    private int executeTargetHint(S source, String hintKey, HelpTopics.Topic plainTopic) {
        Viewer viewer = viewer(source);
        if (viewer.plainText()) {
            sendMessage(source, HelpScreen.topic(viewer, plainTopic,
                    isNavigationMethodSupported(NavigationMethod.TEXT_DISPLAY), Set.of()));
            return Command.SINGLE_SUCCESS;
        }
        sendMessage(source, new ChatLines()
                .add(translatable(hintKey, NamedTextColor.GRAY))
                .add(listScreen(source, getSourceDimension(source), null, ListQuery.DEFAULT))
                .build());
        return Command.SINGLE_SUCCESS;
    }

    private String getOptionalString(CommandContext<S> context, String name, String defaultValue) {
        try {
            return getString(context, name);
        } catch (IllegalArgumentException ignored) {
            return defaultValue;
        }
    }

    private int getOptionalInteger(CommandContext<S> context, String name, int defaultValue) {
        try {
            return getInteger(context, name);
        } catch (IllegalArgumentException ignored) {
            return defaultValue;
        }
    }

    private void executeReload(S source) {
        PlayerActionLog.Context actor = actor(source);
        executeByServer(source, () -> {
            this.waypointServer.reload();
            PlayerActionLog.log(actor, "reload", "completed");
            sendMessage(source, Results.reloaded(getExternalLoadedLanguages()));
        });
    }

    private PlayerActionLog.Context actor(S source) {
        P player = executingPlayer(source);
        PlayerActionLog.Actor executor = player == null
                ? new PlayerActionLog.Actor(null, this.sender.getSenderName(source) instanceof net.kyori.adventure.text.TextComponent text
                        ? text.content() : "server")
                : this.sender.playerActor(player);
        return new PlayerActionLog.Context(executor, this.sender.commandSenderActor(source));
    }

    private void saveChanges(S source, WaypointFileManager fileManager, String action, Object... fields) {
        PlayerActionLog.Context actor = actor(source);
        if (isPrivate()) {
            afterPersistence(() -> PlayerActionLog.log(actor, action, "success", fields));
            return;
        }
        executeByServer(source, () -> {
            try {
                this.waypointServer.saveWaypointFile(fileManager);
                PlayerActionLog.log(actor, action, "success", fields);
            } catch (IOException e) {
                PlayerActionLog.log(actor, action, "save_failed", fields);
                sendError(source, Errors.of("wp.error.save", text(fileManager.getDimensionFile().toString())));
                throw new RuntimeException(e);
            }
        });
    }

    public void register(@NotNull CommandDispatcher<S> dispatcher) {
        dispatcher.getRoot().addChild(build());
        dispatcher.getRoot().addChild(buildKeyGenerationCommand());
    }

    public LiteralCommandNode<S> buildKeyGenerationCommand() {
        return LiteralArgumentBuilder.<S>literal(GENERATE_KEY_COMMAND)
                .requires(this::isServerConsoleWithHighestPermission)
                .executes(context -> {
                    S source = context.getSource();
                    try {
                        var publicFile = StaticKeyGenerator.generate(waypointServer.configDirectory());
                        sender.sendMessage(source, Results.keyGenerated(publicFile.toString()));
                        return Command.SINGLE_SUCCESS;
                    } catch (IOException | IllegalArgumentException exception) {
                        sender.sendError(source, Errors.of("wp.error.key",
                                text(String.valueOf(exception.getMessage()))));
                        return 0;
                    }
                })
                .build();
    }

    private D getDefaultDimension(CommandContext<S> context) {
        try {
            return getArgument(context, DIMENSION_ARG);
        } catch (Exception e) {
            return getSourceDimension(context.getSource());
        }
    }

    private @NotNull String stripOuterQuotes(String string) {
        if (string.startsWith("\"") || string.startsWith("'")) {
            string = string.substring(1);
        }
        if (string.endsWith("\"") || string.endsWith("'")) {
            string = string.substring(0, string.length() - 1);
        }
        return string;
    }

    private @NotNull String warpQuotes(String string) {
        return "\"" + string + "\"";
    }

    /** Marker for providers that need the invocation's borrowed collection manager. */
    private interface CollectionSuggestions<T> extends SuggestionProvider<T> {}

    private class WaypointListSuggestion implements CollectionSuggestions<S> {
        @Override
        public CompletableFuture<Suggestions> getSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
            D dimension = getDefaultDimension(context.getLastChild());
            WaypointFileManager fileManager = CoreWaypointCommand.this.files().getWaypointFileManager(toDimensionName(dimension));
            if (fileManager == null) {
                return Suggestions.empty();
            } else {
                String currentInput = stripOuterQuotes(builder.getRemaining());
                for (WaypointList list : fileManager.getWaypointListMap().values()) {
                    String listName = list.name();
                    if (listName.startsWith(currentInput)) {
                        builder.suggest(
                                escapeListName(listName),
                                suggestionTooltip(list.displayName())
                        );
                    }
                }
            }
            return builder.buildFuture();
        }
    }

    private class WaypointNameSuggestion implements CollectionSuggestions<S> {
        @Override
        public CompletableFuture<Suggestions> getSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
            CommandContext<S> currentContext = context.getLastChild();
            D dimension = getDefaultDimension(currentContext);
            WaypointFileManager fileManager = CoreWaypointCommand.this.files().getWaypointFileManager(toDimensionName(dimension));
            if (fileManager == null) {
                return Suggestions.empty();
            }
            WaypointList waypointList = fileManager.getWaypointListByName(getString(currentContext, LIST_NAME_ARG));
            if (waypointList == null) {
                return Suggestions.empty();
            } else {
                String currentInput = stripOuterQuotes(builder.getRemaining());
                for (SimpleWaypoint waypoint : waypointList.simpleWaypoints()) {
                    String name = waypoint.name();
                    if (name.startsWith(currentInput)) {
                        builder.suggest(
                                _959.server_waypoint.util.StringCommandBuilder.escapeArgument(name),
                                suggestionTooltip(waypoint.displayName())
                        );
                    }
                }
                return builder.buildFuture();
            }
        }
    }

    private Message suggestionTooltip(String displayName) {
        Component component = parse(displayName);
        if (component instanceof net.kyori.adventure.text.TextComponent literal
                && literal.children().isEmpty() && literal.style().isEmpty()) {
            return new LiteralMessage(literal.content());
        }
        return getMessageFromComponent(component);
    }

    private CompletableFuture<Suggestions> getInitialsSuggestions(CommandContext<S> context, SuggestionsBuilder builder, String argName) {
        String name = plainText(getString(context.getLastChild(), argName));
        List<String> initials = WaypointInitials.getInitialsCandidatesFromName(name);
        if (initials.isEmpty()) {
            return Suggestions.empty();
        }
        for (String initial : initials) {
            if (initial.matches(SINGLE_WORD_REGEX)) {
                builder.suggest(initial);
            } else {
                builder.suggest(warpQuotes(initial));
            }
        }
        return builder.buildFuture();
    }

    private class NameInitialsSuggestion implements SuggestionProvider<S> {
        @Override
        public CompletableFuture<Suggestions> getSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
            return getInitialsSuggestions(context, builder, WAYPOINT_NAME_ARG);
        }
    }

    public class PlayerYawSuggestion implements SuggestionProvider<S> {
        @Override
        public CompletableFuture<Suggestions> getSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
            float yaw = getSourceYaw(context.getSource());
            builder.suggest(Math.round(yaw));
            if (yaw != 0f) {
                builder.suggest(0);
            }
            return builder.buildFuture();
        }
    }

    public class HexColorCodeSuggestion implements SuggestionProvider<S> {
        @Override
        public CompletableFuture<Suggestions> getSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
            String currentInput = stripOuterQuotes(builder.getRemaining());
            if (currentInput.isEmpty()) {
                vanillaColorSuggestions(builder);
                builder.suggest(RANDOM_COLOR, getMessageFromComponent(text("🎲")));
                builder.suggest("39C5BB", getMessageFromComponent(text("Miku♪", TextColor.color(0x39C5BB))));
            } else {
                for (int i = 0; i < VANILLA_COLOR_NAMES.length; i++) {
                    String colorName = VANILLA_COLOR_NAMES[i];
                    if (colorName.startsWith(currentInput)) {
                        builder.suggest(colorName, getHexColorCodeTooltip(VANILLA_COLOR_CODES[i], VANILLA_COLORS[i]));
                    }
                }
                if (RANDOM_COLOR.startsWith(currentInput)) {
                    builder.suggest(RANDOM_COLOR, getMessageFromComponent(text("🎲")));
                }
                if ("39C5BB".startsWith(currentInput)) {
                    builder.suggest("39C5BB", getMessageFromComponent(text("miku", TextColor.color(0x39C5BB))));
                }
                int length = currentInput.length();
                if (length < 6) {
                    try {
                        int lengthRemain = 6 - length;
                        int rgb = Integer.parseInt(currentInput, 16) << lengthRemain * 4;
                        String hexCode = currentInput.toUpperCase() + "0".repeat(lengthRemain);
                        builder.suggest("%s".formatted(hexCode), getHexColorCodeTooltip("#" + hexCode, rgb));
                    } catch (NumberFormatException e) {
                        return builder.buildFuture();
                    }
                } else if (length == 6) {
                    try {
                        int rgb = Integer.parseInt(currentInput, 16);
                        String hexCode = currentInput.toUpperCase();
                        builder.suggest("%s ".formatted(hexCode), getHexColorCodeTooltip("#" + hexCode, rgb));
                    } catch (NumberFormatException e) {
                        return builder.buildFuture();
                    }
                }
            }
            return builder.buildFuture();
        }

        private Message getHexColorCodeTooltip(String hexCode, int rgb) {
            return getMessageFromComponent(text("⬛", TextColor.color(rgb))
                    .appendSpace()
                    .append(text(hexCode, NamedTextColor.WHITE)));
        }

        private void vanillaColorSuggestions(SuggestionsBuilder builder) {
            for (int i = 0; i < VANILLA_COLOR_NAMES.length; i++) {
                builder.suggest(VANILLA_COLOR_NAMES[i], getHexColorCodeTooltip(VANILLA_COLOR_CODES[i], VANILLA_COLORS[i]));
            }
        }
    }

    private SuggestionProvider<S> singleFloatSuggestion(BiFunction<CommandContext<S>, SuggestionsBuilder, Float> floatProvider) {
        return (context, builder) -> {
            builder.suggest(String.valueOf(floatProvider.apply(context, builder)));
            return builder.buildFuture();
        };
    }

    private float getTextDisplayTransformationXSuggestion(CommandContext<S> context, String transformationArg) {
        P player = getPlayer(context.getSource());
        if (player == null) return 0F;
        NavigationSession session = this.navigationService.status(player).session();
        if (session != null) {
            switch (transformationArg) {
                case TRANSLATION_X_ARG, TRANSLATION_Y_ARG, TRANSLATION_Z_ARG: return session.textDisplayTransformation().translation().x;
                case ROTATION_X_ARG, ROTATION_Y_ARG, ROTATION_Z_ARG: return session.textDisplayTransformation().rotation().x;
                case SCALE_X_ARG, SCALE_Y_ARG, SCALE_Z_ARG: return session.textDisplayTransformation().scale().x;
            }
        }
        return 0F;
    }

    private float getTextDisplayTransformationYSuggestion(CommandContext<S> context, String transformationArg) {
        P player = getPlayer(context.getSource());
        if (player == null) return 0F;
        NavigationSession session = this.navigationService.status(player).session();
        if (session != null) {
            switch (transformationArg) {
                case TRANSLATION_X_ARG, TRANSLATION_Y_ARG, TRANSLATION_Z_ARG: return session.textDisplayTransformation().translation().y;
                case ROTATION_X_ARG, ROTATION_Y_ARG, ROTATION_Z_ARG: return session.textDisplayTransformation().rotation().y;
                case SCALE_X_ARG, SCALE_Y_ARG, SCALE_Z_ARG: return session.textDisplayTransformation().scale().y;
            }
        }
        return 0F;
    }

    private float getTextDisplayTransformationZSuggestion(CommandContext<S> context, String transformationArg) {
        P player = getPlayer(context.getSource());
        if (player == null) return 0F;
        NavigationSession session = this.navigationService.status(player).session();
        if (session != null) {
            switch (transformationArg) {
                case TRANSLATION_X_ARG, TRANSLATION_Y_ARG, TRANSLATION_Z_ARG: return session.textDisplayTransformation().translation().z;
                case ROTATION_X_ARG, ROTATION_Y_ARG, ROTATION_Z_ARG: return session.textDisplayTransformation().rotation().z;
                case SCALE_X_ARG, SCALE_Y_ARG, SCALE_Z_ARG: return session.textDisplayTransformation().scale().z;
            }
        }
        return 0F;
    }
}
