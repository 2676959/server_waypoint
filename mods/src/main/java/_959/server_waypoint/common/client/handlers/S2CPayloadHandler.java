package _959.server_waypoint.common.client.handlers;

import _959.server_waypoint.common.client.WaypointClientMod;
import _959.server_waypoint.common.client.integrations.MapModIntegrations;
import _959.server_waypoint.common.network.payload.ModPayload;
import _959.server_waypoint.common.network.payload.s2c.*;
import _959.server_waypoint.core.network.SinglePacketMessage;
import _959.server_waypoint.core.network.buffer.*;
import net.minecraft.client.Minecraft;

import java.util.function.Consumer;
import java.util.function.ToLongFunction;

//? if fabric && >= 1.20.5 {
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
//?} elif fabric {
/*import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.minecraft.client.player.LocalPlayer;
*///?}

/**
 * handle mod custom payloads for fabric and neoforge
 * */
public class S2CPayloadHandler {
    public static void dispatch(Consumer<WaypointClientMod> action) {
        dispatch(action, client -> client.collections().generation());
    }

    private static void dispatch(Consumer<WaypointClientMod> action, ToLongFunction<WaypointClientMod> currentGeneration) {
        Minecraft minecraft = Minecraft.getInstance();
        var connection = minecraft.getConnection();
        var account = minecraft.getUser().getProfileId();
        WaypointClientMod client = WaypointClientMod.getInstance();
        long generation = currentGeneration.applyAsLong(client);
        minecraft.execute(() -> {
            if (connection != null && minecraft.getConnection() == connection
                    && account.equals(minecraft.getUser().getProfileId())
                    && generation == currentGeneration.applyAsLong(client)) action.accept(client);
        });
    }

    public interface CustomPayloadHandler<M extends SinglePacketMessage, P extends ModPayload> {
        void messageHandler(M message);
        M payloadToMessage(P payload);
        default void handle(
                P payload,
                //? if fabric && >= 1.20.5 {
                ClientPlayNetworking.Context context
                //?} elif fabric {
                /*LocalPlayer player, PacketSender responseSender
                // }
                *///?} elif neoforge || forge {
                /*Object context
                *///?}
        ) {
            this.messageHandler(this.payloadToMessage(payload));
        }
    }

    public static class ServerHandshakeHandler implements CustomPayloadHandler<ServerHandshakeBuffer, ServerHandshakeS2CPayload> {
        @Override
        public ServerHandshakeBuffer payloadToMessage(ServerHandshakeS2CPayload payload) {
            return payload.serverHandshakeBuffer();
        }

        @Override
        public void messageHandler(ServerHandshakeBuffer buffer) {
            // A passive Local profile change can invalidate edit selections without changing the backend.
            dispatch(client -> client.onServerHandshake(buffer), WaypointClientMod::connectionGeneration);
        }
    }

    public static class MessageChunkHandler implements CustomPayloadHandler<MessageChunkBuffer, MessageChunkS2CPayload> {
        @Override
        public MessageChunkBuffer payloadToMessage(MessageChunkS2CPayload payload) {
            return payload.messageChunk();
        }

        @Override
        public void messageHandler(MessageChunkBuffer buffer) {
            dispatch(client -> client.onMessageChunk(buffer));
        }
    }

    public static class UploadRequestHandler implements CustomPayloadHandler<UploadRequestBuffer, UploadRequestS2CPayload> {
        @Override
        public UploadRequestBuffer payloadToMessage(UploadRequestS2CPayload payload) {
            return payload.uploadRequestBuffer();
        }

        @Override
        public void messageHandler(UploadRequestBuffer buffer) {
            dispatch(client -> client.sendChunkedMessageToServer(MapModIntegrations.collectUpload(buffer)));
        }
    }

}
