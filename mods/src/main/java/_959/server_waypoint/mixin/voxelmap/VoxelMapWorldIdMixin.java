//? if voxelmap {
package _959.server_waypoint.mixin.voxelmap;

import _959.server_waypoint.common.client.WaypointClientMod;
import com.mamiyaotaru.voxelmap.VoxelMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = VoxelMap.class, remap = false)
public class VoxelMapWorldIdMixin {
    @Inject(method = "newSubWorldName", at = @At("TAIL"), remap = false)
    private void sw$observeWorldId(String name, boolean fromServer, CallbackInfo ci) {
        if (fromServer) WaypointClientMod.ifPresent(client -> client.observeLocalMapId("worldinfo", name));
    }
}
//?}
