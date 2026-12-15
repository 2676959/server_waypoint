//? if >=26.4 && !fabric {
/*package _959.server_waypoint.mixin;

import _959.server_waypoint.common.server.command.WaypointRequirement;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.commands.CommandBox;
import net.minecraft.server.permissions.PermissionSetSupplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

@Mixin(CommandBox.class)
abstract class CommandBoxMixin {
    @Inject(method = "convertNodePermissionCheck", at = @At("HEAD"), cancellable = true, remap = false)
    private static void serverWaypoint$convertRequirement(Predicate<?> original,
                                                         CallbackInfoReturnable<Predicate<?>> callback) {
        if (original instanceof WaypointRequirement<?> requirement) {
            callback.setReturnValue(requirement);
        }
    }

    // The packet inspector asks whether a node can run with no sender or permissions.
    @Inject(method = "canNodeRun", at = @At("HEAD"), cancellable = true, remap = false)
    private static void serverWaypoint$inspectRequirement(CommandNode<?> node, PermissionSetSupplier context,
                                                         CallbackInfoReturnable<Boolean> callback) {
        if (node.getRequirement() instanceof WaypointRequirement<?> requirement) {
            callback.setReturnValue(requirement.testSender(context));
        }
    }
}
*///?}
