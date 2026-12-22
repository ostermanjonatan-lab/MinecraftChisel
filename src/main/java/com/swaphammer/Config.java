package com.swaphammer;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    public static final ModConfigSpec.IntValue DURABILITY_PER_BLOCK = BUILDER
            .comment("Durability used for each swapped block. 0 means the hammer never wears out.")
            .defineInRange("durabilityPerBlock", 1, 0, 100);
    static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {}
}
