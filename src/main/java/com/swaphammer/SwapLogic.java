package com.swaphammer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Which blocks a click hits, and the swap itself. The client uses the first half for outlines and preview. */
public final class SwapLogic {
    private static final int UNDO_STEPS = 10;
    private static final double UNDO_DISTANCE = 64;
    private static final Map<UUID, Deque<Swap>> HISTORY = new HashMap<>();

    /** Direction, shape and water are carried over from the old block. Everything else is left at its default. */
    private static final List<Property<?>> KEEP = List.of(
            BlockStateProperties.AXIS, BlockStateProperties.HORIZONTAL_AXIS, BlockStateProperties.FACING,
            BlockStateProperties.HORIZONTAL_FACING, BlockStateProperties.HALF, BlockStateProperties.STAIRS_SHAPE,
            BlockStateProperties.SLAB_TYPE, BlockStateProperties.WATERLOGGED, BlockStateProperties.OPEN,
            BlockStateProperties.NORTH, BlockStateProperties.EAST, BlockStateProperties.SOUTH, BlockStateProperties.WEST,
            BlockStateProperties.UP, BlockStateProperties.DOWN, BlockStateProperties.NORTH_WALL, BlockStateProperties.EAST_WALL,
            BlockStateProperties.SOUTH_WALL, BlockStateProperties.WEST_WALL);

    private record Change(BlockPos pos, BlockState before, BlockState after, List<ItemStack> taken, List<ItemStack> given) {}

    private record Swap(ServerLevel level, List<Change> changes) {}

    private SwapLogic() {}

    // ---- Which blocks ----

    /** Right and up as the player sees the clicked face. */
    public static Direction[] axes(Direction face, Player player) {
        if (face.getAxis() == Direction.Axis.Y) {
            Direction up = player.getDirection();
            return new Direction[]{up.getClockWise(), up};
        }
        return new Direction[]{face.getOpposite().getClockWise(), Direction.UP};
    }

    public static BlockPos at(BlockPos center, Direction[] axes, int right, int up) {
        return center.relative(axes[0], right).relative(axes[1], up);
    }

    public static Set<BlockPos> positions(Level level, BlockPos hit, Direction face, Player player, HammerSettings s, HammerItem hammer) {
        Item clicked = level.getBlockState(hit).getBlock().asItem();
        Item wanted = s.target().map(BuiltInRegistries.ITEM::get).orElse(clicked);
        Set<BlockPos> out = new LinkedHashSet<>();
        if (wanted == Items.AIR) return out;
        Direction[] axes = axes(face, player);
        int r = s.shape() == HammerSettings.SINGLE ? 0 : Math.min(s.radius(), hammer.maxRadius());

        if (s.shape() == HammerSettings.CONNECTED) {
            if (!fits(level, hit, face, wanted, s, hammer)) return out;
            Deque<int[]> queue = new ArrayDeque<>();
            queue.add(new int[]{0, 0});
            out.add(hit.immutable());
            while (!queue.isEmpty()) {
                int[] c = queue.poll();
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int x = c[0] + d[0], y = c[1] + d[1];
                    if (Math.abs(x) > r || Math.abs(y) > r) continue;
                    BlockPos p = at(hit, axes, x, y);
                    if (!out.contains(p) && fits(level, p, face, wanted, s, hammer)) {
                        out.add(p);
                        queue.add(new int[]{x, y});
                    }
                }
            }
            return out;
        }
        // Middle first, so a hammer that breaks or runs out of blocks has done the part you aimed at.
        List<int[]> cells = new ArrayList<>();
        int rv = s.shape() == HammerSettings.LINE ? 0 : r;
        for (int y = -rv; y <= rv; y++) for (int x = -r; x <= r; x++) cells.add(new int[]{x, y});
        cells.sort((a, b) -> Integer.compare(a[0] * a[0] + a[1] * a[1], b[0] * b[0] + b[1] * b[1]));
        for (int[] c : cells) {
            BlockPos p = at(hit, axes, c[0], c[1]);
            if (fits(level, p, face, wanted, s, hammer)) out.add(p);
        }
        return out;
    }

    private static boolean fits(Level level, BlockPos pos, Direction face, Item wanted, HammerSettings s, HammerItem hammer) {
        if (!level.isLoaded(pos)) return false;
        BlockState state = level.getBlockState(pos);
        Item found = state.getBlock().asItem();
        if (!Families.matches(wanted, found, s.fuzzy())) return false;
        if (!replaceable(level, pos, state, hammer)) return false;
        // Blocks already in the mix stay, so a second click only fills in what is left.
        for (HammerSettings.Entry e : s.mix()) {
            if (!e.random() && e.asItem() == found) return false;
        }
        BlockPos front = pos.relative(face);
        return !level.getBlockState(front).isSolidRender(level, front);
    }

    public static boolean replaceable(Level level, BlockPos pos, BlockState state, HammerItem hammer) {
        return simpleBlock(state)
                && state.getDestroySpeed(level, pos) >= 0
                && !state.is(hammer.getTier().getIncorrectBlocksForDrops())
                && !state.getCollisionShape(level, pos).isEmpty();
    }

    /** No containers, no doors or beds, nothing that holds several items in one block. */
    private static boolean simpleBlock(BlockState state) {
        return !state.isAir() && !state.hasBlockEntity() && state.getBlock().asItem() instanceof BlockItem
                && !state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && !state.hasProperty(BlockStateProperties.BED_PART)
                && !state.hasProperty(BlockStateProperties.LAYERS)
                && !state.hasProperty(BlockStateProperties.CANDLES)
                && !state.hasProperty(BlockStateProperties.PICKLES)
                && !state.hasProperty(BlockStateProperties.EGGS)
                && !state.hasProperty(BlockStateProperties.EXTENDED);
    }

    public static boolean placeable(Item item) {
        return item instanceof BlockItem b && simpleBlock(b.getBlock().defaultBlockState());
    }

    // ---- Items ----

    /** Items that can pay for this block: itself first, then the plain block, as in a Chipped workbench. */
    private static List<Item> payment(Item item) {
        Item base = Families.base(item);
        return base == item ? List.of(item) : List.of(item, base);
    }

    private static int count(Inventory inv, Item item) {
        int n = 0;
        for (ItemStack stack : inv.items) if (stack.is(item)) n += stack.getCount();
        return n;
    }

    /** How many blocks of this kind the player can place right now. */
    public static int available(Player player, HammerSettings.Entry entry) {
        if (player.hasInfiniteMaterials()) return Integer.MAX_VALUE;
        Collection<Item> items = entry.random() ? Families.variants(entry.asItem()) : payment(entry.asItem());
        int n = 0;
        for (Item item : new LinkedHashSet<>(items)) n += count(player.getInventory(), item);
        return n;
    }

    private static List<ItemStack> take(Player player, Item item, int amount) {
        if (player.hasInfiniteMaterials()) return List.of();
        Inventory inv = player.getInventory();
        for (Item pay : payment(item)) {
            if (count(inv, pay) < amount) continue;
            int left = amount;
            for (ItemStack stack : inv.items) {
                if (left > 0 && stack.is(pay)) {
                    int n = Math.min(left, stack.getCount());
                    stack.shrink(n);
                    left -= n;
                }
            }
            inv.setChanged();
            return List.of(new ItemStack(pay, amount));
        }
        return null;
    }

    private static Item pick(HammerSettings s, RandomSource random) {
        int roll = random.nextInt(Math.max(1, s.totalWeight()));
        for (HammerSettings.Entry e : s.mix()) {
            roll -= e.weight();
            if (roll < 0) {
                if (!e.random()) return e.asItem();
                List<Item> all = Families.variants(e.asItem()).stream().filter(SwapLogic::placeable).toList();
                return all.isEmpty() ? e.asItem() : all.get(random.nextInt(all.size()));
            }
        }
        return Items.AIR;
    }

    // ---- The swap ----

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static BlockState carryOver(BlockState from, BlockState to) {
        for (Property p : KEEP) {
            if (from.hasProperty(p) && to.hasProperty(p)) to = to.setValue(p, from.getValue(p));
        }
        return to;
    }

    private static int itemsIn(BlockState state) {
        return state.hasProperty(BlockStateProperties.SLAB_TYPE)
                && state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE ? 2 : 1;
    }

    private static boolean allowed(ServerLevel level, Player player, BlockPos pos, BlockState state) {
        return level.mayInteract(player, pos)
                && !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player)).isCanceled();
    }

    private static ItemStack silkTouch(ServerLevel level) {
        ItemStack tool = new ItemStack(Items.NETHERITE_PICKAXE);
        tool.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
        return tool;
    }

    /** Swaps as many blocks as the player can pay for and leaves the rest. Returns how many were swapped. */
    public static int swap(ServerLevel level, Player player, ItemStack hammerStack, EquipmentSlot slot, BlockPos hit, Direction face) {
        if (!(hammerStack.getItem() instanceof HammerItem hammer) || !player.mayBuild()) return 0;
        HammerSettings s = hammer.settings(hammerStack);
        if (s.mix().isEmpty()) {
            player.displayClientMessage(Component.translatable("swaphammer.message.no_mix"), true);
            return 0;
        }
        ItemStack silk = silkTouch(level);
        List<Change> changes = new ArrayList<>();
        SoundType sound = null;
        int missing = 0;
        for (BlockPos pos : positions(level, hit, face, player, s, hammer)) {
            if (hammerStack.isEmpty()) break;
            BlockState before = level.getBlockState(pos);
            Item item = pick(s, level.random);
            if (!placeable(item) || before.is(((BlockItem) item).getBlock())) continue;
            BlockState after = carryOver(before, ((BlockItem) item).getBlock().defaultBlockState());
            if (!after.canSurvive(level, pos)) continue;
            after = Block.updateFromNeighbourShapes(after, level, pos);
            if (after.isAir() || !allowed(level, player, pos, before)) continue;

            List<ItemStack> taken = take(player, item, itemsIn(after));
            if (taken == null) {
                missing++;
                continue;
            }
            List<ItemStack> given = player.hasInfiniteMaterials() ? List.of()
                    : Block.getDrops(before, level, pos, null, player, silk).stream().map(ItemStack::copy).toList();
            level.setBlock(pos, after, Block.UPDATE_ALL);
            for (ItemStack g : given) player.getInventory().placeItemBackInInventory(g.copy());
            changes.add(new Change(pos.immutable(), before, after, taken, given));
            sound = after.getSoundType(level, pos, player);
            int cost = Config.DURABILITY_PER_BLOCK.get();
            if (cost > 0) hammerStack.hurtAndBreak(cost, player, slot);
        }
        if (!changes.isEmpty()) {
            Deque<Swap> history = HISTORY.computeIfAbsent(player.getUUID(), k -> new ArrayDeque<>());
            history.push(new Swap(level, changes));
            while (history.size() > UNDO_STEPS) history.removeLast();
            level.playSound(null, hit, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8F);
        }
        if (missing > 0) player.displayClientMessage(Component.translatable("swaphammer.message.missing", missing), true);
        return changes.size();
    }

    /** Puts the latest swap back. The player hands back the old blocks and gets the new ones. Durability is not returned. */
    public static int undo(ServerLevel level, Player player) {
        Deque<Swap> history = HISTORY.get(player.getUUID());
        if (history == null || history.isEmpty()) {
            player.displayClientMessage(Component.translatable("swaphammer.message.no_undo"), true);
            return 0;
        }
        Swap last = history.peek();
        if (last.level() != level || player.distanceToSqr(last.changes().getFirst().pos().getCenter()) > UNDO_DISTANCE * UNDO_DISTANCE) {
            player.displayClientMessage(Component.translatable("swaphammer.message.undo_far"), true);
            return 0;
        }
        history.pop();
        List<Change> reversed = new ArrayList<>(last.changes());
        Collections.reverse(reversed);
        int done = 0;
        for (Change c : reversed) {
            if (!level.isLoaded(c.pos()) || !sameBlock(level.getBlockState(c.pos()), c.after())) continue;
            if (!allowed(level, player, c.pos(), c.after()) || !handBack(player, c.given())) continue;
            level.setBlock(c.pos(), Block.updateFromNeighbourShapes(c.before(), level, c.pos()), Block.UPDATE_ALL);
            for (ItemStack t : c.taken()) player.getInventory().placeItemBackInInventory(t.copy());
            done++;
        }
        player.displayClientMessage(Component.translatable("swaphammer.message.undone", done, last.changes().size()), true);
        return done;
    }

    private static boolean sameBlock(BlockState now, BlockState placed) {
        return now.is(placed.getBlock()) && itemsIn(now) == itemsIn(placed);
    }

    private static boolean handBack(Player player, List<ItemStack> stacks) {
        if (player.hasInfiniteMaterials()) return true;
        for (ItemStack s : stacks) if (count(player.getInventory(), s.getItem()) < s.getCount()) return false;
        for (ItemStack s : stacks) {
            int left = s.getCount();
            for (ItemStack in : player.getInventory().items) {
                if (left > 0 && in.is(s.getItem())) {
                    int n = Math.min(left, in.getCount());
                    in.shrink(n);
                    left -= n;
                }
            }
        }
        return true;
    }

    static void forget() {
        HISTORY.clear();
    }
}
