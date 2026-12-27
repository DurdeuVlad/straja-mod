package com.dwurdy.straja;

import com.dwurdy.straja.adapter.in.command.CommandAccess;
import com.dwurdy.straja.adapter.in.command.StrajaCommands;
import com.dwurdy.straja.adapter.in.event.StrajaEvents;
import com.dwurdy.straja.adapter.in.form.FormPayloads;
import com.dwurdy.straja.adapter.in.menu.DeskPayloads;
import com.dwurdy.straja.adapter.in.network.CustodyVisualPayload;
import com.dwurdy.straja.adapter.in.npc.StrajaNpcEntity;
import com.dwurdy.straja.bootstrap.StrajaIngredients;
import com.dwurdy.straja.bootstrap.StrajaItems;
import com.dwurdy.straja.bootstrap.StrajaRecipes;
import com.dwurdy.straja.bootstrap.StrajaMenus;
import com.dwurdy.straja.bootstrap.NpcPresentationRuntime;
import com.dwurdy.straja.bootstrap.StrajaRuntime;
import com.dwurdy.straja.config.StrajaCommonConfig;
import com.dwurdy.straja.config.StrajaServerConfig;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Composition root: wires NeoForge adapters to the domain/application ports.
 * All business rules live in application services; this class only registers.
 */
@Mod(StrajaMod.MOD_ID)
public class StrajaMod {
    public static final String MOD_ID = "straja";
    public static final Logger LOGGER = LoggerFactory.getLogger("Straja");

    public StrajaMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, StrajaServerConfig.SPEC);
        container.registerConfig(ModConfig.Type.COMMON, StrajaCommonConfig.SPEC);
        modBus.addListener(ModConfigEvent.Reloading.class, com.dwurdy.straja.config.RecentChanges::onReload);
        modBus.addListener(ModConfigEvent.Loading.class, StrajaCommonConfig::onServerConfig);
        modBus.addListener(ModConfigEvent.Reloading.class, StrajaCommonConfig::onServerConfig);
        modBus.addListener(ModConfigEvent.Loading.class, StrajaServerConfig::onLoaded);
        modBus.addListener(ModConfigEvent.Reloading.class, StrajaServerConfig::onLoaded);
        modBus.addListener(ModConfigEvent.Reloading.class, StrajaRuntime::onSettingsFileChanged);
        StrajaItems.register(modBus);
        StrajaIngredients.register(modBus);
        StrajaRecipes.register(modBus);
        modBus.addListener(StrajaMod::addCreativeItems);
        StrajaMenus.register(modBus);
        StrajaNpcEntity.register(modBus);
        modBus.addListener(RegisterPayloadHandlersEvent.class, FormPayloads::register);
        modBus.addListener(RegisterPayloadHandlersEvent.class, DeskPayloads::register);
        modBus.addListener(RegisterPayloadHandlersEvent.class, CustodyVisualPayload::register);
        NeoForge.EVENT_BUS.addListener(StrajaCommands::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(CommandAccess::onGatherNodes);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CommandAccess::onLogin);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CommandAccess::onRespawn);
        NeoForge.EVENT_BUS.register(new StrajaEvents());
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class,
                event -> StrajaRuntime.start(event.getServer()));
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class,
                event -> NpcPresentationRuntime.start(event.getServer()));
        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class,
                event -> StrajaRuntime.stop());
        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class,
                event -> NpcPresentationRuntime.stop());
        LOGGER.info("Straja mod initialized");
    }

    private static void addCreativeItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept(StrajaItems.BATON);
            event.accept(StrajaItems.WHIP);
        }
    }
}
