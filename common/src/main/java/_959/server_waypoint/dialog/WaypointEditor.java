package _959.server_waypoint.dialog;

import _959.server_waypoint.core.WaypointChange;
import _959.server_waypoint.core.WaypointFilesManagerCore;
import _959.server_waypoint.core.collection.PrivateWaypointStore;
import _959.server_waypoint.core.edit.EditResultStatus;
import _959.server_waypoint.core.edit.EditTarget;
import _959.server_waypoint.core.network.MessageEncodingException;
import _959.server_waypoint.core.waypoint.SimpleWaypoint;
import _959.server_waypoint.core.waypoint.WaypointListRevision;
import _959.server_waypoint.dialog.WaypointBrowser.View;
import _959.server_waypoint.dialog.WaypointDialogs.Action;
import _959.server_waypoint.dialog.WaypointDialogs.Button;
import _959.server_waypoint.dialog.WaypointDialogs.Input;
import _959.server_waypoint.dialog.WaypointDialogs.Page;
import _959.server_waypoint.dialog.WaypointDialogs.Screen;
import _959.server_waypoint.dialog.WaypointDialogs.Selection;
import _959.server_waypoint.dialog.WaypointDraft.Field;
import _959.server_waypoint.text.chat.DimensionStyle;
import _959.server_waypoint.text.chat.Viewer;
import _959.server_waypoint.text.feedback.WaypointRefs;
import _959.server_waypoint.util.ColorUtils;
import _959.server_waypoint.util.NamespacedId;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;

import static _959.server_waypoint.dialog.WaypointDialogs.Action.*;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;

/** One invocation borrows the player's collection. Only immutable routes and raw fields survive it. */
public final class WaypointEditor {
    public sealed interface Route extends View permits Request, Form, Share {
        Request request();
    }

    public record CopySource(String list, String name, WaypointListRevision revision) {
        Request copyTo(String dimension, @Nullable String destination, View back) {
            return new Request(COPY, dimension, destination, null, back, null, this);
        }

        private @Nullable WaypointBrowser.Target resolve(WaypointFilesManagerCore files, String dimension) {
            return WaypointBrowser.resolve(files, dimension, list, name);
        }
    }

    public record Request(Action kind, String dimension, @Nullable String list, @Nullable String waypoint,
                          @Nullable View back, @Nullable WaypointListRevision displayedRevision,
                          @Nullable CopySource copySource) implements Route {
        public Request(Action kind, String dimension, @Nullable String list, @Nullable String waypoint,
                       @Nullable View back, @Nullable WaypointListRevision displayedRevision) {
            this(kind, dimension, list, waypoint, back, displayedRevision, null);
        }

        public Request(Action kind, String dimension, @Nullable String list, @Nullable String waypoint, @Nullable View back) {
            this(kind, dimension, list, waypoint, back, null);
        }

        @Override public Request request() { return this; }
        public boolean creating() { return kind == ADD || kind == NEW_LIST; }
        boolean removing() { return kind == REMOVE || kind == REMOVE_LIST; }
        boolean listEditor() { return kind == NEW_LIST || kind == EDIT_LIST; }

        @Nullable View afterSave() {
            return kind == EDIT_LIST || kind == REMOVE_LIST ? WaypointBrowser.listPicker(back) : back;
        }

        boolean allowed(Viewer viewer) {
            if (creating() || kind == COPY) return viewer.can(Viewer.Permission.ADD);
            return viewer.can(removing() ? Viewer.Permission.REMOVE : Viewer.Permission.EDIT);
        }
    }

    private enum Mode { DESTINATION, MAIN, ADVANCED, DISCARD, CONFIRM, CONFLICT }

    private record Form(Request request, @Nullable WaypointListRevision revision, WaypointDraft draft,
                        Mode mode) implements Route {
        Form mode(Mode next) {
            return new Form(request, revision, draft, next);
        }
    }

    /** A confirmation accepts no new input. Both buttons refer to the exact validated form. */
    private record Share(Form form) implements Route {
        @Override public Request request() { return form.request; }
    }

    private final Page page;
    private final Viewer viewer;
    private final WaypointFilesManagerCore files;
    private final WaypointFilesManagerCore sourceFiles;
    private final Predicate<NamespacedId> icons;
    private final Function<WaypointChange, EditResultStatus> commit;
    private final Function<View, Screen> back;

    public WaypointEditor(Page page, Viewer viewer, WaypointFilesManagerCore files,
                          WaypointFilesManagerCore sourceFiles, Predicate<NamespacedId> icons,
                          Function<WaypointChange, EditResultStatus> commit, Function<View, Screen> back) {
        this.page = page;
        this.viewer = viewer;
        this.files = files;
        this.sourceFiles = sourceFiles;
        this.icons = icons;
        this.commit = commit;
        this.back = back;
    }

    public Screen open(Selection selection) {
        Route route = selection.destination() instanceof Route destination ? destination
                : new Request(selection.action(), viewer.dimension(), null, null, null);
        Request request = route.request();
        if (!request.allowed(viewer)) return back.apply(null);
        if (route instanceof Share share) {
            return selection.action() == SHARE ? save(share.form, true) : show(share.form, null);
        }
        if (route instanceof Request || selection.action() == RELOAD) return start(request, selection.action() == RELOAD);
        Form previous = (Form) route;
        Form form = new Form(request, previous.revision, previous.draft.merge(selection.values()), previous.mode);
        return switch (selection.action()) {
            case CONTINUE -> start(request.kind == COPY
                    ? request.copySource.copyTo(request.dimension, form.draft.get(Field.LIST), request.back)
                    : new Request(ADD, request.dimension, form.draft.get(Field.LIST), null, request.back), false);
            case ADVANCED -> show(form.mode(Mode.ADVANCED), null);
            case BACK, KEEP -> show(form.mode(Mode.MAIN), null);
            case CANCEL -> form.draft.dirty() && form.mode == Mode.MAIN
                    ? show(form.mode(Mode.DISCARD), null) : back.apply(request.back);
            case DISCARD, BACK_LIST -> back.apply(request.back);
            case SAVE, CONFIRM -> save(form, false);
            default -> throw new IllegalArgumentException("Unexpected editor action " + selection.action());
        };
    }

    private Screen start(Request request, boolean reload) {
        if ((request.kind == ADD || request.kind == COPY) && request.list == null) {
            String initialList = request.kind == COPY ? request.copySource.list : "";
            return show(new Form(request, null, WaypointDraft.start(Map.of(Field.LIST, initialList)), Mode.DESTINATION), null);
        }
        if (request.kind == NEW_LIST) {
            return show(new Form(request, null, WaypointDraft.start(Map.of(Field.ID, "", Field.DISPLAY, "")), Mode.MAIN), null);
        }
        var manager = files.getWaypointFileManager(request.dimension);
        var current = manager == null ? null : manager.getWaypointListByName(request.list);
        if (request.kind == COPY) {
            var source = request.copySource;
            var target = source.resolve(sourceFiles, request.dimension);
            if (target == null) return notice(back.apply(request.back), "wp.error.no_waypoint",
                    text(source.name), text(source.list));
            if (reload) {
                request = new CopySource(source.list, source.name, target.revision())
                        .copyTo(request.dimension, request.list, request.back);
            } else if (!target.revision().equals(source.revision)) {
                return notice(back.apply(request.back), "wp.error.edit.stale_revision", text(source.list));
            }
            return show(new Form(request, current == null ? null : current.revision(),
                    WaypointDraft.waypoint(target.waypoint()), Mode.MAIN), null);
        }
        // Only a typed Add destination may name a list that does not exist.
        boolean independentAdd = request.kind == ADD && request.displayedRevision == null;
        if (current == null && !independentAdd) return notice(back.apply(request.afterSave()), "wp.error.no_list",
                text(request.list), DimensionStyle.displayName(request.dimension));
        var list = request.kind == ADD ? current : current.deepCopy();
        var revision = list == null ? null : list.revision();
        if (!independentAdd && !reload && !Objects.equals(revision, request.displayedRevision)) {
            return notice(back.apply(request.back), "wp.error.edit.stale_revision", text(request.list));
        }
        if (request.kind == ADD) {
            var initial = new SimpleWaypoint("", "", viewer.position(), ColorUtils.randomColor(), Math.round(viewer.yaw()), true);
            return show(new Form(request, revision, WaypointDraft.waypoint(initial), Mode.MAIN), null);
        }
        WaypointDraft draft;
        if (request.waypoint != null) {
            SimpleWaypoint waypoint = list.getWaypointByName(request.waypoint);
            if (waypoint == null) return notice(back.apply(request.back), "wp.error.no_waypoint",
                    text(request.waypoint), text(request.list));
            draft = WaypointDraft.waypoint(waypoint);
        } else {
            if (request.removing() && !list.isEmpty()) return notice(back.apply(request.back), "wp.action.remove.blocked");
            draft = WaypointDraft.start(Map.of(Field.ID, list.name(), Field.DISPLAY, Objects.toString(list.displayNameOverride(), "")));
        }
        return show(new Form(request, revision, draft, request.removing() ? Mode.CONFIRM : Mode.MAIN), null);
    }

    private Screen save(Form form, boolean confirmed) {
        Request request = form.request;
        if (request.kind == COPY) {
            var target = request.copySource.resolve(sourceFiles, request.dimension);
            if (target == null || !target.revision().equals(request.copySource.revision)) {
                return show(form.mode(Mode.CONFLICT), null);
            }
        }
        EditResultStatus status;
        try {
            WaypointChange change = change(form);
            if (request.kind == COPY && page == Page.PRIVATE && !confirmed) {
                return confirmShare(form, ((WaypointChange.Add) change.operation()).waypoint());
            }
            status = commit.apply(change);
        } catch (WaypointDraft.Invalid invalid) {
            return show(form.mode(WaypointDraft.ADVANCED.contains(invalid.field()) ? Mode.ADVANCED : Mode.MAIN),
                    invalid.feedback());
        } catch (PrivateWaypointStore.QuotaExceededException quota) {
            return show(form, translatable(quota.quota() == PrivateWaypointStore.Quota.LISTS
                    ? "wp.error.private.list_quota" : "wp.error.private.waypoint_quota"));
        } catch (MessageEncodingException failure) {
            return show(form, translatable("wp.error.encoding"));
        }
        return switch (status) {
            case SUCCESS -> notice(back.apply(request.afterSave()), request.removing() ? "wp.dialog.removed" : "wp.dialog.saved");
            case STALE_REVISION, LIST_NOT_FOUND, WAYPOINT_NOT_FOUND, DIMENSION_NOT_FOUND -> request.removing()
                    ? notice(back.apply(request.back), "wp.error.edit.stale_revision", text(request.list))
                    : show(form.mode(Mode.CONFLICT), null);
            case PERMISSION_DENIED -> back.apply(null);
            case ENCODING_FAILED -> show(form, translatable("wp.error.encoding"));
            case DUPLICATE_KEYWORD -> show(form.mode(Mode.ADVANCED), translatable("wp.error.keywords.duplicate"));
            default -> show(form, translatable("wp.error.edit." + status.name().toLowerCase(java.util.Locale.ROOT)));
        };
    }

    private WaypointChange change(Form form) {
        Request request = form.request;
        WaypointDraft draft = form.draft;
        String list = request.kind == NEW_LIST ? draft.get(Field.ID) : request.list;
        String name = request.kind == ADD || request.kind == COPY ? draft.get(Field.ID) : request.waypoint;
        EditTarget target = name == null ? EditTarget.list(request.dimension, list)
                : EditTarget.waypoint(request.dimension, list, name);
        WaypointChange.Operation operation = switch (request.kind) {
            case NEW_LIST -> new WaypointChange.CreateList(draft.displayName());
            case EDIT_LIST -> new WaypointChange.EditList(draft.listPatch());
            case ADD, COPY -> new WaypointChange.Add(draft.value(icons, request.kind == ADD));
            case EDIT -> new WaypointChange.Edit(draft.patch(draft.value(icons)));
            case REMOVE, REMOVE_LIST -> new WaypointChange.Remove();
            default -> throw new IllegalArgumentException("Unexpected editor request " + request.kind);
        };
        return new WaypointChange(target, form.revision, operation);
    }

    private static Screen notice(Screen screen, String key, Component... arguments) {
        var body = new ArrayList<Component>();
        body.add(translatable(key, arguments));
        body.addAll(screen.body());
        return new Screen(screen.page(), screen.view(), List.copyOf(body), screen.buttons(), screen.exit(),
                screen.title(), screen.inputs());
    }

    private static Component copyDestination(Page source) {
        return translatable(source == Page.PRIVATE ? SHARED.label : PRIVATE.label);
    }

    static Component copyTitle(Page source) {
        return translatable(COPY.label, copyDestination(source));
    }

    private Screen confirmShare(Form form, SimpleWaypoint waypoint) {
        Component name = WaypointBrowser.name(waypoint.displayName(), waypoint.name());
        List<Component> body = List.of(
                translatable("wp.dialog.confirm_share", WaypointRefs.withIcon(viewer, waypoint, name)),
                location(form.request),
                text(DimensionStyle.coordinates(waypoint.pos())));
        var confirmation = new Share(form);
        return new Screen(page, confirmation, body, List.of(new Button(SHARE, confirmation)), new Button(CANCEL, confirmation),
                copyTitle(page), List.of());
    }

    private Component location(Request request) {
        Component collection = request.kind == COPY ? copyDestination(page)
                : translatable(page == Page.PRIVATE ? PRIVATE.label : SHARED.label);
        Component dimension = switch (request.dimension) {
            case "minecraft:overworld", "minecraft:the_nether", "minecraft:the_end" ->
                    DimensionStyle.displayName(request.dimension);
            default -> text(request.dimension);
        };
        Component path = collection.append(text(" / ")).append(dimension);
        return request.list == null ? path : path.append(text(" / " + WaypointBrowser.identifier(request.list)));
    }

    private Screen show(Form form, @Nullable Component error) {
        Request request = form.request;
        var body = new ArrayList<Component>();
        if (error != null) body.add(error);
        body.add(location(request));
        var buttons = new ArrayList<Button>();
        List<Field> fields = List.of();
        Action exit = CANCEL;
        switch (form.mode) {
            case DESTINATION -> {
                body.add(translatable("wp.dialog.choose_list"));
                fields = List.of(Field.LIST);
                buttons.add(new Button(CONTINUE, form));
            }
            case MAIN -> {
                fields = request.listEditor() ? WaypointDraft.LIST_FIELDS : WaypointDraft.MAIN;
                if (!request.listEditor()) buttons.add(new Button(ADVANCED, form));
                buttons.add(new Button(SAVE, form));
            }
            case ADVANCED -> {
                fields = WaypointDraft.ADVANCED;
                exit = BACK;
            }
            case DISCARD -> {
                body.add(translatable("wp.dialog.unsaved"));
                buttons.add(new Button(DISCARD, form));
                exit = KEEP;
            }
            case CONFIRM -> {
                body.add(translatable("wp.dialog.confirm_remove", text(WaypointBrowser.identifier(form.draft.get(Field.ID)))));
                buttons.add(new Button(CONFIRM, form));
            }
            case CONFLICT -> {
                body.add(translatable("wp.dialog.conflict"));
                fields = request.listEditor() ? WaypointDraft.LIST_FIELDS : WaypointDraft.MAIN;
                buttons.add(new Button(RELOAD, form));
                exit = BACK_LIST;
            }
        }
        var inputs = fields.stream().map(field -> new Input(field, form.draft.get(field))).toList();
        Component title = form.mode == Mode.ADVANCED ? translatable(ADVANCED.label)
                : request.kind == COPY ? copyTitle(page) : translatable(request.kind.label);
        title = viewer.icons().withItem(form.draft.previewIcon(icons), title);
        return new Screen(page, form, List.copyOf(body), List.copyOf(buttons), new Button(exit, form), title, inputs);
    }
}
