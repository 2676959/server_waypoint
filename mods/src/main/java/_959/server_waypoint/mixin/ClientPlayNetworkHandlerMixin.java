package _959.server_waypoint.mixin;

import _959.server_waypoint.common.client.WaypointClientMod;
import _959.server_waypoint.common.client.integrations.MapWaypointShareHelper;
import _959.server_waypoint.common.client.local.LocalWaypointFingerprint;
import _959.server_waypoint.common.client.local.VelocityServerReply;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundSetDefaultSpawnPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public class ClientPlayNetworkHandlerMixin {

    @Inject(method = {"sendChat", "sendCommand"}, at = @At("TAIL")/*? if >=26 {*/, remap = false/*?}*/)
    private void sw$promptForSharedWaypoint(String message, CallbackInfo ci) {
        MapWaypointShareHelper.onOutgoingMessage(message);
    }

    @Inject(method = "sendCommand", at = @At("HEAD")/*? if >= 26 {*/, remap = false/*?}*/)
    private void sw$trackServerQuery(String command, CallbackInfo ci) {
        WaypointClientMod.ifPresent(client -> client.onOutgoingFingerprintCommand(command));
    }

    @Inject(method = "handleSystemChat", at = @At("TAIL")/*? if >= 26 {*/, remap = false/*?}*/)
    private void sw$observeVelocityRoute(ClientboundSystemChatPacket packet, CallbackInfo ci) {
        if (packet.overlay()) return;
        WaypointClientMod.ifPresent(client -> {
            if (!client.awaitsVelocityServerReply()) return;
            String route = VelocityServerReply.currentRoute(packet.content());
            if (route != null) client.onVelocityServerReply(route);
        });
    }

    @Inject(method = "handleLogin", at = @At(value = "TAIL")/*? if >= 26 {*/, remap = false/*?}*/)
    private void setHandshakeStatus(ClientboundLoginPacket packet, CallbackInfo ci) {
        //? if >= 1.20.2 {
        var spawn = packet.commonPlayerSpawnInfo();
        //?} else {
        /*var spawn = packet;
        *///?}
        var location = spawn.dimension();
        var level = Minecraft.getInstance().level;
        String dimensionType = level == null ? "" : level.dimensionTypeRegistration().unwrapKey()
                .map(ClientPlayNetworkHandlerMixin::sw$key).orElse("");
        // From 26.4 the join packet omits the biome seed. Zero is a valid value on earlier versions.
        Long seed = /*? if >=26.4 {*//* null *//*?} else {*/ spawn.seed() /*?}*/;
        var fingerprint = new LocalWaypointFingerprint(seed, sw$key(location),
                packet.levels().stream().map(ClientPlayNetworkHandlerMixin::sw$key).toList(), dimensionType, spawn.isFlat());
        WaypointClientMod.getInstance().onJoinServer(fingerprint);
    }

    @Inject(method = "handleSetSpawn", at = @At("TAIL")/*? if >= 26 {*/, remap = false/*?}*/)
    private void sw$observeSpawn(ClientboundSetDefaultSpawnPositionPacket packet, CallbackInfo ci) {
        //? if >= 1.21.9 {
        var spawn = packet.respawnData().pos();
        //?} else {
        /*var spawn = packet.getPos();
        *///?}
        var level = Minecraft.getInstance().level;
        if (level != null) WaypointClientMod.ifPresent(client -> client.observeLocalWorldFingerprint(sw$key(level.dimension()),
                "spawn", spawn.getX() + "," + spawn.getY() + "," + spawn.getZ()));
    }

    @Inject(method = "handleInitializeBorder", at = @At("TAIL")/*? if >= 26 {*/, remap = false/*?}*/)
    private void sw$observeBorder(ClientboundInitializeBorderPacket packet, CallbackInfo ci) {
        var level = Minecraft.getInstance().level;
        if (level != null) WaypointClientMod.ifPresent(client -> client.observeLocalWorldFingerprint(sw$key(level.dimension()),
                "border", packet.getNewCenterX() + "," + packet.getNewCenterZ()));
    }

    @Unique
    private static String sw$key(ResourceKey<?> key) {
        //? if >= 1.21.11 {
        return key.identifier().toString();
        //?} else {
        /*return key.location().toString();
        *///?}
    }
}
