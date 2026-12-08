package com.asagistudio.caac.network.transfer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * One kind of data on the network: a kind of item, or a kind of liquid. Inside the network both are data, and the
 * transporter, CraftMQ, consumer and load balancer move either. One send carries one item, or at most
 * {@link LiquidUnits#SEND_MB} mB of one liquid; room is counted with 1,000 mB worth one item.
 */
public sealed interface Datum permits Datum.Item, Datum.Liquid {
    /** How much one of {@link #amount()}'s units weighs, in thousandths of an item: an item 1,000, a mB of liquid 1. */
    int weight();
    /** The most one send carries: one item, or {@link LiquidUnits#SEND_MB} mB. */
    int mostPerSend();
    boolean liquid();

    record Item(ItemResource resource) implements Datum {
        @Override public int weight() { return LiquidUnits.ITEM_WEIGHT; }
        @Override public int mostPerSend() { return 1; }
        @Override public boolean liquid() { return false; }
        public ItemStack stack() { return resource.toStack(1); }
    }
    record Liquid(FluidResource resource) implements Datum {
        @Override public int weight() { return 1; }
        @Override public int mostPerSend() { return LiquidUnits.SEND_MB; }
        @Override public boolean liquid() { return true; }
    }

    static Datum of(ItemResource item) { return new Item(item); }
    static Datum of(FluidResource liquid) { return new Liquid(liquid); }

    /** Saved as {"item": ...} or {"liquid": ...}. */
    MapCodec<Datum> MAP_CODEC = Codec.mapEither(ItemResource.CODEC.fieldOf("item"), FluidResource.CODEC.fieldOf("liquid"))
            .xmap(either -> either.map(Datum::of, Datum::of),
                    datum -> switch (datum) {
                        case Item item -> com.mojang.datafixers.util.Either.left(item.resource());
                        case Liquid liquid -> com.mojang.datafixers.util.Either.right(liquid.resource());
                    });

    /** A run of one kind and how much of it: items, or mB of liquid. */
    record Amount(Datum datum, int amount) {
        public static final Codec<Amount> CODEC = RecordCodecBuilder.create(run -> run.group(
                MAP_CODEC.forGetter(Amount::datum),
                Codec.INT.fieldOf("count").forGetter(Amount::amount)).apply(run, Amount::new));
    }
}
