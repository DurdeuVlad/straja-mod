package com.dwurdy.straja;

import com.dwurdy.straja.adapter.in.command.CommandAccess;
import com.dwurdy.straja.adapter.out.client.StrajaClient;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.ModLoadingContext;
import com.dwurdy.straja.adapter.in.command.StrajaCommands;
import com.dwurdy.straja.adapter.in.event.StrajaEvents;
import com.dwurdy.straja.adapter.in.form.FormPayloads;
import com.dwurdy.straja.adapter.in.menu.DeskPayloads;
import com.dwurdy.straja.adapter.in.network.CustodyVisualPayload;
import com.dwurdy.straja.adapter.in.npc.StrajaNpcEntity;
import com.dwurdy.straja.bootstrap.StrajaItems;
import com.dwurdy.straja.bootstrap.StrajaRecipes;
import com.dwurdy.straja.bootstrap.StrajaMenus;
import com.dwurdy.straja.bootstrap.NpcPresentationRuntime;
import com.dwurdy.straja.bootstrap.StrajaRuntime;
import com.dwurdy.straja.config.StrajaServerConfig;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Composition root: wires Forge adapters to the domain/application ports.
 * All business rules live in application services; this class only registers.
 */
@Mod(StrajaMod.MOD_ID)
public class StrajaMod {
    public static final String MOD_ID = "straja";
    public static final Logger LOGGER = LoggerFactory.getLogger("Straja");

    public StrajaMod() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        // Forge 1.20.1 hides server configs inside each world. As a common config the
        // file stays where the docs and the 1.21.1 build have it: config/straja-server.toml.
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, StrajaServerConfig.SPEC,
                StrajaMod.MOD_ID + "-server.toml");
        modBus.addListener((ModConfigEvent.Loading event) -> StrajaServerConfig.onLoaded(event));
        modBus.addListener((ModConfigEvent.Reloading event) -> {
            StrajaServerConfig.onLoaded(event);
            StrajaRuntime.onSettingsFileChanged(event);
        });
        StrajaItems.register(modBus);
        StrajaRecipes.register(modBus);
        modBus.addListener(StrajaMod::addCreativeItems);
        StrajaMenus.register(modBus);
        StrajaNpcEntity.register(modBus);
        FormPayloads.register();
        DeskPayloads.register();
        CustodyVisualPayload.register();
        MinecraftForge.EVENT_BUS.addListener(StrajaCommands::onRegisterCommands);
        MinecraftForge.EVENT_BUS.addListener(CommandAccess::onGatherNodes);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, CommandAccess::onLogin);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, CommandAccess::onRespawn);
        MinecraftForge.EVENT_BUS.register(new StrajaEvents());
        MinecraftForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            StrajaRuntime.start(event.getServer());
            NpcPresentationRuntime.start(event.getServer());
        });
        MinecraftForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            StrajaRuntime.stop();
            NpcPresentationRuntime.stop();
        });
        if (FMLEnvironment.dist == Dist.CLIENT) StrajaClient.register(modBus);
        LOGGER.info("Straja mod initialized");
    }

    private static void addCreativeItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept(StrajaItems.BATON);
            event.accept(StrajaItems.WHIP);
        }
    }
}
