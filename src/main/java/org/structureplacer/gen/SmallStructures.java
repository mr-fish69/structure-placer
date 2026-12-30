package org.structureplacer.gen;

import java.util.Random;

/** The smaller structures which Minecraft does not have templates for. */
public final class SmallStructures {
    private static final Block COBBLE = Block.of("cobblestone"), MOSSY = Block.of("mossy_cobblestone"), SANDSTONE = Block.of("sandstone"),
            CUT = Block.of("cut_sandstone"), CHISELED = Block.of("chiseled_sandstone"), ORANGE = Block.of("orange_terracotta"), BLUE = Block.of("blue_terracotta");

    private SmallStructures() {
    }

    private static Block stairs(String material, String facing) {
        return Block.of(material + "_stairs", "facing", facing, "half", "bottom", "shape", "straight", "waterlogged", "false");
    }

    private static Block slab(String material) {
        return Block.of(material + "_slab", "type", "bottom", "waterlogged", "false");
    }

    public static void dungeon(Blocks out, Random random, int x, int y, int z, int rotation) {
        int halfX = 2 + random.nextInt(2), halfZ = 2 + random.nextInt(2);
        Room r = Room.centred(out, x, y - 1, z, rotation, halfX * 2 + 3, 6, halfZ * 2 + 3);
        for (int lx = 0; lx < r.w; lx++) {
            for (int lz = 0; lz < r.l; lz++) {
                boolean wall = (lx == 0) || (lz == 0) || (lx == r.w - 1) || (lz == r.l - 1);
                r.set(lx, 0, lz, (random.nextInt(4) != 0) ? MOSSY : COBBLE);
                for (int ly = 1; ly <= 4; ly++) {
                    if (wall) {
                        // Leave holes where a cave touches the wall, so that the dungeon can be found
                        r.set(lx, ly, lz, COBBLE, Blocks.IF_SOLID);
                    } else {
                        r.set(lx, ly, lz, Block.CAVE_AIR);
                    }
                }
                r.set(lx, 5, lz, COBBLE, Blocks.IF_SOLID);
            }
        }
        String[] mobs = {"skeleton", "zombie", "zombie", "spider"};
        r.set(halfX + 1, 1, halfZ + 1, Block.of("spawner"), Nbt.spawner(mobs[random.nextInt(4)]));
        r.chest(1, 1, 2 + random.nextInt(r.l - 4), "east", "simple_dungeon");
        if (random.nextInt(3) != 0) {
            r.chest(2 + random.nextInt(r.w - 4), 1, r.l - 2, "north", "simple_dungeon");
        }
        out.floorY = y;
        out.outline.add(r.box);
    }

    public static void buriedTreasure(Blocks out, int x, int y, int z, int rotation) {
        Room r = Room.centred(out, x, y, z, rotation, 1, 1, 1);
        r.chest(0, 0, 0, "north", "buried_treasure");
        out.floorY = y;
        out.outline.add(new Box(x - 1, y, z - 1, x + 1, y, z + 1));
    }

    public static void desertWell(Blocks out, Random random, int x, int ground, int z, int rotation) {
        Room r = Room.centred(out, x, ground - 2, z, rotation, 5, 8, 5);
        r.fill(0, 0, 0, 4, 2, 4, SANDSTONE);
        r.set(2, 2, 2, Block.WATER);
        r.set(1, 2, 2, Block.WATER);
        r.set(3, 2, 2, Block.WATER);
        r.set(2, 2, 1, Block.WATER);
        r.set(2, 2, 3, Block.WATER);
        r.fill(1, 1, 1, 3, 1, 3, Block.of("sand"));
        for (int i = 0; i < 2; i++) {
            r.set(1 + random.nextInt(3), 1 - i, 1 + random.nextInt(3), Block.of("suspicious_sand", "dusted", "0"),
                    Nbt.map("id", "minecraft:brushable_block", "LootTable", "minecraft:archaeology/desert_well"));
        }
        for (int i = 0; i < 5; i++) {
            Block rim = (i == 2) ? slab("sandstone") : SANDSTONE;
            r.set(i, 3, 0, rim);
            r.set(i, 3, 4, rim);
            r.set(0, 3, i, rim);
            r.set(4, 3, i, rim);
        }
        for (int lx = 1; lx <= 3; lx += 2) {
            for (int lz = 1; lz <= 3; lz += 2) {
                r.fill(lx, 3, lz, lx, 5, lz, SANDSTONE);
            }
        }
        r.fill(1, 6, 1, 3, 6, 3, slab("sandstone"));
        r.set(2, 6, 2, SANDSTONE);
        out.floorY = ground;
        out.pad(r.box, ground);
        out.outline.add(r.box);
    }

    public static void swampHut(Blocks out, int x, int surface, int z, int rotation) {
        Block planks = Block.of("spruce_planks"), log = Block.of("oak_log", "axis", "y"),
                fence = Block.of("oak_fence", "north", "false", "south", "false", "east", "false", "west", "false", "waterlogged", "false");
        Room r = Room.centred(out, x, surface + 1, z, rotation, 7, 7, 9);
        r.fill(1, 1, 1, 5, 1, 7, planks);
        r.fill(1, 2, 2, 5, 4, 7, planks);
        r.fill(2, 2, 3, 4, 3, 6, Block.AIR);
        r.fill(1, 4, 1, 5, 4, 7, planks);
        r.fill(2, 1, 0, 4, 1, 0, planks);
        r.fill(3, 2, 2, 3, 3, 2, Block.AIR);
        // Windows
        r.set(2, 3, 2, fence);
        r.set(1, 3, 5, Block.of("potted_red_mushroom"));
        r.set(5, 3, 4, Block.AIR);
        r.set(5, 3, 5, Block.AIR);
        r.set(1, 2, 1, fence);
        r.set(5, 2, 1, fence);
        r.set(3, 2, 6, Block.of("crafting_table"));
        r.set(4, 2, 6, Block.of("cauldron"));
        // The roof overhangs on all sides
        for (int lx = 0; lx <= 6; lx++) {
            r.set(lx, 4, 0, stairs("spruce", "south"));
            r.set(lx, 4, 8, stairs("spruce", "north"));
        }
        for (int lz = 1; lz <= 7; lz++) {
            r.set(0, 4, lz, stairs("spruce", "east"));
            r.set(6, 4, lz, stairs("spruce", "west"));
        }
        for (int lx = 1; lx <= 5; lx += 4) {
            for (int lz = 2; lz <= 7; lz += 5) {
                r.fill(lx, 0, lz, lx, 3, lz, log);
                r.pillar(lx, -1, lz, 40, log);
            }
        }
        r.mob(3, 2, 4, Nbt.map("id", "minecraft:witch", "PersistenceRequired", (byte) 1));
        r.mob(2, 2, 5, Nbt.map("id", "minecraft:cat", "PersistenceRequired", (byte) 1, "variant", "minecraft:all_black"));
        out.connect();
        out.floorY = surface + 3;
        out.outline.add(r.box);
    }

    public static void desertPyramid(Blocks out, Random random, int x, int ground, int z, int rotation) {
        // Local y 0 is the floor
        Room r = Room.centred(out, x, ground, z, rotation, 21, 15, 21);
        r.fill(0, -4, 0, 20, 0, 20, SANDSTONE);
        for (int y = 1; y <= 9; y++) {
            r.fill(y, y, y, 20 - y, y, 20 - y, SANDSTONE);
            if (y < 9) {
                r.fill(y + 1, y, y + 1, 19 - y, y, 19 - y, Block.AIR);
            }
        }
        // The hall, with pillars and a second floor along the edges
        for (int lx = 8; lx <= 12; lx += 4) {
            for (int lz = 8; lz <= 12; lz += 4) {
                r.fill(lx, 1, lz, lx, 5, lz, CUT);
                r.set(lx, 3, lz, CHISELED);
            }
        }
        // Two towers at the front
        for (int tx = 0; tx <= 16; tx += 16) {
            r.fill(tx, 1, 0, tx + 4, 9, 4, SANDSTONE);
            r.fill(tx + 1, 1, 1, tx + 3, 8, 3, Block.AIR);
            r.fill(tx + 1, 5, 1, tx + 3, 5, 3, SANDSTONE);
            r.fill(tx + 1, 10, 1, tx + 3, 10, 3, SANDSTONE);
            r.set(tx + 2, 10, 0, stairs("sandstone", "south"));
            r.set(tx + 2, 10, 4, stairs("sandstone", "north"));
            r.set(tx, 10, 2, stairs("sandstone", "east"));
            r.set(tx + 4, 10, 2, stairs("sandstone", "west"));
            // The symbol on the front
            r.fill(tx + 1, 2, 0, tx + 3, 8, 0, CUT);
            r.set(tx + 2, 2, 0, ORANGE);
            r.set(tx + 1, 3, 0, ORANGE);
            r.set(tx + 3, 3, 0, ORANGE);
            r.set(tx + 2, 4, 0, CHISELED);
            r.set(tx + 1, 5, 0, ORANGE);
            r.set(tx + 3, 5, 0, ORANGE);
            r.set(tx + 2, 6, 0, ORANGE);
            r.set(tx + 2, 8, 0, ORANGE);
            // A ladder up, and a doorway into the hall
            int ladderX = (tx == 0) ? 1 : 19;
            for (int y = 1; y <= 5; y++) {
                r.set(ladderX, y, 3, Block.of("ladder", "facing", "north", "waterlogged", "false"));
            }
            int doorX = (tx == 0) ? 4 : 16;
            r.fill(Math.min(doorX, (tx == 0) ? 5 : 15), 1, 2, Math.max(doorX, (tx == 0) ? 5 : 15), 2, 2, Block.AIR);
        }
        // The entrance between the towers
        r.fill(5, 1, 0, 15, 4, 4, Block.AIR);
        r.fill(5, 1, 0, 7, 4, 1, SANDSTONE);
        r.fill(13, 1, 0, 15, 4, 1, SANDSTONE);
        r.fill(5, 5, 0, 15, 5, 5, SANDSTONE);
        r.fill(8, 4, 0, 12, 4, 1, CUT);
        r.set(10, 4, 0, CHISELED);
        r.set(10, 5, 0, ORANGE);
        r.fill(8, 1, 5, 12, 3, 6, Block.AIR);
        r.fill(5, 1, 2, 5, 2, 2, Block.AIR);
        r.fill(15, 1, 2, 15, 2, 2, Block.AIR);
        // The floor pattern which gives away the secret
        for (int[] p: new int[][] {{10, 7}, {10, 8}, {9, 9}, {11, 9}, {8, 10}, {12, 10}, {7, 10}, {13, 10}, {9, 11}, {11, 11}, {10, 12}, {10, 13}}) {
            r.set(p[0], 0, p[1], ORANGE);
        }
        r.set(10, 0, 10, BLUE);
        // The treasure chamber
        r.fill(8, -14, 8, 12, -1, 12, CUT);
        r.fill(8, -11, 8, 12, -11, 12, CHISELED);
        r.fill(9, -11, 9, 11, -1, 11, Block.AIR);
        r.fill(9, -13, 9, 11, -13, 11, Block.of("tnt", "unstable", "false"));
        r.set(10, -11, 10, Block.of("stone_pressure_plate", "powered", "false"));
        r.fill(10, -11, 8, 10, -10, 8, Block.AIR);
        r.fill(10, -11, 12, 10, -10, 12, Block.AIR);
        r.fill(8, -11, 10, 8, -10, 10, Block.AIR);
        r.fill(12, -11, 10, 12, -10, 10, Block.AIR);
        r.fill(10, -12, 7, 10, -9, 7, CUT);
        r.fill(10, -12, 13, 10, -9, 13, CUT);
        r.fill(7, -12, 10, 7, -9, 10, CUT);
        r.fill(13, -12, 10, 13, -9, 10, CUT);
        r.chest(10, -11, 8, "south", "desert_pyramid");
        r.chest(10, -11, 12, "north", "desert_pyramid");
        r.chest(8, -11, 10, "east", "desert_pyramid");
        r.chest(12, -11, 10, "west", "desert_pyramid");
        // The buried room for archaeologists
        r.fill(13, -5, 13, 18, -1, 18, SANDSTONE);
        r.fill(14, -4, 14, 17, -1, 17, Block.of("sand"));
        for (int i = 0; i < 7; i++) {
            r.set(14 + random.nextInt(4), -4 + random.nextInt(3), 14 + random.nextInt(4), Block.of("suspicious_sand", "dusted", "0"),
                    Nbt.map("id", "minecraft:brushable_block", "LootTable", "minecraft:archaeology/desert_pyramid"));
        }
        out.floorY = ground + 1;
        out.pad(new Box(r.box.x1, ground, r.box.z1, r.box.x2, ground + 11, r.box.z2), ground);
        out.outline.add(r.box);
    }

    public static void jungleTemple(Blocks out, Random random, int x, int ground, int z, int rotation) {
        // Local y 0 is the ground floor, and the cellar floor is at -4
        Room r = Room.centred(out, x, ground, z, rotation, 12, 10, 15);
        cobble(r, random, 0, -5, 0, 11, 3, 14);
        r.fill(1, 1, 1, 10, 3, 13, Block.AIR);
        cobble(r, random, 0, 4, 0, 11, 4, 14);
        cobble(r, random, 2, 5, 2, 9, 8, 12);
        r.fill(3, 5, 3, 8, 7, 11, Block.AIR);
        cobble(r, random, 3, 9, 3, 8, 9, 11);
        // Battlements and windows
        for (int lx = 0; lx <= 11; lx += 11) {
            for (int lz = 0; lz <= 14; lz += 14) {
                cobble(r, random, lx, 5, lz, lx, 5, lz);
            }
        }
        for (int lz = 3; lz <= 11; lz += 4) {
            r.set(0, 2, lz, Block.AIR);
            r.set(11, 2, lz, Block.AIR);
            r.set(2, 6, lz, Block.AIR);
            r.set(9, 6, lz, Block.AIR);
        }
        // The entrance, with steps
        r.fill(5, 1, 0, 6, 2, 0, Block.AIR);
        // Stairs up to the first floor along the left wall, and a doorway onto the terrace
        for (int i = 0; i < 4; i++) {
            cobble(r, random, 1, 1, 3 + i, 2, Math.max(1, i), 3 + i);
            r.fill(1, 1 + i, 3 + i, 2, 1 + i, 3 + i, stairs("cobblestone", "south"));
        }
        r.fill(1, 4, 4, 2, 4, 5, Block.AIR);
        r.fill(2, 5, 7, 2, 6, 7, Block.AIR);
        // Stairs down into the cellar along the right wall
        for (int i = 0; i < 4; i++) {
            r.fill(9, -i, 4 + i, 10, 2, 4 + i, Block.AIR);
            r.fill(9, -i, 4 + i, 10, -i, 4 + i, stairs("cobblestone", "north"));
        }
        // The cellar: a trapped corridor towards the chest
        r.fill(9, -3, 8, 10, -1, 12, Block.AIR);
        r.fill(1, -3, 10, 8, -2, 12, Block.AIR);
        r.fill(1, -3, 2, 3, -2, 9, Block.AIR);
        trap(r, 6, 10, true);
        trap(r, 1, 6, false);
        r.chest(2, -3, 1, "south", "jungle_temple");
        r.set(2, -2, 1, Block.AIR);
        // A second chest, bricked up in the wall
        r.fill(5, -3, 5, 7, -2, 7, Block.AIR);
        r.set(4, -3, 6, Block.of("chiseled_stone_bricks"));
        r.set(4, -2, 6, Block.of("chiseled_stone_bricks"));
        r.chest(7, -3, 6, "west", "jungle_temple");
        for (int i = 0; i < 26; i++) {
            int side = random.nextInt(2), lz = random.nextInt(15), ly = 1 + random.nextInt(3);
            r.set((side == 0) ? -1 : 12, ly, lz, Block.of("vine", "east", Boolean.toString(side == 0), "west", Boolean.toString(side == 1),
                    "north", "false", "south", "false", "up", "false"), Blocks.IF_OPEN);
        }
        out.floorY = ground + 1;
        out.pad(new Box(r.box.x1, ground, r.box.z1, r.box.x2, ground + 9, r.box.z2), ground);
        out.outline.add(r.box);
    }

    private static void cobble(Room r, Random random, int x1, int y1, int z1, int x2, int y2, int z2) {
        for (int y = y1; y <= y2; y++) {
            for (int z = z1; z <= z2; z++) {
                for (int x = x1; x <= x2; x++) {
                    r.set(x, y, z, (random.nextInt(5) < 2) ? COBBLE : MOSSY);
                }
            }
        }
    }

    /** A tripwire across a three block wide corridor, which sets off a dispenser above one of its hooks. */
    private static void trap(Room r, int lx, int lz, boolean alongZ) {
        int dx = alongZ ? 0 : 1, dz = alongZ ? 1 : 0;
        String near = alongZ ? "south" : "east", far = alongZ ? "north" : "west";
        Block hook = Block.of("tripwire_hook", "attached", "true", "powered", "false");
        r.set(lx, -3, lz, hook.with("facing", near));
        r.set(lx + dx, -3, lz + dz, Block.of("tripwire", "attached", "true", "disarmed", "false", "powered", "false",
                "north", Boolean.toString(alongZ), "south", Boolean.toString(alongZ), "east", Boolean.toString(! alongZ), "west", Boolean.toString(! alongZ)));
        r.set(lx + 2 * dx, -3, lz + 2 * dz, hook.with("facing", far));
        r.set(lx - dx, -2, lz - dz, Block.of("dispenser", "facing", near, "triggered", "false"),
                Nbt.map("id", "minecraft:dispenser", "LootTable", "minecraft:chests/jungle_temple_dispenser"));
    }
}
