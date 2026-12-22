package com.swaphammer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Everything the player has chosen on one hammer. Items are kept as ids so a removed mod never breaks the tool. */
public record HammerSettings(int shape, int radius, int fuzzy, Optional<ResourceLocation> target, List<Entry> mix, String palette) {
    public static final int SINGLE = 0, AREA = 1, LINE = 2, CONNECTED = 3;
    public static final int FUZZY_OFF = 0, FUZZY_SIMILAR = 1, FUZZY_MATERIAL = 2;
    public static final int MAX_MIX = 14, MAX_WEIGHT = 20;
    public static final String[] SHAPES = {"single", "area", "line", "connected"};
    public static final String[] FUZZY = {"off", "similar", "material"};

    public static final HammerSettings DEFAULT = new HammerSettings(SINGLE, 1, FUZZY_OFF, Optional.empty(), List.of(), "");

    /** Hammers saved by an older version can hold a choice that no longer exists. */
    public HammerSettings {
        shape = Mth.clamp(shape, 0, SHAPES.length - 1);
        fuzzy = Mth.clamp(fuzzy, 0, FUZZY.length - 1);
        radius = Math.max(0, radius);
    }

    public record Entry(ResourceLocation item, int weight) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("item").forGetter(Entry::item),
                Codec.INT.optionalFieldOf("weight", 1).forGetter(Entry::weight)
        ).apply(i, Entry::new));
        public static final StreamCodec<ByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Entry::item,
                ByteBufCodecs.VAR_INT, Entry::weight,
                Entry::new);

        public Item asItem() {
            return BuiltInRegistries.ITEM.get(item);
        }
    }

    public static final Codec<HammerSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("shape", SINGLE).forGetter(HammerSettings::shape),
            Codec.INT.optionalFieldOf("radius", 1).forGetter(HammerSettings::radius),
            Codec.INT.optionalFieldOf("fuzzy", FUZZY_OFF).forGetter(HammerSettings::fuzzy),
            ResourceLocation.CODEC.optionalFieldOf("target").forGetter(HammerSettings::target),
            Entry.CODEC.listOf().optionalFieldOf("mix", List.of()).forGetter(HammerSettings::mix),
            Codec.STRING.optionalFieldOf("palette", "").forGetter(HammerSettings::palette)
    ).apply(i, HammerSettings::new));

    public static final StreamCodec<ByteBuf, HammerSettings> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, HammerSettings::shape,
            ByteBufCodecs.VAR_INT, HammerSettings::radius,
            ByteBufCodecs.VAR_INT, HammerSettings::fuzzy,
            ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC), HammerSettings::target,
            Entry.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_MIX)), HammerSettings::mix,
            ByteBufCodecs.stringUtf8(64), HammerSettings::palette,
            HammerSettings::new);

    public HammerSettings withShape(int v) { return new HammerSettings(v, radius, fuzzy, target, mix, palette); }
    public HammerSettings withRadius(int v) { return new HammerSettings(shape, v, fuzzy, target, mix, palette); }
    public HammerSettings withFuzzy(int v) { return new HammerSettings(shape, radius, v, target, mix, palette); }
    public HammerSettings withTarget(Optional<ResourceLocation> v) { return new HammerSettings(shape, radius, fuzzy, v, mix, palette); }
    public HammerSettings withMix(List<Entry> v, String name) { return new HammerSettings(shape, radius, fuzzy, target, List.copyOf(v), name); }

    /** Never trust the client: keep every number inside what this hammer allows. */
    public HammerSettings clamped(HammerItem hammer) {
        List<Entry> entries = new ArrayList<>();
        for (Entry e : mix) {
            if (entries.size() < hammer.mixSlots()) entries.add(new Entry(e.item(), Mth.clamp(e.weight(), 1, MAX_WEIGHT)));
        }
        return new HammerSettings(shape, Mth.clamp(radius, 0, hammer.maxRadius()), fuzzy, target,
                List.copyOf(entries), palette.length() > 16 ? palette.substring(0, 16) : palette);
    }

    public int totalWeight() {
        int total = 0;
        for (Entry e : mix) total += e.weight();
        return total;
    }

    public int size() {
        return shape == SINGLE ? 1 : radius * 2 + 1;
    }
}
