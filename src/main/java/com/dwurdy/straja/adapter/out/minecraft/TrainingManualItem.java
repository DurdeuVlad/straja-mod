package com.dwurdy.straja.adapter.out.minecraft;

import com.dwurdy.straja.compat.ItemData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.WrittenBookItem;
import net.minecraft.world.level.Level;

/** A genuine Minecraft written book whose pages come from the bundled manual resource. */
public final class TrainingManualItem extends WrittenBookItem {
    public TrainingManualItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!ItemData.hasBook(stack)) {
            var manual = GuardManualContent.content();
            ItemData.writeBook(stack, manual.title(), manual.author(), manual.pages());
        }
        // On 1.20.1 the open-book packet only opens items of the type
        // written_book, so the player's own game opens the pages.
        if (level.isClientSide()) {
            com.dwurdy.straja.adapter.out.client.ManualBookOpener.open(stack);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
