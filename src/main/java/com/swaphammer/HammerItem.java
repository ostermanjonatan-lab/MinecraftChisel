package com.swaphammer;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

public class HammerItem extends TieredItem {
    private final int maxRadius, mixSlots;

    public HammerItem(Tier tier, int maxRadius, int mixSlots, Properties properties) {
        super(tier, properties);
        this.maxRadius = maxRadius;
        this.mixSlots = mixSlots;
    }

    public int maxRadius() {
        return maxRadius;
    }

    /** How many different blocks this hammer can mix. */
    public int mixSlots() {
        return mixSlots;
    }

    public HammerSettings settings(ItemStack stack) {
        return stack.getOrDefault(SwapHammer.SETTINGS.get(), HammerSettings.DEFAULT);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        BlockPos pos = context.getClickedPos();
        ItemStack stack = context.getItemInHand();
        if (player.isSecondaryUseActive()) {
            pickBlock(level.getBlockState(pos), stack, player);
        } else {
            EquipmentSlot slot = context.getHand() == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
            SwapLogic.swap(level, player, stack, slot, pos, context.getClickedFace());
            player.getCooldowns().addCooldown(this, 4);
        }
        return InteractionResult.CONSUME;
    }

    private void pickBlock(BlockState state, ItemStack stack, Player player) {
        Item item = state.getBlock().asItem();
        if (!SwapLogic.placeable(item)) {
            player.displayClientMessage(Component.translatable("swaphammer.message.cannot_use"), true);
            return;
        }
        stack.set(SwapHammer.SETTINGS.get(), settings(stack).withMix(List.of(new HammerSettings.Entry(Families.id(item), 1)), ""));
        player.displayClientMessage(Component.translatable("swaphammer.message.picked", item.getDescription()), true);
    }

    @Override
    public boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        return enchantment.is(Enchantments.SILK_TOUCH) || super.supportsEnchantment(stack, enchantment);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        HammerSettings s = settings(stack);
        lines.add(describe(s).withStyle(ChatFormatting.GRAY));
        for (HammerSettings.Entry e : s.mix()) {
            lines.add(Component.literal(" " + Math.round(100F * e.weight() / s.totalWeight()) + "% ").append(e.asItem().getDescription()).withStyle(ChatFormatting.DARK_GRAY));
        }
        int size = maxRadius * 2 + 1;
        lines.add(Component.translatable("swaphammer.tooltip.limits", size + "×" + size, mixSlots).withStyle(ChatFormatting.BLUE));
        lines.add(Component.translatable("swaphammer.tooltip.pick").withStyle(ChatFormatting.BLUE));
    }

    public static net.minecraft.network.chat.MutableComponent describe(HammerSettings s) {
        var text = Component.translatable("swaphammer.shape." + HammerSettings.SHAPES[s.shape()]);
        if (s.shape() == HammerSettings.LINE) text.append(" " + s.size());
        else if (s.shape() != HammerSettings.SINGLE) text.append(" " + s.size() + "×" + s.size());
        if (!s.palette().isEmpty()) text.append(", " + s.palette());
        return text;
    }
}
