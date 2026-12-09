package com.asagistudio.caac.item.material;

import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/** The shared {@code c:} tags CaaC's plates, wire, dusts and silicon are in, so other mods' work too. */
public final class MaterialTags {
    private MaterialTags() {}

    public static final TagKey<Item> PLATES_IRON = tag("plates/iron");
    public static final TagKey<Item> PLATES_COPPER = tag("plates/copper");
    public static final TagKey<Item> WIRES_COPPER = tag("wires/copper");
    public static final TagKey<Item> DUSTS_IRON = tag("dusts/iron");
    public static final TagKey<Item> DUSTS_COPPER = tag("dusts/copper");
    public static final TagKey<Item> DUSTS_GOLD = tag("dusts/gold");
    public static final TagKey<Item> SILICON = tag("silicon");

    private static TagKey<Item> tag(String name) { return ItemTags.create(Identifier.fromNamespaceAndPath("c", name)); }
}
