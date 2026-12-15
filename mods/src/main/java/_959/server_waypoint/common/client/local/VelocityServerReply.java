package _959.server_waypoint.common.client.local;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/** Reads the locale-independent styling of Velocity's native /server list. */
public final class VelocityServerReply {
    private VelocityServerReply() {
    }

    public static @Nullable String currentRoute(Component message) {
        Set<String> current = new LinkedHashSet<>();
        Set<String> otherRoutes = new LinkedHashSet<>();
        message./*? if >=26.4 {*//*visitWithoutResult*//*?} else {*/visit/*?}*/((style, text) -> {
            if (style.getHoverEvent() != null && text.matches("[A-Za-z0-9_.-]{1,128}")) {
                var click = style.getClickEvent();
                if (click == null && style.getColor() != null && style.getColor().getValue() == 0x55ff55) {
                    current.add(text);
                } else if (sw$isRouteButton(click, text)) {
                    otherRoutes.add(text);
                }
            }
            return Optional.empty();
        }, Style.EMPTY);
        if (current.size() != 1 || otherRoutes.isEmpty()) return null;
        String route = current.iterator().next();
        return otherRoutes.contains(route) ? null : route;
    }

    private static boolean sw$isRouteButton(@Nullable ClickEvent click, String route) {
        //? if >= 1.21.5 {
        return click instanceof ClickEvent.RunCommand command && command.command().equals("/server " + route);
        //?} else {
        /*return click != null && click.getAction() == ClickEvent.Action.RUN_COMMAND && click.getValue().equals("/server " + route);
        *///?}
    }
}
