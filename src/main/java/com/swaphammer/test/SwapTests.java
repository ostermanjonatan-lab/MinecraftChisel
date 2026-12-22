package com.swaphammer.test;

import com.swaphammer.Families;
import com.swaphammer.HammerItem;
import com.swaphammer.HammerSettings;
import com.swaphammer.SwapHammer;
import com.swaphammer.SwapLogic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Optional;

/** Run by GitHub on every build. They only load when game tests are switched on, never in a normal game. */
@GameTestHolder(SwapHammer.MODID)
@PrefixGameTestTemplate(false)
public class SwapTests {
    private static final BlockPos MID = new BlockPos(5, 5, 5);

    private static HammerSettings.Entry entry(Item item, boolean random) {
        return new HammerSettings.Entry(Families.id(item), 1, random);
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
        Player p = player(t, SwapHammer.IRON.get(), settings(HammerSettings.AREA, 2, 0, entry(Items.STONE_BRICKS, false)), new ItemStack(Items.STONE_BRICKS, 40));
        same(t, "swapped", 25, swap(t, p));
        same(t, "placed", 25, count(t, Blocks.STONE_BRICKS));
        same(t, "bricks left", 15, p.getInventory().countItem(Items.STONE_BRICKS));
        same(t, "cobblestone returned", 25, p.getInventory().countItem(Items.COBBLESTONE));
        same(t, "wear", 25, p.getMainHandItem().getDamageValue());
        SwapLogic.undo(t.getLevel(), p);
        same(t, "undone", 81, count(t, Blocks.COBBLESTONE));
        same(t, "bricks back", 40, p.getInventory().countItem(Items.STONE_BRICKS));
        same(t, "cobblestone handed back", 0, p.getInventory().countItem(Items.COBBLESTONE));
        t.succeed();
    }

    @GameTest(template = "empty")
    public static void stopsWhenOutOfBlocks(GameTestHelper t) {
        wall(t, Blocks.COBBLESTONE.defaultBlockState());
        Player p = player(t, SwapHammer.NETHERITE.get(), settings(HammerSettings.AREA, 4, 0, entry(Items.STONE_BRICKS, false)), new ItemStack(Items.STONE_BRICKS, 10));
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
            Player p = player(t, SwapHammer.DIAMOND.get(), settings(shapes[i], 3, 0, entry(Items.STONE_BRICKS, false)), bricks);
            same(t, "shape " + i, expected[i], swap(t, p));
        }
        t.succeed();
    }

    @GameTest(template = "empty")
    public static void fuzzyLevels(GameTestHelper t) {
        int[] expected = {1, 1, 2, 3};
        for (int fuzzy = 0; fuzzy < 4; fuzzy++) {
            wall(t, Blocks.DIRT.defaultBlockState());
            t.setBlock(MID, Blocks.COBBLESTONE);
            t.setBlock(MID.above(), Blocks.MOSSY_COBBLESTONE);
            t.setBlock(MID.below(), Blocks.ANDESITE);
            Player p = player(t, SwapHammer.IRON.get(), settings(HammerSettings.AREA, 2, fuzzy, entry(Items.STONE_BRICKS, false)), new ItemStack(Items.STONE_BRICKS, 64));
            same(t, "fuzzy " + fuzzy, expected[fuzzy], swap(t, p));
        }
        t.succeed();
    }

    @GameTest(template = "empty")
    public static void keepsDirection(GameTestHelper t) {
        wall(t, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
        Player p = player(t, SwapHammer.IRON.get(), settings(HammerSettings.SINGLE, 1, 0, entry(Items.SPRUCE_STAIRS, false)), new ItemStack(Items.SPRUCE_STAIRS, 1));
        same(t, "swapped", 1, swap(t, p));
        t.assertBlockProperty(MID, StairBlock.FACING, Direction.SOUTH);
        t.succeed();
    }

    @GameTest(template = "empty")
    public static void leavesContainersAndHardBlocks(GameTestHelper t) {
        for (Block block : List.of(Blocks.CHEST, Blocks.BEDROCK, Blocks.OBSIDIAN)) {
            wall(t, block.defaultBlockState());
            Player p = player(t, SwapHammer.IRON.get(), settings(HammerSettings.AREA, 2, 3, entry(Items.STONE_BRICKS, false)), new ItemStack(Items.STONE_BRICKS, 64));
            same(t, block.toString(), 0, swap(t, p));
        }
        t.succeed();
    }

    @GameTest(template = "empty")
    public static void breaksWhenWornOut(GameTestHelper t) {
        wall(t, Blocks.COBBLESTONE.defaultBlockState());
        Player p = player(t, SwapHammer.IRON.get(), settings(HammerSettings.AREA, 2, 0, entry(Items.STONE_BRICKS, false)), new ItemStack(Items.STONE_BRICKS, 64));
        p.getMainHandItem().setDamageValue(p.getMainHandItem().getMaxDamage() - 5);
        same(t, "swapped before breaking", 5, swap(t, p));
        t.assertTrue(p.getMainHandItem().isEmpty(), "the hammer should be gone");
        t.succeed();
    }

    @GameTest(template = "empty")
    public static void chippedVariants(GameTestHelper t) {
        if (!ModList.get().isLoaded(Families.CHIPPED)) {
            t.succeed();
            return;
        }
        t.assertTrue(Families.variants(Items.COBBLESTONE).size() > 20, "Chipped cobblestone variants not found");
        wall(t, Blocks.COBBLESTONE.defaultBlockState());
        Player p = player(t, SwapHammer.IRON.get(), settings(HammerSettings.AREA, 2, 1, entry(Items.STONE, true)), new ItemStack(Items.STONE, 64));
        same(t, "random stone", 25, swap(t, p));
        same(t, "paid with plain stone", 39, p.getInventory().countItem(Items.STONE));
        // Fuzzy Chipped takes the whole mixed area in one go.
        p = player(t, SwapHammer.IRON.get(), settings(HammerSettings.AREA, 2, 1, entry(Items.OAK_PLANKS, false)), new ItemStack(Items.OAK_PLANKS, 64));
        same(t, "variants replaced", 25, swap(t, p));
        t.succeed();
    }
}
