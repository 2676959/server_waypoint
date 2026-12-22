package _959.server_waypoint.dialog;

import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Function;

import static net.kyori.adventure.text.Component.translatable;

/** Native dialog state belongs to the server. A click carries only an opaque button ID and the form input. */
public final class WaypointDialogs<P> {
    public static final String PREFIX = "dialog/";
    public static final String SEARCH = "search";
    public static final int SEARCH_LIMIT = 128;

    public record Button(String id, Component label) {
        private Button(String key) {
            this(PREFIX + UUID.randomUUID(), translatable(key));
        }
    }

    public record Screen(Component title, List<Button> buttons, Button exit) {}

    private final Map<UUID, Screen> active = new ConcurrentHashMap<>();
    private final Function<P, UUID> owner;
    private final BiConsumer<P, Screen> show;
    private final BiConsumer<P, Component> feedback;

    public WaypointDialogs(Function<P, UUID> owner, BiConsumer<P, Screen> show, BiConsumer<P, Component> feedback) {
        this.owner = owner;
        this.show = show;
        this.feedback = feedback;
    }

    public void open(P player) {
        Screen screen = new Screen(translatable("wp.menu.title"), List.of(new Button("wp.search")),
                new Button("gui.cancel"));
        active.put(owner.apply(player), screen);
        show.accept(player, screen);
    }

    public void respond(P player, String id, @Nullable String search) {
        UUID key = owner.apply(player);
        Screen screen = active.get(key);
        if (screen == null) return;
        if (screen.exit().id().equals(id)) {
            active.remove(key, screen);
            return;
        }
        if (!screen.buttons().get(0).id().equals(id) || search == null || search.length() > SEARCH_LIMIT) return;
        if (active.remove(key, screen)) {
            feedback.accept(player, translatable("wp.search.results", Component.text(search)));
        }
    }

    public void disconnect(P player) {
        active.remove(owner.apply(player));
    }
}
