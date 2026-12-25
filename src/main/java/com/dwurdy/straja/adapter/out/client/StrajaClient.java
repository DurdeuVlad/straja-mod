package com.dwurdy.straja.adapter.out.client;

import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraft.client.gui.screens.MenuScreens;
import com.dwurdy.straja.adapter.in.menu.DeskPayloads;
import com.dwurdy.straja.adapter.in.network.CustodyVisualPayload;
import com.dwurdy.straja.adapter.in.npc.StrajaNpcEntity;
import com.dwurdy.straja.bootstrap.StrajaMenus;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.common.MinecraftForge;

/** Client-only registrations: the NPC renderer and the screens. */
public final class StrajaClient {
    private StrajaClient() {}

    public static void register(IEventBus modBus) {
        StrajaClientVisuals visuals = new StrajaClientVisuals();
        CustodyVisualPayload.setClientConsumer(visuals::accept);
        MinecraftForge.EVENT_BUS.register(visuals);
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
                event.registerEntityRenderer(StrajaNpcEntity.NPC.get(), StrajaNpcRenderer::new));
        modBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> {
            MenuScreens.register(StrajaMenus.FORM.get(), StrajaFormScreen::new);
            MenuScreens.register(StrajaMenus.DESK.get(), StrajaDeskScreen::new);
        }));
        DeskPayloads.setClientPageConsumer(StrajaDeskScreen::acceptPage);
    }
}
