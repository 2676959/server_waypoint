package _959.server_waypoint.dialog;

import _959.server_waypoint.dialog.WaypointBrowser.View;
import _959.server_waypoint.dialog.WaypointDraft.Field;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Function;

import static net.kyori.adventure.text.Component.translatable;

/** Native dialog state belongs to the server. A click carries only an opaque button ID and the form input. */
public final class WaypointDialogs<P> {
    public static final String PREFIX = "dialog/";

    public enum Page {
        PICKER("wp.dialog.title"), SHARED("wp.dialog.shared"), PRIVATE("wp.menu.private"), REMOTE("wp.menu.remote");

        private final String title;

        Page(String title) {
            this.title = title;
        }
    }

    public enum Action {
        SHARED(Page.SHARED.title), PRIVATE(Page.PRIVATE.title), REMOTE(Page.REMOTE.title),
        BROWSE("wp.menu.browse"), SEARCH("wp.search"), ADD("wp.add.waypoint"), NEW_LIST("wp.new_list"),
        DIMENSION("wp.dimensions.title"), LIST("wp.menu.list"), ALL("wp.all"), DETAILS("wp.help.topic.details"),
        PREVIOUS("wp.page.previous"), NEXT("wp.page.next"), SORT("wp.sort"), CLEAR("wp.search.clear_search"),
        EDIT_LIST("wp.dialog.edit_list"), REMOVE_LIST("wp.list.remove"),
        EDIT("wp.dialog.edit_waypoint"), REMOVE("wp.action.remove"), ADVANCED("wp.dialog.advanced"),
        COPY("wp.dialog.copy"), SHARE("wp.dialog.share"),
        SAVE("wp.dialog.save"), CANCEL("wp.dialog.cancel"), CONFIRM("wp.action.remove"),
        DISCARD("wp.dialog.discard"), KEEP("wp.dialog.keep"), RELOAD("wp.menu.reload"),
        BACK_LIST("wp.dialog.back_list"), CONTINUE("wp.dialog.next"),
        NAVIGATE("wp.action.navigate"), TELEPORT("wp.action.teleport"),
        SERVER("wp.remote.choose"), BACK("wp.action.back"), CLOSE("wp.dialog.close");

        final String label;

        Action(String label) {
            this.label = label;
        }
    }

    public record Access(boolean sharedAdd, boolean anyPrivate, boolean privateList, boolean privateAdd,
                         boolean remote) {
        private boolean allows(Page page) {
            return switch (page) {
                case PICKER, SHARED -> true;
                case PRIVATE -> anyPrivate;
                case REMOTE -> remote;
            };
        }

        private List<Action> choices(Page page) {
            List<Action> actions = new ArrayList<>();
            if (page == Page.PICKER) {
                actions.add(Action.SHARED);
                if (anyPrivate) actions.add(Action.PRIVATE);
                if (remote) actions.add(Action.REMOTE);
                return actions;
            }
            if (page == Page.REMOTE) return List.of(Action.BACK);
            if (page == Page.SHARED || privateList) {
                actions.add(Action.BROWSE);
                actions.add(Action.SEARCH);
            }
            if (page == Page.SHARED ? sharedAdd : privateAdd) {
                actions.add(Action.ADD);
                actions.add(Action.NEW_LIST);
            }
            actions.add(Action.BACK);
            return actions;
        }
    }

    public record Button(String id, Action action, Component label, @Nullable View destination) {
        Button(Action action, Component label, @Nullable View destination) {
            this(PREFIX + UUID.randomUUID(), action, label, destination);
        }

        Button(Action action, @Nullable View destination) {
            this(action, translatable(action.label), destination);
        }

        private Button(Action action) {
            this(action, null);
        }
    }

    public record Input(Field field, String initial) {
        public int limit() {
            // Native text inputs must accommodate the entire stored value.
            return Math.max(field.limit(), initial.length());
        }
    }

    public record Screen(Page page, @Nullable View view, List<Component> body, List<Button> buttons, Button exit,
                         Component title, List<Input> inputs) {
        Screen(Page page, @Nullable View view, List<Component> body, List<Button> buttons) {
            this(page, view, List.copyOf(body), List.copyOf(buttons), new Button(Action.CLOSE), translatable(page.title),
                    buttons.stream().anyMatch(button -> button.action == Action.SEARCH)
                            ? List.of(new Input(Field.SEARCH, view == null ? "" : view.search())) : List.of());
        }

        public String search() {
            return view == null ? "" : view.search();
        }

        public boolean searchable() {
            return buttons.stream().anyMatch(button -> button.action == Action.SEARCH);
        }
    }

    public record Selection(Page page, Action action, Map<Field, String> values, @Nullable View destination) {
        public boolean copying() {
            return destination instanceof WaypointEditor.Route route && route.request().kind() == Action.COPY;
        }

        public boolean creating() {
            return action == Action.ADD || action == Action.NEW_LIST
                    || destination instanceof WaypointEditor.Route route && route.request().creating();
        }

        public String search() {
            return values.getOrDefault(Field.SEARCH, "");
        }
    }

    /** Bind work to the responding player and the generation that issued the button. */
    public final class Visit {
        private final P player;
        private final UUID key;
        private final AtomicReference<Screen> generation;

        private Visit(P player, UUID key, AtomicReference<Screen> generation) {
            this.player = player;
            this.key = key;
            this.generation = generation;
        }

        public P player() {
            return player;
        }

        public boolean isCurrent() {
            return active.get(key) == generation;
        }

        public void display(Screen next) {
            if (generation.compareAndSet(null, next) && isCurrent()) {
                show.accept(player, next);
            }
        }

        private void display(Page page, Access access) {
            display(collection(page, access));
        }
    }

    // Each open installs a fresh reference. Its identity survives consumption while the next screen is pending.
    private final Map<UUID, AtomicReference<Screen>> active = new ConcurrentHashMap<>();
    private final Function<P, UUID> owner;
    private final BiConsumer<P, Screen> show;
    private final Function<P, Access> permissions;
    private final BiConsumer<Visit, Selection> execute;

    public WaypointDialogs(Function<P, UUID> owner, BiConsumer<P, Screen> show, Function<P, Access> permissions,
                           BiConsumer<Visit, Selection> execute) {
        this.owner = owner;
        this.show = show;
        this.permissions = permissions;
        this.execute = execute;
    }

    public void open(P player) {
        UUID key = owner.apply(player);
        var generation = new AtomicReference<Screen>();
        active.put(key, generation);
        new Visit(player, key, generation).display(Page.PICKER, permissions.apply(player));
    }

    public Screen collection(P player, Page page) {
        Access access = permissions.apply(player);
        return collection(access.allows(page) ? page : Page.PICKER, access);
    }

    private Screen collection(Page page, Access access) {
        List<Component> body = new ArrayList<>();
        if (page == Page.PRIVATE && !access.privateList() && !access.privateAdd()) {
            body.add(translatable("wp.dialog.private_command"));
        }
        return new Screen(page, null, body, access.choices(page).stream().map(Button::new).toList());
    }

    /** Called on the sender's owning thread. Consume exactly the screen that issued the button. */
    public void respond(P player, String id, Map<Field, String> submitted) {
        UUID key = owner.apply(player);
        var generation = active.get(key);
        if (generation == null) return;
        Screen screen = generation.get();
        if (screen == null) return;
        Button button = screen.exit().id().equals(id) ? screen.exit()
                : screen.buttons().stream().filter(candidate -> candidate.id().equals(id)).findFirst().orElse(null);
        if (button == null) return;
        Action action = button.action();
        var values = new EnumMap<Field, String>(Field.class);
        for (Input input : screen.inputs()) {
            Field field = input.field();
            if (field == Field.SEARCH && action != Action.SEARCH) continue;
            String value = submitted.get(field);
            if (value == null || value.length() > input.limit()) return;
            if (field == Field.GLOBAL && !value.equals("true") && !value.equals("false")) return;
            values.put(field, value);
        }
        if (!generation.compareAndSet(screen, null)) return;
        if (action == Action.CLOSE) {
            active.remove(key, generation);
            return;
        }

        Visit visit = new Visit(player, key, generation);
        if (!visit.isCurrent()) return;
        Access access = permissions.apply(player);
        Page page = screen.page();
        if (!access.allows(page)) {
            visit.display(Page.PICKER, access);
        } else if (page == Page.REMOTE) {
            if (button.destination() == null) visit.display(Page.PICKER, access);
            else execute.accept(visit, new Selection(page, action, Map.copyOf(values), button.destination()));
        } else if (screen.view() != null) {
            var selection = new Selection(page, action, Map.copyOf(values), button.destination());
            boolean deniedCopy = selection.copying() && !(page == Page.PRIVATE ? access.sharedAdd() : access.privateAdd());
            if (button.destination() == null || deniedCopy
                    || !access.choices(page).contains(selection.creating() ? Action.ADD : Action.BROWSE)) {
                visit.display(page, access);
            } else {
                execute.accept(visit, selection);
            }
        } else if (!access.choices(page).contains(action)) {
            visit.display(page, access);
        } else {
            switch (action) {
                case SHARED -> visit.display(Page.SHARED, access);
                case PRIVATE -> visit.display(Page.PRIVATE, access);
                case REMOTE -> execute.accept(visit, new Selection(Page.REMOTE, action, Map.of(), null));
                case BACK -> visit.display(Page.PICKER, access);
                default -> execute.accept(visit, new Selection(page, action, Map.copyOf(values), null));
            }
        }
    }

    public void disconnect(P player) {
        active.remove(owner.apply(player));
    }
}
