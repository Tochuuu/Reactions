package me.tochuuu.reactions.neoforge;

import me.tochuuu.reactions.client.ReactionsClient;
import me.tochuuu.reactions.client.ReactionsConfigScreen;
import me.tochuuu.reactions.network.ReactionsNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;

final class ReactionsNeoForgeClient {
    private static boolean initialized;

    private ReactionsNeoForgeClient() {
    }

    static void init(IEventBus modEventBus) {
        if (initialized) {
            return;
        }
        initialized = true;
        ReactionsClient.init();
        modEventBus.addListener(ReactionsNeoForgeClient::registerKeyMappings);
        MinecraftForge.EVENT_BUS.addListener(ReactionsNeoForgeClient::onClientJoin);
        MinecraftForge.EVENT_BUS.addListener(ReactionsNeoForgeClient::onClientQuit);
        MinecraftForge.EVENT_BUS.addListener(ReactionsNeoForgeClient::onClientTick);
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class, () -> new ConfigScreenHandler.ConfigScreenFactory((minecraft, parent) -> new ReactionsConfigScreen(parent)));
    }

    private static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(ReactionsClient.openConfigKey());
        event.register(ReactionsClient.manualCloseEyesKey());
        event.register(ReactionsClient.manualSquintEyesKey());
        event.register(ReactionsClient.manualLookEyesKey());
        event.register(ReactionsClient.manualRaiseEyebrowKey());
    }

    private static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            ReactionsClient.onClientTick(Minecraft.getInstance());
            ReactionsNetworking.onClientTick();
        }
    }

    private static void onClientJoin(ClientPlayerNetworkEvent.LoggingIn event) {
        ReactionsNetworking.onClientJoin();
    }

    private static void onClientQuit(ClientPlayerNetworkEvent.LoggingOut event) {
        ReactionsNetworking.onClientQuit();
    }

    static boolean canSendToServer() {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection != null && ReactionsNeoForgeNetworking.canUseChannel(connection.getConnection());
    }
}
