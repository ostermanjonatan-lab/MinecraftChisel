package com.swaphammer.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.swaphammer.HammerSettings;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Saved block mixes. They live in the config folder, so they are the same in every world. */
public final class Palettes {
    public record Palette(String name, List<HammerSettings.Entry> mix) {
        static final Codec<Palette> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Palette::name),
                HammerSettings.Entry.CODEC.listOf().fieldOf("mix").forGetter(Palette::mix)
        ).apply(i, Palette::new));
    }

    private static final Logger LOG = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("swaphammer-palettes.json");
    private static List<Palette> list;

    private Palettes() {}

    public static List<Palette> all() {
        if (list == null) load();
        return list;
    }

    private static HammerSettings.Entry block(String id, int weight) {
        return new HammerSettings.Entry(ResourceLocation.withDefaultNamespace(id), weight, false);
    }

    private static void load() {
        list = new ArrayList<>();
        if (!Files.exists(FILE)) {
            list.add(new Palette("Stone wall", List.of(block("stone", 6), block("andesite", 3), block("diorite", 1))));
            list.add(new Palette("Old ruin", List.of(block("stone_bricks", 5), block("mossy_stone_bricks", 3), block("cracked_stone_bricks", 2))));
            list.add(new Palette("Wood wall", List.of(block("oak_planks", 3), block("spruce_planks", 1))));
            return;
        }
        try {
            JsonElement json = JsonParser.parseString(Files.readString(FILE));
            Palette.CODEC.listOf().parse(JsonOps.INSTANCE, json).resultOrPartial(LOG::error).ifPresent(list::addAll);
        } catch (Exception e) {
            LOG.error("Could not read {}", FILE, e);
        }
    }

    private static void write() {
        Palette.CODEC.listOf().encodeStart(JsonOps.INSTANCE, list).resultOrPartial(LOG::error).ifPresent(json -> {
            try {
                Files.writeString(FILE, GSON.toJson(json));
            } catch (Exception e) {
                LOG.error("Could not write {}", FILE, e);
            }
        });
    }

    /** Saving under a name that exists replaces that palette. */
    public static void save(String name, List<HammerSettings.Entry> mix) {
        Palette p = new Palette(name, List.copyOf(mix));
        for (int i = 0; i < all().size(); i++) {
            if (all().get(i).name().equals(name)) {
                list.set(i, p);
                write();
                return;
            }
        }
        list.addFirst(p);
        write();
    }

    public static void delete(int index) {
        all().remove(index);
        write();
    }
}
