package org.structureplacer.mc;

import org.jnbt.CompoundTag;
import org.structureplacer.gen.*;

import java.util.*;

/** An end city: towers, houses and bridges, and sometimes a ship, put together from Minecraft's own templates. */
public final class EndCity {
    private static final int REACH = 126, MAX_DEPTH = 8;
    /** Rotation, x, y and z of the places on a tower where a bridge can start. */
    private static final int[][] TOWER_BRIDGES = {{0, 1, -1, 0}, {1, 6, -1, 1}, {3, 0, -1, 5}, {2, 5, -1, 6}};
    private static final int[][] FAT_TOWER_BRIDGES = {{0, 4, -1, 0}, {1, 12, -1, 4}, {3, 0, -1, 8}, {2, 8, -1, 12}};

    private enum Section { HOUSE, TOWER, BRIDGE, FAT_TOWER }

    private static final class Piece {
        Template template;
        int x, y, z, rotation, group;
        boolean withAir;
        Box box;
    }

    private final Blocks out;
    private final MinecraftFiles files;
    private final Terrain terrain;
    private final Random random;
    private Box limits;
    private boolean shipBuilt;

    private EndCity(Blocks out, MinecraftFiles files, Terrain terrain, Random random) {
        this.out = out;
        this.files = files;
        this.terrain = terrain;
        this.random = random;
    }

    public static void build(Blocks out, MinecraftFiles files, Terrain terrain, Random random, int x, Integer y, int z, int rotation) {
        new EndCity(out, files, terrain, random).build(x, y, z, rotation);
    }

    private void build(int x, Integer y, int z, int rotation) {
        limits = new Box(x - REACH, terrain.minY() + 1, z - REACH, x + REACH, terrain.maxY(), z + REACH);
        Template base = files.template("end_city/base_floor");
        int cx = x - Template.rotX(base.sizeX / 2, base.sizeZ / 2, rotation), cz = z - Template.rotZ(base.sizeX / 2, base.sizeZ / 2, rotation);
        Box footprint = base.box(cx, 0, cz, rotation);
        int bottom = (y != null) ? (y - 1) : terrain.averageGround(footprint.x1, footprint.z1, footprint.x2, footprint.z2);

        List<Piece> best = null;
        for (int attempt = 0; attempt < 12; attempt++) {
            shipBuilt = false;
            List<Piece> pieces = new ArrayList<>();
            Piece p = piece("base_floor", cx, bottom, cz, rotation, true);
            pieces.add(p);
            p = add(pieces, p, -1, 0, -1, "second_floor_1", 0, false);
            p = add(pieces, p, -1, 4, -1, "third_floor_1", 0, false);
            p = add(pieces, p, -1, 8, -1, "third_roof", 0, true);
            extend(Section.TOWER, 1, p, null, pieces);
            if ((best == null) || (pieces.size() > best.size())) {
                best = pieces;
            }
            if (best.size() > 12) {
                break;
            }
        }
        for (Piece piece: best) {
            out.outline.add(piece.box);
            TemplatePlacer.place(out, files, piece.template, piece.x, piece.y, piece.z, piece.rotation, null, ! piece.withAir, null, terrain, random,
                    (name, mx, my, mz) -> marker(piece, name, mx, my, mz));
        }
        out.floorY = bottom + 1;
        out.pad(new Box(footprint.x1, bottom, footprint.z1, footprint.x2, bottom + 3, footprint.z2), bottom - 1);
    }

    private void marker(Piece piece, String name, int x, int y, int z) {
        if (name.startsWith("Chest")) {
            Block there = out.get(x, y - 1, z);
            out.set(x, y - 1, z, ((there != null) && there.is("chest")) ? there : Block.of("chest", "facing", "north", "type", "single", "waterlogged", "false"),
                    Nbt.lootChest("end_city_treasure"));
        } else if (name.startsWith("Sentry")) {
            out.mob(x + 0.5, y, z + 0.5, Nbt.map("id", "minecraft:shulker", "PersistenceRequired", (byte) 1));
        } else if (name.startsWith("Elytra")) {
            final byte[] facing = {3, 4, 2, 5}; // south, west, north, east
            out.mob(x + 0.5, y + 0.5, z + 0.5, Nbt.map("id", "minecraft:item_frame", "Facing", facing[piece.rotation], "TileX", x, "TileY", y, "TileZ", z,
                    "Item", new CompoundTag("Item", Nbt.map("id", "minecraft:elytra", "Count", (byte) 1))));
        }
    }

    private Piece piece(String name, int x, int y, int z, int rotation, boolean withAir) {
        Piece piece = new Piece();
        piece.template = files.template("end_city/" + name);
        piece.x = x;
        piece.y = y;
        piece.z = z;
        piece.rotation = rotation & 3;
        piece.withAir = withAir;
        piece.box = piece.template.box(x, y, z, piece.rotation);
        return piece;
    }

    /** Add a piece at a position relative to its parent. */
    private Piece add(List<Piece> pieces, Piece parent, int dx, int dy, int dz, String name, int turn, boolean withAir) {
        Piece piece = piece(name, parent.x + Template.rotX(dx, dz, parent.rotation), parent.y + dy, parent.z + Template.rotZ(dx, dz, parent.rotation),
                parent.rotation + turn, withAir);
        pieces.add(piece);
        return piece;
    }

    /** Try to add a section, which is left out altogether if it would run into another one. */
    private boolean extend(Section section, int depth, Piece parent, int[] offset, List<Piece> pieces) {
        if (depth > MAX_DEPTH) {
            return false;
        }
        final boolean shipBefore = shipBuilt;
        List<Piece> added = new ArrayList<>();
        boolean ok = false;
        switch (section) {
            case HOUSE: ok = house(depth, parent, offset, added); break;
            case TOWER: ok = tower(depth, parent, added); break;
            case BRIDGE: ok = bridge(depth, parent, added); break;
            case FAT_TOWER: ok = fatTower(depth, parent, added); break;
        }
        final int group = random.nextInt();
        for (Piece piece: added) {
            piece.group = group;
            ok = ok && limits.contains(piece.box);
            for (Piece other: pieces) {
                if (other.box.intersects(piece.box)) {
                    // Touching the section it is attached to is unavoidable
                    ok = ok && (other.group == parent.group);
                    break;
                }
            }
        }
        if (ok) {
            pieces.addAll(added);
        } else {
            shipBuilt = shipBefore;
        }
        return ok;
    }

    private boolean house(int depth, Piece parent, int[] offset, List<Piece> pieces) {
        Piece p = add(pieces, parent, offset[0], offset[1], offset[2], "base_floor", 0, true);
        switch (random.nextInt(3)) {
            case 0:
                add(pieces, p, -1, 4, -1, "base_roof", 0, true);
                break;
            case 1:
                p = add(pieces, p, -1, 0, -1, "second_floor_2", 0, false);
                p = add(pieces, p, -1, 8, -1, "second_roof", 0, false);
                extend(Section.TOWER, depth + 1, p, null, pieces);
                break;
            default:
                p = add(pieces, p, -1, 0, -1, "second_floor_2", 0, false);
                p = add(pieces, p, -1, 4, -1, "third_floor_2", 0, false);
                p = add(pieces, p, -1, 8, -1, "third_roof", 0, true);
                extend(Section.TOWER, depth + 1, p, null, pieces);
                break;
        }
        return true;
    }

    private boolean tower(int depth, Piece parent, List<Piece> pieces) {
        Piece p = add(pieces, parent, 3 + random.nextInt(2), -3, 3 + random.nextInt(2), "tower_base", 0, true);
        p = add(pieces, p, 0, 7, 0, "tower_piece", 0, true);
        Piece junction = (random.nextInt(3) == 0) ? p : null;
        int height = 1 + random.nextInt(3);
        for (int i = 0; i < height; i++) {
            p = add(pieces, p, 0, 4, 0, "tower_piece", 0, true);
            if ((i < height - 1) && random.nextBoolean()) {
                junction = p;
            }
        }
        if (junction != null) {
            bridges(depth, junction, TOWER_BRIDGES, pieces);
        } else if (depth != 7) {
            return extend(Section.FAT_TOWER, depth + 1, p, null, pieces);
        }
        add(pieces, p, -1, 4, -1, "tower_top", 0, true);
        return true;
    }

    private void bridges(int depth, Piece junction, int[][] positions, List<Piece> pieces) {
        for (int[] b: positions) {
            if (random.nextBoolean()) {
                Piece end = add(pieces, junction, b[1], b[2], b[3], "bridge_end", b[0], true);
                extend(Section.BRIDGE, depth + 1, end, null, pieces);
            }
        }
    }

    private boolean bridge(int depth, Piece parent, List<Piece> pieces) {
        int length = 1 + random.nextInt(4), rise = 0;
        Piece p = add(pieces, parent, 0, 0, -4, "bridge_piece", 0, true);
        for (int i = 0; i < length; i++) {
            if (random.nextBoolean()) {
                p = add(pieces, p, 0, rise, -4, "bridge_piece", 0, true);
                rise = 0;
            } else {
                p = random.nextBoolean() ? add(pieces, p, 0, rise, -4, "bridge_steep_stairs", 0, true) : add(pieces, p, 0, rise, -8, "bridge_gentle_stairs", 0, true);
                rise = 4;
            }
        }
        if ((! shipBuilt) && (random.nextInt(Math.max(1, 10 - depth)) == 0)) {
            add(pieces, p, -8 + random.nextInt(8), rise, -70 + random.nextInt(10), "ship", 0, true);
            shipBuilt = true;
        } else if (! extend(Section.HOUSE, depth + 1, p, new int[] {-3, rise + 1, -11}, pieces)) {
            return false;
        }
        add(pieces, p, 4, rise, 0, "bridge_end", 2, true);
        return true;
    }

    private boolean fatTower(int depth, Piece parent, List<Piece> pieces) {
        Piece p = add(pieces, parent, -3, 4, -3, "fat_tower_base", 0, true);
        p = add(pieces, p, 0, 4, 0, "fat_tower_middle", 0, true);
        for (int i = 0; (i < 2) && (random.nextInt(3) != 0); i++) {
            p = add(pieces, p, 0, 8, 0, "fat_tower_middle", 0, true);
            bridges(depth, p, FAT_TOWER_BRIDGES, pieces);
        }
        add(pieces, p, -2, 8, -2, "fat_tower_top", 0, true);
        return true;
    }
}
