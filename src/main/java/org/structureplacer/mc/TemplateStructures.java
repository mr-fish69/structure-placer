package org.structureplacer.mc;

import org.structureplacer.gen.*;

import java.util.*;

/** Structures which consist of one or a few of Minecraft's templates, without jigsaw connections. */
public final class TemplateStructures {
    private TemplateStructures() {
    }

    private static String pick(List<String> ids, Random random) {
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("No structure templates found");
        }
        return ids.get(random.nextInt(ids.size()));
    }

    /** The position at which a template has to be placed for its middle to be at x,z. */
    private static int[] centre(Template template, int x, int z, int rotation) {
        return new int[] {x - Template.rotX(template.sizeX / 2, template.sizeZ / 2, rotation), z - Template.rotZ(template.sizeX / 2, template.sizeZ / 2, rotation)};
    }

    private static void chest(Blocks out, int x, int y, int z, String loot) {
        Block there = out.get(x, y, z);
        Block chest = ((there != null) && there.is("chest")) ? there : Block.of("chest", "facing", "north", "type", "single", "waterlogged", "false");
        out.set(x, y, z, chest, Nbt.lootChest(loot));
    }

    private static Map<String, Object> rot(double integrity) {
        Map<String, Object> processor = new HashMap<>();
        processor.put("processor_type", "minecraft:block_rot");
        processor.put("integrity", integrity);
        return processor;
    }

    public static void shipwreck(Blocks out, MinecraftFiles files, Terrain terrain, Random random, int x, Integer y, int z, int rotation) {
        boolean beached = terrain.fluid(x, z) <= terrain.ground(x, z);
        // Upside down wrecks are only found under water
        Template template = files.template(pick(files.templates("shipwreck", beached ? "(with_mast|rightsideup|sideways).*" : ".*"), random));
        int[] pos = centre(template, x, z, rotation);
        Box box = template.box(pos[0], 0, pos[1], rotation);
        int bottom = (y != null) ? y : (beached
                ? (terrain.lowestGround(box.x1, box.z1, box.x2, box.z2) + 1 - template.sizeY / 4 - random.nextInt(2))
                : (terrain.averageGround(box.x1, box.z1, box.x2, box.z2) + 1));
        TemplatePlacer.place(out, files, template, pos[0], bottom, pos[1], rotation, null, true, null, terrain, random, (name, mx, my, mz) -> {
            if (name.endsWith("_chest")) {
                chest(out, mx, my - 1, mz, "shipwreck_" + name.substring(0, name.length() - 6));
            }
        });
        out.keepWater = true;
        out.floorY = bottom;
        out.outline.add(box.moved(0, bottom, 0));
    }

    public static void igloo(Blocks out, MinecraftFiles files, Terrain terrain, Random random, int x, Integer y, int z, int rotation) {
        Template top = files.template("igloo/top"), middle = files.template("igloo/middle"), bottom = files.template("igloo/bottom");
        int[] pos = centre(top, x, z, rotation);
        Box box = top.box(pos[0], 0, pos[1], rotation);
        int floor = (y != null) ? y : terrain.averageGround(box.x1, box.z1, box.x2, box.z2);
        if (random.nextBoolean()) {
            // The laboratory, at the bottom of a ladder
            int depth = 4 + random.nextInt(8);
            if (floor - 3 - 3 * depth > terrain.minY() + 2) {
                part(out, files, bottom, pos, 0, floor - 3 - 3 * depth, -2, rotation, terrain, random);
                for (int i = 0; i < depth - 1; i++) {
                    part(out, files, middle, pos, 2, floor - 3 - 3 * i, 4, rotation, terrain, random);
                }
            }
            part(out, files, top, pos, 0, floor, 0, rotation, terrain, random);
        } else {
            part(out, files, top, pos, 0, floor, 0, rotation, terrain, random);
            // Without a laboratory there is no trapdoor either
            out.set(pos[0] + Template.rotX(3, 5, rotation), floor, pos[1] + Template.rotZ(3, 5, rotation), Block.of("snow_block"));
        }
        out.floorY = floor + 1;
        out.pad(new Box(box.x1, floor, box.z1, box.x2, floor + 4, box.z2), floor);
        out.outline.add(box.moved(0, floor, 0));
    }

    private static void part(Blocks out, MinecraftFiles files, Template template, int[] pos, int dx, int y, int dz, int rotation, Terrain terrain, Random random) {
        TemplatePlacer.place(out, files, template, pos[0] + Template.rotX(dx, dz, rotation), y, pos[1] + Template.rotZ(dx, dz, rotation), rotation,
                null, false, null, terrain, random, (name, mx, my, mz) -> {
                    if (name.equals("chest")) {
                        chest(out, mx, my - 1, mz, "igloo_chest");
                    }
                });
    }

    public static void oceanRuin(Blocks out, MinecraftFiles files, Terrain terrain, Random random, int x, Integer y, int z, int rotation, boolean warm) {
        boolean big = random.nextInt(10) < 4;
        out.floorY = ruin(out, files, terrain, random, x, y, z, rotation, warm, big);
        if (big) {
            // Smaller ruins scattered around it
            int count = 3 + random.nextInt(4);
            for (int i = 0; i < count; i++) {
                double angle = (i + random.nextDouble() * 0.6) * 2 * Math.PI / count, distance = 16 + random.nextInt(8);
                int rx = x + (int) Math.round(Math.cos(angle) * distance), rz = z + (int) Math.round(Math.sin(angle) * distance);
                ruin(out, files, terrain, random, rx, y, rz, random.nextInt(4), warm, false);
            }
        }
        out.keepWater = true;
    }

    private static int ruin(Blocks out, MinecraftFiles files, Terrain terrain, Random random, int x, Integer y, int z, int rotation, boolean warm, boolean big) {
        String prefix = "underwater_ruin/" + (big ? "big_" : "");
        List<String> ids = new ArrayList<>();
        List<Double> integrities = new ArrayList<>();
        if (warm) {
            ids.add(pick(files.templates("underwater_ruin", (big ? "big_" : "") + "warm_\\d+"), random));
            integrities.add(big ? 0.9 : 0.8);
        } else {
            // Cold ruins are three layers of differently aged bricks on top of each other
            String brick = pick(files.templates("underwater_ruin", (big ? "big_" : "") + "brick_\\d+"), random);
            String number = brick.substring(brick.lastIndexOf('_'));
            ids.addAll(Arrays.asList(brick, prefix + "cracked" + number, prefix + "mossy" + number));
            integrities.addAll(Arrays.asList(big ? 0.9 : 0.8, 0.7, 0.5));
        }
        Template first = files.template(ids.get(0));
        int[] pos = centre(first, x, z, rotation);
        Box box = first.box(pos[0], 0, pos[1], rotation);
        int bottom = (y != null) ? y : (terrain.averageGround(box.x1, box.z1, box.x2, box.z2) + 1);
        for (int i = 0; i < ids.size(); i++) {
            final boolean last = i == ids.size() - 1;
            TemplatePlacer.place(out, files, files.template(ids.get(i)), pos[0], bottom, pos[1], rotation, Collections.singletonList(rot(integrities.get(i))),
                    true, null, terrain, random, (name, mx, my, mz) -> {
                        if (! last) {
                            return;
                        } else if (name.equals("chest")) {
                            chest(out, mx, my, mz, big ? "underwater_ruin_big" : "underwater_ruin_small");
                        } else if (name.equals("drowned")) {
                            out.mob(mx + 0.5, my, mz + 0.5, Nbt.map("id", "minecraft:drowned", "PersistenceRequired", (byte) 1));
                        }
                    });
        }
        out.outline.add(box.moved(0, bottom, 0));
        return bottom;
    }

    public static void ruinedPortal(Blocks out, MinecraftFiles files, Terrain terrain, Random random, int x, Integer y, int z, int rotation, boolean nether) {
        Template template = files.template(pick(files.templates("ruined_portal", (random.nextInt(20) == 0) ? "giant_portal_\\d+" : "portal_\\d+"), random));
        int[] pos = centre(template, x, z, rotation);
        Box box = template.box(pos[0], 0, pos[1], rotation);
        int bottom = (y != null) ? y : terrain.lowestGround(box.x1, box.z1, box.x2, box.z2);
        boolean buried = bottom + template.sizeY < terrain.ground(x, z);
        Blocks part = new Blocks();
        // Scorch the ground around it
        int cx = (box.x1 + box.x2) / 2, cz = (box.z1 + box.z2) / 2, size = Math.max(box.x2 - box.x1, box.z2 - box.z1) / 2;
        Block netherrack = Block.of("netherrack"), magma = Block.of("magma_block");
        for (int dx = -size - 7; dx <= size + 7; dx++) {
            for (int dz = -size - 7; dz <= size + 7; dz++) {
                double distance = Math.max(0, Math.sqrt(dx * dx + dz * dz) - size);
                if (random.nextDouble() < 0.95 - distance / 7.5) {
                    int gx = cx + dx, gz = cz + dz, gy = buried ? bottom : terrain.ground(gx, gz);
                    if (Math.abs(gy - bottom) <= 4) {
                        out.set(gx, gy, gz, (random.nextDouble() < 0.07) ? magma : netherrack, Blocks.IF_SOLID);
                        if (random.nextInt(3) == 0) {
                            out.set(gx, gy - 1, gz, netherrack, Blocks.IF_SOLID);
                        }
                    }
                }
            }
        }
        TemplatePlacer.place(part, files, template, pos[0], bottom, pos[1], rotation, null, ! buried, null, terrain, random, null);
        for (Blocks.Section s: part.sections.values()) {
            for (int i = 0; i < 4096; i++) {
                Block b = s.blocks[i];
                if (b == null) {
                    continue;
                }
                double roll = random.nextDouble();
                if (b.is("gold_block") && (roll < 0.3)) {
                    b = Block.AIR;
                } else if ((b.is("lava") && (roll < 0.2)) || (b.is("netherrack") && (roll < 0.07))) {
                    b = magma;
                } else if (nether && b.name.contains("stone_brick")) {
                    b = Block.of(b.name.replace("mossy_", "").replace("chiseled_stone_bricks", "chiseled_polished_blackstone")
                            .replace("cracked_stone_brick", "cracked_polished_blackstone_brick").replace(":stone_brick", ":polished_blackstone_brick"), b.properties);
                } else if (nether && (b.is("stone") || b.is("stone_slab"))) {
                    b = Block.of(b.name.replace("stone", "polished_blackstone"), b.properties);
                } else if (b.is("stone_bricks") || b.is("stone") || b.is("chiseled_stone_bricks")) {
                    b = (roll < 0.25) ? Block.of("cracked_stone_bricks") : ((roll < 0.4) ? Block.of("mossy_stone_bricks") : b);
                } else if (b.is("obsidian") && (roll < 0.15)) {
                    b = Block.of("crying_obsidian");
                }
                int bx = (s.x << 4) | (i & 15), bz = (s.z << 4) | ((i >> 4) & 15), by = (s.y << 4) | (i >> 8);
                Map<String, org.jnbt.Tag> nbt = part.blockEntities.get(Blocks.key(bx, by, bz));
                if (nbt != null) {
                    out.set(bx, by, bz, b, nbt);
                } else {
                    out.set(bx, by, bz, b);
                }
            }
        }
        out.keepWater = true;
        out.floorY = bottom + 1;
        out.outline.add(box.moved(0, bottom, 0));
    }

    public static void netherFossil(Blocks out, MinecraftFiles files, Terrain terrain, Random random, int x, Integer y, int z, int rotation) {
        Template template = files.template(pick(files.templates("nether_fossils", ".*"), random));
        int[] pos = centre(template, x, z, rotation);
        int bottom = (y != null) ? y : (terrain.ground(x, z) + 1);
        TemplatePlacer.place(out, files, template, pos[0], bottom, pos[1], rotation, null, true, null, terrain, random, null);
        out.floorY = bottom;
        out.outline.add(template.box(pos[0], bottom, pos[1], rotation));
    }
}
