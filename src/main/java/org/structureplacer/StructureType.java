package org.structureplacer;

import org.structureplacer.gen.*;
import org.structureplacer.mc.JigsawStructure;
import org.structureplacer.mc.JigsawStructure.Config;
import org.structureplacer.mc.EndCity;
import org.structureplacer.mc.Mansion;
import org.structureplacer.mc.MinecraftFiles;
import org.structureplacer.mc.TemplateStructures;

import java.util.Random;

/**
 * Every structure which can be placed. The names of these constants are stored in the user's worlds, so they should
 * never be changed.
 */
public enum StructureType implements Structure {
    DUNGEON("Dungeon", Group.UNDERGROUND, false, 0x55FF55, 10, 16),
    MINESHAFT("Mineshaft", Group.UNDERGROUND, false, 0xD8A657, 18, 160),
    MINESHAFT_MESA("Mineshaft (badlands, dark oak)", Group.UNDERGROUND, false, 0x9C6B3C, 18, 160),
    STRONGHOLD("Stronghold", Group.UNDERGROUND, false, 0xC77DFF, 22, 200),
    ANCIENT_CITY("Ancient city", Group.UNDERGROUND, true, 0x1FC8DB, 0, 220),
    TRAIL_RUINS("Trail ruins", Group.UNDERGROUND, true, 0xE07A5F, 0, 60),
    TRIAL_CHAMBERS("Trial chambers", Group.UNDERGROUND, true, 0xF4845F, 0, 200),
    BURIED_TREASURE("Buried treasure", Group.UNDERGROUND, false, 0xFFD60A, 0, 16),

    VILLAGE_PLAINS("Village (plains)", Group.SURFACE, true, 0xF1FA3C, 0, 160),
    VILLAGE_DESERT("Village (desert)", Group.SURFACE, true, 0xFFE8A3, 0, 160),
    VILLAGE_SAVANNA("Village (savanna)", Group.SURFACE, true, 0xFF9E40, 0, 160),
    VILLAGE_SNOWY("Village (snowy)", Group.SURFACE, true, 0xB8E8FF, 0, 160),
    VILLAGE_TAIGA("Village (taiga)", Group.SURFACE, true, 0x7FC8A9, 0, 160),
    PILLAGER_OUTPOST("Pillager outpost", Group.SURFACE, true, 0xC0C0C0, 0, 80),
    DESERT_PYRAMID("Desert pyramid", Group.SURFACE, false, 0xFFB703, 0, 32),
    DESERT_WELL("Desert well", Group.SURFACE, false, 0xFFF3B0, 0, 16),
    JUNGLE_TEMPLE("Jungle temple", Group.SURFACE, false, 0x80B918, 0, 24),
    SWAMP_HUT("Swamp hut", Group.SURFACE, false, 0x9D4EDD, 0, 16),
    WOODLAND_MANSION("Woodland mansion", Group.SURFACE, true, 0x5C4033, 0, 90),
    IGLOO("Igloo", Group.SURFACE, true, 0xFFFFFF, 0, 16),
    RUINED_PORTAL("Ruined portal", Group.SURFACE, true, 0xA100FF, 0, 32),

    OCEAN_MONUMENT("Ocean monument", Group.OCEAN, false, 0x2A9D8F, 0, 90),
    SHIPWRECK("Shipwreck", Group.OCEAN, true, 0xCB997E, 0, 40),
    OCEAN_RUIN_COLD("Ocean ruins (cold)", Group.OCEAN, true, 0x90E0EF, 0, 64),
    OCEAN_RUIN_WARM("Ocean ruins (warm)", Group.OCEAN, true, 0xFFD6A5, 0, 64),

    NETHER_FORTRESS("Nether fortress", Group.NETHER, false, 0x8B1E3F, 0, 220),
    BASTION_REMNANT("Bastion remnant", Group.NETHER, true, 0x6C757D, 0, 130),
    RUINED_PORTAL_NETHER("Ruined portal (blackstone)", Group.NETHER, true, 0x7B2CBF, 0, 32),
    NETHER_FOSSIL("Nether fossil", Group.NETHER, true, 0xE9ECEF, 0, 16),

    END_CITY("End city", Group.END, true, 0xE0AAFF, 0, 200);

    public enum Group {
        UNDERGROUND("Underground"), SURFACE("On the surface"), OCEAN("In the sea"), NETHER("Nether"), END("The End");

        public final String displayName;

        Group(String displayName) {
            this.displayName = displayName;
        }
    }

    public final String displayName;
    public final Group group;
    /** Whether this is built from the templates in the user's Minecraft installation. */
    public final boolean needsMinecraft;
    public final int colour;
    /** For structures with a free height: how far below the surface the floor has to stay. Zero for all others. */
    public final int cover;
    /** Roughly how large it can get, for advice about spacing. */
    public final int size;

    StructureType(String displayName, Group group, boolean needsMinecraft, int colour, int cover, int size) {
        this.displayName = displayName;
        this.group = group;
        this.needsMinecraft = needsMinecraft;
        this.colour = colour;
        this.cover = cover;
        this.size = size;
    }

    // Structure

    @Override
    public String getId() {
        return name();
    }

    @Override
    public String getDisplayName() {
        return displayName;
    }

    @Override
    public Group getGroup() {
        return group;
    }

    @Override
    public String getSource() {
        return null;
    }

    @Override
    public int getColour() {
        return colour;
    }

    @Override
    public int getSize() {
        return size;
    }

    @Override
    public String getProblem() {
        MinecraftFiles files = needsMinecraft ? MinecraftFiles.get() : null;
        if (isAvailable(files)) {
            return null;
        }
        return (files == null) ? "It needs the files of your Minecraft installation. Click \"Minecraft version\" in the Structures tool to choose it."
                : ("It does not exist in " + files.file.getName() + ". It needs Minecraft 1.21 or later.");
    }

    @Override
    public Blocks generate(Terrain terrain, int x, Integer y, int z, int rotation, long seed, Integer from, Integer to, boolean relative) {
        return generate(terrain, needsMinecraft ? MinecraftFiles.get() : null, x, y, z, rotation, seed, from, to, relative);
    }

    @Override
    public String toString() {
        return displayName;
    }

    /** Whether this can be placed at the moment, given the available Minecraft files. */
    public boolean isAvailable(MinecraftFiles files) {
        return (! needsMinecraft) || ((files != null) && ((this != TRIAL_CHAMBERS) || files.hasPool("trial_chambers/chamber/end")));
    }

    @Override
    public boolean hasHeightRange() {
        return (cover > 0) || (this == ANCIENT_CITY) || (this == TRIAL_CHAMBERS);
    }

    /** How far below the surface the floor has to stay to have the structure covered. */
    private int requiredCover() {
        return (cover > 0) ? cover : ((this == ANCIENT_CITY) ? 45 : 40);
    }

    /**
     * Pick a height for the floor. This only depends on where the surface and the bottom of the world are, so it works
     * for worlds of any height.
     *
     * @return The height, or null to leave it to the structure, which will then follow the land.
     */
    private Integer pickHeight(Terrain terrain, Random random, int x, int z, Integer from, Integer to, boolean relative) {
        if (! hasHeightRange()) {
            return null;
        }
        final int ground = terrain.ground(x, z), bottom = terrain.minY(), thickness = ground - bottom, limit = ground - requiredCover();
        if (limit < bottom + 6) {
            throw new TooShallowException(displayName, thickness, requiredCover() + 6);
        }
        int lowest = bottom + 8, highest = limit;
        // The parts of the way up from the bottom to the surface at which Minecraft has these in a normal world
        if (this == ANCIENT_CITY) {
            lowest = highest = bottom + Math.max(8, Math.round(thickness * 0.1f));
        } else if (this == TRIAL_CHAMBERS) {
            lowest = bottom + Math.max(8, Math.round(thickness * 0.18f));
            highest = bottom + Math.max(8, Math.round(thickness * 0.33f));
        } else if (this == STRONGHOLD) {
            lowest = bottom + Math.max(8, Math.round(thickness * 0.22f));
        }
        if ((from != null) && (to != null)) {
            lowest = relative ? (ground + 1 - Math.max(from, to)) : Math.min(from, to);
            highest = relative ? (ground + 1 - Math.min(from, to)) : Math.max(from, to);
        }
        highest = Math.max(bottom + 6, Math.min(highest, limit));
        lowest = Math.max(bottom + 6, Math.min(lowest, highest));
        return lowest + random.nextInt(highest - lowest + 1);
    }

    /**
     * Generate the structure.
     *
     * @param y        The height of the floor, or null to choose one.
     * @param from     The lowest height to choose, or null for the usual heights. The same goes for {@code to}.
     * @param relative Whether the heights are given as a number of blocks below the surface.
     * @param rotation The number of clockwise quarter turns, or -1 for a random one.
     */
    public Blocks generate(Terrain terrain, MinecraftFiles files, int x, Integer y, int z, int rotation, long seed, Integer from, Integer to, boolean relative) {
        Random random = new Random(seed * 0x5DEECE66DL + 0xBL);
        Blocks out = new Blocks();
        int r = random.nextInt(4);
        if (rotation >= 0) {
            r = rotation & 3;
        }
        final boolean exact = y != null;
        if (exact && relative) {
            y = Math.max(terrain.minY() + 2, terrain.ground(x, z) + 1 - y);
        }
        if (! exact) {
            y = pickHeight(terrain, random, x, z, from, to, relative);
        }
        final int ground = terrain.ground(x, z);
        switch (this) {
            case DUNGEON:
                SmallStructures.dungeon(out, random, x, y, z, r);
                break;
            case MINESHAFT:
            case MINESHAFT_MESA:
                Mineshaft.build(out, terrain, random, x, y, z, this == MINESHAFT_MESA);
                break;
            case STRONGHOLD:
                Stronghold.build(out, terrain, random, x, y, z, r);
                break;
            case ANCIENT_CITY:
                jigsaw(out, files, terrain, random, x, y, z, r, new Config("ancient_city", "ancient_city/city_center", "minecraft:city_anchor", 7, 116, false, false).buried(exact), 0);
                out.caverns.addAll(out.outline);
                break;
            case TRAIL_RUINS:
                jigsaw(out, files, terrain, random, x, y, z, r, new Config("trail_ruins", "trail_ruins/tower", null, 7, 80, false, false).buried(exact), ground - 14);
                break;
            case TRIAL_CHAMBERS:
                jigsaw(out, files, terrain, random, x, y, z, r, new Config("trial_chambers", "trial_chambers/chamber/end", null, 20, 116, false, false).buried(exact), 0);
                break;
            case BASTION_REMNANT:
                jigsaw(out, files, terrain, random, x, y, z, r, new Config("bastion_remnant", "bastion/starts", null, 6, 80, false, false),
                        Math.max(terrain.lowestGround(x - 16, z - 16, x + 16, z + 16), terrain.fluid(x, z) + 1));
                break;
            case VILLAGE_PLAINS:
            case VILLAGE_DESERT:
            case VILLAGE_SAVANNA:
            case VILLAGE_SNOWY:
            case VILLAGE_TAIGA: {
                String id = name().toLowerCase(java.util.Locale.ROOT);
                jigsaw(out, files, terrain, random, x, y, z, r, new Config(id, id.replace('_', '/') + "/town_centers", null, 6, 80, true, true), ground);
                break;
            }
            case PILLAGER_OUTPOST:
                out.record = "pillager_outpost";
                jigsaw(out, files, terrain, random, x, y, z, r, new Config("pillager_outpost", "pillager_outpost/base_plates", null, 7, 80, true, true), ground);
                break;
            case BURIED_TREASURE:
                SmallStructures.buriedTreasure(out, x, (y != null) ? y : (ground - 2 - random.nextInt(3)), z, r);
                break;
            // For these the given height is that of the floor inside, which is one block up from the ground
            case DESERT_PYRAMID:
                SmallStructures.desertPyramid(out, random, x, (y != null) ? (y - 1) : terrain.averageGround(x - 10, z - 10, x + 10, z + 10), z, r);
                break;
            case JUNGLE_TEMPLE:
                SmallStructures.jungleTemple(out, random, x, (y != null) ? (y - 1) : terrain.averageGround(x - 7, z - 7, x + 7, z + 7), z, r);
                break;
            case DESERT_WELL:
                SmallStructures.desertWell(out, random, x, (y != null) ? y : ground, z, r);
                break;
            case SWAMP_HUT:
                out.record = "swamp_hut";
                SmallStructures.swampHut(out, x, (y != null) ? (y - 3) : terrain.surface(x, z), z, r);
                break;
            case WOODLAND_MANSION:
                Mansion.build(out, files, terrain, random, x, y, z, r);
                break;
            case END_CITY:
                EndCity.build(out, files, terrain, random, x, y, z, r);
                break;
            case NETHER_FORTRESS:
                Fortress.build(out, terrain, random, x, (y != null) ? y : Fortress.pickHeight(terrain, random, x, z), z, r);
                break;
            case OCEAN_MONUMENT:
                Monument.build(out, terrain, random, x, y, z, r);
                break;
            case IGLOO:
                TemplateStructures.igloo(out, files, terrain, random, x, (y != null) ? (y - 1) : null, z, r);
                break;
            case RUINED_PORTAL:
            case RUINED_PORTAL_NETHER:
                TemplateStructures.ruinedPortal(out, files, terrain, random, x, (y != null) ? (y - 1) : null, z, r, this == RUINED_PORTAL_NETHER);
                break;
            case SHIPWRECK:
                TemplateStructures.shipwreck(out, files, terrain, random, x, y, z, r);
                break;
            case OCEAN_RUIN_COLD:
            case OCEAN_RUIN_WARM:
                TemplateStructures.oceanRuin(out, files, terrain, random, x, y, z, r, this == OCEAN_RUIN_WARM);
                break;
            case NETHER_FOSSIL:
                TemplateStructures.netherFossil(out, files, terrain, random, x, y, z, r);
                break;
        }
        return out;
    }

    private static void jigsaw(Blocks out, MinecraftFiles files, Terrain terrain, Random random, int x, Integer y, int z, int rotation, Config config, int defaultY) {
        new JigsawStructure(files, terrain, config, random).build(out, x, y, z, rotation, defaultY);
    }
}
