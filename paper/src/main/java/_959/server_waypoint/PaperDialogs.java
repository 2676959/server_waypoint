//? if >=1.21.7 {
package _959.server_waypoint;

import _959.server_waypoint.dialog.WaypointDialogs;
import _959.server_waypoint.dialog.WaypointDraft.Field;
import _959.server_waypoint.server.command.WaypointCommand;
import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.translation.GlobalTranslator;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.EnumMap;
import java.util.List;

final class PaperDialogs implements Listener {
    private static final String NAMESPACE = "server_waypoint";
    private final PaperScheduler scheduler;
    private final WaypointDialogs<Player> sessions;

    PaperDialogs(ServerWaypointPaperMC plugin, WaypointCommand command) {
        scheduler = new PaperScheduler(plugin);
        sessions = command.enableDialogs(player -> ((CraftPlayer) player).getHandle().createCommandSourceStack(),
                PaperDialogs::show);
    }

    private static void show(Player player, WaypointDialogs.Screen screen) {
        List<DialogInput> inputs = screen.inputs().stream().<DialogInput>map(input -> {
            Field field = input.field();
            Component label = render(player, field.label());
            if (field == Field.GLOBAL) return DialogInput.bool(field.key(), label,
                    Boolean.parseBoolean(input.initial()), "true", "false");
            var builder = DialogInput.text(field.key(), label).initial(input.initial()).maxLength(field.limit());
            if (field == Field.DESCRIPTION) builder.multiline(TextDialogInput.MultilineOptions.create(null, 60));
            return builder.build();
        }).toList();
        var body = screen.body().stream().map(line -> DialogBody.plainMessage(render(player, line), 240)).toList();
        var base = DialogBase.builder(render(player, screen.title())).pause(false).canCloseWithEscape(true)
                .body(body).inputs(inputs).build();
        var exit = button(player, screen.exit());
        DialogType type = screen.buttons().isEmpty() ? DialogType.notice(exit)
                : DialogType.multiAction(screen.buttons().stream().map(b -> button(player, b)).toList(), exit, 1);
        player.showDialog(Dialog.create(factory -> factory.empty().base(base).type(type)));
    }

    private static Component render(Player player, Component message) {
        return GlobalTranslator.render(message, player.locale());
    }

    private static ActionButton button(Player player, WaypointDialogs.Button button) {
        return ActionButton.create(render(player, button.label()), null, 200,
                DialogAction.customClick(Key.key(NAMESPACE, button.id()), null));
    }

    @EventHandler
    public void onClick(PlayerCustomClickEvent event) {
        Key id = event.getIdentifier();
        if (!NAMESPACE.equals(id.namespace()) || !id.value().startsWith(WaypointDialogs.PREFIX)
                || !(event.getCommonConnection() instanceof PlayerGameConnection connection)) return;
        var response = event.getDialogResponseView();
        if (response == null) return;
        Player player = connection.getPlayer();
        var fields = new EnumMap<Field, String>(Field.class);
        for (Field field : Field.values()) {
            Object value = field == Field.GLOBAL ? response.getBoolean(field.key()) : response.getText(field.key());
            if (value != null) fields.put(field, value.toString());
        }
        scheduler.execute(player, () -> sessions.respond(player, id.value(), fields));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        sessions.disconnect(event.getPlayer());
    }
}
//?}
