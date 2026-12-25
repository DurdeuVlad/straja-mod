package com.dwurdy.straja.adapter.out.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.world.item.ItemStack;

/** Opens a book item that is not a vanilla written book. Only call it on the client. */
public final class ManualBookOpener {
    private ManualBookOpener() {}

    public static void open(ItemStack book) {
        Minecraft.getInstance().setScreen(new BookViewScreen(new BookViewScreen.WrittenBookAccess(book)));
    }
}
