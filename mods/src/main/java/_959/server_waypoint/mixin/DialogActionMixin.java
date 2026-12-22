//? if >=1.21.6 {
package _959.server_waypoint.mixin;

import _959.server_waypoint.ModInfo;
import _959.server_waypoint.common.server.WaypointServerMod;
import _959.server_waypoint.dialog.WaypointDialogs;
import _959.server_waypoint.dialog.WaypointDraft.Field;
import java.util.EnumMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class DialogActionMixin {
    // Vanilla dispatches to the server thread before reaching this point. Ignore configuration connections.
    @Inject(method = "handleCustomClickAction", at = @At("TAIL")/*? if >=26 {*/, remap = false/*?}*/)
    private void serverWaypoint$dialogAction(ServerboundCustomClickActionPacket packet, CallbackInfo ci) {
        if ((Object) this instanceof ServerGamePacketListenerImpl game
                && packet.id().getNamespace().equals(ModInfo.MOD_ID)
                && packet.id().getPath().startsWith(WaypointDialogs.PREFIX)
                && packet.payload().orElse(null) instanceof CompoundTag values) {
            var fields = new EnumMap<Field, String>(Field.class);
            for (Field field : Field.values()) {
                if (field == Field.GLOBAL) {
                    values.getBoolean(field.key()).ifPresent(value -> fields.put(field, value.toString()));
                } else {
                    values.getString(field.key()).ifPresent(value -> fields.put(field, value));
                }
            }
            WaypointServerMod.getInstance().dialogs().respond(game.player, packet.id().getPath(), fields);
        }
    }
}
//?}
