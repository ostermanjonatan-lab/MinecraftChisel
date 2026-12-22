package com.swaphammer;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallBlock;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Decides which blocks belong together. Chipped puts each block and its variants in one item tag,
 * for example chipped:cobblestone, so no dependency on Chipped is needed.
 */
public final class Families {
    public static final String CHIPPED = "chipped";
    private static final TagKey<Item> STONE = tag("materials/stone");
    private static final TagKey<Item> DIRT = tag("materials/dirt");
    private static final TagKey<Item> CONCRETE = tag("materials/concrete");
    private static final TagKey<Item> GLASS = tag("materials/glass");
    private static final String[] PREFIXES = {"mossy_", "cracked_", "chiseled_", "polished_", "smooth_", "cut_"};

    private Families() {}

    private static TagKey<Item> tag(String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(SwapHammer.MODID, path));
    }

    public static ResourceLocation id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item);
    }

    /** The Chipped tag this item is in, or empty. */
    public static Optional<TagKey<Item>> chippedTag(Item item) {
        Holder<Item> holder = BuiltInRegistries.ITEM.wrapAsHolder(item);
        String path = id(item).getPath();
        List<TagKey<Item>> tags = holder.tags().filter(t -> t.location().getNamespace().equals(CHIPPED)).toList();
        for (TagKey<Item> t : tags) {
            if (t.location().getPath().equals(path)) return Optional.of(t);
        }
        return tags.stream().min((a, b) -> a.location().compareTo(b.location()));
    }

    /** The block and all its Chipped variants, the plain block first. */
    public static List<Item> variants(Item item) {
        List<Item> out = new ArrayList<>();
        Item base = base(item);
        out.add(base);
        chippedTag(item).ifPresent(t -> {
            for (Holder<Item> h : BuiltInRegistries.ITEM.getTagOrEmpty(t)) {
                if (h.value() != base && h.value() instanceof BlockItem) out.add(h.value());
            }
        });
        return out;
    }

    /** The plain block a Chipped variant was made from. Any other block is its own base. */
    public static Item base(Item item) {
        Optional<TagKey<Item>> t = chippedTag(item);
        if (t.isEmpty()) return item;
        Optional<Item> plain = BuiltInRegistries.ITEM.getOptional(ResourceLocation.withDefaultNamespace(t.get().location().getPath()));
        if (plain.isPresent() && plain.get() != Items.AIR) return plain.get();
        for (Holder<Item> h : BuiltInRegistries.ITEM.getTagOrEmpty(t.get())) {
            if (!id(h.value()).getNamespace().equals(CHIPPED)) return h.value();
        }
        return item;
    }

    private static ResourceLocation similarKey(Item item) {
        ResourceLocation id = id(base(item));
        String path = id.getPath();
        for (boolean again = true; again; ) {
            again = false;
            for (String p : PREFIXES) {
                if (path.startsWith(p)) {
                    path = path.substring(p.length());
                    again = true;
                }
            }
        }
        return id.withPath(path);
    }

    @SuppressWarnings("deprecation")
    private static String materialKey(Item item) {
        Item base = base(item);
        if (!(base instanceof BlockItem blockItem)) return null;
        Block block = blockItem.getBlock();
        Holder<Item> h = BuiltInRegistries.ITEM.wrapAsHolder(base);
        String kind = block.builtInRegistryHolder().is(BlockTags.MINEABLE_WITH_AXE) ? "wood" : "stone";
        if (block instanceof StairBlock) return kind + "_stairs";
        if (block instanceof SlabBlock) return kind + "_slab";
        if (block instanceof WallBlock) return "wall";
        if (block instanceof FenceBlock) return kind + "_fence";
        if (block instanceof FenceGateBlock) return "fence_gate";
        if (block instanceof TrapDoorBlock) return kind + "_trapdoor";
        if (h.is(STONE)) return "stone";
        if (h.is(DIRT)) return "dirt";
        if (h.is(CONCRETE)) return "concrete";
        if (h.is(GLASS)) return "glass";
        if (h.is(ItemTags.PLANKS)) return "planks";
        if (h.is(ItemTags.LOGS)) return "logs";
        if (h.is(ItemTags.WOOL)) return "wool";
        if (h.is(ItemTags.TERRACOTTA)) return "terracotta";
        return null;
    }

    public static boolean matches(Item wanted, Item found, int fuzzy) {
        if (wanted == found) return true;
        if (fuzzy >= HammerSettings.FUZZY_CHIPPED && base(wanted) == base(found)) return true;
        if (fuzzy >= HammerSettings.FUZZY_SIMILAR && similarKey(wanted).equals(similarKey(found))) return true;
        if (fuzzy >= HammerSettings.FUZZY_MATERIAL) {
            String key = materialKey(wanted);
            return key != null && key.equals(materialKey(found));
        }
        return false;
    }
}
