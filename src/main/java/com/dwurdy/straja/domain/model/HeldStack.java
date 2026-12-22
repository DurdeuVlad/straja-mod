package com.dwurdy.straja.domain.model;

/** Personal goods the Straja office keeps for a prisoner when no locker has room. */
public class HeldStack {
    public String itemId = "";
    public int count;
    /** Full serialized stack, so names, enchantments and contents survive. */
    public String snbt = "";

    public HeldStack() {}

    public HeldStack(String itemId, int count, String snbt) {
        this.itemId = itemId;
        this.count = count;
        this.snbt = snbt == null ? "" : snbt;
    }
}
