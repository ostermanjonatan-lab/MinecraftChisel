package com.swaphammer.test;

import com.swaphammer.Families;
import com.swaphammer.HammerItem;
import com.swaphammer.HammerSettings;
import com.swaphammer.SwapHammer;
import com.swaphammer.SwapLogic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Optional;

/** Run by GitHub on every build. They only load when game tests are switched on, never in a normal game. */
@GameTestHolder(SwapHammer.MODID)
@PrefixGameTestTemplate(false)
public class SwapTests {
    private static final BlockPos MID = new BlockPos(5, 5, 5);

    private static HammerSettings.Entry entry(Item item) {
        return new HammerSettings.Entry(Families.id(item), 1);
    }

    private static HammerSettings settings(int shape, int radius, int fuzzy, HammerSettings.Entry... mix) {
        return new HammerSettings(shape, radius, fuzzy, Optional.empty(), List.of(mix), "");
    }

    /** A 9 by 9 wall facing north. */
    private static void wall(GameTestHelper t, BlockState state) {
        for (int x = 1; x <= 9; x++) for (int y = 1; y <= 9; y++) t.setBlock(new BlockPos(x, y, 5), state);
    }

    private static Player player(GameTestHelper t, HammerItem hammer, HammerSettings s, ItemStack... items) {
        Player p = t.makeMockPlayer(GameType.SURVIVAL);
        p.setPos(t.absolutePos(new BlockPos(5, 5, 2)).getCenter());
        ItemStack stack = new ItemStack(hammer);
        stack.set(SwapHammer.SETTINGS.get(), s);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
        for (ItemStack i : items) p.getInventory().add(i.copy());
        return p;
    }

    private static int swap(GameTestHelper t, Player p) {
        return SwapLogic.swap(t.getLevel(), p, p.getMainHandItem(), EquipmentSlot.MAINHAND, t.absolutePos(MID), Direction.NORTH);
    }

    private static int count(GameTestHelper t, Block block) {
        int n = 0;
        for (int x = 1; x <= 9; x++) for (int y = 1; y <= 9; y++) if (t.getBlockState(new BlockPos(x, y, 5)).is(block)) n++;
        return n;
    }

    private static void same(GameTestHelper t, String what, int expected, int found) {
        t.assertTrue(expected == found, what + ": expected " + expected + ", found " + found);
    }

    @GameTest(template = "empty")
    public static void areaSwapsAndPays(GameTestHelper t) {
        wall(t, Blocks.COBBLESTONE.defaultBlockState());
        Player p = player(t, SwapHammer.IRON.get(), settings(HammerSettings.AREA, 2, 0, entry(Items.STONE_BRICKS)), new ItemStack(Items.STONE_BRICKS, 40));
        same(t, "swapped", 25, swap(t, p));
        same(t, "placed", 25, count(t, Blocks.STONE_BRICKS));
        same(t, "bricks left", 15, p.getInventory().countItem(Items.STONE_BRICKS));
        same(t, "cobblestone returned", 25, p.getInventory().countItem(Items.COBBLESTONE));
        same(t, "wear", 25, p.getMainHandItem().getDamageValue());
        t.succeed();
    }

    @GameTest(template = "empty")
    public static void stopsWhenOutOfBlocks(GameTestHelper t) {
        wall(t, Blocks.COBBLESTONE.defaultBlockState());
        Player p = player(t, SwapHammer.NETHERITE.get(), settings(HammerSettings.AREA, 4, 0, entry(Items.STONE_BRICKS)), new ItemStack(Items.STONE_BRICKS, 10));
        same(t, "swapped", 10, swap(t, p));
        same(t, "left", 71, count(t, Blocks.COBBLESTONE));
        t.succeed();
    }

    @GameTest(template = "empty")
    public static void singleLineAndConnected(GameTestHelper t) {
        ItemStack bricks = new ItemStack(Items.STONE_BRICKS, 64);
        int[] expected = {1, 7, 14};
        int[] shapes = {HammerSettings.SINGLE, HammerSettings.LINE, HammerSettings.CONNECTED};
        for (int i = 0; i < 3; i++) {
            wall(t, Blocks.COBBLESTONE.defaultBlockState());
            // A dirt row and column cut the wall off, so only a 7 by 2 strip touches the clicked block.
            if (i == 2) for (int x = 1; x <= 9; x++) {
                t.setBlock(new BlockPos(x, 7, 5), Blocks.DIRT);
                t.setBlock(new BlockPos(x, 4, 5), Blocks.DIRT);
            }
            Player p = player(t, SwapHammer.DIAMOND.get(), settings(shapes[i], 3, 0, entry(Items.STONE_BRICKS)), bricks);
            same(t, "shape " + i, expected[i], swap(t, p));
        }
        t.succeed();
    }

    @GameTest(template = "empty")
    public static void fuzzyLevels(GameTestHelper t) {
        int[] expected = {1, 2, 3};
        for (int fuzzy = 0; fuzzy < 3; fuzzy++) {
            wall(t, Blocks.DIRT.defaultBlockState());
            t.setBlock(MID, Blocks.COBBLESTONE);
            t.setBlock(MID.above(), Blocks.MOSSY_COBBLESTONE);
            t.setBlock(MID.below(), Blocks.ANDESITE);
            Player p = player(t, SwapHammer.IRON.get(), settings(HammerSettings.AREA, 2, fuzzy, entry(Items.STONE_BRICKS)), new ItemStack(Items.STONE_BRICKS, 64));
            same(t, "fuzzy " + fuzzy, expected[fuzzy], swap(t, p));
        }
        t.succeed();
    }

    @GameTest(template = "empty")
    public static void keepsDirection(GameTestHelper t) {
        wall(t, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
        Player p = player(t, SwapHammer.IRON.get(), settings(HammerSettings.SINGLE, 1, 0, entry(Items.SPRUCE_STAIRS)), new ItemStack(Items.SPRUCE_STAIRS, 1));
        same(t, "swapped", 1, swap(t, p));
        t.assertBlockProperty(MID, StairBlock.FACING, Direction.SOUTH);
        t.succeed();
    }

    @GameTest(template = "empty")
    public static void leavesContainersAndHardBlocks(GameTestHelper t) {
        for (Block block : List.of(Blocks.CHEST, Blocks.BEDROCK, Blocks.OBSIDIAN)) {
            wall(t, block.defaultBlockState());
            Player p = player(t, SwapHammer.IRON.get(), settings(HammerSettings.AREA, 2, 2, entry(Items.STONE_BRICKS)), new ItemStack(Items.STONE_BRICKS, 64));
            same(t, block.toString(), 0, swap(t, p));
        }
        t.succeed();
    }

    @GameTest(template = "empty")
    public static void breaksWhenWornOut(GameTestHelper t) {
        wall(t, Blocks.COBBLESTONE.defaultBlockState());
        Player p = player(t, SwapHammer.IRON.get(), settings(HammerSettings.AREA, 2, 0, entry(Items.STONE_BRICKS)), new ItemStack(Items.STONE_BRICKS, 64));
        p.getMainHandItem().setDamageValue(p.getMainHandItem().getMaxDamage() - 5);
        same(t, "swapped before breaking", 5, swap(t, p));
        t.assertTrue(p.getMainHandItem().isEmpty(), "the hammer should be gone");
        t.succeed();
    }

    @GameTest(template = "empty")
    public static void everyHammerHasARecipe(GameTestHelper t) {
        for (var hammer : SwapHammer.ALL) {
            boolean found = t.getLevel().getRecipeManager().getRecipes().stream()
                    .anyMatch(r -> r.value().getResultItem(t.getLevel().registryAccess()).is(hammer.get()));
            t.assertTrue(found, "no recipe for " + hammer.getId());
        }
        t.succeed();
    }

    @GameTest(template = "empty")
    public static void smallHammersStaySmall(GameTestHelper t) {
        int[] expected = {9, 25, 25, 49, 25, 81, 81};
        for (int i = 0; i < expected.length; i++) {
            wall(t, Blocks.DIRT.defaultBlockState());
            // Creative, so a wooden or golden hammer does not wear out halfway.
            Player p = player(t, SwapHammer.ALL.get(i).get(), settings(HammerSettings.AREA, 6, 0, entry(Items.OAK_PLANKS)));
            p.getAbilities().instabuild = true;
            same(t, SwapHammer.ALL.get(i).getId().getPath(), expected[i], swap(t, p));
        }
        t.succeed();
    }

    @GameTest(template = "empty")
    public static void betterHammersMixMoreBlocks(GameTestHelper t) {
        wall(t, Blocks.DIRT.defaultBlockState());
        Item[] seven = {Items.STONE, Items.ANDESITE, Items.DIORITE, Items.GRANITE, Items.BRICKS, Items.OAK_PLANKS, Items.COBBLESTONE};
        HammerSettings.Entry[] mix = new HammerSettings.Entry[7];
        ItemStack[] items = new ItemStack[7];
        for (int i = 0; i < 7; i++) {
            mix[i] = entry(seven[i]);
            items[i] = new ItemStack(seven[i], 64);
        }
        HammerSettings s = settings(HammerSettings.AREA, 4, 0, mix).clamped(SwapHammer.NETHERITE.get());
        int[] slots = {1, 2, 3, 4, 4, 5, 7};
        for (int i = 0; i < 7; i++) same(t, SwapHammer.ALL.get(i).getId().getPath(), slots[i], s.clamped(SwapHammer.ALL.get(i).get()).mix().size());
        same(t, "swapped", 81, swap(t, player(t, SwapHammer.NETHERITE.get(), s, items)));
        t.succeed();
    }

    @GameTest(template = "empty")
    public static void netheriteCoversThirteen(GameTestHelper t) {
        for (int x = 0; x < 15; x++) for (int y = 0; y < 15; y++) t.setBlock(new BlockPos(x, y, 7), Blocks.DIRT);
        ItemStack planks = new ItemStack(Items.OAK_PLANKS, 64);
        Player p = player(t, SwapHammer.NETHERITE.get(), settings(HammerSettings.AREA, 6, 0, entry(Items.OAK_PLANKS)), planks, planks, planks);
        same(t, "swapped", 169, SwapLogic.swap(t.getLevel(), p, p.getMainHandItem(), EquipmentSlot.MAINHAND, t.absolutePos(new BlockPos(7, 7, 7)), Direction.NORTH));
        same(t, "planks left", 23, p.getInventory().countItem(Items.OAK_PLANKS));
        t.succeed();
    }

    /** The same limits as a pickaxe of that material. Gold is as weak as wood, copper as strong as stone. */
    @GameTest(template = "empty")
    public static void sameLimitsAsAPickaxe(GameTestHelper t) {
        // Lowest pickaxe that works: 0 wood, 1 stone, 2 iron, 3 diamond.
        java.util.Map<Block, Integer> needs = java.util.Map.of(
                Blocks.STONE, 0, Blocks.COAL_ORE, 0, Blocks.IRON_ORE, 1, Blocks.COPPER_BLOCK, 1, Blocks.GOLD_ORE, 2, Blocks.DIAMOND_BLOCK, 2,
                Blocks.OBSIDIAN, 3, Blocks.CRYING_OBSIDIAN, 3, Blocks.ANCIENT_DEBRIS, 3, Blocks.NETHERITE_BLOCK, 3);
        int[] level = {0, 1, 1, 2, 0, 3, 3};
        for (int i = 0; i < level.length; i++) {
            HammerItem hammer = SwapHammer.ALL.get(i).get();
            for (var need : needs.entrySet()) {
                wall(t, need.getKey().defaultBlockState());
                Player p = player(t, hammer, settings(HammerSettings.AREA, 1, HammerSettings.FUZZY_MATERIAL, entry(Items.OAK_PLANKS)), new ItemStack(Items.OAK_PLANKS, 9));
                same(t, SwapHammer.ALL.get(i).getId().getPath() + " on " + need.getKey(), level[i] >= need.getValue() ? 9 : 0, swap(t, p));
            }
        }
        t.succeed();
    }

    @GameTest(template = "empty")
    public static void dropsLikeMining(GameTestHelper t) {
        Block[] before = {Blocks.GRASS_BLOCK, Blocks.MYCELIUM, Blocks.PODZOL, Blocks.STONE, Blocks.DEEPSLATE, Blocks.GLASS};
        Item[] mined = {Items.DIRT, Items.DIRT, Items.DIRT, Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, null};
        var silkTouch = t.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH);
        for (int i = 0; i < before.length; i++) {
            for (boolean silk : new boolean[]{false, true}) {
                wall(t, before[i].defaultBlockState());
                Player p = player(t, SwapHammer.IRON.get(), settings(HammerSettings.AREA, 1, 0, entry(Items.OAK_PLANKS)), new ItemStack(Items.OAK_PLANKS, 9));
                if (silk) p.getMainHandItem().enchant(silkTouch, 1);
                String what = before[i] + (silk ? " with" : " without") + " Silk Touch";
                same(t, what, 9, swap(t, p));
                Item item = before[i].asItem();
                same(t, what + ", block itself", silk ? 9 : 0, p.getInventory().countItem(item));
                if (mined[i] != null) same(t, what + ", mined drop", silk ? 0 : 9, p.getInventory().countItem(mined[i]));
            }
        }
        t.assertTrue(new ItemStack(SwapHammer.IRON.get()).supportsEnchantment(silkTouch), "Silk Touch should fit the hammer");
        t.succeed();
    }
}
