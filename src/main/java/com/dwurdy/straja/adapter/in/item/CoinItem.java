package com.dwurdy.straja.adapter.in.item;

import com.dwurdy.straja.adapter.out.minecraft.MinecraftPlayerGateway;
import com.dwurdy.straja.bootstrap.StrajaRuntime;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Straja's own coin. Using it sorts every coin the player carries into the
 * fewest coins; using it while sneaking breaks one coin into smaller ones.
 */
public final class CoinItem extends Item {
    public CoinItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        var runtime = StrajaRuntime.get();
        if (player instanceof ServerPlayer serverPlayer && runtime != null) {
            var gateway = new MinecraftPlayerGateway(serverPlayer.server, serverPlayer.getUUID());
            var currency = runtime.context().currency();
            boolean done = player.isShiftKeyDown()
                    ? currency.breakCoin(gateway, BuiltInRegistries.ITEM.getKey(this).toString())
                    : currency.tidy(gateway);
            if (done) {
                gateway.actionbarKey("straja.coin.balance", currency.balanceOf(gateway));
            } else {
                gateway.actionbarKey(player.isShiftKeyDown()
                        ? "straja.coin.cannot_break" : "straja.coin.already_tidy",
                        currency.balanceOf(gateway));
            }
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, @org.jetbrains.annotations.Nullable Level level, List<Component> tooltip,
                                TooltipFlag flag) {
        tooltip.add(Component.translatable("straja.coin.tip_tidy").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("straja.coin.tip_break").withStyle(ChatFormatting.GRAY));
    }
}
