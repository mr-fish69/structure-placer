package org.structureplacer.gen;

import java.util.*;

/**
 * An ocean monument: a stepped prismarine building with two wings, and inside it a flooded maze of rooms around a hoard
 * of gold, guarded by three elder guardians.
 */
public final class Monument {
    private static final Block ROUGH = Block.of("prismarine"), BRICKS = Block.of("prismarine_bricks"), DARK = Block.of("dark_prismarine"),
            LIGHT = Block.of("sea_lantern"), GOLD = Block.of("gold_block"), SPONGE = Block.of("wet_sponge");
    private static final int SIZE = 58, HEIGHT = 23, CELL = 8, LEVEL = 5;
    /** The number of rooms on each level. */
    private static final int[] ROOMS_X = {5, 5, 3}, ROOMS_Z = {4, 4, 2};

    private final Blocks out;
    private final Random random;
    private final int waterY;
    private Room r;

    private Monument(Blocks out, Random random, int waterY) {
        this.out = out;
        this.random = random;
        this.waterY = waterY;
    }

    public static void build(Blocks out, Terrain terrain, Random random, int x, Integer y, int z, int rotation) {
        // Minecraft assumes that monuments are lined up with the chunks, and lets guardians appear accordingly
        x = Math.floorDiv(x + 8, 16) * 16;
        z = Math.floorDiv(z + 8, 16) * 16;
        final int water = terrain.fluid(x, z), ground = terrain.averageGround(x - 29, z - 29, x + 28, z + 28);
        // The top ends up just below the water, as in Minecraft, which puts it at 39 with the sea at 62
        int bottom = (y != null) ? (y - 1) : ((water > ground) ? Math.max(water - HEIGHT, terrain.minY() + 2) : (ground + 1));
        new Monument(out, random, (water > terrain.ground(x, z)) ? water : Integer.MIN_VALUE).build(x, bottom, z, rotation);
    }

    private void build(int x, int y, int z, int rotation) {
        // Occupy x - 29 to x + 28 whichever way it is turned
        final int[] cornerX = {-29, 28, 28, -29}, cornerZ = {-29, -29, 28, 28};
        r = new Room(out, x + cornerX[rotation], y, z + cornerZ[rotation], 0, 0, rotation, SIZE, HEIGHT, SIZE);
        base();
        hall();
        wing(1);
        wing(43);
        out.floorY = y + 1;
        out.outline.add(r.box);
        out.pad(r.box, y - 1);
        out.record = "monument";
    }

    /** Water below sea level, and air above it. */
    private void hollow(int x1, int y1, int z1, int x2, int y2, int z2) {
        for (int y = y1; y <= y2; y++) {
            r.fill(x1, y, z1, x2, y, z2, (r.oy + y <= waterY) ? Block.WATER : Block.AIR);
        }
    }

    private void shell(int x1, int y1, int z1, int x2, int y2, int z2, Block wall) {
        r.fill(x1, y1, z1, x2, y2, z2, wall);
        hollow(x1 + 1, y1 + 1, z1 + 1, x2 - 1, y2 - 1, z2 - 1);
    }

    private void base() {
        for (int lx = 0; lx < SIZE; lx++) {
            for (int lz = 0; lz < SIZE; lz++) {
                boolean edge = (lx == 0) || (lz == 0) || (lx == SIZE - 1) || (lz == SIZE - 1);
                r.set(lx, 0, lz, (edge || ((lx % 4 == 1) && (lz % 4 == 1))) ? BRICKS : ROUGH);
                r.pillar(lx, -1, lz, 40, ROUGH);
            }
        }
        // Lanterns along the way to the entrance
        for (int lz = 2; lz <= 14; lz += 4) {
            r.set(24, 0, lz, LIGHT);
            r.set(33, 0, lz, LIGHT);
        }
    }

    /** A sloping roof, from the edges inwards. */
    private void roof(int x1, int z1, int x2, int z2, int y, int steps) {
        for (int s = 0; s < steps; s++) {
            r.fill(x1 + s, y + s, z1 + s, x2 - s, y + s, z2 - s, ((s & 1) == 0) ? BRICKS : ROUGH);
            for (int corner = 0; corner < 4; corner++) {
                r.set(((corner & 1) == 0) ? (x1 + s) : (x2 - s), y + s, ((corner & 2) == 0) ? (z1 + s) : (z2 - s), DARK);
            }
        }
    }

    private void hall() {
        // Three levels of rooms on top of each other; the top one is where an elder guardian lives
        for (int level = 0; level < 3; level++) {
            int[] o = origin(level);
            int w = ROOMS_X[level] * CELL, l = ROOMS_Z[level] * CELL, y = 1 + level * LEVEL;
            r.fill(o[0], y - 1, o[1], o[0] + w, y + LEVEL - 1, o[1] + l, BRICKS);
            for (int i = 0; i < ROOMS_X[level]; i++) {
                for (int j = 0; j < ROOMS_Z[level]; j++) {
                    int rx = o[0] + i * CELL, rz = o[1] + j * CELL;
                    hollow(rx + 1, y, rz + 1, rx + CELL - 1, y + LEVEL - 2, rz + CELL - 1);
                }
            }
        }
        roof(9, 17, 49, 49, 11, 2);
        int[] top = origin(2);
        roof(top[0], top[1], top[0] + 24, top[1] + 16, 16, 5);
        // The roof of the lower levels covered part of the upper one
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 2; j++) {
                hollow(top[0] + i * CELL + 1, 11, top[1] + j * CELL + 1, top[0] + i * CELL + CELL - 1, 14, top[1] + j * CELL + CELL - 1);
            }
        }
        maze();

        // The top is one large room
        hollow(top[0] + 1, 11, top[1] + 1, top[0] + 23, 14, top[1] + 15);
        for (int lx = top[0] + 4; lx <= top[0] + 20; lx += 16) {
            for (int lz = top[1] + 4; lz <= top[1] + 12; lz += 8) {
                r.fill(lx, 11, lz, lx, 14, lz, DARK);
                r.set(lx, 13, lz, LIGHT);
            }
        }
        elder(top[0] + 12, 12, top[1] + 8);

        // The front: an arcade with the entrance in the middle
        r.fill(9, 1, 14, 49, 1, 16, BRICKS);
        for (int lx = 9; lx <= 49; lx += 5) {
            r.fill(lx, 1, 14, lx, 7, 14, BRICKS);
            r.set(lx, 5, 14, LIGHT);
        }
        r.fill(9, 8, 14, 49, 8, 17, BRICKS);
        r.fill(9, 9, 15, 49, 9, 17, DARK);
        hollow(26, 1, 14, 31, 4, 17);
        r.fill(25, 1, 14, 25, 7, 14, DARK);
        r.fill(32, 1, 14, 32, 7, 14, DARK);
        r.fill(25, 6, 14, 32, 7, 14, DARK);
        r.set(28, 6, 14, LIGHT);
        r.set(29, 6, 14, LIGHT);
        // Slits of light and dark bands around the outside
        for (int lx = 9; lx <= 49; lx++) {
            r.set(lx, 5, 49, DARK);
            if (lx % 8 == 5) {
                r.set(lx, 3, 49, LIGHT);
                r.set(lx, 8, 49, LIGHT);
            }
        }
        for (int lz = 17; lz <= 49; lz++) {
            r.set(9, 5, lz, DARK);
            r.set(49, 5, lz, DARK);
            if (lz % 8 == 5) {
                r.set(9, 8, lz, LIGHT);
                r.set(49, 8, lz, LIGHT);
            }
        }
    }

    private static int[] origin(int level) {
        return (level == 2) ? new int[] {17, 25} : new int[] {9, 17};
    }

    /** Connect all of the rooms, with a few extra openings, and furnish them. */
    private void maze() {
        final int columns = 5, depth = 4, total = columns * depth * 2;
        // The four rooms in the middle of both levels are taken up by the treasure
        Set<Integer> done = new HashSet<>();
        Deque<Integer> stack = new ArrayDeque<>();
        final int start = 2;
        done.add(start);
        stack.push(start);
        int[][] steps = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        List<int[]> extra = new ArrayList<>();
        while (! stack.isEmpty()) {
            int room = stack.peek(), i = room % columns, j = (room / columns) % depth, k = room / (columns * depth);
            List<int[]> options = new ArrayList<>();
            for (int[] s: steps) {
                int ni = i + s[0], nj = j + s[1], nk = k + s[2];
                if ((ni >= 0) && (nj >= 0) && (nk >= 0) && (ni < columns) && (nj < depth) && (nk < 2)) {
                    if (! done.contains(ni + nj * columns + nk * columns * depth)) {
                        options.add(s);
                    } else {
                        extra.add(new int[] {i, j, k, s[0], s[1], s[2]});
                    }
                }
            }
            if (options.isEmpty()) {
                stack.pop();
                continue;
            }
            int[] s = options.get(random.nextInt(options.size()));
            opening(i, j, k, s);
            int next = (i + s[0]) + (j + s[1]) * columns + (k + s[2]) * columns * depth;
            done.add(next);
            stack.push(next);
        }
        Collections.shuffle(extra, random);
        for (int n = 0; (n < 14) && (n < extra.size()); n++) {
            int[] e = extra.get(n);
            opening(e[0], e[1], e[2], new int[] {e[3], e[4], e[5]});
        }
        // Up to the top
        opening(2, 1, 1, new int[] {0, 0, 1});

        List<Integer> plain = new ArrayList<>();
        for (int room = 0; room < total; room++) {
            if ((room != start) && (room != 2 + columns) && (room != 2 + columns + columns * depth)) {
                plain.add(room);
            }
        }
        Collections.shuffle(plain, random);
        treasure();
        for (int n = 0; n < plain.size(); n++) {
            int room = plain.get(n);
            int x = 9 + (room % columns) * CELL, z = 17 + ((room / columns) % depth) * CELL, y = 1 + (room / (columns * depth)) * LEVEL;
            if (n < 2) {
                // Sponges stuck to the ceiling
                for (int lx = x + 1; lx <= x + 7; lx++) {
                    for (int lz = z + 1; lz <= z + 7; lz++) {
                        boolean hole = (Math.abs(lx - x - 4) <= 1) && (Math.abs(lz - z - 4) <= 1);
                        if ((! hole) && (random.nextInt(3) != 0)) {
                            r.set(lx, y + 3, lz, SPONGE);
                        }
                    }
                }
            } else if (n % 3 == 0) {
                for (int corner = 0; corner < 4; corner++) {
                    int lx = x + 2 + (corner & 1) * 4, lz = z + 2 + (corner >> 1) * 4;
                    r.fill(lx, y, lz, lx, y + 3, lz, DARK);
                    r.set(lx, y + 2, lz, LIGHT);
                }
            } else if (n % 3 == 1) {
                r.fill(x + 1, y, z + 1, x + 1, y, z + 7, BRICKS);
                r.fill(x + 7, y, z + 1, x + 7, y, z + 7, BRICKS);
                r.set(x + 1, y + 1, z + 1, LIGHT);
                r.set(x + 7, y + 1, z + 7, LIGHT);
            }
            // Keep the passages through the walls free
        }
        for (int[] o: openings) {
            hollow(o[0], o[1], o[2], o[3], o[4], o[5]);
        }
    }

    private final List<int[]> openings = new ArrayList<>();

    private void opening(int i, int j, int k, int[] s) {
        int x = 9 + i * CELL, z = 17 + j * CELL, y = 1 + k * LEVEL;
        int[] o;
        if (s[2] != 0) {
            int floor = (s[2] > 0) ? (y + LEVEL - 1) : (y - 1);
            o = new int[] {x + 3, floor, z + 3, x + 5, floor, z + 5};
        } else if (s[0] != 0) {
            int wall = (s[0] > 0) ? (x + CELL) : x;
            o = new int[] {wall - 1, y, z + 3, wall + 1, y + 2, z + 5};
        } else {
            int wall = (s[1] > 0) ? (z + CELL) : z;
            o = new int[] {x + 3, y, wall - 1, x + 5, y + 2, wall + 1};
        }
        openings.add(o);
        hollow(o[0], o[1], o[2], o[3], o[4], o[5]);
    }

    /** Eight blocks of gold inside a casing of dark prismarine, in a room of two storeys. */
    private void treasure() {
        int x = 9 + 2 * CELL, z = 17 + CELL;
        hollow(x + 1, 5, z + 1, x + 7, 5, z + 7);
        r.fill(x + 2, 3, z + 2, x + 5, 6, z + 5, DARK);
        r.fill(x + 3, 4, z + 3, x + 4, 5, z + 4, GOLD);
        for (int corner = 0; corner < 4; corner++) {
            int lx = x + 2 + (corner & 1) * 3, lz = z + 2 + (corner >> 1) * 3;
            r.fill(lx, 1, lz, lx, 9, lz, DARK);
            r.set(lx, 2, lz, LIGHT);
            r.set(lx, 7, lz, LIGHT);
        }
    }

    private void wing(int x) {
        // Each wing is a single tall room, open towards the front
        shell(x, 0, 1, x + 13, 9, 24, BRICKS);
        r.fill(x, 5, 1, x + 13, 5, 1, DARK);
        roof(x, 1, x + 13, 24, 9, 4);
        hollow(x + 1, 9, 2, x + 12, 9, 23);
        r.fill(x + 1, 0, 2, x + 12, 0, 23, ROUGH);
        hollow(x + 5, 1, 1, x + 8, 4, 1);
        for (int lz = 5; lz <= 20; lz += 5) {
            r.fill(x + 2, 1, lz, x + 2, 9, lz, DARK);
            r.fill(x + 11, 1, lz, x + 11, 9, lz, DARK);
            r.set(x + 2, 4, lz, LIGHT);
            r.set(x + 11, 4, lz, LIGHT);
        }
        elder(x + 6, 3, 14);
    }

    private void elder(int x, int y, int z) {
        r.mob(x, y, z, Nbt.map("id", "minecraft:elder_guardian", "PersistenceRequired", (byte) 1));
    }
}
