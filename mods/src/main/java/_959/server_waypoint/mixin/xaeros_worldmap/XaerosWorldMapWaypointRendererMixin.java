package _959.server_waypoint.mixin.xaeros_worldmap;

import _959.server_waypoint.access.XaerosWorldMapWaypointAccess;
import _959.server_waypoint.common.client.WaypointClientMod;
import _959.server_waypoint.common.client.integrations.XaerosWorldMapIcons;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.map.mods.gui.Waypoint;
import xaero.map.mods.gui.WaypointRenderer;

@Mixin(value = WaypointRenderer.class, remap = false)
public abstract class XaerosWorldMapWaypointRendererMixin {
    // At getSymbol the pose is anchored at the pin tip, before Xaero offsets its flag or hover label.
    @Inject(method = "renderElement", at = @At(value = "INVOKE",
            target = "Lxaero/map/mods/gui/Waypoint;getSymbol()Ljava/lang/String;"))
    private void sw$queueIconAbovePin(CallbackInfoReturnable<Boolean> cir,
                                      @Local(argsOnly = true) Waypoint waypoint,
                                      @Local(name = "matrixStack") PoseStack pose,
                                      @Local(name = "renderBackground") boolean background,
                                      @Local(name = "visibilityAlpha") float alpha) {
        var screen = Minecraft.getInstance()./*? if >=26.2 {*//*gui.screen()*//*?} else {*/screen/*?}*/;
        if (screen instanceof XaerosWorldMapIcons.Host map && WaypointClientMod.getClientConfig().isXaeroWorldMapIcons()) {
            map.sw$waypointIcons().queue((XaerosWorldMapWaypointAccess) waypoint,
                    pose.last().pose(), background, alpha);
        }
    }
}
