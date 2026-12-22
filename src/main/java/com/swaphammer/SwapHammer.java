package com.swaphammer;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Tiers;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(SwapHammer.MODID)
public class SwapHammer {
    public static final String MODID = "swaphammer";

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MODID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<HammerSettings>> SETTINGS = COMPONENTS.registerComponentType(
            "settings", b -> b.persistent(HammerSettings.CODEC).networkSynchronized(HammerSettings.STREAM_CODEC));

    public static final DeferredItem<HammerItem> IRON = ITEMS.register("iron_swap_hammer",
            () -> new HammerItem(Tiers.IRON, 2, new Item.Properties()));
    public static final DeferredItem<HammerItem> DIAMOND = ITEMS.register("diamond_swap_hammer",
            () -> new HammerItem(Tiers.DIAMOND, 3, new Item.Properties()));
    public static final DeferredItem<HammerItem> NETHERITE = ITEMS.register("netherite_swap_hammer",
            () -> new HammerItem(Tiers.NETHERITE, 4, new Item.Properties().fireResistant()));

    public SwapHammer(IEventBus modBus, ModContainer container) {
        ITEMS.register(modBus);
        COMPONENTS.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        modBus.addListener(Payloads::register);
        modBus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                event.accept(IRON);
                event.accept(DIAMOND);
                event.accept(NETHERITE);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> SwapLogic.forget());
    }
}
