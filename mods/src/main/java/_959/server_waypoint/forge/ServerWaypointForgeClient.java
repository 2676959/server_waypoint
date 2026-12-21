package _959.server_waypoint.forge;

import _959.server_waypoint.common.client.ClientConfig;
import _959.server_waypoint.common.client.WaypointClientMod;
import _959.server_waypoint.common.client.command.ClientWaypointCommand;
import _959.server_waypoint.common.client.gui.screens.ClientConfigScreen;
import _959.server_waypoint.common.client.gui.screens.WaypointManagerScreen;
import _959.server_waypoint.common.client.handlers.S2CPayloadHandler;
import _959.server_waypoint.common.client.render.OptimizedWaypointRenderer;
import _959.server_waypoint.common.client.util.MinecraftClientHelper;
import _959.server_waypoint.common.network.payload.ModPayload;
import _959.server_waypoint.common.network.payload.s2c.ServerHandshakeS2CPayload;
import _959.server_waypoint.common.network.payload.s2c.MessageChunkS2CPayload;
import _959.server_waypoint.common.network.payload.s2c.UploadRequestS2CPayload;
import com.mojang.blaze3d.platform.InputConstants;
//? if >= 1.20.5
import io.netty.buffer.ByteBuf;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.FriendlyByteBuf;
//? if >= 1.20.5
import net.minecraft.network.codec.StreamCodec;
//? if <= 1.20.2
/*import net.minecraftforge.client.ConfigScreenHandler;*/
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
//? if < 1.20.5
/*import net.minecraftforge.client.event.RenderGuiEvent;*/
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
//? if < 1.21.6
/*import net.minecraftforge.eventbus.api.IEventBus;*/
import net.minecraftforge.fml.ModList;
//? if <= 1.20.2
/*import net.minecraftforge.fml.ModLoadingContext;*/
//? if >= 1.21.6 && < 1.21.9
/*import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;*/
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.network.NetworkDirection;
//? if <= 1.20.1 {
/*import net.minecraftforge.network.NetworkEvent;
*///?}

import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

import static _959.server_waypoint.common.util.ResourceLocationHelper.modId;

public class ServerWaypointForgeClient {
    private static KeyMapping keyBinding;
    private static boolean clientInitialized;

//? if < 1.21.6 {
    /*public static void initialize(IEventBus modEventBus) {
        modEventBus.addListener(ServerWaypointForgeClient::registerKeyBindings);
        MinecraftForge.EVENT_BUS.addListener(ServerWaypointForgeClient::registerClientCommands);
        MinecraftForge.EVENT_BUS.addListener(ServerWaypointForgeClient::onClientTick);
        //? if < 1.20.5
        /^MinecraftForge.EVENT_BUS.addListener(ServerWaypointForgeClient::onRenderGui);^/
        registerConfigScreen();
    }
*///?} else {
    public static void initialize() {
        //? if >= 1.21.6 && < 1.21.9 {
        /*RegisterKeyMappingsEvent.getBus(FMLJavaModLoadingContext.get().getModBusGroup()).addListener(ServerWaypointForgeClient::registerKeyBindings);
        *///?} else {
        RegisterKeyMappingsEvent.BUS.addListener(ServerWaypointForgeClient::registerKeyBindings);
        //?}
        RegisterClientCommandsEvent.BUS.addListener(ServerWaypointForgeClient::registerClientCommands);
        TickEvent.ClientTickEvent.Post.BUS.addListener(ServerWaypointForgeClient::onClientTick);
        registerConfigScreen();
    }
    //?}

    private static void registerKeyBindings(RegisterKeyMappingsEvent event) {
        keyBinding = new KeyMapping(
                "server_waypoint.waypoint_manager_gui.keybind",
                InputConstants.UNKNOWN.getType(),
                InputConstants.KEY_RSHIFT,
                /*? if >= 1.21.9 {*/ KeyMapping.Category.register(modId("mod_name")) /*?} else {*/ /*"key.category.server_waypoint.mod_name" *//*?}*/
        );
        event.register(keyBinding);
    }

    private static void registerClientCommands(RegisterClientCommandsEvent event) {
        ClientWaypointCommand.register(event.getDispatcher());
    }

//? if < 1.21.6 {
    /*private static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        ensureClientStarted();
        WaypointClientMod.tickChunkedMessagesIfInitialized();
        while (keyBinding != null && keyBinding.consumeClick()) {
            net.minecraft.client.Minecraft.getInstance().setScreen(new WaypointManagerScreen(WaypointClientMod.getInstance()));
        }
    }
*///?} else {
    private static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        ensureClientStarted();
        WaypointClientMod.tickChunkedMessagesIfInitialized();
        while (keyBinding != null && keyBinding.consumeClick()) {
            MinecraftClientHelper.setScreen(new WaypointManagerScreen(WaypointClientMod.getInstance()));
        }
    }
    //?}

//? if < 1.20.5 {
    /*private static void onRenderGui(RenderGuiEvent.Pre event) {
        OptimizedWaypointRenderer.render(event.getGuiGraphics());
    }
*///?}

    private static void ensureClientStarted() {
        if (clientInitialized) {
            return;
        }
        clientInitialized = true;
        ClientConfig.isXaerosMinimapLoaded = ModList/*? if < 26 {*//*.get()*//*?}*/.isLoaded("xaerominimap");
        ClientConfig.isXaerosWorldMapLoaded = ModList/*? if < 26 {*//*.get()*//*?}*/.isLoaded("xaeroworldmap");
        //? if voxelmap && <26 {
        /*ClientConfig.isVoxelMapLoaded = ModList.get().isLoaded("voxelmap");
        *///?} elif voxelmap {
        ClientConfig.isVoxelMapLoaded = ModList.isLoaded("voxelmap");
        //?}
        WaypointClientMod.createInstance(net.minecraft.client.Minecraft.getInstance(), FMLPaths.GAMEDIR.get(), FMLPaths.CONFIGDIR.get());
        OptimizedWaypointRenderer.init();
    }

    /** The Mods screen's config button opens the client settings. */
    private static void registerConfigScreen() {
        //? if <= 1.20.2 {
        /*ModLoadingContext.get().registerExtensionPoint(
                ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((minecraft, parent) -> createConfigScreen(parent))
        );
        *///?} else {
        MinecraftForge.registerConfigScreen(ServerWaypointForgeClient::createConfigScreen);
        //?}
    }

    /** Forge creates the client mod on the first client tick; make sure it exists before the screen. */
    private static Screen createConfigScreen(Screen parent) {
        ensureClientStarted();
        return new ClientConfigScreen(parent);
    }

    public static void registerClientPayloadHandlers() {
        S2CPayloadHandler.MessageChunkHandler messageChunkHandler = new S2CPayloadHandler.MessageChunkHandler();
        S2CPayloadHandler.ServerHandshakeHandler serverHandshakeHandler = new S2CPayloadHandler.ServerHandshakeHandler();
        S2CPayloadHandler.UploadRequestHandler uploadRequestHandler = new S2CPayloadHandler.UploadRequestHandler();

        registerClientPayload(MessageChunkS2CPayload.class, 0, /*? if >= 1.20.5 {*/ MessageChunkS2CPayload.PACKET_CODEC /*?} else {*/ /*MessageChunkS2CPayload::new *//*?}*/, messageChunkHandler);
        registerClientPayload(ServerHandshakeS2CPayload.class, 1, /*? if >= 1.20.5 {*/ ServerHandshakeS2CPayload.PACKET_CODEC /*?} else {*/ /*ServerHandshakeS2CPayload::new *//*?}*/, serverHandshakeHandler);
        registerClientPayload(UploadRequestS2CPayload.class, 2, /*? if >= 1.20.5 {*/ UploadRequestS2CPayload.PACKET_CODEC /*?} else {*/ /*UploadRequestS2CPayload::new *//*?}*/, uploadRequestHandler);
    }

    private static <P extends ModPayload> void registerClientPayload(
            Class<P> payloadClass,
            int id,
            //? if >= 1.20.5 {
            StreamCodec<ByteBuf, P> codec,
            //?} else {
            /*Function<FriendlyByteBuf, P> decoder,
            *///?}
            S2CPayloadHandler.CustomPayloadHandler<?, P> handler
    ) {
//? if <= 1.20.1 {
        /*ServerWaypointForge.PACKET_CHANNEL.registerMessage(
                id,
                payloadClass,
                (payload, buf) -> payload.write(buf),
                decoder,
                (payload, context) -> {
                    handler.handle(payload, context);
                    context.get().setPacketHandled(true);
                },
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
*///?} else {
        ServerWaypointForge.PACKET_CHANNEL.messageBuilder(payloadClass, id, NetworkDirection.PLAY_TO_CLIENT)
                //? if >= 1.20.5 {
                .encoder((payload, buf) -> codec.encode(buf, payload))
                .decoder(codec::decode)
                //?} else {
                /*.encoder((payload, buf) -> payload.write(buf))
                .decoder(decoder)
                *///?}
                .consumerNetworkThread((payload, context) -> {
                    handler.handle(payload, context);
                    context.setPacketHandled(true);
                })
                .add();
        //?}
    }
}
