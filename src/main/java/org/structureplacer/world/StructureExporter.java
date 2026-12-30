package org.structureplacer.world;

import org.jnbt.CompoundTag;
import org.jnbt.Tag;
import org.pepsoft.minecraft.Chunk;
import org.pepsoft.minecraft.Entity;
import org.pepsoft.minecraft.Material;
import org.pepsoft.minecraft.TileEntity;
import org.pepsoft.worldpainter.Dimension;
import org.pepsoft.worldpainter.Platform;
import org.pepsoft.worldpainter.exporting.AbstractLayerExporter;
import org.pepsoft.worldpainter.exporting.Fixup;
import org.pepsoft.worldpainter.exporting.MinecraftWorld;
import org.pepsoft.worldpainter.exporting.SecondPassLayerExporter;
import org.pepsoft.worldpainter.layers.Layer;
import org.pepsoft.worldpainter.layers.exporters.ExporterSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.structureplacer.Structure;
import org.structureplacer.StructureType;
import org.structureplacer.gen.*;

import java.awt.Rectangle;
import java.util.*;
import java.util.function.Function;

/**
 * Exports structures. Every region generates each structure which overlaps it in full, which always gives the same
 * result, and then only copies its own part of it.
 */
public final class StructureExporter extends AbstractLayerExporter<Layer> implements SecondPassLayerExporter {
    private static final int CAVERN_REACH = 12;
    private static final Logger logger = LoggerFactory.getLogger(StructureExporter.class);

    private final Function<Rectangle, List<Placement>> placements;
    /** Whether to show a structure up in the air, for the preview in the layer settings. */
    private final boolean preview;
    private final Map<Block, Material> materials = new IdentityHashMap<>();

    /**
     * @param placements Provides the structures of which the location is inside an area. It may return more than that.
     */
    public StructureExporter(Dimension dimension, Platform platform, ExporterSettings settings, Layer layer,
                             Function<Rectangle, List<Placement>> placements, boolean preview) {
        super(dimension, platform, settings, layer);
        this.placements = placements;
        this.preview = preview;
    }

    @Override
    public Set<Stage> getStages() {
        return Collections.singleton(Stage.ADD_FEATURES);
    }

    @Override
    public List<Fixup> addFeatures(Rectangle area, Rectangle exportedArea, MinecraftWorld world) {
        if (! platform.capabilities.contains(Platform.Capability.NAME_BASED)) {
            Problems.report("Structures can only be exported to Minecraft 1.15 or later, so none have been placed.");
            return null;
        }
        Rectangle reach = new Rectangle(area.x - Placement.REACH, area.y - Placement.REACH, area.width + 2 * Placement.REACH, area.height + 2 * Placement.REACH);
        for (Placement placement: placements.apply(reach)) {
            Structure type = placement.getType();
            if (type == null) {
                continue;
            }
            if ((! reach.contains(placement.x, placement.z)) && ((! type.isAvailable()) || (! isNear(placement, type.getReach(), area)))) {
                continue;
            }
            if (! type.isAvailable()) {
                Problems.report("The structure \"" + type + "\" has not been placed. " + type.getProblem() + " Then export again.");
                continue;
            }
            if ((type.getReach() > Placement.REACH) && (! (layer instanceof PlacedStructuresLayer))) {
                Problems.report("The structure \"" + type + "\" is too large for a layer of random structures. Place it with the Structures tool instead.");
                continue;
            }
            try {
                Blocks blocks;
                if (preview) {
                    blocks = generatePreview(placement);
                } else {
                    blocks = placement.generate(dimension);
                }
                place(blocks, placement, area, exportedArea, world);
            } catch (TooShallowException e) {
                logger.warn("Left out {} at {},{}: {}", type, placement.x, placement.z, e.getMessage());
                Problems.report("Some structures (such as \"" + type + "\") have been left out, because the ground is not deep enough for them everywhere. "
                        + "Raise the land, or give the map a lower minimum height.");
            } catch (RuntimeException e) {
                logger.error("Could not place {} at {},{}", type, placement.x, placement.z, e);
                Problems.report("The structure \"" + type + "\" at " + placement.x + ", " + placement.z + " could not be placed (" + e.getMessage() + ").");
            }
        }
        return null;
    }

    private static boolean isNear(Placement placement, int reach, Rectangle area) {
        return (placement.x >= area.x - reach) && (placement.x < area.x + area.width + reach) && (placement.z >= area.y - reach) && (placement.z < area.y + area.height + reach);
    }

    private Blocks generatePreview(Placement placement) {
        final Terrain real = new DimensionTerrain(dimension, placement.x, placement.z);
        final boolean underground = placement.getType().getGroup() == StructureType.Group.UNDERGROUND;
        // Pretend that the land is higher than it is, so that the inside is on show above ground
        final Terrain terrain = underground ? new Terrain() {
            @Override public int ground(int x, int z) { return real.maxY() + 60; }
            @Override public int fluid(int x, int z) { return Integer.MIN_VALUE; }
            @Override public int minY() { return real.minY(); }
            @Override public int maxY() { return real.maxY(); }
        } : real;
        return placement.getType().generate(terrain, placement.x, underground ? (real.surface(placement.x, placement.z) + 12) : null, placement.z,
                placement.rotation, placement.seed, null, null, false);
    }

    private void place(Blocks blocks, Placement placement, Rectangle area, Rectangle exportedArea, MinecraftWorld world) {
        final Terrain terrain = new DimensionTerrain(dimension, placement.x, placement.z);
        if (! preview) {
            if (! blocks.caverns.isEmpty()) {
                hollowOut(blocks.caverns, terrain, area, world, placement.seed);
            }
            level(blocks.pads, terrain, area, world);
        }

        final Map<Long, Block> placed = new HashMap<>();
        for (Blocks.Section section: blocks.sections.values()) {
            final int baseX = section.x << 4, baseY = section.y << 4, baseZ = section.z << 4;
            if ((! area.contains(baseX, baseZ)) || (! isChunkThere(world, section.x, section.z)) || (baseY > maxZ) || (baseY + 15 < minZ)) {
                continue;
            }
            for (int i = 0; i < 4096; i++) {
                Block block = section.blocks[i];
                int x = baseX | (i & 15), z = baseZ | ((i >> 4) & 15), y = baseY | (i >> 8);
                if ((block == null) || (y < minZ) || (y > maxZ)) {
                    continue;
                }
                Material existing = world.getMaterialAt(x, z, y);
                if (existing.isNamed("minecraft:bedrock") || (preview && block.isAir())) {
                    continue;
                }
                byte mode = section.modes[i];
                if ((! preview) && (mode != Blocks.ALWAYS) && ((mode == Blocks.IF_SOLID) != isSolid(existing))) {
                    continue;
                }
                if ((blocks.keepWater || blocks.waterlog) && existing.containsWater()) {
                    if (block.isAir()) {
                        if (blocks.keepWater) {
                            continue;
                        }
                    } else if (block.properties.containsKey("waterlogged")) {
                        block = block.with("waterlogged", "true");
                    }
                }
                if (existing.tileEntity) {
                    removeTileEntity(world, x, y, z);
                }
                world.setMaterialAt(x, z, y, material(block));
                if (! blocks.blockEntities.isEmpty()) {
                    placed.put(Blocks.key(x, y, z), block);
                }
            }
        }
        if (preview) {
            return;
        }
        if (placement.getType().getGroup() == StructureType.Group.UNDERGROUND) {
            plug(blocks, area, world);
        }
        for (Map.Entry<Long, Map<String, Tag>> entry: blocks.blockEntities.entrySet()) {
            if (placed.containsKey(entry.getKey())) {
                long key = entry.getKey();
                world.addTileEntity(Blocks.keyX(key), Blocks.keyZ(key), Blocks.keyY(key), TileEntity.fromNBT(new CompoundTag("", new HashMap<>(entry.getValue()))));
            }
        }
        for (Blocks.Pillar pillar: blocks.pillars) {
            if (area.contains(pillar.x, pillar.z) && isChunkThere(world, pillar.x >> 4, pillar.z >> 4)) {
                int bottom = pillar.y;
                while ((bottom >= minZ) && (pillar.y - bottom < pillar.maxLength) && (! isSolid(world.getMaterialAt(pillar.x, pillar.z, bottom)))) {
                    bottom--;
                }
                if ((bottom >= minZ) && (pillar.y - bottom < pillar.maxLength)) {
                    for (int y = pillar.y; y > bottom; y--) {
                        world.setMaterialAt(pillar.x, pillar.z, y, material(pillar.block));
                    }
                }
            }
        }
        if (blocks.record != null) {
            Box first = blocks.outline.get(0);
            boolean monument = blocks.record.equals("monument");
            // Monuments are lined up with the chunks, so the middle of the building is the location which counts
            StructureRecords.write(blocks.record, blocks.outline, monument ? (first.x1 + 29) : placement.x, monument ? (first.z1 + 29) : placement.z, area, world);
        }
        for (Blocks.Mob mob: blocks.mobs) {
            if (exportedArea.contains((int) Math.floor(mob.x), (int) Math.floor(mob.z)) && (mob.y >= minZ) && (mob.y <= maxZ)) {
                world.addEntity(mob.x, mob.z, mob.y, Entity.fromNBT(new CompoundTag("", new HashMap<>(mob.nbt))));
            }
        }
    }

    private static boolean isChunkThere(MinecraftWorld world, int chunkX, int chunkZ) {
        return world.isChunkPresent(chunkX, chunkZ);
    }

    private static boolean isSolid(Material material) {
        return ! (material.air || material.insubstantial || material.vegetation || material.isNamedOneOf("minecraft:water", "minecraft:lava"));
    }

    private static boolean isFluid(Material material) {
        return material.isNamedOneOf("minecraft:water", "minecraft:lava");
    }

    /** Plug springs next to the open spaces of an underground structure, so that it does not get flooded. */
    private void plug(Blocks blocks, Rectangle area, MinecraftWorld world) {
        final Material stone = Material.get("minecraft:stone"), deepslate = Material.get("minecraft:deepslate", "axis", "y");
        final int[][] neighbours = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (Blocks.Section section: blocks.sections.values()) {
            for (int i = 0; i < 4096; i++) {
                if ((section.blocks[i] == null) || (! section.blocks[i].is("cave_air"))) {
                    continue;
                }
                for (int[] n: neighbours) {
                    int x = (section.x << 4 | (i & 15)) + n[0], z = (section.z << 4 | ((i >> 4) & 15)) + n[2], y = (section.y << 4 | (i >> 8)) + n[1];
                    if (area.contains(x, z) && (y >= minZ) && (y <= maxZ) && isChunkThere(world, x >> 4, z >> 4)
                            && ((blocks.get(x, y, z) == null) || (n[1] == -1)) && isFluid(world.getMaterialAt(x, z, y)) && (! isOwnFluid(blocks.get(x, y, z)))) {
                        world.setMaterialAt(x, z, y, (y < 0) ? deepslate : stone);
                    }
                }
            }
        }
    }

    private static boolean isOwnFluid(Block block) {
        return (block != null) && (block.is("water") || block.is("lava"));
    }

    private static void removeTileEntity(MinecraftWorld world, int x, int y, int z) {
        Chunk chunk = world.getChunkForEditing(x >> 4, z >> 4);
        if (chunk != null) {
            chunk.getTileEntities().removeIf(t -> (t.getX() == x) && (t.getY() == y) && (t.getZ() == z));
        }
    }

    private Material material(Block block) {
        return materials.computeIfAbsent(block, b -> {
            Map<String, String> properties = new HashMap<>(b.properties);
            if (b.is("mossy_stone_brick_stairs")) {
                // WorldPainter thinks these are plants of two blocks high, and removes them for missing the other half
                if ("top".equals(properties.get("half"))) {
                    return Material.get("minecraft:mossy_cobblestone_stairs", properties);
                }
                // Minecraft assumes the bottom half if there is no property
                properties.remove("half");
            }
            return Material.get(b.name, properties);
        });
    }

    /** Bring the land level with the buildings standing on it, keeping its surface material and any plants or snow. */
    private void level(List<Blocks.Pad> pads, Terrain terrain, Rectangle area, MinecraftWorld world) {
        if (pads.isEmpty()) {
            return;
        }
        Terrain levelled = new LevelledTerrain(terrain, pads);
        Box bounds = null;
        for (Blocks.Pad pad: pads) {
            bounds = (bounds == null) ? pad.box : bounds.union(pad.box);
        }
        int x1 = Math.max(area.x, bounds.x1 - LevelledTerrain.REACH), x2 = Math.min(area.x + area.width - 1, bounds.x2 + LevelledTerrain.REACH);
        int z1 = Math.max(area.y, bounds.z1 - LevelledTerrain.REACH), z2 = Math.min(area.y + area.height - 1, bounds.z2 + LevelledTerrain.REACH);
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                if (! isChunkThere(world, x >> 4, z >> 4)) {
                    continue;
                }
                int top = -1000;
                for (Blocks.Pad pad: pads) {
                    if (pad.box.distance(x, z) == 0) {
                        top = Math.max(top, pad.box.y2);
                    }
                }
                final boolean inside = top > -1000;
                final int before = terrain.ground(x, z), after = Math.max(minZ, Math.min(maxZ, levelled.ground(x, z))), fluid = terrain.fluid(x, z);
                if (after != before) {
                    Material surface = world.getMaterialAt(x, z, before);
                    if (! isSolid(surface)) {
                        continue;
                    }
                    Material below = world.getMaterialAt(x, z, Math.max(before - 1, minZ));
                    if (! isSolid(below)) {
                        below = surface;
                    }
                    Material cover = (before + 1 <= maxZ) ? world.getMaterialAt(x, z, before + 1) : Material.AIR;
                    boolean keepCover = (! inside) && (! cover.air) && (! isSolid(cover)) && (! cover.watery) && (! cover.treeRelated)
                            && (cover.getProperty("half") == null) && (! cover.isNamedOneOf("minecraft:water", "minecraft:lava"));
                    if (after > before) {
                        for (int y = before; y < after; y++) {
                            world.setMaterialAt(x, z, y, below);
                        }
                    } else {
                        for (int y = after + 1; y <= before; y++) {
                            world.setMaterialAt(x, z, y, (y <= fluid) ? Material.WATER : Material.AIR);
                        }
                    }
                    world.setMaterialAt(x, z, after, surface);
                    // Remove what was growing on it, including the upper halves of tall plants
                    for (int y = Math.min(before, after) + 1; y <= Math.min(maxZ, Math.max(before, after) + 2); y++) {
                        if (world.getMaterialAt(x, z, y).vegetation || ((y == before + 1) && (y > after) && (! cover.watery) && (! isSolid(cover)) && (y > fluid))) {
                            world.setMaterialAt(x, z, y, (y <= fluid) ? Material.WATER : Material.AIR);
                        }
                    }
                    if (keepCover && (after + 1 <= maxZ) && (after + 1 > fluid)) {
                        world.setMaterialAt(x, z, after + 1, cover);
                    }
                }
                if (inside) {
                    for (int y = Math.max(after, fluid) + 1; y <= Math.min(top, maxZ); y++) {
                        if (! world.getMaterialAt(x, z, y).air) {
                            world.setMaterialAt(x, z, y, Material.AIR);
                        }
                    }
                }
            }
        }
    }

    /** Hollow out one large cavern around the pieces of an ancient city. */
    private void hollowOut(List<Box> pieces, Terrain terrain, Rectangle area, MinecraftWorld world, long seed) {
        final Material air = Material.get("minecraft:cave_air"), deepslate = Material.get("minecraft:deepslate", "axis", "y"), sculk = Material.get("minecraft:sculk");
        Box bounds = pieces.get(0);
        for (Box piece: pieces) {
            bounds = bounds.union(piece);
        }
        final int margin = CAVERN_REACH + 5;
        int x1 = Math.max(area.x, bounds.x1 - margin), x2 = Math.min(area.x + area.width - 1, bounds.x2 + margin);
        int z1 = Math.max(area.y, bounds.z1 - margin), z2 = Math.min(area.y + area.height - 1, bounds.z2 + margin);
        final int sealFrom = Math.max(minZ, bounds.y1 - 3), sealTo = Math.min(maxZ, bounds.y2 + 40);
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                if (! isChunkThere(world, x >> 4, z >> 4)) {
                    continue;
                }
                double noise = noise(x, z, 11, seed), fine = noise(x, z, 5, seed + 1);
                int bottom = Integer.MAX_VALUE, top = Integer.MIN_VALUE;
                boolean inside = false;
                for (Box piece: pieces) {
                    double distance = piece.distance(x, z) + noise * 3;
                    if (distance < CAVERN_REACH) {
                        double f = Math.max(0, distance) / CAVERN_REACH;
                        double profile = Math.sqrt(1 - f * f);
                        bottom = Math.min(bottom, piece.y1 + (int) Math.round(f * f * 5));
                        top = Math.max(top, piece.y1 + (int) Math.round(profile * (22 + noise * 9 + fine * 3)));
                        inside |= piece.distance(x, z) == 0;
                    }
                }
                top = Math.min(top, Math.min(maxZ, terrain.ground(x, z) - 8));
                bottom = Math.max(bottom, minZ + 1);
                // Plug any springs in the walls and ceiling, which would otherwise pour lava over the city
                for (int y = sealFrom; y <= Math.min(sealTo, terrain.ground(x, z) - 4); y++) {
                    if (((y < bottom) || (y > top)) && isFluid(world.getMaterialAt(x, z, y))) {
                        world.setMaterialAt(x, z, y, deepslate);
                    }
                }
                if (top <= bottom) {
                    continue;
                }
                for (int y = bottom; y <= top; y++) {
                    world.setMaterialAt(x, z, y, air);
                }
                if ((! isSolid(world.getMaterialAt(x, z, bottom - 1))) || inside) {
                    world.setMaterialAt(x, z, bottom - 1, deepslate);
                }
                if (noise(x, z, 7, seed + 2) + fine * 0.5 > 0.2) {
                    world.setMaterialAt(x, z, bottom - 1, sculk);
                }
            }
        }
    }

    /** Smooth noise between -1 and 1. */
    private static double noise(int x, int z, int scale, long seed) {
        int cx = Math.floorDiv(x, scale), cz = Math.floorDiv(z, scale);
        double fx = Math.floorMod(x, scale) / (double) scale, fz = Math.floorMod(z, scale) / (double) scale;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = hash(cx, cz, seed) * (1 - fx) + hash(cx + 1, cz, seed) * fx, b = hash(cx, cz + 1, seed) * (1 - fx) + hash(cx + 1, cz + 1, seed) * fx;
        return a * (1 - fz) + b * fz;
    }

    private static double hash(int x, int z, long seed) {
        return (RandomStructuresSettings.mix(seed, x, z) >>> 11) / (double) (1L << 52) - 1;
    }
}
