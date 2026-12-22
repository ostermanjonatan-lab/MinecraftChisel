package com.swaphammer;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.SimpleTier;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

@Mod(SwapHammer.MODID)
public class SwapHammer {
    public static final String MODID = "swaphammer";

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MODID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<HammerSettings>> SETTINGS = COMPONENTS.registerComponentType(
            "settings", b -> b.persistent(HammerSettings.CODEC).networkSynchronized(HammerSettings.STREAM_CODEC));

    /** Copper has no tools in 1.21.1. These are the numbers Minecraft later gave them, between stone and iron. */
    private static final Tier COPPER_TIER = new SimpleTier(BlockTags.INCORRECT_FOR_STONE_TOOL, 190, 5, 1, 13, () -> Ingredient.of(Items.COPPER_INGOT));

    public static final DeferredItem<HammerItem> WOODEN = hammer("wooden", Tiers.WOOD, 1, 1);
    public static final DeferredItem<HammerItem> STONE = hammer("stone", Tiers.STONE, 2, 2);
    public static final DeferredItem<HammerItem> COPPER = hammer("copper", COPPER_TIER, 2, 3);
    public static final DeferredItem<HammerItem> IRON = hammer("iron", Tiers.IRON, 3, 4);
    public static final DeferredItem<HammerItem> GOLDEN = hammer("golden", Tiers.GOLD, 2, 4);
    public static final DeferredItem<HammerItem> DIAMOND = hammer("diamond", Tiers.DIAMOND, 4, 5);
    public static final DeferredItem<HammerItem> NETHERITE = hammer("netherite", Tiers.NETHERITE, 6, 7);
    public static final List<DeferredItem<HammerItem>> ALL = List.of(WOODEN, STONE, COPPER, IRON, GOLDEN, DIAMOND, NETHERITE);

    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("hammers", () -> CreativeModeTab.builder()
            .title(Component.translatable("swaphammer.title"))
            .icon(() -> DIAMOND.get().getDefaultInstance())
            .displayItems((parameters, output) -> ALL.forEach(output::accept))
            .build());

    private static DeferredItem<HammerItem> hammer(String material, Tier tier, int maxRadius, int mixSlots) {
        return ITEMS.register(material + "_swap_hammer", () -> new HammerItem(tier, maxRadius, mixSlots,
                tier == Tiers.NETHERITE ? new Item.Properties().fireResistant() : new Item.Properties()));
    }

    public SwapHammer(IEventBus modBus, ModContainer container) {
        ITEMS.register(modBus);
        COMPONENTS.register(modBus);
        TABS.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        modBus.addListener(Payloads::register);
    }
}
