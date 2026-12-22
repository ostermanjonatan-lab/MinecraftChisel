package com.swaphammer.test;

import com.swaphammer.Families;
import com.swaphammer.HammerSettings;
import com.swaphammer.SwapHammer;
import com.swaphammer.client.HammerScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.List;
import java.util.Optional;

/** Starts a world, opens the menu and takes screenshots, so every build can be looked at. Not in the finished .jar. */
@EventBusSubscriber(modid = SwapHammer.MODID, value = Dist.CLIENT)
public class ClientTour {
    private static final boolean ON = Boolean.getBoolean("swaphammer.tour");
    private static int tick = -1;
    private static boolean started;

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        if (!ON) return;
        Minecraft mc = Minecraft.getInstance();
        if (!started) {
            if (!(mc.screen instanceof TitleScreen) || mc.getOverlay() != null) return;
            started = true;
            mc.createWorldOpenFlows().createFreshLevel("tour" + System.currentTimeMillis(),
                    new LevelSettings("tour", GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                    new WorldOptions(1, false, false),
                    access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                    mc.screen);
            return;
        }
        if (mc.player == null || mc.level == null) return;
        tick++;
        boolean chipped = ModList.get().isLoaded(Families.CHIPPED);
        switch (tick) {
            case 60 -> mc.getSingleplayerServer().execute(() -> prepare(mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst()));
            case 140 -> shot("1-world");
            case 150 -> mc.setScreen(new HammerScreen());
            case 170 -> shot("2-menu");
            case 175 -> click(8 + 60 + 20, 108);
            case 190 -> shot("3-chipped");
            case 195 -> click(196 + 90, 130 + 8);
            case 205 -> shot("4-delete");
            case 210 -> mc.setScreen(null);
            case 220 -> {
                if (mc.hitResult instanceof BlockHitResult hit) mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
            }
            case 250 -> shot("5-swapped");
            case 270 -> {
                System.out.println("TOUR DONE chipped=" + chipped + " damage=" + mc.player.getMainHandItem().getDamageValue());
                mc.stop();
            }
            default -> {}
        }
    }

    private static void click(int x, int y) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen == null) return;
        double x0 = (mc.screen.width - 302) / 2, y0 = (mc.screen.height - 202) / 2;
        mc.screen.mouseClicked(x0 + x, y0 + y, 0);
        mc.screen.mouseReleased(x0 + x, y0 + y, 0);
    }

    private static void shot(String name) {
        Minecraft mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), m -> {});
    }

    private static HammerSettings.Entry entry(Item item, int weight, boolean random) {
        return new HammerSettings.Entry(Families.id(item), weight, random);
    }

    private static void prepare(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        level.setDayTime(6000);
        BlockPos feet = p.blockPosition();
        for (int x = -8; x <= 8; x++) for (int y = 0; y < 9; y++) {
            int k = Math.floorMod(x * 7 + y * 5, 11);
            level.setBlockAndUpdate(feet.offset(x, y, 4), (k == 0 ? Blocks.MOSSY_COBBLESTONE : k == 1 ? Blocks.ANDESITE : Blocks.COBBLESTONE).defaultBlockState());
        }
        ItemStack hammer = new ItemStack(SwapHammer.DIAMOND.get());
        hammer.set(SwapHammer.SETTINGS.get(), new HammerSettings(HammerSettings.AREA, 2, HammerSettings.FUZZY_SIMILAR, Optional.empty(),
                List.of(entry(Items.STONE, 5, ModList.get().isLoaded(Families.CHIPPED)), entry(Items.STONE_BRICKS, 3, false), entry(Items.MOSS_BLOCK, 2, false)), "Old ruin"));
        p.getInventory().clearContent();
        p.getInventory().selected = 0;
        p.setItemInHand(InteractionHand.MAIN_HAND, hammer);
        for (Item i : List.of(Items.STONE, Items.STONE_BRICKS, Items.OAK_PLANKS, Items.DIORITE, Items.BRICKS)) p.getInventory().add(new ItemStack(i, 64));
        p.getInventory().add(new ItemStack(Items.MOSS_BLOCK, 2));
        p.connection.teleport(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, 0, -10);
    }
}
