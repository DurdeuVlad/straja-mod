package com.dwurdy.straja.adapter.out.minecraft;

import com.dwurdy.straja.application.port.out.InventoryView;
import com.dwurdy.straja.application.port.out.ItemView;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.adapter.in.PlayerLanguage;
import com.dwurdy.straja.adapter.in.form.StrajaFormMenu;
import com.dwurdy.straja.bootstrap.StrajaItems;
import com.dwurdy.straja.domain.model.ItemSpec;
import com.dwurdy.straja.domain.model.Tr;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;

/** ServerPlayer → PlayerGateway. All MC API calls are confined here. */
public class MinecraftPlayerGateway implements PlayerGateway {
    private final MinecraftServer server;
    private final UUID uuid;

    public MinecraftPlayerGateway(MinecraftServer server, UUID uuid) {
        this.server = server;
        this.uuid = uuid;
    }

    public ServerPlayer entity() {
        return server.getPlayerList().getPlayer(uuid);
    }

    @Override public UUID uuid() { return uuid; }

    @Override public String name() {
        ServerPlayer player = entity();
        return player != null ? player.getGameProfile().getName() : uuid.toString();
    }

    @Override public boolean isOnline() { return entity() != null; }

    @Override public boolean isOp() {
        ServerPlayer player = entity();
        return player != null && server.getPlayerList().isOp(player.getGameProfile());
    }

    @Override public String dimension() {
        ServerPlayer player = entity();
        return player != null ? player.level().dimension().location().toString() : "";
    }

    @Override public double x() { ServerPlayer p = entity(); return p != null ? p.getX() : 0; }
    @Override public double y() { ServerPlayer p = entity(); return p != null ? p.getY() : 0; }
    @Override public double z() { ServerPlayer p = entity(); return p != null ? p.getZ() : 0; }

    @Override public float yaw() { ServerPlayer p = entity(); return p != null ? p.getYRot() : 0; }

    @Override public double health() { ServerPlayer p = entity(); return p != null ? p.getHealth() : 0; }
    @Override public double maxHealth() {
        ServerPlayer p = entity();
        return p != null ? p.getMaxHealth() : 0;
    }
    @Override public double absorption() { ServerPlayer p = entity(); return p != null ? p.getAbsorptionAmount() : 0; }

    @Override public void setHealth(double value) {
        ServerPlayer p = entity();
        if (p != null) p.setHealth((float) value);
    }

    /** Real death: runs ServerPlayer.die so drops, LivingDeathEvent and corpse mods all fire. */
    @Override public void kill() {
        ServerPlayer p = entity();
        if (p == null || p.isDeadOrDying()) return;
        p.setHealth(0);
        p.die(p.damageSources().genericKill());
    }

    @Override public void tell(String text) {
        ServerPlayer p = entity();
        if (p != null) p.sendSystemMessage(Component.literal(PlayerLanguage.reword(p, text)));
    }

    @Override public void tellKey(String translationKey, Object... args) {
        ServerPlayer p = entity();
        if (p != null) p.sendSystemMessage(Component.translatable(translationKey, PlayerLanguage.reword(p, args)));
    }

    @Override public void tellAction(String translationKey,
                                     java.util.List<ActionLink> links, Object... args) {
        ServerPlayer p = entity();
        if (p == null) return;
        var message = Component.translatable(translationKey, PlayerLanguage.reword(p, args));
        if (links != null) {
            for (ActionLink link : links) {
                if (link == null || link.actionId() == null
                        || link.actionId().isBlank()) continue;
                String label = PlayerLanguage.reword(p, link.label());
                String token = link.ttlMillis() > 0
                        ? com.dwurdy.straja.adapter.in.npc.NpcInteractionService
                                .issueActionToken(uuid, link.actionId(),
                                        link.ttlMillis() * 1_000_000L)
                        : com.dwurdy.straja.adapter.in.npc.NpcInteractionService
                                .issueActionToken(uuid, link.actionId());
                message = message.append(Component.literal(" [" + label + "]")
                        .withStyle(style -> style
                                .withColor(net.minecraft.ChatFormatting.AQUA)
                                .withUnderlined(true)
                                .withHoverEvent(new net.minecraft.network.chat.HoverEvent(
                                        net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT,
                                        Component.literal(label)))
                                .withClickEvent(new net.minecraft.network.chat.ClickEvent(
                                        net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND,
                                        "/straja npc-action " + token))));
            }
        }
        p.sendSystemMessage(message);
    }

    @Override public void refuse(String reasonKey, String remedyKey, Object... reasonArgs) {
        ServerPlayer p = entity();
        if (p == null) return;
        p.sendSystemMessage(Component.translatable("straja.refusal.format",
                Component.translatable(reasonKey, PlayerLanguage.reword(p, reasonArgs)),
                Component.translatable(remedyKey)));
    }

    @Override public void actionbar(String text) {
        ServerPlayer p = entity();
        if (p != null) p.displayClientMessage(Component.literal(PlayerLanguage.reword(p, text)), true);
    }

    @Override public void actionbarKey(String translationKey, Object... args) {
        ServerPlayer p = entity();
        if (p != null) p.displayClientMessage(Component.translatable(translationKey, PlayerLanguage.reword(p, args)), true);
    }

    @Override public String gameModeName() {
        ServerPlayer p = entity();
        return p != null ? p.gameMode.getGameModeForPlayer().getName() : "survival";
    }

    @Override public void setGameMode(String gameModeName) {
        ServerPlayer p = entity();
        if (p == null || gameModeName == null || gameModeName.isBlank()) return;
        var type = net.minecraft.world.level.GameType.byName(gameModeName.trim(), null);
        if (type != null) p.setGameMode(type);
    }

    @Override public void setSprinting(boolean sprinting) {
        ServerPlayer p = entity();
        if (p != null) p.setSprinting(sprinting);
    }

    @Override public void giveWrittenBook(String title, String author, java.util.List<String> pages) {
        ServerPlayer p = entity();
        if (p == null) {
            PlayerGateway.super.giveWrittenBook(title, author, pages);
            return;
        }
        try {
            ItemStack book = new ItemStack(net.minecraft.world.item.Items.WRITTEN_BOOK);
            java.util.List<Component> written = new java.util.ArrayList<>();
            if (pages != null) {
                for (String page : pages) {
                    written.add(Component.literal(page == null ? "" : page));
                }
            }
            com.dwurdy.straja.compat.ItemData.writeBook(book,
                    title == null ? Tr.t("Official record") : title,
                    author == null ? "Straja" : author, written);
            if (!p.getInventory().add(book)) {
                p.drop(book, false);
            }
        } catch (RuntimeException ex) {
            PlayerGateway.super.giveWrittenBook(title, author, pages);
        }
    }

    @Override public void giveStack(String itemId, int count, String snbt) {
        ServerPlayer p = entity();
        if (p == null || count <= 0) return;
        ItemStack stack = parseStack(itemId, count, snbt);
        if (stack == null || stack.isEmpty()) return;
        if (!p.getInventory().add(stack)) {
            p.drop(stack, false);
        }
    }

    /** Rebuilds a seized/drained stack from SNBT; falls back to a plain stack. */
    private ItemStack parseStack(String itemId, int count, String snbt) {
        if (snbt != null && !snbt.isBlank()) {
            try {
                var tag = net.minecraft.nbt.TagParser.parseTag(snbt);
                var stack = ItemStack.of(tag);
                if (!stack.isEmpty()) {
                    stack.setCount(count);
                    return stack;
                }
            } catch (Exception ignored) {
                // malformed SNBT — fall through to the plain-stack build
            }
        }
        var item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse(itemId));
        return item.isEmpty() || item.get() == net.minecraft.world.item.Items.AIR
                ? ItemStack.EMPTY : new ItemStack(item.get(), count);
    }

    @Override public void title(String titleKey, String subtitleKey, Object... args) {
        ServerPlayer p = entity();
        if (p == null) return;
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(10, 60, 10));
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(
                Component.translatable(subtitleKey)));
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(
                Component.translatable(titleKey, PlayerLanguage.reword(p, args))));
    }

    @Override public boolean give(ItemSpec item) {
        ServerPlayer p = entity();
        if (p == null) return false;
        return p.getInventory().add(MinecraftInventoryView.build(item));
    }

    @Override public boolean giveVerified(ItemSpec item) {
        ServerPlayer p = entity();
        if (p == null) return false;
        if (!inventory().canReceive(java.util.List.of(item))) return false;
        return p.getInventory().add(MinecraftInventoryView.build(item));
    }

    @Override public InventoryView inventory() {
        ServerPlayer p = entity();
        return p != null ? new MinecraftInventoryView(p.getInventory()) : InventoryView.empty();
    }

    @Override public ItemView mainHand() {
        ServerPlayer p = entity();
        return p != null ? MinecraftInventoryView.view(p.getMainHandItem()) : ItemView.EMPTY;
    }

    @Override public ItemView headItem() {
        ServerPlayer p = entity();
        return p != null ? MinecraftInventoryView.view(
                p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD))
                : ItemView.EMPTY;
    }

    @Override public BookCopyResult copyMainHandBook() {
        ServerPlayer p = entity();
        if (p == null) return BookCopyResult.NOT_A_BOOK;

        ItemStack source = p.getMainHandItem();
        if (source.isEmpty() || isArchivePaper(source) || !source.is(ItemTags.BOOKSHELF_BOOKS)) {
            return BookCopyResult.NOT_A_BOOK;
        }

        // copyWithCount preserves every component (written-book pages, title,
        // author, custom data, and modded components) while copying one item.
        ItemStack copy = source.copyWithCount(1);
        var inventory = p.getInventory();
        if (inventory.getSlotWithRemainingSpace(copy) < 0 && inventory.getFreeSlot() < 0) {
            return BookCopyResult.NO_SPACE;
        }
        return inventory.add(copy) ? BookCopyResult.COPIED : BookCopyResult.NO_SPACE;
    }

    /** Archive papers are bookshelf-readable, but are not copyable books. */
    private static boolean isArchivePaper(ItemStack source) {
        return source.is(StrajaItems.ARCHIVE_FOLDER.get())
                || source.is(StrajaItems.ARCHIVE_DOCUMENT.get());
    }

    @Override public int selectedSlot() {
        ServerPlayer p = entity();
        return p != null ? p.getInventory().selected : -1;
    }

    @Override public void selectSlot(int slot) {
        ServerPlayer p = entity();
        if (p != null && slot >= 0 && slot <= 8) p.getInventory().selected = slot;
    }

    @Override public void applyEffect(String effectId, int durationTicks, int amplifier) {
        ServerPlayer p = entity();
        if (p == null) return;
        var holder = BuiltInRegistries.MOB_EFFECT.getOptional(new ResourceLocation(effectId));
        holder.ifPresent(effect -> p.addEffect(new MobEffectInstance(effect, durationTicks, amplifier)));
    }

    @Override public void closeMenu() {
        ServerPlayer p = entity();
        if (p != null) p.closeContainer();
    }

    @Override public boolean isActionFormOpen() {
        ServerPlayer p = entity();
        return p != null && p.containerMenu instanceof StrajaFormMenu;
    }

    @Override public void teleport(String dimension, double x, double y, double z) {
        ServerPlayer p = entity();
        if (p == null) return;
        var levelKey = net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.DIMENSION, new ResourceLocation(dimension));
        ServerLevel level = server.getLevel(levelKey);
        if (level != null) {
            move(p, level, x, y, z, p.getYRot(), p.getXRot());
        }
    }

    @Override public void teleport(String dimension, double x, double y, double z,
                                   float yaw, float pitch) {
        ServerPlayer p = entity();
        if (p == null) return;
        var levelKey = net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.DIMENSION, new ResourceLocation(dimension));
        ServerLevel level = server.getLevel(levelKey);
        if (level != null) {
            move(p, level, x, y, z, yaw, pitch);
        }
    }

    /**
     * The connection remembers where the player began the tick and puts them
     * back there when it ends. Without the reset, a teleport made while the
     * player is ticking is undone on the server until their client answers.
     */
    private static void move(ServerPlayer player, ServerLevel level, double x, double y, double z,
                             float yaw, float pitch) {
        forgetGround(player, level);
        player.teleportTo(level, x, y, z, yaw, pitch);
        if (player.connection != null) player.connection.resetPosition();
    }

    /**
     * Minecraft keeps the block a player last stood on and looks it up again on
     * the next tick, in the new dimension. Where that spot was never generated,
     * the server stops for seconds to generate it.
     */
    private static void forgetGround(ServerPlayer player, ServerLevel target) {
        if (player.serverLevel() != target) player.mainSupportingBlockPos = java.util.Optional.empty();
    }

    @Override public void setVelocity(double vx, double vy, double vz) {
        ServerPlayer p = entity();
        if (p == null) return;
        p.setDeltaMovement(vx, vy, vz);
        p.hurtMarked = true; // sync velocity to the client
    }

    @Override public boolean ridingBoatLike() {
        ServerPlayer p = entity();
        if (p == null) return false;
        var vehicle = p.getVehicle();
        if (vehicle == null) return false;
        String type = BuiltInRegistries.ENTITY_TYPE.getKey(vehicle.getType()).toString();
        return type.contains("boat") || type.contains("raft");
    }

    @Override public boolean startRiding(UUID vehicleUuid) {
        ServerPlayer passenger = entity();
        ServerPlayer vehicle = vehicleUuid == null ? null : server.getPlayerList().getPlayer(vehicleUuid);
        return passenger != null && vehicle != null && passenger.startRiding(vehicle, true);
    }

    @Override public void stopRiding() {
        ServerPlayer p = entity();
        if (p != null) p.stopRiding();
    }

    @Override public boolean isPassenger() {
        ServerPlayer p = entity();
        return p != null && p.isPassenger();
    }

    @Override public boolean isPassengerOf(UUID vehicleUuid) {
        ServerPlayer p = entity();
        return p != null && vehicleUuid != null && p.getVehicle() != null
                && vehicleUuid.equals(p.getVehicle().getUUID());
    }

    @Override public boolean hasPassenger(UUID passengerUuid) {
        ServerPlayer p = entity();
        return p != null && passengerUuid != null
                && p.getPassengers().stream().anyMatch(entity -> passengerUuid.equals(entity.getUUID()));
    }
}
