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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallBlock;

/** Decides which blocks belong together. */
public final class Families {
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

    private static ResourceLocation similarKey(Item item) {
        ResourceLocation id = id(item);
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
        if (!(item instanceof BlockItem blockItem)) return null;
        Block block = blockItem.getBlock();
        Holder<Item> h = BuiltInRegistries.ITEM.wrapAsHolder(item);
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
        if (fuzzy >= HammerSettings.FUZZY_SIMILAR && similarKey(wanted).equals(similarKey(found))) return true;
        if (fuzzy >= HammerSettings.FUZZY_MATERIAL) {
            String key = materialKey(wanted);
            return key != null && key.equals(materialKey(found));
        }
        return false;
    }
}
