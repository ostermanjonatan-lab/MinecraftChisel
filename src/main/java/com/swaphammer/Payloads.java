package com.swaphammer;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class Payloads {
    private Payloads() {}

    public record Settings(HammerSettings settings) implements CustomPacketPayload {
        public static final Type<Settings> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SwapHammer.MODID, "settings"));
        public static final StreamCodec<ByteBuf, Settings> STREAM_CODEC = HammerSettings.STREAM_CODEC.map(Settings::new, Settings::settings);

        @Override
        public Type<Settings> type() {
            return TYPE;
        }
    }

    public record Undo() implements CustomPacketPayload {
        public static final Type<Undo> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SwapHammer.MODID, "undo"));
        public static final StreamCodec<ByteBuf, Undo> STREAM_CODEC = StreamCodec.unit(new Undo());

        @Override
        public Type<Undo> type() {
            return TYPE;
        }
    }

    public static ItemStack held(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            if (player.getItemInHand(hand).getItem() instanceof HammerItem) return player.getItemInHand(hand);
        }
        return ItemStack.EMPTY;
    }

    static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(Settings.TYPE, Settings.STREAM_CODEC, (payload, context) -> context.enqueueWork(() -> {
            ItemStack stack = held(context.player());
            if (stack.getItem() instanceof HammerItem hammer) {
                stack.set(SwapHammer.SETTINGS.get(), payload.settings().clamped(hammer.maxRadius()));
            }
        }));
        registrar.playToServer(Undo.TYPE, Undo.STREAM_CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && !held(player).isEmpty() && player.mayBuild()) {
                SwapLogic.undo(player.serverLevel(), player);
            }
        }));
    }
}
