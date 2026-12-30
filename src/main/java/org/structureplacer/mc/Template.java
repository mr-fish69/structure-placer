package org.structureplacer.mc;

import org.jnbt.*;
import org.structureplacer.gen.Block;
import org.structureplacer.gen.Blocks;
import org.structureplacer.gen.Box;
import org.structureplacer.gen.Nbt;

import java.util.*;

/** One Minecraft structure template (.nbt file). */
public final class Template {
    public static final class Cell {
        public final int x, y, z, state;
        public final Map<String, Tag> nbt;

        Cell(int x, int y, int z, int state, Map<String, Tag> nbt) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.state = state;
            this.nbt = nbt;
        }
    }

    public static final class Jigsaw {
        public final int x, y, z, selectionPriority, placementPriority;
        /** The directions "front_top", as in Minecraft's orientation property. */
        public final String front, top, name, target, pool;
        public final boolean aligned;

        Jigsaw(Cell cell, Block block) {
            x = cell.x;
            y = cell.y;
            z = cell.z;
            String orientation = (block.get("orientation") != null) ? block.get("orientation") : "north_up";
            front = orientation.substring(0, orientation.indexOf('_'));
            top = orientation.substring(orientation.indexOf('_') + 1);
            name = Nbt.string(cell.nbt, "name", "minecraft:empty");
            target = Nbt.string(cell.nbt, "target", "minecraft:empty");
            pool = Nbt.string(cell.nbt, "pool", "minecraft:empty");
            boolean vertical = front.equals("up") || front.equals("down");
            aligned = Nbt.string(cell.nbt, "joint", vertical ? "rollable" : "aligned").equals("aligned");
            selectionPriority = Nbt.integer(cell.nbt, "selection_priority", 0);
            placementPriority = Nbt.integer(cell.nbt, "placement_priority", 0);
        }
    }

    public final int sizeX, sizeY, sizeZ;
    public final List<Cell> cells = new ArrayList<>();
    public final List<Block[]> palettes = new ArrayList<>();
    public final List<Jigsaw> jigsaws = new ArrayList<>();
    private final List<Tag> entities;

    Template(Map<String, Tag> nbt) {
        List<Tag> size = Nbt.list(nbt, "size");
        sizeX = integer(size, 0);
        sizeY = integer(size, 1);
        sizeZ = integer(size, 2);
        if (nbt.containsKey("palettes")) {
            for (Tag palette: Nbt.list(nbt, "palettes")) {
                palettes.add(palette(((ListTag<?>) palette).getValue()));
            }
        } else {
            palettes.add(palette(Nbt.list(nbt, "palette")));
        }
        for (Tag tag: Nbt.list(nbt, "blocks")) {
            Map<String, Tag> block = ((CompoundTag) tag).getValue();
            List<Tag> pos = Nbt.list(block, "pos");
            Cell cell = new Cell(integer(pos, 0), integer(pos, 1), integer(pos, 2), Nbt.integer(block, "state", 0), Nbt.compound(block, "nbt"));
            cells.add(cell);
            Block state = palettes.get(0)[cell.state];
            if (state.is("jigsaw")) {
                jigsaws.add(new Jigsaw(cell, state));
            }
        }
        entities = Nbt.list(nbt, "entities");
    }

    private static int integer(List<Tag> list, int index) {
        return Nbt.number(list.get(index)).intValue();
    }

    private static Block[] palette(List<? extends Tag> list) {
        Block[] palette = new Block[list.size()];
        for (int i = 0; i < palette.length; i++) {
            palette[i] = block(((CompoundTag) list.get(i)).getValue());
        }
        return palette;
    }

    private static Block block(Map<String, Tag> nbt) {
        Map<String, String> properties = new TreeMap<>();
        Map<String, Tag> props = Nbt.compound(nbt, nbt.containsKey("Properties") ? "Properties" : "properties");
        if (props != null) {
            props.forEach((key, value) -> properties.put(key, ((StringTag) value).getValue()));
        }
        // Minecraft versions from 2026 on use "id" and "properties"
        return Block.of(Nbt.string(nbt, "Name", Nbt.string(nbt, "id", "minecraft:air")), properties);
    }

    /** Rotate a local position by clockwise quarter turns around 0,0. */
    public static int rotX(int x, int z, int rotation) {
        switch (rotation & 3) {
            case 1: return -z;
            case 2: return -x;
            case 3: return z;
            default: return x;
        }
    }

    public static int rotZ(int x, int z, int rotation) {
        switch (rotation & 3) {
            case 1: return x;
            case 2: return -z;
            case 3: return -x;
            default: return z;
        }
    }

    public Box box(int x, int y, int z, int rotation) {
        int mx = sizeX - 1, mz = sizeZ - 1;
        return new Box(x, y, z, x + rotX(mx, mz, rotation), y + sizeY - 1, z + rotZ(mx, mz, rotation));
    }

    /** Add the entities of this template, such as villagers and item frames, to the structure. */
    public void placeEntities(Blocks out, int x, int y, int z, int rotation) {
        for (Tag tag: entities) {
            Map<String, Tag> entry = ((CompoundTag) tag).getValue();
            Map<String, Tag> original = Nbt.compound(entry, "nbt");
            List<Tag> pos = Nbt.list(entry, "pos");
            if ((original == null) || (pos.size() != 3)) {
                continue;
            }
            Map<String, Tag> nbt = new LinkedHashMap<>(original);
            // Every copy has to be a distinct entity, so let Minecraft assign new ids
            nbt.keySet().removeAll(Arrays.asList("UUID", "UUIDMost", "UUIDLeast", "Pos"));
            double px = Nbt.number(pos.get(0)).doubleValue(), py = Nbt.number(pos.get(1)).doubleValue(), pz = Nbt.number(pos.get(2)).doubleValue();
            double rx = px, rz = pz;
            for (int i = 0; i < (rotation & 3); i++) {
                double t = rx;
                rx = 1 - rz;
                rz = t;
            }
            List<Tag> rot = Nbt.list(nbt, "Rotation");
            if (rot.size() == 2) {
                float yaw = ((Nbt.number(rot.get(0)).floatValue() + 90 * (rotation & 3)) % 360);
                nbt.put("Rotation", new ListTag<>("Rotation", FloatTag.class, Arrays.asList(new FloatTag("", yaw), (FloatTag) rot.get(1))));
            }
            if (nbt.get("Facing") instanceof ByteTag) {
                nbt.put("Facing", new ByteTag("Facing", rotateFacing(((ByteTag) nbt.get("Facing")).getValue(), rotation)));
            }
            out.mob(x + rx, y + py, z + rz, nbt);
        }
    }

    private static byte rotateFacing(byte facing, int rotation) {
        final byte[] clockwise = {0, 1, 5, 4, 2, 3}; // down, up, north, south, west, east
        for (int i = 0; (i < (rotation & 3)) && (facing >= 0) && (facing < 6); i++) {
            facing = clockwise[facing];
        }
        return facing;
    }
}
