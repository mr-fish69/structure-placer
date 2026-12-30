package org.structureplacer.gen;

import org.jnbt.Tag;

import java.util.*;

/**
 * The blocks, block entities, mobs and ground changes which make up one generated structure. It is generated in full,
 * after which each exported region copies the part which overlaps it. That way structures are never cut off at region
 * boundaries.
 */
public final class Blocks {
    /** Always place the block. */
    public static final byte ALWAYS = 1;
    /** Only place the block where there is nothing solid, for instance bridges across caves. */
    public static final byte IF_OPEN = 2;
    /** Only place the block where there is something solid, for instance dungeon walls, which caves break open. */
    public static final byte IF_SOLID = 3;

    public static final class Section {
        public final int x, y, z;
        public final Block[] blocks = new Block[4096];
        public final byte[] modes = new byte[4096];

        Section(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    /** A pillar which goes down from y until it hits something solid. */
    public static final class Pillar {
        public final int x, y, z, maxLength;
        public final Block block;

        Pillar(int x, int y, int z, int maxLength, Block block) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.maxLength = maxLength;
            this.block = block;
        }
    }

    public static final class Mob {
        public final double x, y, z;
        public final Map<String, Tag> nbt;

        Mob(double x, double y, double z, Map<String, Tag> nbt) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.nbt = nbt;
        }
    }

    /** An area to which the surrounding land should be brought level. */
    public static final class Pad {
        public final Box box;
        public final int groundY;

        Pad(Box box, int groundY) {
            this.box = box;
            this.groundY = groundY;
        }
    }

    public final Map<Long, Section> sections = new HashMap<>();
    public final Map<Long, Map<String, Tag>> blockEntities = new LinkedHashMap<>();
    public final List<Pillar> pillars = new ArrayList<>();
    public final List<Mob> mobs = new ArrayList<>();
    public final List<Pad> pads = new ArrayList<>();
    /** Pieces around which a cavern should be hollowed out, if any. */
    public final List<Box> caverns = new ArrayList<>();
    /** The boxes of the pieces, for drawing the outline on the map. */
    public final List<Box> outline = new ArrayList<>();
    /**
     * The name under which to tell Minecraft about the structure, so that the mobs which belong to it keep spawning, or
     * null if there are none.
     */
    public String record;
    /** The y of the floor of the structure. */
    public int floorY;
    /** Template structures leave water standing where they do not have a block, and get waterlogged by it. */
    public boolean keepWater;
    /** Waterlog blocks which are placed in water, but do place air there. */
    public boolean waterlog;

    private Section lastSection;

    public static long key(int x, int y, int z) {
        return ((x & 0x3FFFFFFL) << 38) | ((z & 0x3FFFFFFL) << 12) | (y & 0xFFFL);
    }

    public static int keyX(long key) {
        return (int) (key >> 38);
    }

    public static int keyY(long key) {
        return (int) (key << 52 >> 52);
    }

    public static int keyZ(long key) {
        return (int) (key << 26 >> 38);
    }

    private Section section(int x, int y, int z, boolean create) {
        final int sx = x >> 4, sy = y >> 4, sz = z >> 4;
        if ((lastSection != null) && (lastSection.x == sx) && (lastSection.y == sy) && (lastSection.z == sz)) {
            return lastSection;
        }
        Section section = sections.get(key(sx, sy, sz));
        if ((section == null) && create) {
            section = new Section(sx, sy, sz);
            sections.put(key(sx, sy, sz), section);
        }
        if (section != null) {
            lastSection = section;
        }
        return section;
    }

    public void set(int x, int y, int z, Block block) {
        set(x, y, z, block, ALWAYS);
    }

    public void set(int x, int y, int z, Block block, byte mode) {
        Section section = section(x, y, z, true);
        int index = index(x, y, z);
        section.blocks[index] = block;
        section.modes[index] = mode;
        if (! blockEntities.isEmpty()) {
            blockEntities.remove(key(x, y, z));
        }
    }

    public void set(int x, int y, int z, Block block, Map<String, Tag> blockEntity) {
        set(x, y, z, block, ALWAYS);
        blockEntities.put(key(x, y, z), blockEntity);
    }

    public Block get(int x, int y, int z) {
        Section section = section(x, y, z, false);
        return (section != null) ? section.blocks[index(x, y, z)] : null;
    }

    public static int index(int x, int y, int z) {
        return ((y & 15) << 8) | ((z & 15) << 4) | (x & 15);
    }

    public void pillar(int x, int y, int z, int maxLength, Block block) {
        pillars.add(new Pillar(x, y, z, maxLength, block));
    }

    public void mob(double x, double y, double z, Map<String, Tag> nbt) {
        mobs.add(new Mob(x, y, z, nbt));
    }

    public void pad(Box box, int groundY) {
        pads.add(new Pad(box, groundY));
    }

    /** Join up fences, panes and iron bars with their neighbours, which Minecraft does not do by itself on loading. */
    public void connect() {
        for (Section s: sections.values()) {
            for (int i = 0; i < 4096; i++) {
                Block b = s.blocks[i];
                if (b == null) {
                    continue;
                }
                boolean fence = b.name.endsWith("_fence"), pane = b.name.endsWith("_pane") || b.is("iron_bars");
                if (fence || pane) {
                    int x = (s.x << 4) | (i & 15), z = (s.z << 4) | ((i >> 4) & 15), y = (s.y << 4) | (i >> 8);
                    s.blocks[i] = b.with("north", joins(x, y, z - 1, fence, pane)).with("south", joins(x, y, z + 1, fence, pane))
                            .with("west", joins(x - 1, y, z, fence, pane)).with("east", joins(x + 1, y, z, fence, pane));
                }
            }
        }
    }

    private String joins(int x, int y, int z, boolean fence, boolean pane) {
        Block b = get(x, y, z);
        return Boolean.toString((b != null) && (b.isFullBlock()
                || (fence && b.name.endsWith("_fence"))
                || (pane && (b.name.endsWith("_pane") || b.is("iron_bars")))));
    }
}
