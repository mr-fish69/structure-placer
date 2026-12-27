package org.structureplacer.gen;

import java.util.*;

/** An abandoned mineshaft: a dirt room with a maze of supported tunnels, crossings and stairs around it. */
public final class Mineshaft {
    private static final int REACH = 80, MAX_DEPTH = 8;
    private static final Block RAIL = Block.of("rail", "shape", "north_south", "waterlogged", "false"), COBWEB = Block.of("cobweb");

    private enum Kind { CORRIDOR, CROSSING, STAIRS }

    private static final class Piece {
        Kind kind;
        Room room;
        int depth, sections;
        boolean rails, spiders, tall;
    }

    private final Blocks out;
    private final Terrain terrain;
    private final Random random;
    private final Block planks, fence, log, slab;
    private final List<Piece> pieces = new ArrayList<>();
    private final Deque<Piece> open = new ArrayDeque<>();
    private Box start, limits;
    private int maxPieces;

    private Mineshaft(Blocks out, Terrain terrain, Random random, boolean mesa) {
        this.out = out;
        this.terrain = terrain;
        this.random = random;
        String wood = mesa ? "dark_oak" : "oak";
        planks = Block.of(wood + "_planks");
        fence = Block.of(wood + "_fence", "north", "false", "south", "false", "east", "false", "west", "false", "waterlogged", "false");
        log = Block.of(wood + "_log", "axis", "y");
        slab = Block.of(wood + "_slab", "type", "bottom", "waterlogged", "false");
    }

    public static void build(Blocks out, Terrain terrain, Random random, int x, int y, int z, boolean mesa) {
        new Mineshaft(out, terrain, random, mesa).build(x, y, z);
    }

    private void build(int x, int y, int z) {
        final int halfX = 4 + random.nextInt(2), halfZ = 4 + random.nextInt(2), height = 5 + random.nextInt(3);
        start = new Box(x - halfX, y - 1, z - halfZ, x + halfX, y + height, z + halfZ);
        limits = new Box(x - REACH, Math.max(terrain.minY() + 6, y - 30), z - REACH, x + REACH, y + 25, z + REACH);
        maxPieces = 90 + random.nextInt(90);
        out.floorY = y;
        out.outline.add(start);
        // Tunnels leave the starting room on every side
        for (int side = 0; side < 4; side++) {
            boolean alongX = (side & 1) == 1;
            int half = alongX ? halfZ : halfX;
            for (int offset = -half + 2; offset <= half - 2; offset += 5) {
                int across = offset + random.nextInt(2);
                int px = alongX ? ((side == 1) ? (start.x1 - 1) : (start.x2 + 1)) : (x + across);
                int pz = alongX ? (z + across) : ((side == 0) ? (start.z2 + 1) : (start.z1 - 1));
                for (int attempt = 0; attempt < 4; attempt++) {
                    if (tryPiece(px, y + (random.nextInt(3) == 0 ? 1 : 0), pz, side, 0)) {
                        break;
                    }
                }
            }
        }
        while (! open.isEmpty()) {
            extend(open.removeFirst());
        }

        for (int bx = start.x1; bx <= start.x2; bx++) {
            for (int bz = start.z1; bz <= start.z2; bz++) {
                out.set(bx, y - 1, bz, Block.of("dirt"), Blocks.IF_SOLID);
                for (int by = y; by <= start.y2; by++) {
                    // Round off the ceiling
                    double dx = (bx - x) / (halfX + 0.5), dz = (bz - z) / (halfZ + 0.5), dy = (by - y - 2) / (height - 1.5);
                    if ((by < y + 3) || (dx * dx + dz * dz + dy * dy < 1.15)) {
                        out.set(bx, by, bz, Block.CAVE_AIR);
                    }
                }
            }
        }
        for (Piece piece: pieces) {
            out.outline.add(piece.room.box);
            switch (piece.kind) {
                case CORRIDOR: corridor(piece); break;
                case CROSSING: crossing(piece); break;
                case STAIRS: stairs(piece); break;
            }
        }
        out.connect();
    }

    private boolean tryPiece(int x, int y, int z, int rotation, int depth) {
        if ((depth > MAX_DEPTH) || (pieces.size() >= maxPieces)) {
            return false;
        }
        Piece piece = new Piece();
        piece.depth = depth;
        int roll = random.nextInt(100);
        if ((roll >= 80) && (depth > 0)) {
            piece.kind = Kind.CROSSING;
            piece.tall = random.nextInt(4) == 0;
            piece.room = new Room(out, x, y, z, 2, 0, rotation, 5, piece.tall ? 7 : 3, 5);
        } else if ((roll >= 68) && (depth > 0)) {
            piece.kind = Kind.STAIRS;
            // Down more often than up, by five blocks. The entrance is at the top or the bottom respectively
            piece.tall = random.nextInt(3) == 0;
            piece.room = new Room(out, x, y, z, 1, piece.tall ? 0 : 5, rotation, 3, 8, 9);
        } else {
            piece.kind = Kind.CORRIDOR;
            piece.sections = 2 + random.nextInt(3);
            piece.rails = random.nextInt(3) == 0;
            piece.spiders = (! piece.rails) && (random.nextInt(23) == 0);
            while (true) {
                piece.room = new Room(out, x, y, z, 1, 0, rotation, 3, 3, piece.sections * 5);
                if (fits(piece.room.box)) {
                    break;
                } else if (--piece.sections == 0) {
                    return false;
                }
            }
        }
        if (! fits(piece.room.box)) {
            return false;
        }
        pieces.add(piece);
        open.add(piece);
        return true;
    }

    private boolean fits(Box box) {
        if ((! limits.contains(box)) || start.intersects(box)) {
            return false;
        }
        for (Piece other: pieces) {
            if (other.room.box.intersects(box)) {
                return false;
            }
        }
        // Stay underground, with a few blocks between the tunnel and lakes, the sea or the open air
        return box.y2 + 4 <= terrain.lowestGround(box.x1 - 1, box.z1 - 1, box.x2 + 1, box.z2 + 1);
    }

    private void extend(Piece piece) {
        Room r = piece.room;
        int depth = piece.depth + 1;
        switch (piece.kind) {
            case CORRIDOR:
                branch(r, 1, random.nextInt(4) == 0 ? 1 : 0, r.l, 0, depth);
                if (piece.depth < 5) {
                    for (int s = 0; s < piece.sections; s++) {
                        int roll = random.nextInt(5);
                        if (roll == 0) {
                            branch(r, -1, 0, s * 5 + 2 + (s & 1), 1, depth);
                        } else if (roll == 1) {
                            branch(r, 3, 0, s * 5 + 2 + (s & 1), 3, depth);
                        }
                    }
                }
                break;
            case CROSSING:
                for (int level = 0; level <= (piece.tall ? 4 : 0); level += 4) {
                    branch(r, 2, level, 5, 0, depth);
                    branch(r, -1, level, 2, 1, depth);
                    branch(r, 5, level, 2, 3, depth);
                }
                break;
            case STAIRS:
                branch(r, 1, piece.tall ? 5 : 0, 9, 0, depth);
                break;
        }
    }

    private void branch(Room r, int lx, int ly, int lz, int turn, int depth) {
        for (int attempt = 0; attempt < 3; attempt++) {
            if (tryPiece(r.x(lx, lz), r.oy + ly, r.z(lx, lz), r.rotation + turn, depth)) {
                return;
            }
        }
    }

    private void bridge(Room r, int x1, int z1, int x2, int z2, int y) {
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                r.set(x, y, z, planks, Blocks.IF_OPEN);
            }
        }
    }

    private void corridor(Piece piece) {
        Room r = piece.room;
        r.fill(0, 0, 0, 2, 2, r.l - 1, Block.CAVE_AIR);
        bridge(r, 0, 0, 2, r.l - 1, -1);
        if (piece.spiders) {
            for (int z = 0; z < r.l; z++) {
                for (int x = 0; x < 3; x++) {
                    for (int y = 0; y < 2; y++) {
                        if (Room.chance(random, 0.55)) {
                            r.set(x, y, z, COBWEB);
                        }
                    }
                }
            }
            r.set(1, 0, 2 + random.nextInt(r.l - 3), Block.of("spawner"), Nbt.spawner("cave_spider"));
        }
        for (int s = 0; s < piece.sections; s++) {
            int z = s * 5 + 2;
            r.set(0, 0, z, fence);
            r.set(0, 1, z, fence);
            r.set(2, 0, z, fence);
            r.set(2, 1, z, fence);
            r.pillar(0, -2, z, 24, log);
            r.pillar(2, -2, z, 24, log);
            r.set(0, 2, z, planks);
            r.set(2, 2, z, planks);
            if (random.nextInt(4) != 0) {
                r.set(1, 2, z, planks);
                if (Room.chance(random, 0.08)) {
                    r.set(1, 2, z - 1, Block.of("wall_torch", "facing", "north"));
                }
                if (Room.chance(random, 0.08)) {
                    r.set(1, 2, z + 1, Block.of("wall_torch", "facing", "south"));
                }
            }
            for (int distance = 1; distance <= 2; distance++) {
                for (int side = -1; side <= 1; side += 2) {
                    for (int x = 0; x <= 2; x += 2) {
                        if (Room.chance(random, 0.15 - distance * 0.05)) {
                            r.set(x, 2, z + side * distance, COBWEB);
                        }
                    }
                }
            }
        }
        if (piece.rails) {
            for (int z = 0; z < r.l; z++) {
                if (Room.chance(random, 0.75)) {
                    r.set(1, 0, z, RAIL);
                }
            }
        }
        if (Room.chance(random, 0.02 + 0.02 * piece.sections)) {
            int x = random.nextBoolean() ? 0 : 2, z = random.nextInt(piece.sections) * 5 + (random.nextBoolean() ? 0 : 4);
            r.set(x, 0, z, RAIL);
            r.mob(x, 0.0625, z, Nbt.map("id", "minecraft:chest_minecart", "LootTable", "minecraft:chests/abandoned_mineshaft"));
        }
    }

    private void crossing(Piece piece) {
        Room r = piece.room;
        for (int level = 0; level <= (piece.tall ? 4 : 0); level += 4) {
            r.fill(1, level, 0, 3, level + 2, 4, Block.CAVE_AIR);
            r.fill(0, level, 1, 4, level + 2, 3, Block.CAVE_AIR);
        }
        if (piece.tall) {
            r.fill(1, 3, 1, 3, 3, 3, Block.CAVE_AIR);
        }
        for (int x = 1; x <= 3; x += 2) {
            for (int z = 1; z <= 3; z += 2) {
                r.fill(x, 0, z, x, r.h - 1, z, planks);
            }
        }
        bridge(r, 0, 0, 4, 4, -1);
    }

    private void stairs(Piece piece) {
        Room r = piece.room;
        for (int z = 0; z < 9; z++) {
            // Two blocks level at either end, and five steps in between
            int step = Math.max(0, Math.min(5, z - 1));
            int y = piece.tall ? step : (5 - step);
            r.fill(0, y, z, 2, y + 2, z, Block.CAVE_AIR);
            bridge(r, 0, z, 2, z, y - 1);
            if (piece.tall ? ((z >= 1) && (step < 5)) : ((step > 0) && (step <= 5) && (z <= 6))) {
                if (random.nextInt(4) != 0) {
                    r.set(1, y, z, slab);
                }
            }
        }
    }
}
