package com.example;

import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.phys.AABB;

public class SeedOres implements ClientModInitializer {
    private static final int RADIUS = 4; // chunks
    private static final int BLUE = 0xFF33EEFF, BROWN = 0xFFFF8833;

    private Long seed;
    private HolderLookup.Provider registries;
    private List<FeatureSorter.StepFeatureData> overworld, nether;

    /** Height range and attempt chance of one vanilla ore feature. */
    private interface Height { int pick(WorldgenRandom r); }

    @Override
    public void onInitializeClient() {
        // "!seed 12345" sets the seed, "!seed off" clears it. Never sent to the server.
        ClientSendMessageEvents.ALLOW_CHAT.register(msg -> {
            if (!msg.startsWith("!seed ")) return true;
            String s = msg.substring(6).trim();
            if (s.equals("off")) {
                seed = null;
            } else {
                try { seed = Long.parseLong(s); }
                catch (NumberFormatException e) { seed = (long) s.hashCode(); }
            }
            Minecraft.getInstance().player.sendSystemMessage(
                    Component.literal(seed == null ? "Seed ores off" : "Seed ores using " + seed));
            return false;
        });
        ClientTickEvents.END_CLIENT_TICK.register(this::draw);
    }

    private void draw(Minecraft mc) {
        if (seed == null || mc.player == null || mc.level == null) return;
        boolean inNether = mc.level.dimension() == Level.NETHER;
        if (!inNether && mc.level.dimension() != Level.OVERWORLD) return;
        if (registries == null) load();

        int cx = mc.player.getBlockX() >> 4, cz = mc.player.getBlockZ() >> 4;
        try (var ignored = mc.collectPerTickGizmos()) {
            for (int x = cx - RADIUS; x <= cx + RADIUS; x++) {
                for (int z = cz - RADIUS; z <= cz + RADIUS; z++) {
                    if (inNether) {
                        // Ancient debris: one attempt each per chunk, exact blocks (last number = vein size)
                        mark(nether, "ore_ancient_debris_large", x, z, 1,
                                r -> 8 + r.nextInt(9) + r.nextInt(9), BROWN, 3);
                        mark(nether, "ore_debris_small", x, z, 1,
                                r -> 8 + r.nextInt(112), BROWN, 2);
                    } else {
                        // Diamonds: first attempt of each of the four features
                        Height triangle = r -> -144 + r.nextInt(81) + r.nextInt(81);
                        mark(overworld, "ore_diamond", x, z, 1, triangle, BLUE, 0);
                        mark(overworld, "ore_diamond_medium", x, z, 1,
                                r -> -64 + r.nextInt(61), BLUE, 0);
                        mark(overworld, "ore_diamond_large", x, z, 9, triangle, BLUE, 0);
                        mark(overworld, "ore_diamond_buried", x, z, 1, triangle, BLUE, 0);
                    }
                }
            }
        }
    }

    /** Replays the game's own random numbers to find where a vein starts. */
    private void mark(List<FeatureSorter.StepFeatureData> steps, String name,
                      int chunkX, int chunkZ, int rarity, Height height, int color, int scatteredSize) {
        var key = ResourceKey.create(Registries.PLACED_FEATURE, Identifier.withDefaultNamespace(name));
        var feature = registries.lookupOrThrow(Registries.PLACED_FEATURE).getOrThrow(key).value();
        for (int step = 0; step < steps.size(); step++) {
            int index = steps.get(step).features().indexOf(feature);
            if (index < 0) continue;

            var r = new WorldgenRandom(new XoroshiroRandomSource(0L));
            long decoration = r.setDecorationSeed(seed, chunkX << 4, chunkZ << 4);
            r.setFeatureSeed(decoration, index, step);
            if (rarity > 1 && r.nextFloat() >= 1.0F / rarity) return;

            int x = (chunkX << 4) + r.nextInt(16);
            int z = (chunkZ << 4) + r.nextInt(16);
            int y = height.pick(r);
            if (y < -64) return; // below the world

            if (scatteredSize > 0) {
                // Same steps as the game's scattered_ore feature; it can roll zero blocks
                int count = r.nextInt(scatteredSize + 1);
                for (int i = 0; i < count; i++) {
                    int bx = x + offset(r, i);
                    int by = y + offset(r, i);
                    int bz = z + offset(r, i);
                    Gizmos.cuboid(new AABB(bx, by, bz, bx + 1, by + 1, bz + 1),
                            GizmoStyle.stroke(color, 2.0F)).setAlwaysOnTop();
                }
                return;
            }

            // Veins spread a little around their start point
            Gizmos.cuboid(new AABB(x - 1, y - 2, z - 1, x + 2, y + 2, z + 2),
                    GizmoStyle.stroke(color, 2.0F)).setAlwaysOnTop();
            return;
        }
    }

    private static int offset(WorldgenRandom r, int spread) {
        return Math.round((r.nextFloat() - r.nextFloat()) * spread);
    }

    private void load() {
        registries = VanillaRegistries.createWorldLookup();
        overworld = sort(MultiNoiseBiomeSourceParameterList.Preset.OVERWORLD);
        nether = sort(MultiNoiseBiomeSourceParameterList.Preset.NETHER);
    }

    private List<FeatureSorter.StepFeatureData> sort(MultiNoiseBiomeSourceParameterList.Preset preset) {
        var biomes = registries.lookupOrThrow(Registries.BIOME);
        return FeatureSorter.buildFeaturesPerStep(
                preset.usedBiomes().map(biomes::getOrThrow).toList(),
                biome -> biome.value().getGenerationSettings().features(), true);
    }
}
