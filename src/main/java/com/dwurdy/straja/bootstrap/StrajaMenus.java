package com.dwurdy.straja.bootstrap;

import com.dwurdy.straja.StrajaMod;
import com.dwurdy.straja.adapter.in.form.StrajaFormMenu;
import com.dwurdy.straja.adapter.in.menu.DeskGuiMenu;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.registries.DeferredRegister;

/** Native Straja menu types. */
public final class StrajaMenus {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, StrajaMod.MOD_ID);

    public static final Supplier<MenuType<StrajaFormMenu>> FORM =
            MENUS.register("form", () -> IForgeMenuType.create(StrajaFormMenu::client));

    /** The purpose-built desk GUI — a real client screen, not a chest grid. */
    public static final Supplier<MenuType<DeskGuiMenu>> DESK =
            MENUS.register("desk", () -> IForgeMenuType.create(DeskGuiMenu::client));

    private StrajaMenus() {}

    public static void register(IEventBus bus) {
        MENUS.register(bus);
    }
}
