package org.structureplacer.gen;

import org.jnbt.Tag;
import org.structureplacer.mc.Template;

import java.util.Map;
import java.util.Random;

/**
 * A part of a structure with its own coordinate system: z points away from the entrance (south if the rotation is 0), y
 * is up and x is across (east if the rotation is 0). Blocks are rotated along with it.
 */
public class Room {
    public final Blocks out;
    public final int ox, oy, oz, rotation, w, h, l;
    public final Box box;

    /** Create a room of which the local position (entranceX, entranceY, 0) is at the specified location. */
    public Room(Blocks out, int x, int y, int z, int entranceX, int entranceY, int rotation, int w, int h, int l) {
        this.out = out;
        this.rotation = rotation & 3;
        ox = x - Template.rotX(entranceX, 0, this.rotation);
        oy = y - entranceY;
        oz = z - Template.rotZ(entranceX, 0, this.rotation);
        this.w = w;
        this.h = h;
        this.l = l;
        box = new Box(ox, oy, oz, x(w - 1, l - 1), oy + h - 1, z(w - 1, l - 1));
    }

    /** Create a room which is centred horizontally on the specified location, with its lowest layer at y. */
    public static Room centred(Blocks out, int x, int y, int z, int rotation, int w, int h, int l) {
        int cx = w / 2, cz = l / 2;
        int ox = x - Template.rotX(cx, cz, rotation), oz = z - Template.rotZ(cx, cz, rotation);
        return new Room(out, ox, y, oz, 0, 0, rotation, w, h, l);
    }

    public final int x(int lx, int lz) {
        return ox + Template.rotX(lx, lz, rotation);
    }

    public final int z(int lx, int lz) {
        return oz + Template.rotZ(lx, lz, rotation);
    }

    public final void set(int lx, int ly, int lz, Block block) {
        out.set(x(lx, lz), oy + ly, z(lx, lz), block.rotate(rotation));
    }

    public final void set(int lx, int ly, int lz, Block block, byte mode) {
        out.set(x(lx, lz), oy + ly, z(lx, lz), block.rotate(rotation), mode);
    }

    public final void set(int lx, int ly, int lz, Block block, Map<String, Tag> nbt) {
        out.set(x(lx, lz), oy + ly, z(lx, lz), block.rotate(rotation), nbt);
    }

    public final Block get(int lx, int ly, int lz) {
        return out.get(x(lx, lz), oy + ly, z(lx, lz));
    }

    public final void fill(int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
        for (int y = y1; y <= y2; y++) {
            for (int z = z1; z <= z2; z++) {
                for (int x = x1; x <= x2; x++) {
                    set(x, y, z, block);
                }
            }
        }
    }

    public final void pillar(int lx, int ly, int lz, int maxLength, Block block) {
        out.pillar(x(lx, lz), oy + ly, z(lx, lz), maxLength, block.rotate(rotation));
    }

    /** Place a chest with a loot table, facing in the specified local direction. */
    public final void chest(int lx, int ly, int lz, String facing, String loot) {
        set(lx, ly, lz, Block.of("chest", "facing", facing, "type", "single", "waterlogged", "false"), Nbt.lootChest(loot));
    }

    public final void mob(double lx, double ly, double lz, Map<String, Tag> nbt) {
        // Work with the centre of the block, so that rotation does not shift it to a neighbour
        int bx = (int) Math.floor(lx), bz = (int) Math.floor(lz);
        out.mob(x(bx, bz) + 0.5, oy + ly, z(bx, bz) + 0.5, nbt);
    }

    public static boolean chance(Random random, double chance) {
        return random.nextDouble() < chance;
    }
}
