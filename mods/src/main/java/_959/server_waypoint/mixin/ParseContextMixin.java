//? if >=26.4 && !fabric {
/*package _959.server_waypoint.mixin;

import _959.server_waypoint.common.server.command.WaypointRequirement;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ParseContext;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ParseContext.class)
interface ParseContextMixin {
    @ModifyReturnValue(method = "of(Lnet/minecraft/commands/CommandSourceStack;)Lnet/minecraft/commands/ParseContext;",
            at = @At("RETURN"), remap = false)
    private static ParseContext serverWaypoint$withSender(ParseContext original, CommandSourceStack sender) {
        return new WaypointRequirement.WithSource(original, () -> sender);
    }

    @ModifyReturnValue(method = "of(Lnet/minecraft/server/level/ServerPlayer;)Lnet/minecraft/commands/ParseContext;",
            at = @At("RETURN"), remap = false)
    private static ParseContext serverWaypoint$withPlayer(ParseContext original, ServerPlayer player) {
        return new WaypointRequirement.WithSource(original, player::createCommandSourceStack);
    }
}
*///?}
