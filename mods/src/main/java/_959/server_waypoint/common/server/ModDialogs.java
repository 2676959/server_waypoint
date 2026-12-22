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
import net.minecraft.server.dialog.NoticeDialog;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.dialog.input.BooleanInput;
import net.minecraft.server.dialog.input.TextInput;
import _959.server_waypoint.dialog.WaypointDraft.Field;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Optional;

final class ModDialogs {
    private ModDialogs() {}

    private static net.minecraft.network.chat.Component render(ServerPlayer player, Component message) {
        return ModMessageSender.toVanillaText(GlobalTranslator.render(message, PlayerLocaleHelper.forPlayer(player)));
    }

    static void show(ServerPlayer player, WaypointDialogs.Screen screen) {
        List<Input> inputs = screen.inputs().stream().map(input -> {
            Field field = input.field();
            var label = render(player, field.label());
            if (field == Field.GLOBAL) return new Input(field.key(),
                    new BooleanInput(label, Boolean.parseBoolean(input.initial()), "true", "false"));
            return new Input(field.key(), new TextInput(200, label, true, input.initial(), field.limit(),
                    field == Field.DESCRIPTION
                            ? Optional.of(new TextInput.MultilineOptions(Optional.empty(), Optional.of(60)))
                            : Optional.empty()));
        }).toList();
        List<DialogBody> body = screen.body().stream().<DialogBody>map(line ->
                new PlainMessage(render(player, line), 240)).toList();
        var base = new CommonDialogData(render(player, screen.title()), Optional.empty(), true, false,
                DialogAction.CLOSE, body, inputs);
        var exit = button(player, screen.exit());
        Dialog dialog = screen.buttons().isEmpty() ? new NoticeDialog(base, exit)
                : new MultiActionDialog(base, screen.buttons().stream().map(b -> button(player, b)).toList(),
                        Optional.of(exit), 1);
        player.connection.send(new ClientboundShowDialogPacket(Holder.direct(dialog)));
    }

    private static ActionButton button(ServerPlayer player, WaypointDialogs.Button button) {
        var data = new CommonButtonData(render(player, button.label()), Optional.empty(), 200);
        return new ActionButton(data, Optional.of(new CustomAll(ResourceLocationHelper.modId(button.id()), Optional.empty())));
    }
}
//?}
