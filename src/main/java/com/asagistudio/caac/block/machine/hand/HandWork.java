package com.asagistudio.caac.block.machine.hand;

import com.asagistudio.caac.block.machine.crusher.CrusherBlockEntity;
import com.asagistudio.caac.block.machine.press.PressBlockEntity;
import com.asagistudio.caac.item.ModItems;
import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;

/**
 * What a hand machine does with a material, and in how many turns. Each makes what its powered machine makes: the
 * Hand Crusher two dusts from a raw metal or its ore, as the Simple Crusher; the Hand Press a plate from an iron or
 * copper ingot, as the Simple Press's plate mold; the Hand Wire Drawer three copper wires from a copper plate, as its
 * wire mold.
 */
public enum HandWork implements StringRepresentable {
    CRUSHER("hand_crusher", 8, 2),
    PRESS("hand_press", 4, 1),
    WIRE_DRAWER("hand_wire_drawer", 4, 3);

    public static final Codec<HandWork> CODEC = StringRepresentable.fromEnum(HandWork::values);
    private final String id;
    private final int turns, yield;

    HandWork(String id, int turns, int yield) {
        this.id = id;
        this.turns = turns;
        this.yield = yield;
    }
    /** How many one material makes: two dusts, one plate, three wires. */
    public int yield() { return yield; }

    /** The block's name, and the start of its words' keys. */
    public String id() { return id; }
    /** Turns that work one material. */
    public int turns() { return turns; }
    @Override public String getSerializedName() { return id; }

    /** What one {@code material} becomes, or nothing when this machine does not take it. */
    public ItemStack made(ItemStack material) {
        if (material.isEmpty()) return ItemStack.EMPTY;
        return switch (this) {
            case CRUSHER -> CrusherBlockEntity.crushed(material);
            case PRESS -> PressBlockEntity.pressed(new ItemStack(ModItems.PLATE_MOLD.get()), material);
            case WIRE_DRAWER -> PressBlockEntity.pressed(new ItemStack(ModItems.WIRE_MOLD.get()), material);
        };
    }
}
