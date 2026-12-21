package com.dwurdy.straja.bootstrap;

import com.dwurdy.straja.StrajaMod;
import com.dwurdy.straja.adapter.out.minecraft.WhipItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import com.dwurdy.straja.adapter.out.minecraft.TrainingManualItem;

/**
 * Native Straja items. Registry names keep the legacy kubejs names (minus the
 * kubejs: namespace) so migrations and documentation stay unambiguous.
 */
public final class StrajaItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(StrajaMod.MOD_ID);

    public static final DeferredItem<Item> ORDER_BOOK = ITEMS.register("order_book",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    /** Legacy ID kept for compatibility with already-issued books. */
    public static final DeferredItem<Item> MISSION_CARNET = ITEMS.register("mission_carnet",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));

    public static final DeferredItem<Item> ARCHIVE_FOLDER = ITEMS.register("archive_folder",
            () -> new Item(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> ARCHIVE_DOCUMENT = ITEMS.register("archive_document",
            () -> new Item(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> IDENTITY_CARD = ITEMS.register("identity_card",
            () -> new com.dwurdy.straja.adapter.in.item.ForgeableDocumentItem(
                    new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    public static final DeferredItem<Item> CARBON_PAPER = ITEMS.register("carbon_paper",
            () -> new Item(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<Item> ARCHIVE_STAMP = ITEMS.register("archive_stamp",
            () -> new Item(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> OFFICIAL_ENVELOPE = ITEMS.register("official_envelope",
            () -> new Item(new Item.Properties().stacksTo(16)));
    /** Generic physical projections for V2 document/instrument records.
     * Forgeable: also the result items of the #247 smithing-table copies. */
    public static final DeferredItem<Item> OFFICIAL_DOCUMENT = ITEMS.register("official_document",
            () -> new com.dwurdy.straja.adapter.in.item.ForgeableDocumentItem(
                    new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    public static final DeferredItem<Item> OFFICIAL_INSTRUMENT = ITEMS.register("official_instrument",
            () -> new com.dwurdy.straja.adapter.in.item.ForgeableDocumentItem(
                    new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON)));

    public static final DeferredItem<Item> ROOM_MARKER = ITEMS.register("room_marker",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    public static final DeferredItem<Item> PRISON_MARKER = ITEMS.register("prison_marker",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));

    // Physical admin tools (CustomNPCs-style, one item per verb). Creative
    // inventory / `/straja setup tools` only — no recipes, non-stackable.
    public static final DeferredItem<Item> NPC_WAND = ITEMS.register("npc_wand",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));
    public static final DeferredItem<Item> PATROL_WAND = ITEMS.register("patrol_wand",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));
    public static final DeferredItem<Item> SURVEY_ROD = ITEMS.register("survey_rod",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));
    public static final DeferredItem<Item> NPC_CLONER = ITEMS.register("npc_cloner",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));

    public static final DeferredItem<Item> CUFFS = ITEMS.register("cuffs",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    public static final DeferredItem<Item> CUFF_KEY = ITEMS.register("cuff_key",
            () -> new Item(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<Item> BOLT_CUTTERS = ITEMS.register("bolt_cutters",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    /** Legacy registry ID for the same tool; still accepted by release logic. */
    public static final DeferredItem<Item> CROWBAR = ITEMS.register("crowbar",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    public static final DeferredItem<Item> ROPE = ITEMS.register("rope",
            () -> new Item(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<Item> HEAD_SACK = ITEMS.register("head_sack",
            () -> new Item(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> BATON = ITEMS.register("baton",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    public static final DeferredItem<WhipItem> WHIP = ITEMS.register("whip",
            () -> new WhipItem(WhipItem.properties()));
    public static final DeferredItem<Item> KEYCHAIN = ITEMS.register("keychain",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));

    // FUN-9 contraband — smuggled tools and a stolen uniform. Both are
    // physical, findable on inspection, and confiscated on detection.
    public static final DeferredItem<Item> LOCKPICK = ITEMS.register("lockpick",
            () -> new Item(new Item.Properties().stacksTo(8)));
    public static final DeferredItem<Item> GUARD_UNIFORM = ITEMS.register("guard_uniform",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    /** FUN-10: a favor made physical — the debtor signs it, the creditor holds
     *  it, and anyone who steals it holds the leverage. */
    public static final DeferredItem<Item> IOU_NOTE = ITEMS.register("iou_note",
            () -> new Item(new Item.Properties().stacksTo(16)));

    public static final DeferredItem<Item> FINE_BOOK = ITEMS.register("fine_book",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    public static final DeferredItem<Item> FINE_NOTICE = ITEMS.register("fine_notice",
            () -> new Item(new Item.Properties().stacksTo(1)));

    public static final DeferredItem<Item> TRAINING_MANUAL = ITEMS.register("training_manual",
            () -> new TrainingManualItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    public static final DeferredItem<Item> ALARM_WHISTLE = ITEMS.register("alarm_whistle",
            () -> new com.dwurdy.straja.adapter.out.minecraft.AlarmWhistleItem(
                    new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    public static final DeferredItem<Item> EVIDENCE_BAG = ITEMS.register("evidence_bag",
            () -> new Item(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<Item> CONFISCATION_RECEIPT = ITEMS.register("confiscation_receipt",
            () -> new Item(new Item.Properties().stacksTo(16)));

    // #246 artifact registry — the licensed-inspector die and the transporter’s
    // sealable crate. Same item both sealed and unsealed; the seal is item data.
    public static final DeferredItem<Item> SEAL_STAMP = ITEMS.register("seal_stamp",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));
    public static final DeferredItem<Item> SEALED_MILITARY_CRATE = ITEMS.register("sealed_military_crate",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));

    /** The default currency, so pay and fines work without another mod. */
    public static final DeferredItem<Item> BRONZE_COIN = coin("bronze_coin");
    public static final DeferredItem<Item> BRASS_COIN = coin("brass_coin");
    public static final DeferredItem<Item> SILVER_COIN = coin("silver_coin");
    public static final DeferredItem<Item> GOLD_COIN = coin("gold_coin");

    private static DeferredItem<Item> coin(String name) {
        return ITEMS.register(name,
                () -> new com.dwurdy.straja.adapter.in.item.CoinItem(new Item.Properties()));
    }

    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, StrajaMod.MOD_ID);

    /** Kept registered for old worlds; their replacements are in the tab. */
    private static final java.util.Set<DeferredItem<?>> LEGACY = java.util.Set.of(MISSION_CARNET, CROWBAR);

    static {
        TABS.register("straja", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.straja"))
                .icon(() -> new ItemStack(CUFFS.get()))
                .displayItems((parameters, output) -> ITEMS.getEntries().stream()
                        .filter(item -> !LEGACY.contains(item))
                        .forEach(item -> output.accept(item.get())))
                .build());
    }

    private StrajaItems() {}

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        TABS.register(bus);
    }
}
