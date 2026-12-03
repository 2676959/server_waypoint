package _959.server_waypoint.mixin.xaeros_worldmap;

import _959.server_waypoint.common.client.WaypointClientMod;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.map.MapProcessor;

@Mixin(value = MapProcessor.class, remap = false)
public class MapProcessorWorldIdMixin {
    @Inject(method = "onServerLevelId", at = @At("TAIL"), remap = false)
    private void sw$observeWorldId(int id, CallbackInfo ci) {
        WaypointClientMod.ifPresent(client -> client.observeLocalMapId("xaero-world-map", Integer.toString(id)));
    }
}
