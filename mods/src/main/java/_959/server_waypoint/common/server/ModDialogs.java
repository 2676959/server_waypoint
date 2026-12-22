//? if >=1.21.6 {
package _959.server_waypoint.common.server;

import _959.server_waypoint.common.network.ModMessageSender;
import _959.server_waypoint.common.util.PlayerLocaleHelper;
import _959.server_waypoint.common.util.ResourceLocationHelper;
import _959.server_waypoint.dialog.WaypointDialogs;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.translation.GlobalTranslator;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.common.ClientboundShowDialogPacket;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.input.TextInput;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Optional;

public final class ModDialogs {
    public final WaypointDialogs<ServerPlayer> sessions = new WaypointDialogs<>(ServerPlayer::getUUID,
            ModDialogs::show, (player, message) -> player.sendSystemMessage(render(player, message)));

    private static net.minecraft.network.chat.Component render(ServerPlayer player, Component message) {
        return ModMessageSender.toVanillaText(GlobalTranslator.render(message, PlayerLocaleHelper.forPlayer(player)));
    }

    private static void show(ServerPlayer player, WaypointDialogs.Screen screen) {
        var search = new Input(WaypointDialogs.SEARCH, new TextInput(200,
                render(player, Component.translatable("wp.search")), true, "", WaypointDialogs.SEARCH_LIMIT, Optional.empty()));
        var base = new CommonDialogData(render(player, screen.title()), Optional.empty(), true, false,
                DialogAction.CLOSE, List.of(), List.of(search));
        var dialog = new MultiActionDialog(base, screen.buttons().stream().map(b -> button(player, b)).toList(),
                Optional.of(button(player, screen.exit())), 1);
        player.connection.send(new ClientboundShowDialogPacket(Holder.direct(dialog)));
    }

    private static ActionButton button(ServerPlayer player, WaypointDialogs.Button button) {
        var data = new CommonButtonData(render(player, button.label()), Optional.empty(), 200);
        return new ActionButton(data, Optional.of(new CustomAll(ResourceLocationHelper.modId(button.id()), Optional.empty())));
    }
}
//?}
