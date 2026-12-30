package org.structureplacer.gen;

import java.util.*;

/** A nether fortress: bridges on tall pillars, leading to covered corridors, with blaze platforms and wart gardens. */
public final class Fortress {
    private static final int REACH = 112;

    private enum Kind {
        // width, height, length, entrance x, entrance y, weight, maximum count, whether it is on a bridge
        BRIDGE(5, 8, 19, 2, 3, 30, 99, true),
        BRIDGE_CROSSING(19, 8, 19, 9, 3, 12, 4, true),
        PAVILION(7, 9, 7, 3, 3, 10, 4, true),
        BLAZES(7, 10, 12, 3, 3, 8, 2, true),
        GATE(13, 12, 13, 6, 3, 9, 1, true),
        CORRIDOR(5, 7, 9, 2, 1, 30, 99, false),
        CORRIDOR_CROSSING(5, 7, 5, 2, 1, 15, 5, false),
        TURN_LEFT(5, 7, 5, 2, 1, 10, 6, false),
        TURN_RIGHT(5, 7, 5, 2, 1, 10, 6, false),
        STAIRS(5, 14, 10, 2, 7, 10, 3, false),
        BALCONY(9, 7, 9, 4, 1, 7, 2, false),
        GARDEN(13, 9, 13, 6, 1, 12, 2, false);

        final int w, h, l, ex, ey, weight, max;
        final boolean bridge;

        Kind(int w, int h, int l, int ex, int ey, int weight, int max, boolean bridge) {
            this.w = w;
            this.h = h;
            this.l = l;
            this.ex = ex;
            this.ey = ey;
            this.weight = weight;
            this.max = max;
            this.bridge = bridge;
        }
    }

    private static final class Piece {
        Kind kind;
        Room room;
        int depth;
        final Set<Integer> exits = new TreeSet<>();
    }

    private static final Block BRICKS = Block.of("nether_bricks"), LAVA = Block.LAVA,
            FENCE = Block.of("nether_brick_fence", "north", "false", "south", "false", "east", "false", "west", "false", "waterlogged", "false");

    private final Blocks out;
    private final Terrain terrain;
    private final Random random;
    private final List<Piece> pieces = new ArrayList<>();
    private final Map<Kind, Integer> counts = new EnumMap<>(Kind.class);
    private Box limits;

    private Fortress(Blocks out, Terrain terrain, Random random) {
        this.out = out;
        this.terrain = terrain;
        this.random = random;
    }

    /** A height which lets the bridges stand out above the land, or above the lava. */
    public static int pickHeight(Terrain terrain, Random random, int x, int z) {
        int y = terrain.surface(x, z) + 12 + random.nextInt(10);
        return Math.min(y, terrain.maxY() - 30);
    }

    public static void build(Blocks out, Terrain terrain, Random random, int x, int y, int z, int rotation) {
        Fortress best = null;
        for (int attempt = 0; attempt < 40; attempt++) {
            Fortress candidate = new Fortress(out, terrain, new Random(random.nextLong()));
            candidate.layOut(x, y, z, rotation);
            if ((best == null) || (candidate.score() > best.score())) {
                best = candidate;
            }
            if (best.score() >= 330) {
                break;
            }
        }
        for (Piece piece: best.pieces) {
            out.outline.add(piece.room.box);
            best.construct(piece);
        }
        out.connect();
        out.floorY = y;
        out.record = "fortress";
    }

    /** Prefer fortresses which have everything. */
    private int score() {
        return Math.min(pieces.size(), 40) + (counts.containsKey(Kind.BLAZES) ? 150 : 0) + (counts.containsKey(Kind.GARDEN) ? 100 : 0) + (counts.containsKey(Kind.GATE) ? 50 : 0);
    }

    private void layOut(int x, int y, int z, int rotation) {
        limits = new Box(x - REACH, Math.max(terrain.minY() + 6, y - 24), z - REACH, x + REACH, Math.min(terrain.maxY() - 2, y + 24), z + REACH);
        Piece start = new Piece();
        start.kind = Kind.BRIDGE_CROSSING;
        start.room = Room.centred(out, x, y - Kind.BRIDGE_CROSSING.ey, z, rotation, 19, 8, 19);
        pieces.add(start);
        counts.put(start.kind, 1);
        // The starting point has four sides, one of which looks like an entrance to the others
        attach(start, 9, 3, 0, 2, true);
        for (int i = 0; (i < pieces.size()) && (pieces.size() < 70); i++) {
            Piece p = pieces.get(i);
            switch (p.kind) {
                case BRIDGE: attach(p, 2, 3, 18, 0, true); break;
                case BRIDGE_CROSSING:
                    attach(p, 9, 3, 18, 0, true);
                    attach(p, 0, 3, 9, 1, true);
                    attach(p, 18, 3, 9, 3, true);
                    break;
                case PAVILION:
                    attach(p, 3, 3, 6, 0, true);
                    attach(p, 0, 3, 3, 1, true);
                    attach(p, 6, 3, 3, 3, true);
                    break;
                case GATE: attach(p, 6, 3, 12, 0, false); break;
                case CORRIDOR: attach(p, 2, 1, 8, 0, false); break;
                case CORRIDOR_CROSSING:
                    attach(p, 2, 1, 4, 0, false);
                    attach(p, 0, 1, 2, 1, false);
                    attach(p, 4, 1, 2, 3, false);
                    break;
                case TURN_LEFT: attach(p, 4, 1, 2, 3, false); break;
                case TURN_RIGHT: attach(p, 0, 1, 2, 1, false); break;
                case STAIRS: attach(p, 2, 1, 9, 0, false); break;
                case BALCONY:
                    attach(p, 0, 1, 2, 1, false);
                    attach(p, 8, 1, 2, 3, false);
                    break;
                case GARDEN: attach(p, 6, 1, 12, 0, false); break;
                default: break;
            }
        }
    }

    private void attach(Piece from, int lx, int ly, int lz, int turn, boolean bridge) {
        int depth = from.depth + 1;
        if (depth > 18) {
            return;
        }
        int outX = lx + ((turn == 1) ? -1 : ((turn == 3) ? 1 : 0)), outZ = lz + ((turn == 0) ? 1 : ((turn == 2) ? -1 : 0));
        int x = from.room.x(outX, outZ), z = from.room.z(outX, outZ), y = from.room.oy + ly;
        for (int attempt = 0; attempt < 6; attempt++) {
            Kind kind = pick(depth, bridge, from.kind);
            if (kind == null) {
                return;
            }
            Room room = new Room(out, x, y, z, kind.ex, kind.ey, from.room.rotation + turn, kind.w, kind.h, kind.l);
            if (! limits.contains(room.box)) {
                continue;
            }
            boolean free = true;
            for (Piece other: pieces) {
                free &= ! other.room.box.intersects(room.box);
            }
            if (free) {
                Piece piece = new Piece();
                piece.kind = kind;
                piece.room = room;
                piece.depth = depth;
                pieces.add(piece);
                counts.merge(kind, 1, Integer::sum);
                from.exits.add(turn);
                return;
            }
        }
    }

    private boolean available(Kind kind, int depth, boolean bridge, Kind previous) {
        return (kind.bridge == bridge) && (counts.getOrDefault(kind, 0) < kind.max) && ((kind != previous) || (kind.max > 6))
                && ((depth > 2) || ((kind != Kind.GATE) && (kind != Kind.BLAZES)));
    }

    private Kind pick(int depth, boolean bridge, Kind previous) {
        int total = 0;
        for (Kind kind: Kind.values()) {
            total += available(kind, depth, bridge, previous) ? kind.weight : 0;
        }
        if (total == 0) {
            return null;
        }
        int roll = random.nextInt(total);
        for (Kind kind: Kind.values()) {
            if (available(kind, depth, bridge, previous) && ((roll -= kind.weight) < 0)) {
                return kind;
            }
        }
        return null;
    }

    private static Block stairs(String facing) {
        return Block.of("nether_brick_stairs", "facing", facing, "half", "bottom", "shape", "straight", "waterlogged", "false");
    }

    private static void support(Room r, int x1, int z1, int x2, int z2) {
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                r.pillar(x, -1, z, 110, BRICKS);
            }
        }
    }

    private void construct(Piece p) {
        Room r = p.room;
        switch (p.kind) {
            case BRIDGE:
                deck(r, 0, 0, 4, 18, false);
                break;
            case BRIDGE_CROSSING:
                deck(r, 7, 0, 11, 18, false);
                deck(r, 0, 7, 18, 11, true);
                r.fill(8, 3, 0, 10, 6, 18, Block.CAVE_AIR);
                r.fill(0, 3, 8, 18, 6, 10, Block.CAVE_AIR);
                break;
            case PAVILION:
                r.fill(0, 0, 0, 6, 2, 6, BRICKS);
                r.fill(0, 3, 0, 6, 7, 6, Block.CAVE_AIR);
                r.fill(0, 8, 0, 6, 8, 6, BRICKS);
                r.fill(0, 7, 0, 6, 7, 6, BRICKS);
                r.fill(1, 7, 1, 5, 7, 5, Block.CAVE_AIR);
                for (int x = 0; x <= 5; x += 5) {
                    for (int z = 0; z <= 5; z += 5) {
                        r.fill(x, 3, z, x + 1, 6, z + 1, BRICKS);
                    }
                }
                support(r, 0, 0, 6, 6);
                rail(r, p);
                break;
            case BLAZES: blazes(r); break;
            case GATE: gate(r); break;
            case CORRIDOR: corridor(r, p, r.l); break;
            case CORRIDOR_CROSSING:
            case TURN_LEFT:
            case TURN_RIGHT:
                corridor(r, p, r.l);
                if ((p.kind != Kind.CORRIDOR_CROSSING) && (random.nextInt(3) == 0)) {
                    r.chest((p.kind == Kind.TURN_LEFT) ? 1 : 3, 1, 3, "north", "nether_bridge");
                }
                break;
            case STAIRS: steps(r); break;
            case BALCONY: balcony(r, p); break;
            case GARDEN: garden(r, p); break;
        }
        if (! p.kind.bridge) {
            r.fill(p.kind.ex - 1, p.kind.ey, 0, p.kind.ex + 1, p.kind.ey + 2, 0, Block.CAVE_AIR);
        }
    }

    /** Close off the sides of a pavilion which lead nowhere. */
    private void rail(Room r, Piece p) {
        if (! p.exits.contains(0)) {
            r.fill(2, 3, 6, 4, 3, 6, FENCE);
        }
        if (! p.exits.contains(1)) {
            r.fill(0, 3, 2, 0, 3, 4, FENCE);
        }
        if (! p.exits.contains(3)) {
            r.fill(6, 3, 2, 6, 3, 4, FENCE);
        }
    }

    /** A bridge deck with parapets, resting on arches at both ends. */
    private void deck(Room r, int x1, int z1, int x2, int z2, boolean alongX) {
        r.fill(x1, 2, z1, x2, 2, z2, BRICKS);
        r.fill(x1, 3, z1, x2, 7, z2, Block.CAVE_AIR);
        int length = alongX ? (x2 - x1) : (z2 - z1);
        for (int a = 0; a <= length; a++) {
            int fromEnd = Math.min(a, length - a);
            for (int side = 0; side <= 4; side++) {
                int x = alongX ? (x1 + a) : (x1 + side), z = alongX ? (z1 + side) : (z1 + a);
                if ((side == 0) || (side == 4)) {
                    r.set(x, 3, z, BRICKS);
                    r.set(x, 4, z, FENCE);
                }
                if (fromEnd <= 4) {
                    r.set(x, 1, z, BRICKS);
                }
                if (fromEnd <= 2) {
                    r.set(x, 0, z, BRICKS);
                    r.pillar(x, -1, z, 110, BRICKS);
                }
            }
        }
    }

    private void blazes(Room r) {
        r.fill(0, 0, 0, 6, 2, 11, BRICKS);
        r.fill(0, 3, 0, 6, 9, 11, Block.CAVE_AIR);
        r.fill(0, 3, 0, 1, 3, 3, BRICKS);
        r.fill(5, 3, 0, 6, 3, 3, BRICKS);
        r.fill(0, 4, 0, 0, 4, 3, FENCE);
        r.fill(6, 4, 0, 6, 4, 3, FENCE);
        // Steps up to the platform
        for (int step = 0; step < 3; step++) {
            r.fill(0, 3, 3 + step, 6, 3 + step, 3 + step, BRICKS);
            r.fill(2, 3 + step, 3 + step, 4, 3 + step, 3 + step, stairs("south"));
            r.set(0, 4 + step, 3 + step, FENCE);
            r.set(6, 4 + step, 3 + step, FENCE);
        }
        r.fill(0, 3, 6, 6, 5, 11, BRICKS);
        r.fill(0, 6, 6, 0, 6, 11, FENCE);
        r.fill(6, 6, 6, 6, 6, 11, FENCE);
        r.fill(0, 6, 11, 6, 7, 11, FENCE);
        r.fill(2, 8, 11, 4, 8, 11, FENCE);
        r.set(3, 6, 9, Block.of("spawner"), Nbt.spawner("blaze"));
        support(r, 0, 0, 6, 11);
    }

    private void gate(Room r) {
        r.fill(0, 0, 0, 12, 2, 12, BRICKS);
        r.fill(0, 3, 0, 12, 10, 12, BRICKS);
        r.fill(2, 3, 2, 10, 9, 10, Block.CAVE_AIR);
        r.fill(5, 3, 0, 7, 6, 1, Block.CAVE_AIR);
        r.fill(5, 3, 11, 7, 5, 12, Block.CAVE_AIR);
        for (int a = 2; a <= 10; a += 2) {
            r.fill(0, 6, a, 1, 8, a, FENCE);
            r.fill(11, 6, a, 12, 8, a, FENCE);
            if ((a < 4) || (a > 8)) {
                r.fill(a, 6, 0, a, 8, 1, FENCE);
                r.fill(a, 6, 11, a, 8, 12, FENCE);
            }
        }
        for (int a = 0; a <= 12; a += 2) {
            r.set(a, 11, 0, BRICKS);
            r.set(a, 11, 12, BRICKS);
            r.set(0, 11, a, BRICKS);
            r.set(12, 11, a, BRICKS);
        }
        // The lava well in the middle
        r.fill(5, 3, 5, 7, 3, 7, BRICKS);
        r.set(6, 3, 6, LAVA);
        r.set(6, 2, 6, BRICKS);
        support(r, 0, 0, 12, 12);
    }

    private void corridor(Room r, Piece p, int length) {
        r.fill(0, 0, 0, 4, 0, length - 1, BRICKS);
        r.fill(0, 1, 0, 4, 5, length - 1, BRICKS);
        r.fill(1, 1, 1, 3, 4, length - 2, Block.CAVE_AIR);
        r.fill(0, 6, 0, 4, 6, length - 1, BRICKS);
        for (int z = 1; z < length - 1; z += 2) {
            r.fill(0, 3, z, 0, 4, z, FENCE);
            r.fill(4, 3, z, 4, 4, z, FENCE);
        }
        if (p.exits.contains(0)) {
            r.fill(1, 1, length - 1, 3, 3, length - 1, Block.CAVE_AIR);
        }
        if (p.exits.contains(1)) {
            r.fill(0, 1, 1, 0, 3, 3, Block.CAVE_AIR);
        }
        if (p.exits.contains(3)) {
            r.fill(4, 1, 1, 4, 3, 3, Block.CAVE_AIR);
        }
        support(r, 0, 0, 4, length - 1);
    }

    private void steps(Room r) {
        for (int z = 0; z < 10; z++) {
            int y = Math.max(0, Math.min(6, 7 - z));
            r.fill(0, 0, z, 4, y, z, BRICKS);
            r.fill(0, y + 1, z, 4, Math.min(13, y + 6), z, BRICKS);
            r.fill(1, y + 1, z, 3, y + 4, z, Block.CAVE_AIR);
            if ((z >= 1) && (z <= 6)) {
                r.fill(1, y, z, 3, y, z, stairs("north"));
                r.fill(1, y + 1, z, 3, y + 4, z, Block.CAVE_AIR);
            }
            if ((z & 1) == 1) {
                r.fill(0, y + 3, z, 0, y + 4, z, FENCE);
                r.fill(4, y + 3, z, 4, y + 4, z, FENCE);
            }
        }
        r.fill(0, 1, 9, 4, 6, 9, BRICKS);
        r.fill(1, 1, 9, 3, 3, 9, Block.CAVE_AIR);
        support(r, 0, 0, 4, 9);
    }

    private void balcony(Room r, Piece p) {
        r.fill(0, 0, 0, 8, 0, 8, BRICKS);
        r.fill(0, 1, 0, 8, 6, 8, Block.CAVE_AIR);
        r.fill(0, 1, 0, 8, 5, 4, BRICKS);
        r.fill(1, 1, 1, 7, 4, 3, Block.CAVE_AIR);
        r.fill(0, 6, 0, 8, 6, 4, BRICKS);
        r.fill(3, 1, 4, 5, 3, 4, Block.CAVE_AIR);
        if (p.exits.contains(1)) {
            r.fill(0, 1, 1, 0, 3, 3, Block.CAVE_AIR);
        }
        if (p.exits.contains(3)) {
            r.fill(8, 1, 1, 8, 3, 3, Block.CAVE_AIR);
        }
        // The balcony itself is open
        r.fill(0, 1, 5, 0, 1, 8, FENCE);
        r.fill(8, 1, 5, 8, 1, 8, FENCE);
        r.fill(0, 1, 8, 8, 1, 8, FENCE);
        support(r, 0, 0, 8, 4);
    }

    private void garden(Room r, Piece p) {
        r.fill(0, 0, 0, 12, 0, 12, BRICKS);
        r.fill(0, 1, 0, 12, 8, 12, BRICKS);
        r.fill(1, 1, 1, 11, 7, 11, Block.CAVE_AIR);
        for (int a = 1; a <= 11; a += 2) {
            r.fill(0, 4, a, 0, 6, a, FENCE);
            r.fill(12, 4, a, 12, 6, a, FENCE);
        }
        // Two beds of nether wart, with steps up to them
        for (int side = 0; side < 2; side++) {
            int x1 = (side == 0) ? 1 : 9, x2 = x1 + 2;
            r.fill(x1, 1, 3, x2, 1, 11, Block.of("soul_sand"));
            for (int x = x1; x <= x2; x++) {
                for (int z = 3; z <= 11; z++) {
                    r.set(x, 2, z, Block.of("nether_wart", "age", Integer.toString(random.nextInt(4))));
                }
            }
            int edge = (side == 0) ? 4 : 8;
            r.fill(edge, 1, 3, edge, 1, 11, stairs((side == 0) ? "west" : "east"));
            r.fill(x1, 1, 2, x2, 1, 2, BRICKS);
        }
        if (p.exits.contains(0)) {
            r.fill(5, 1, 12, 7, 3, 12, Block.CAVE_AIR);
        }
        support(r, 0, 0, 12, 12);
    }
}
