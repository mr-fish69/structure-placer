package org.structureplacer.gen;

import java.util.*;

/** A stronghold: a maze of stone brick corridors, cells and libraries, always including one end portal. */
public final class Stronghold {
    private static final int REACH = 108;

    private enum Kind {
        // width, height, length, entrance x, entrance y, weight, maximum count, minimum depth
        START(5, 11, 5, 2, 6, 0, 0, 0),
        CORRIDOR(5, 5, 7, 2, 1, 35, 99, 0),
        TURN_LEFT(5, 5, 5, 2, 1, 15, 99, 0),
        TURN_RIGHT(5, 5, 5, 2, 1, 15, 99, 0),
        PRISON(9, 5, 11, 2, 1, 6, 5, 1),
        CROSSING(11, 7, 11, 5, 1, 16, 6, 1),
        STAIRS(5, 11, 8, 2, 7, 6, 5, 1),
        CHEST(5, 5, 7, 2, 1, 6, 4, 1),
        LIBRARY(14, 11, 15, 4, 1, 12, 2, 4),
        PORTAL(11, 8, 16, 5, 1, 25, 1, 5);

        final int w, h, l, ex, ey, weight, max, minDepth;

        Kind(int w, int h, int l, int ex, int ey, int weight, int max, int minDepth) {
            this.w = w;
            this.h = h;
            this.l = l;
            this.ex = ex;
            this.ey = ey;
            this.weight = weight;
            this.max = max;
            this.minDepth = minDepth;
        }
    }

    private static final class Piece {
        Kind kind;
        Room room;
        int depth;
        final List<int[]> exits = new ArrayList<>();
    }

    private static final Block STONE = Block.of("stone_bricks"), MOSSY = Block.of("mossy_stone_bricks"), CRACKED = Block.of("cracked_stone_bricks"),
            INFESTED = Block.of("infested_stone_bricks"), PLANKS = Block.of("oak_planks"), SHELF = Block.of("bookshelf"),
            BARS = Block.of("iron_bars", "north", "false", "south", "false", "east", "false", "west", "false", "waterlogged", "false"),
            FENCE = Block.of("oak_fence", "north", "false", "south", "false", "east", "false", "west", "false", "waterlogged", "false");

    private final Blocks out;
    private final Terrain terrain;
    private final Random random;
    private final List<Piece> pieces = new ArrayList<>();
    private final Map<Kind, Integer> counts = new EnumMap<>(Kind.class);
    private Box limits;

    private Stronghold(Blocks out, Terrain terrain, Random random) {
        this.out = out;
        this.terrain = terrain;
        this.random = random;
    }

    public static void build(Blocks out, Terrain terrain, Random random, int x, int y, int z, int rotation) {
        Stronghold best = null;
        for (int attempt = 0; attempt < 60; attempt++) {
            Stronghold candidate = new Stronghold(out, terrain, new Random(random.nextLong()));
            candidate.layOut(x, y, z, rotation, attempt);
            boolean portal = candidate.counts.containsKey(Kind.PORTAL);
            if ((best == null) || (portal && ((! best.counts.containsKey(Kind.PORTAL)) || (candidate.pieces.size() > best.pieces.size())))) {
                best = candidate;
            }
            if (portal && ((candidate.pieces.size() >= 30) || (attempt >= 40))) {
                break;
            }
        }
        out.floorY = y;
        for (Piece piece: best.pieces) {
            out.outline.add(piece.room.box);
            best.construct(piece);
        }
        out.connect();
    }

    private void layOut(int x, int y, int z, int rotation, int attempt) {
        limits = new Box(x - REACH, Math.max(terrain.minY() + 6, y - 40), z - REACH, x + REACH, y + 25, z + REACH);
        Piece start = new Piece();
        start.kind = Kind.START;
        // The centre of the bottom of the spiral staircase goes at the requested location
        start.room = Room.centred(out, x, y - 1, z, rotation, 5, 11, 5);
        pieces.add(start);
        exit(start, 2, 1, 4, 0);
        for (int i = 0; (i < pieces.size()) && (pieces.size() < 90); i++) {
            Piece piece = pieces.get(i);
            switch (piece.kind) {
                case CORRIDOR:
                    exit(piece, 2, 1, 6, 0);
                    if (random.nextInt(2) == 0) {
                        exit(piece, 0, 1, 3, 1);
                    }
                    if (random.nextInt(2) == 0) {
                        exit(piece, 4, 1, 3, 3);
                    }
                    break;
                case TURN_LEFT: exit(piece, 4, 1, 2, 3); break;
                case TURN_RIGHT: exit(piece, 0, 1, 2, 1); break;
                case PRISON: exit(piece, 2, 1, 10, 0); break;
                case CHEST: exit(piece, 2, 1, 6, 0); break;
                case STAIRS: exit(piece, 2, 1, 7, 0); break;
                case CROSSING:
                    exit(piece, 5, 1, 10, 0);
                    exit(piece, 0, 1, 5, 1);
                    exit(piece, 10, 1, 5, 3);
                    break;
                default: break;
            }
        }
    }

    /** Try to attach a room to an exit, given by the bottom centre of its doorway in the wall. */
    private void exit(Piece from, int lx, int ly, int lz, int turn) {
        int depth = from.depth + 1, outX = lx + ((turn == 1) ? -1 : ((turn == 3) ? 1 : 0)), outZ = lz + ((turn == 0) ? 1 : 0);
        int x = from.room.x(outX, outZ), y = from.room.oy + ly, z = from.room.z(outX, outZ), rotation = from.room.rotation + turn;
        if (depth > 40) {
            return;
        }
        for (int attempt = 0; attempt < 6; attempt++) {
            Kind kind = pick(depth);
            Room room = new Room(out, x, y, z, kind.ex, kind.ey, rotation, kind.w, kind.h, kind.l);
            if (fits(room.box)) {
                Piece piece = new Piece();
                piece.kind = kind;
                piece.room = room;
                piece.depth = depth;
                pieces.add(piece);
                counts.merge(kind, 1, Integer::sum);
                from.exits.add(new int[] {lx, ly, lz, turn});
                return;
            }
        }
    }

    private Kind pick(int depth) {
        int total = 0;
        for (Kind kind: Kind.values()) {
            total += available(kind, depth) ? kind.weight : 0;
        }
        int roll = random.nextInt(total);
        for (Kind kind: Kind.values()) {
            if (available(kind, depth) && ((roll -= kind.weight) < 0)) {
                return kind;
            }
        }
        return Kind.CORRIDOR;
    }

    private boolean available(Kind kind, int depth) {
        return (kind.weight > 0) && (depth >= kind.minDepth) && (counts.getOrDefault(kind, 0) < kind.max);
    }

    private boolean fits(Box box) {
        if (! limits.contains(box)) {
            return false;
        }
        for (Piece other: pieces) {
            if (other.room.box.intersects(box)) {
                return false;
            }
        }
        return box.y2 + 3 <= terrain.lowestGround(box.x1, box.z1, box.x2, box.z2);
    }

    private Block brick() {
        double roll = random.nextDouble();
        return (roll < 0.2) ? CRACKED : ((roll < 0.5) ? MOSSY : ((roll < 0.55) ? INFESTED : STONE));
    }

    private void bricks(Room r, int x1, int y1, int z1, int x2, int y2, int z2) {
        for (int y = y1; y <= y2; y++) {
            for (int z = z1; z <= z2; z++) {
                for (int x = x1; x <= x2; x++) {
                    r.set(x, y, z, brick());
                }
            }
        }
    }

    private static Block stairs(String material, String facing) {
        return Block.of(material + "_stairs", "facing", facing, "half", "bottom", "shape", "straight", "waterlogged", "false");
    }

    private static Block slab(String material, String type) {
        return Block.of(material + "_slab", "type", type, "waterlogged", "false");
    }

    private static Block torch(String facing) {
        return Block.of("wall_torch", "facing", facing);
    }

    private void construct(Piece piece) {
        Room r = piece.room;
        bricks(r, 0, 0, 0, r.w - 1, r.h - 1, r.l - 1);
        r.fill(1, 1, 1, r.w - 2, r.h - 2, r.l - 2, Block.CAVE_AIR);
        for (int[] exit: piece.exits) {
            boolean side = (exit[3] & 1) == 1;
            for (int a = -1; a <= 1; a++) {
                r.fill(exit[0] + (side ? 0 : a), exit[1], exit[2] + (side ? a : 0), exit[0] + (side ? 0 : a), exit[1] + 2, exit[2] + (side ? a : 0), Block.CAVE_AIR);
            }
        }
        switch (piece.kind) {
            case START: spiral(r); break;
            case CORRIDOR:
                if (Room.chance(random, 0.4)) {
                    r.set(1, 3, 1, torch("east"));
                }
                if (Room.chance(random, 0.4)) {
                    r.set(3, 3, 5, torch("west"));
                }
                break;
            case PRISON: prison(r); break;
            case CROSSING: crossing(r); break;
            case STAIRS: stairs(r); break;
            case CHEST:
                r.fill(3, 1, 2, 3, 1, 4, STONE);
                r.set(3, 1, 1, slab("stone_brick", "bottom"));
                r.set(3, 1, 5, slab("stone_brick", "bottom"));
                r.set(3, 2, 2, slab("stone_brick", "bottom"));
                r.set(3, 2, 4, slab("stone_brick", "bottom"));
                r.chest(3, 2, 3, "west", "stronghold_corridor");
                break;
            case LIBRARY: library(r); break;
            case PORTAL: portal(r); break;
            default: break;
        }
        if (piece.kind != Kind.START) {
            door(r, piece.kind.ex, piece.kind.ey, piece.kind == Kind.PORTAL);
        }
    }

    private void door(Room r, int x, int y, boolean grates) {
        r.fill(x - 1, y, 0, x + 1, y + 2, 0, Block.CAVE_AIR);
        int type = grates ? 2 : random.nextInt(5);
        if (type <= 1) {
            return;
        }
        if (type == 2) {
            r.fill(x - 1, y, 0, x - 1, y + 2, 0, BARS);
            r.fill(x + 1, y, 0, x + 1, y + 2, 0, BARS);
            r.set(x, y + 2, 0, BARS);
            return;
        }
        bricks(r, x - 1, y, 0, x + 1, y + 2, 0);
        Block door = Block.of((type == 3) ? "oak_door" : "iron_door", "facing", "south", "half", "lower", "hinge", "left", "open", "false", "powered", "false");
        r.set(x, y, 0, door);
        r.set(x, y + 1, 0, door.with("half", "upper"));
        if (type == 4) {
            Block button = Block.of("stone_button", "face", "wall", "facing", "south", "powered", "false");
            r.set(x + 1, y + 1, 1, button);
            r.set(x + 1, y + 1, -1, button.with("facing", "north"));
        }
    }

    private void spiral(Room r) {
        r.fill(2, 1, 2, 2, 9, 2, STONE);
        // Clockwise around the central pillar, half a block at a time
        int[][] steps = {{1, 3}, {1, 2}, {1, 1}, {2, 1}, {3, 1}, {3, 2}, {3, 3}, {2, 3}};
        for (int i = 0; i < 14; i++) {
            int[] step = steps[i & 7];
            r.set(step[0], 1 + i / 2, step[1], ((i & 1) == 0) ? slab("smooth_stone", "bottom") : STONE);
        }
    }

    private void stairs(Room r) {
        for (int z = 1; z <= 6; z++) {
            int y = 7 - z;
            bricks(r, 1, 1, z, 3, y, z);
            r.fill(1, y, z, 3, y, z, stairs("cobblestone", "north"));
        }
        // Lower the ceiling along with the steps
        for (int z = 4; z <= 6; z++) {
            bricks(r, 1, 13 - z, z, 3, 9, z);
        }
    }

    private void prison(Room r) {
        r.fill(4, 1, 1, 4, 3, 9, BARS);
        for (int z = 3; z <= 7; z += 4) {
            Block door = Block.of("iron_door", "facing", "west", "half", "lower", "hinge", "left", "open", "false", "powered", "false");
            r.set(4, 1, z, door);
            r.set(4, 2, z, door.with("half", "upper"));
        }
        bricks(r, 4, 1, 5, 7, 3, 5);
    }

    private void crossing(Room r) {
        switch (random.nextInt(3)) {
            case 0:
                r.fill(5, 1, 5, 5, 3, 5, STONE);
                r.set(4, 3, 5, torch("west"));
                r.set(6, 3, 5, torch("east"));
                r.set(5, 3, 4, torch("north"));
                r.set(5, 3, 6, torch("south"));
                for (int x = 4; x <= 6; x++) {
                    for (int z = 4; z <= 6; z++) {
                        if ((x != 5) || (z != 5)) {
                            r.set(x, 1, z, slab("smooth_stone", "bottom"));
                        }
                    }
                }
                break;
            case 1:
                r.fill(3, 1, 3, 7, 1, 7, STONE);
                r.fill(4, 1, 4, 6, 1, 6, Block.WATER);
                r.fill(5, 1, 5, 5, 3, 5, STONE);
                r.set(5, 4, 5, Block.WATER);
                break;
            default:
                // A storeroom with a loft
                r.fill(1, 1, 1, 1, 1, 9, Block.of("cobblestone"));
                r.fill(9, 1, 1, 9, 1, 9, Block.of("cobblestone"));
                r.fill(2, 4, 2, 8, 4, 8, PLANKS);
                r.fill(4, 4, 4, 6, 4, 6, Block.CAVE_AIR);
                for (int x = 2; x <= 8; x += 6) {
                    for (int z = 2; z <= 8; z += 6) {
                        r.fill(x, 1, z, x, 3, z, Block.of("oak_log", "axis", "y"));
                    }
                }
                r.set(3, 3, 2, torch("east"));
                r.set(7, 3, 8, torch("west"));
                r.fill(9, 2, 3, 9, 4, 3, Block.of("cobblestone"));
                r.fill(8, 1, 3, 8, 4, 3, Block.of("ladder", "facing", "west", "waterlogged", "false"));
                r.chest(3, 5, 8, "north", "stronghold_crossing");
                // The passages through the side walls have to stay clear
                r.fill(1, 1, 4, 1, 3, 6, Block.CAVE_AIR);
                r.fill(9, 1, 4, 9, 3, 6, Block.CAVE_AIR);
                break;
        }
    }

    private void library(Room r) {
        r.fill(1, 1, 1, 12, 1, 13, Block.CAVE_AIR);
        // Shelves along the walls, with timber posts
        for (int z = 1; z <= 13; z++) {
            boolean post = (z % 4) == 1;
            for (int x = 1; x <= 12; x += 11) {
                r.fill(x, 1, z, x, 4, z, post ? PLANKS : SHELF);
                r.fill(x, 6, z, x, 9, z, post ? PLANKS : SHELF);
            }
            if (post) {
                r.set(2, 3, z, torch("east"));
                r.set(11, 3, z, torch("west"));
            }
        }
        // Free standing shelves
        for (int z = 3; z <= 11; z += 2) {
            r.fill(3, 1, z, 4, 3, z, SHELF);
            r.fill(6, 1, z, 7, 3, z, SHELF);
            r.fill(9, 1, z, 10, 3, z, SHELF);
        }
        // A gallery around the first floor
        r.fill(1, 5, 1, 3, 5, 13, PLANKS);
        r.fill(10, 5, 1, 12, 5, 13, PLANKS);
        r.fill(4, 5, 1, 9, 5, 2, PLANKS);
        r.fill(4, 5, 12, 9, 5, 13, PLANKS);
        r.fill(3, 6, 2, 3, 6, 12, FENCE);
        r.fill(10, 6, 2, 10, 6, 12, FENCE);
        r.fill(4, 6, 2, 9, 6, 2, FENCE);
        r.fill(4, 6, 12, 9, 6, 12, FENCE);
        r.set(10, 6, 12, FENCE);
        // The way up
        r.set(10, 6, 13, Block.CAVE_AIR);
        for (int y = 1; y <= 7; y++) {
            r.set(10, y, 13, Block.of("ladder", "facing", "north", "waterlogged", "false"));
        }
        // The chandelier
        r.fill(6, 7, 7, 6, 9, 7, FENCE);
        for (int x = 5; x <= 7; x++) {
            for (int z = 6; z <= 8; z++) {
                r.set(x, 7, z, FENCE);
                if ((x != 6) || (z != 7)) {
                    r.set(x, 8, z, Block.of("torch"));
                }
            }
        }
        for (int i = 0; i < 90; i++) {
            int x = 2 + random.nextInt(10), y = 1 + random.nextInt(9), z = 1 + random.nextInt(13);
            Block there = r.get(x, y, z);
            if ((there == Block.CAVE_AIR) && ((y == 4) || (y == 9) || (random.nextInt(4) == 0)) && ((z > 2) || (y > 5))) {
                r.set(x, y, z, Block.of("cobweb"));
            }
        }
        r.chest(3, 4, 5, "south", "stronghold_library");
        r.chest(11, 6, 1, "south", "stronghold_library");
    }

    private void portal(Room r) {
        // Lava on either side of the entrance
        for (int x = 1; x <= 8; x += 7) {
            r.fill(x, 1, 1, x + 1, 1, 4, Block.LAVA);
            int inner = (x == 1) ? 3 : 7;
            bricks(r, inner, 1, 1, inner, 1, 4);
            bricks(r, x, 1, 4, x + 1, 1, 4);
        }
        // Barred windows
        for (int z = 3; z <= 13; z += 2) {
            r.fill(0, 3, z, 0, 4, z, BARS);
            r.fill(10, 3, z, 10, 4, z, BARS);
        }
        for (int x = 2; x <= 8; x += 2) {
            r.fill(x, 3, 15, x, 4, 15, BARS);
        }
        // The platform, with stairs leading up to it and lava below the portal
        bricks(r, 3, 1, 8, 7, 2, 12);
        r.fill(4, 1, 9, 6, 1, 11, Block.LAVA);
        r.fill(4, 2, 9, 6, 2, 11, Block.CAVE_AIR);
        for (int step = 0; step < 3; step++) {
            int z = 5 + step;
            if (step > 0) {
                bricks(r, 4, 1, z, 6, step, z);
            }
            r.fill(4, 1 + step, z, 6, 1 + step, z, stairs("stone_brick", "south"));
        }
        r.set(5, 3, 7, Block.of("spawner"), Nbt.spawner("silverfish"));
        // Every frame has to face the middle for the portal to work
        for (int i = 4; i <= 6; i++) {
            frame(r, i, 8, "south");
            frame(r, i, 12, "north");
            frame(r, 3, i + 5, "east");
            frame(r, 7, i + 5, "west");
        }
    }

    private void frame(Room r, int x, int z, String facing) {
        r.set(x, 3, z, Block.of("end_portal_frame", "facing", facing, "eye", Boolean.toString(random.nextInt(10) == 0)));
    }
}
