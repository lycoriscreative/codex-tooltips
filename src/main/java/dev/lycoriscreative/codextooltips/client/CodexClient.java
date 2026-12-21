package dev.lycoriscreative.codextooltips.client;

import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/** Arranque del lado del cliente: eventos, teclas, lector de datos e integraciones. */
public final class CodexClient {

    private CodexClient() {}

    public static void init() {
        IEventBus mod = FMLJavaModLoadingContext.get().getModEventBus();
        mod.addListener(CodexClient::keys);
        mod.addListener(CodexClient::factories);
        mod.addListener(CodexClient::reloaders);
        mod.addListener(CodexClient::setup);
        MinecraftForge.EVENT_BUS.register(CodexTooltip.class);
        MinecraftForge.EVENT_BUS.register(Compare.class);
        MinecraftForge.EVENT_BUS.register(SlotBorders.class);
    }

    private static void setup(FMLClientSetupEvent e) {
        e.enqueueWork(Integration::load);
    }

    private static void keys(RegisterKeyMappingsEvent e) {
        e.register(Keys.SCROLL);
        e.register(Keys.COMPACT);
        e.register(Keys.COMPARE);
        e.register(Keys.EXIT);
    }

    private static void factories(RegisterClientTooltipComponentFactoriesEvent e) {
        e.register(CodexTooltip.GearComponent.class, GearPanel::new);
        e.register(CodexTooltip.ItemComponent.class, ItemPanel::new);
    }

    private static void reloaders(RegisterClientReloadListenersEvent e) {
        e.registerReloadListener(CodexData.INSTANCE);
    }
}
