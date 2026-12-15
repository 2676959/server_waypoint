//? if >=26.4 && fabric {
/*package _959.server_waypoint.common.server.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import net.fabricmc.fabric.api.permission.v1.PermissionContext;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ParseContext;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WaypointCommandTreeTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void vanillaBuildsBothTreesAndPreservesBoundsOnSuggestedArguments() {
        var raw = new CommandDispatcher<CommandSourceStack>();
        raw.register(Commands.literal("wp").then(Commands.argument("page", IntegerArgumentType.integer(1, 3))
                .suggests((context, builder) -> Suggestions.empty()).executes(context -> 1)));
        var commands = new Commands(dispatcher -> new WaypointCommandTree().convert(raw.getRoot())
                .getChildren().forEach(dispatcher.getRoot()::addChild));

        assertTrue(commands.suggestionBox().dumpReport().getAsJsonObject().getAsJsonObject("children").has("wp"));
        ParseContext context = new ParseContext.Simple(PermissionSet.NO_PERMISSIONS, null, null, null);
        assertDoesNotThrow(() -> commands.parseBox().parse("wp 2", context).unpack());
        assertThrows(CommandSyntaxException.class, () -> commands.parseBox().parse("wp 0", context).unpack());
        assertThrows(CommandSyntaxException.class, () -> commands.parseBox().parse("wp 4", context).unpack());
    }

    @Test
    void onlyTheOriginalSenderCanSatisfyTheWaypointPredicate() {
        var source = new CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null,
                PermissionSet.ALL_PERMISSIONS, Component.literal("test"), null);
        // Reproduce the context supplied by Fabric's command conversion without launching the loader.
        @SuppressWarnings("unchecked")
        var check = (java.util.function.Predicate<PermissionContext>) (java.util.function.Predicate<?>)
                new WaypointCommandTree().convert((CommandSourceStack sender) -> sender == source);
        var context = PermissionContext.create(Util.NIL_UUID, PermissionContext.Type.OTHER, PermissionLevel.byId(4));
        assertFalse(check.test(context));
        context.set(PermissionContext.COMMAND_SOURCE_STACK, source);
        assertTrue(check.test(context));
    }
}
*///?}
