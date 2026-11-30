package _959.server_waypoint.mixin;

import _959.server_waypoint.common.client.WaypointClientMod;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if >= 1.20.2 {
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ClientConfigurationPacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
//?} else {
/*import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundResourcePackPacket;
*///?}
//? if >= 1.20.3 {
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
//?} else if >= 1.20.2 {
/*import net.minecraft.network.protocol.common.ClientboundResourcePackPacket;
*///?}

//? if >= 1.20.2 {
@Mixin(ClientCommonPacketListenerImpl.class)
//?} else {
/*@Mixin(ClientPacketListener.class)
*///?}
public abstract class ClientResourcePackFingerprintMixin {
    //? if >= 1.20.2 {
    @Shadow(/*? if >= 26 {*/remap = false/*?}*/) @Final protected Connection connection;
    //?}

    //? if >= 1.20.3 {
    @Inject(method = "handleResourcePackPush", at = @At("TAIL")/*? if >= 26 {*/, remap = false/*?}*/)
    private void sw$observePack(ClientboundResourcePackPushPacket packet, CallbackInfo ci) {
        sw$recordPack(packet.hash());
    }
    //?} else {
    /*@Inject(method = "handleResourcePack", at = @At("TAIL"))
    private void sw$observePack(ClientboundResourcePackPacket packet, CallbackInfo ci) {
        sw$recordPack(packet.getHash());
    }
    *///?}

    @Unique
    private void sw$recordPack(String hash) {
        //? if >= 1.20.2 {
        Connection source = this.connection;
        boolean configuration = (Object) this instanceof ClientConfigurationPacketListenerImpl;
        //?} else {
        /*Connection source = ((ClientPacketListener) (Object) this).getConnection();
        boolean configuration = false;
        *///?}
        Minecraft.getInstance().execute(() -> WaypointClientMod.ifPresent(client -> client.observeResourcePack(source, configuration, hash)));
    }
}
