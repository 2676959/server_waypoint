package _959.server_waypoint.common.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class ClientCommandUtils {
    public static CompletableFuture<List<String>> getCommandSuggestions(String command) {
        ClientPacketListener networkHandler = Minecraft.getInstance().getConnection();
        if (networkHandler == null) {
            return CompletableFuture.completedFuture(List.of());
        }
        //? if >=26.4 {
        /*var completions = networkHandler.commandSuggestions()
                .parse(command, networkHandler.getSuggestionsProvider()).computeSuggestions();
        *///?} else {
        var commands = networkHandler.getCommands();
        var parseResults = commands.parse(command, networkHandler.getSuggestionsProvider());
        var completions = commands.getCompletionSuggestions(parseResults);
        //?}
        return completions.thenApply(suggestions ->
                suggestions.getList().stream().map(suggestion -> suggestion.getText()).toList()
        );
    }

    public static boolean sendCommand(String command) {
        ClientPacketListener networkHandler = Minecraft.getInstance().getConnection();
        if (networkHandler != null) {
            networkHandler.sendCommand(command);
            return true;
        } else {
            return false;
        }
    }
}
