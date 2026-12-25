package com.dwurdy.straja.adapter.in.crafting;

import net.minecraftforge.common.crafting.IIngredientSerializer;
import net.minecraftforge.common.crafting.AbstractIngredient;
import net.minecraft.util.GsonHelper;
import net.minecraft.network.FriendlyByteBuf;
import com.google.gson.JsonObject;
import com.google.gson.JsonElement;
import com.dwurdy.straja.StrajaMod;
import com.dwurdy.straja.compat.CustomData;
import com.dwurdy.straja.bootstrap.StrajaItems;
import java.util.Map;
import net.minecraft.world.item.ItemStack;

/**
 * Smithing-template ingredient for #247 document forging: matches only a
 * stack that carries genuine registry/issuance data — a real exemplar the
 * forger has held. A blank {@code identity_card} item never matches: the
 * physical enforcement of "you can't fake a document class you've never
 * held". The {@code kind} field pins the document class per recipe.
 */
public final class ExemplarIngredient extends AbstractIngredient {
    /** Data key each document class carries when genuinely issued/registered. */
    private static final Map<String, String> KIND_KEYS = Map.of(
            "card", "IdentityCardId",
            "document", "DocumentId",
            "instrument", "InstrumentId");

    public static final IIngredientSerializer<ExemplarIngredient> SERIALIZER = new Serializer();

    private final String kind;
    private ItemStack[] shown;

    public ExemplarIngredient(String kind) {
        this.kind = kind;
    }

    public static boolean hasExemplarData(ItemStack stack, String key) {
        if (stack == null || stack.isEmpty()) return false;
        CustomData data = CustomData.get(stack);
        if (data == null) return false;
        String value = data.copyTag().getString(key);
        return value != null && !value.isBlank();
    }

    @Override
    public boolean test(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        String id = net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(stack.getItem()).toString();
        String key = switch (kind) {
            case "card" -> "straja:identity_card".equals(id) ? KIND_KEYS.get("card") : null;
            case "document" -> "straja:official_document".equals(id) ? KIND_KEYS.get("document") : null;
            case "instrument" -> "straja:official_instrument".equals(id) ? KIND_KEYS.get("instrument") : null;
            default -> switch (id) {
                case "straja:identity_card" -> KIND_KEYS.get("card");
                case "straja:official_document" -> KIND_KEYS.get("document");
                case "straja:official_instrument" -> KIND_KEYS.get("instrument");
                default -> null;
            };
        };
        // An artifact-serial-stamped item of the right class also counts:
        // a registered exemplar is the gold standard a forger studies.
        if (key == null) return false;
        var runtime = com.dwurdy.straja.bootstrap.StrajaRuntime.get();
        boolean required = runtime == null
                || runtime.policies() == null
                || runtime.policies().forgeryExemplarRequired;
        if (!required) return true; // template accepts the doc class outright
        return hasExemplarData(stack, key) || hasExemplarData(stack, "ArtifactSerial");
    }

    /** Recipe viewers show these; matching depends on the item's data. */
    @Override
    public ItemStack[] getItems() {
        if (shown == null) {
            shown = switch (kind) {
                case "card" -> new ItemStack[] {new ItemStack(StrajaItems.IDENTITY_CARD.get())};
                case "document" -> new ItemStack[] {new ItemStack(StrajaItems.OFFICIAL_DOCUMENT.get())};
                case "instrument" -> new ItemStack[] {new ItemStack(StrajaItems.OFFICIAL_INSTRUMENT.get())};
                default -> new ItemStack[] {
                        new ItemStack(StrajaItems.IDENTITY_CARD.get()),
                        new ItemStack(StrajaItems.OFFICIAL_DOCUMENT.get()),
                        new ItemStack(StrajaItems.OFFICIAL_INSTRUMENT.get())};
            };
        }
        return shown;
    }

    @Override
    public boolean isEmpty() {
        return false;
    }

    @Override
    public boolean isSimple() {
        // Data-dependent: must always be stack-tested.
        return false;
    }

    @Override
    public IIngredientSerializer<ExemplarIngredient> getSerializer() {
        return SERIALIZER;
    }

    @Override
    public JsonElement toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("type", StrajaMod.MOD_ID + ":exemplar");
        json.addProperty("kind", kind);
        return json;
    }

    private static final class Serializer implements IIngredientSerializer<ExemplarIngredient> {
        @Override
        public ExemplarIngredient parse(JsonObject json) {
            return new ExemplarIngredient(GsonHelper.getAsString(json, "kind", "any"));
        }

        @Override
        public ExemplarIngredient parse(FriendlyByteBuf buffer) {
            return new ExemplarIngredient(buffer.readUtf());
        }

        @Override
        public void write(FriendlyByteBuf buffer, ExemplarIngredient ingredient) {
            buffer.writeUtf(ingredient.kind);
        }
    }
}
