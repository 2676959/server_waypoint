//? if >=1.21.7 {
package _959.server_waypoint;

import _959.server_waypoint.dialog.WaypointDialogs;
import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.translation.GlobalTranslator;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.List;
import java.util.function.BiConsumer;

final class PaperDialogs implements Listener {
    private static final String NAMESPACE = "server_waypoint";
    private final PaperScheduler scheduler;
    final WaypointDialogs<Player> sessions;

    PaperDialogs(ServerWaypointPaperMC plugin, BiConsumer<Player, Component> feedback) {
        scheduler = new PaperScheduler(plugin);
        sessions = new WaypointDialogs<>(Player::getUniqueId, PaperDialogs::show,
                (player, message) -> feedback.accept(player, render(player, message)));
    }

    private static void show(Player player, WaypointDialogs.Screen screen) {
        var search = DialogInput.text(WaypointDialogs.SEARCH, render(player, Component.translatable("wp.search")))
                .maxLength(WaypointDialogs.SEARCH_LIMIT).build();
        var base = DialogBase.builder(render(player, screen.title())).pause(false).canCloseWithEscape(true)
                .inputs(List.of(search)).build();
        var type = DialogType.multiAction(screen.buttons().stream().map(b -> button(player, b)).toList(),
                button(player, screen.exit()), 1);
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
        String search = response.getText(WaypointDialogs.SEARCH);
        scheduler.execute(player, () -> sessions.respond(player, id.value(), search));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        sessions.disconnect(event.getPlayer());
    }
}
//?}
