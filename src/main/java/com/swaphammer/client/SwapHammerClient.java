package com.swaphammer.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.swaphammer.HammerItem;
import com.swaphammer.HammerSettings;
import com.swaphammer.Payloads;
import com.swaphammer.SwapHammer;
import com.swaphammer.SwapLogic;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Set;

@Mod(value = SwapHammer.MODID, dist = Dist.CLIENT)
public class SwapHammerClient {
    static final KeyMapping MENU = key("menu", GLFW.GLFW_KEY_R);
    static final KeyMapping UNDO = key("undo", GLFW.GLFW_KEY_Z);
    static final KeyMapping SIZE = key("size", GLFW.GLFW_KEY_LEFT_ALT);
    static final KeyMapping PALETTE = key("palette", GLFW.GLFW_KEY_LEFT_CONTROL);

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.swaphammer." + name, InputConstants.Type.KEYSYM, code, "key.categories.swaphammer");
    }

    public SwapHammerClient(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent event) -> {
            event.register(MENU);
            event.register(UNDO);
            event.register(SIZE);
            event.register(PALETTE);
        });
        NeoForge.EVENT_BUS.addListener(SwapHammerClient::tick);
        NeoForge.EVENT_BUS.addListener(SwapHammerClient::scroll);
        NeoForge.EVENT_BUS.addListener(SwapHammerClient::click);
        NeoForge.EVENT_BUS.addListener(SwapHammerClient::render);
    }

    static ItemStack held() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? ItemStack.EMPTY : Payloads.held(mc.player);
    }

    /** Applies the change here at once and tells the server. Returns what this hammer can actually hold. */
    static HammerSettings update(HammerSettings settings) {
        ItemStack stack = held();
        if (!(stack.getItem() instanceof HammerItem hammer)) return settings;
        settings = settings.clamped(hammer);
        stack.set(SwapHammer.SETTINGS.get(), settings);
        PacketDistributor.sendToServer(new Payloads.Settings(settings));
        return settings;
    }

    private static void updateAndShow(HammerSettings settings) {
        settings = update(settings);
        Minecraft.getInstance().player.displayClientMessage(HammerItem.describe(settings), true);
    }

    /** Read straight from the keyboard, since Ctrl is also sprint. */
    private static boolean holding(KeyMapping key) {
        InputConstants.Key k = key.getKey();
        return k.getType() == InputConstants.Type.KEYSYM && k.getValue() != InputConstants.UNKNOWN.getValue()
                && InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), k.getValue());
    }

    private static void tick(ClientTickEvent.Post event) {
        boolean has = !held().isEmpty();
        while (MENU.consumeClick()) if (has && Minecraft.getInstance().screen == null) Minecraft.getInstance().setScreen(new HammerScreen());
        while (UNDO.consumeClick()) if (has) PacketDistributor.sendToServer(new Payloads.Undo());
    }

    private static void scroll(InputEvent.MouseScrollingEvent event) {
        ItemStack stack = held();
        if (!(stack.getItem() instanceof HammerItem hammer) || event.getScrollDeltaY() == 0) return;
        int step = event.getScrollDeltaY() > 0 ? 1 : -1;
        HammerSettings s = hammer.settings(stack);
        if (holding(SIZE)) {
            int radius = Math.clamp(s.radius() + step, 0, hammer.maxRadius());
            // Scrolling up from a single block is the same as asking for an area.
            if (s.shape() == HammerSettings.SINGLE && step > 0) s = s.withShape(HammerSettings.AREA);
            updateAndShow(s.withRadius(Math.max(radius, 1)));
            event.setCanceled(true);
        } else if (holding(PALETTE) && !Palettes.all().isEmpty()) {
            List<Palettes.Palette> all = Palettes.all();
            int at = -1;
            for (int i = 0; i < all.size(); i++) if (all.get(i).name().equals(s.palette())) at = i;
            Palettes.Palette next = all.get(at < 0 ? 0 : Math.floorMod(at - step, all.size()));
            updateAndShow(s.withMix(next.mix(), next.name()));
            event.setCanceled(true);
        }
    }

    private static void click(InputEvent.InteractionKeyMappingTriggered event) {
        ItemStack stack = held();
        if (!event.isUseItem() || !(stack.getItem() instanceof HammerItem hammer) || !holding(SIZE)) return;
        event.setCanceled(true);
        event.setSwingHand(false);
        HammerSettings s = hammer.settings(stack);
        updateAndShow(s.withShape((s.shape() + 1) % HammerSettings.SHAPES.length));
    }

    // ---- White outline around the blocks a click would change ----

    private static Object outlineKey;
    private static Set<BlockPos> outline = Set.of();

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        ItemStack stack = held();
        if (!(stack.getItem() instanceof HammerItem hammer) || mc.level == null || mc.options.hideGui) return;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;

        Direction face = hit.getDirection();
        Direction[] axes = SwapLogic.axes(face, mc.player);
        // Large areas are looked up once per tick, not once per frame.
        Object key = List.of(hit.getBlockPos(), face, axes[1], hammer.settings(stack), hammer, mc.level.getGameTime());
        if (!key.equals(outlineKey)) {
            outlineKey = key;
            outline = SwapLogic.positions(mc.level, hit.getBlockPos(), face, mc.player, hammer.settings(stack), hammer);
        }
        Set<BlockPos> set = outline;
        if (set.isEmpty()) return;

        Vec3 cam = event.getCamera().getPosition();
        PoseStack poses = event.getPoseStack();
        poses.pushPose();
        poses.translate(-cam.x, -cam.y, -cam.z);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        for (BlockPos pos : set) {
            for (int i = 0; i < 2; i++) {
                edge(poses.last(), lines, set, pos, face, axes[i], axes[1 - i]);
                edge(poses.last(), lines, set, pos, face, axes[i].getOpposite(), axes[1 - i]);
            }
        }
        buffers.endBatch(RenderType.lines());
        poses.popPose();
    }

    private static void edge(PoseStack.Pose pose, VertexConsumer lines, Set<BlockPos> set, BlockPos pos, Direction face, Direction side, Direction along) {
        if (set.contains(pos.relative(side))) return;
        Vec3 mid = Vec3.atCenterOf(pos)
                .add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.505))
                .add(Vec3.atLowerCornerOf(side.getNormal()).scale(0.5));
        Vec3 dir = Vec3.atLowerCornerOf(along.getNormal());
        Vec3 a = mid.subtract(dir.scale(0.5)), b = mid.add(dir.scale(0.5));
        for (Vec3 v : new Vec3[]{a, b}) {
            lines.addVertex(pose, (float) v.x, (float) v.y, (float) v.z).setColor(255, 255, 255, 255)
                    .setNormal(pose, (float) dir.x, (float) dir.y, (float) dir.z);
        }
    }
}
