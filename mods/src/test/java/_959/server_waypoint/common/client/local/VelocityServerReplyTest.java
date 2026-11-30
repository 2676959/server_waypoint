package _959.server_waypoint.common.client.local;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class VelocityServerReplyTest {
    @Test
    void readsTheCurrentRouteFromTheStyledListAcrossLocales() {
        Component response = Component.literal("可用服务器：")
                .append(Component.literal("survival").withStyle(style -> style.withColor(ChatFormatting.GREEN).withHoverEvent(hover())))
                .append(", ")
                .append(Component.literal("creative").withStyle(style -> style.withColor(ChatFormatting.GRAY)
                        .withHoverEvent(hover()).withClickEvent(runCommand("/server creative"))));
        assertEquals("survival", VelocityServerReply.currentRoute(response));
    }

    @Test
    void ordinarySystemMessagesAndUnconfirmedRouteListsDoNotMatch() {
        assertNull(VelocityServerReply.currentRoute(Component.literal("You are on survival")));
        assertNull(VelocityServerReply.currentRoute(Component.literal("survival")
                .withStyle(style -> style.withColor(ChatFormatting.GREEN).withHoverEvent(hover()))));
    }

    private static HoverEvent hover() {
        //? if >= 1.21.5 {
        return new HoverEvent.ShowText(Component.literal("Info"));
        //?} else {
        /*return new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Info"));
        *///?}
    }

    private static ClickEvent runCommand(String command) {
        //? if >= 1.21.5 {
        return new ClickEvent.RunCommand(command);
        //?} else {
        /*return new ClickEvent(ClickEvent.Action.RUN_COMMAND, command);
        *///?}
    }
}
