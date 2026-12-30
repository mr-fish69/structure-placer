package org.structureplacer.mods;

import org.structureplacer.Structure;
import org.structureplacer.StructureType.Group;
import org.structureplacer.gen.*;
import org.structureplacer.mc.JigsawStructure;
import org.structureplacer.mc.Json;
import org.structureplacer.mc.Template;
import org.structureplacer.mc.TemplatePlacer;

import java.awt.Color;
import java.util.*;

/** A structure from a mod or datapack: either a complete one, or one of its building pieces by itself. */
public final class ModStructure implements Structure {
    static final String COMPLETE = "mod:", PIECE = "piece:";
    /** The largest distance pieces may be from the start. Together with that this stays within what is exported. */
    private static final int MAX_REACH = 116;
    /** What Minecraft's normal world looks like, which mods base their heights on. */
    private static final int NORMAL_BOTTOM = -64, NORMAL_SURFACE = 62;

    private final ModFiles files;
    private final String id;
    private final boolean piece;
    private String displayName;
    private Group group = Group.SURFACE;
    // For complete structures only
    private String pool, anchor, adaptation;
    private int depth, reach;
    private boolean expand, waterlog, onLand;
    private Object startHeight;
    private Boolean needsCode;

    private ModStructure(ModFiles files, String id, boolean piece) {
        this.files = files;
        this.id = id;
        this.piece = piece;
    }

    static ModStructure piece(ModFiles files, String id) {
        ModStructure structure = new ModStructure(files, id, true);
        structure.displayName = id.substring(id.indexOf(':') + 1);
        return structure;
    }

    /** Read a structure, or return null if it is of a kind which is made with code. */
    static ModStructure complete(ModFiles files, String id) {
        Map<String, Object> json = files.structure(id);
        if (json.get("config") instanceof Map) {
            // The format of Minecraft 1.18
            Map<String, Object> combined = new HashMap<>(json);
            combined.putAll(Json.object(json.get("config")));
            json = combined;
        }
        if (! (json.get("start_pool") instanceof String)) {
            return null;
        }
        ModStructure s = new ModStructure(files, id, false);
        s.displayName = makeName(id);
        s.pool = (String) json.get("start_pool");
        s.anchor = Json.string(json.get("start_jigsaw_name"), null);
        s.adaptation = Json.string(json.get("terrain_adaptation"), "none");
        s.depth = Math.max(0, Math.min(128, (int) Json.number(json.get("size"), 6)));
        Object distance = json.get("max_distance_from_center");
        s.reach = Math.min(MAX_REACH, (int) Json.number((distance instanceof Map) ? Json.object(distance).get("horizontal") : distance, 80));
        s.expand = Boolean.TRUE.equals(json.get("use_expansion_hack"));
        s.waterlog = ! "ignore_waterlogging".equals(Json.string(json.get("liquid_settings"), ""));
        s.startHeight = json.get("start_height");
        String heightmap = Json.string(json.get("project_start_to_heightmap"), null), type = Json.string(json.get("type"), "");
        s.onLand = heightmap != null;

        Object biomes = json.get("biomes");
        int usualHeight = height(s.startHeight, null);
        if (type.contains("nether") || files.biomesMention(biomes, "nether", "crimson", "warped", "basalt", "soul_sand")) {
            s.group = Group.NETHER;
        } else if (files.biomesMention(biomes, "the_end", "is_end", "end_highlands", "end_midlands", "end_barrens", "small_end")) {
            s.group = Group.END;
        } else if (s.onLand) {
            s.group = (usualHeight < -10) ? Group.UNDERGROUND : (heightmap.startsWith("OCEAN_FLOOR") ? Group.OCEAN : Group.SURFACE);
        } else {
            s.group = ((usualHeight <= NORMAL_SURFACE) || Json.string(json.get("step"), "").startsWith("underground")) ? Group.UNDERGROUND : Group.SURFACE;
        }
        return s;
    }

    /** Turn "ctov:small/village_beach" into "Village beach (small)". */
    private static String makeName(String id) {
        String path = id.substring(id.indexOf(':') + 1);
        int p = path.lastIndexOf('/');
        String name = path.substring(p + 1).replace('_', ' ').trim();
        name = name.isEmpty() ? path : (Character.toUpperCase(name.charAt(0)) + name.substring(1));
        return (p > 0) ? (name + " (" + path.substring(0, p).replace('_', ' ').replace("/", ", ") + ")") : name;
    }

    /** Choose a height from one of Minecraft's height providers, or the middle one if random is null. */
    private static int height(Object provider, Random random) {
        Map<String, Object> map = Json.object(provider);
        if (map.get("value") instanceof Map) {
            return height(map.get("value"), random);
        } else if (map.get("absolute") instanceof Double) {
            return (int) Json.number(map.get("absolute"), 0);
        } else if (map.get("above_bottom") instanceof Double) {
            return NORMAL_BOTTOM + (int) Json.number(map.get("above_bottom"), 0);
        } else if (map.get("below_top") instanceof Double) {
            return 319 - (int) Json.number(map.get("below_top"), 0);
        } else if (map.containsKey("min_inclusive")) {
            int min = height(map.get("min_inclusive"), random), max = Math.max(min, height(map.get("max_inclusive"), random));
            return (random != null) ? (min + random.nextInt(max - min + 1)) : ((min + max) / 2);
        }
        return 0;
    }

    @Override
    public String getId() {
        return (piece ? PIECE : COMPLETE) + id;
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
        return files.name;
    }

    public boolean isPiece() {
        return piece;
    }

    @Override
    public int getColour() {
        return Color.HSBtoRGB((id.hashCode() & 0xFFFF) / 65536f, 0.55f, 0.95f) & 0xFFFFFF;
    }

    @Override
    public int getSize() {
        if (piece) {
            // Not worth reading the file for while making a list
            return 32;
        }
        return Math.min(2 * reach, 24 + 24 * depth);
    }

    @Override
    public int getReach() {
        if (! piece) {
            return 128;
        }
        Template template = files.template(id);
        return Math.max(128, Math.max(template.sizeX, template.sizeZ) / 2 + 12);
    }

    @Override
    public boolean hasHeightRange() {
        return piece || (group == Group.UNDERGROUND);
    }

    @Override
    public String getProblem() {
        if (piece || files.hasPool(pool)) {
            return null;
        }
        String namespace = pool.contains(":") ? pool.substring(0, pool.indexOf(':')) : "minecraft";
        return namespace.equals("minecraft") ? "It needs the files of your Minecraft installation. Click \"Minecraft version\" in the Structures tool to choose it."
                : ("It needs parts of another mod, \"" + namespace + "\". Add that one too.");
    }

    @Override
    public synchronized String getRemark() {
        if ((! piece) && (needsCode == null)) {
            needsCode = JigsawStructure.needsCode(files, pool);
        }
        return (piece || (! needsCode)) ? null
                : "This mod finishes this structure with its own code, so some blocks may differ from the real one. Check it in the game first.";
    }

    @Override
    public Blocks generate(Terrain terrain, int x, Integer y, int z, int rotation, long seed, Integer from, Integer to, boolean relative) {
        Random random = new Random(seed * 0x5DEECE66DL + 0xBL);
        int r = random.nextInt(4);
        if (rotation >= 0) {
            r = rotation & 3;
        }
        final int ground = terrain.ground(x, z), bottom = terrain.minY(), usual = height(startHeight, random);
        final boolean exact = y != null;
        if (exact && relative) {
            y = Math.max(bottom + 2, ground + 1 - y);
        } else if ((! exact) && (from != null) && (to != null) && hasHeightRange()) {
            int lowest = relative ? (ground + 1 - Math.max(from, to)) : Math.min(from, to), highest = relative ? (ground + 1 - Math.min(from, to)) : Math.max(from, to);
            lowest = Math.max(lowest, bottom + 2);
            y = lowest + random.nextInt(Math.max(0, highest - lowest) + 1);
        }
        Blocks out = new Blocks();
        if (piece) {
            buildPiece(out, terrain, random, x, y, z, r);
        } else {
            build(out, terrain, random, x, y, z, r, exact, usual);
        }
        return out;
    }

    private void buildPiece(Blocks out, Terrain terrain, Random random, int x, Integer y, int z, int r) {
        Template template = files.template(id);
        if (template.cells.isEmpty()) {
            throw new IllegalArgumentException("it is empty");
        }
        int px = x - Template.rotX(template.sizeX / 2, template.sizeZ / 2, r), pz = z - Template.rotZ(template.sizeX / 2, template.sizeZ / 2, r);
        Box box = template.box(px, 0, pz, r);
        boolean dry = terrain.fluid(x, z) <= terrain.ground(x, z);
        // The lowest layer is usually the floor, which goes in the place of the top layer of the ground
        int bottom = (y != null) ? y : terrain.averageGround(box.x1, box.z1, box.x2, box.z2);
        box = box.moved(0, bottom, 0);
        TemplatePlacer.place(out, files, template, px, bottom, pz, r, null, false, null, terrain, random, null);
        if (dry && (y == null)) {
            out.pad(box, bottom);
        }
        out.waterlog = true;
        out.floorY = bottom;
        out.outline.add(box);
    }

    private void build(Blocks out, Terrain terrain, Random random, int x, Integer y, int z, int r, boolean exact, int usual) {
        final int ground = terrain.ground(x, z), surface = terrain.surface(x, z), bottom = terrain.minY();
        final boolean underground = group == Group.UNDERGROUND, dry = terrain.fluid(x, z) <= ground;
        JigsawStructure.Config config = new JigsawStructure.Config(id, pool, anchor, depth, reach, onLand || (! underground), expand);
        config.mod = true;
        int start;
        if (onLand) {
            // A height above or below the land
            config.offset = usual;
            start = ((group == Group.OCEAN) ? ground : surface) + usual;
        } else if (underground) {
            // As far up from the bottom to the surface as it is in a normal world
            start = bottom + Math.round((ground - bottom) * (usual - NORMAL_BOTTOM) / (float) (NORMAL_SURFACE - NORMAL_BOTTOM));
            start = Math.max(bottom + 6, Math.min(ground, start));
            config.buried(exact);
        } else if (group == Group.SURFACE) {
            // Up in the air
            config.offset = usual - NORMAL_SURFACE;
            start = surface + config.offset;
        } else {
            // The heights for the Nether are for a landscape without a sky, so follow the land instead
            start = Math.max(terrain.lowestGround(x - 12, z - 12, x + 12, z + 12), terrain.fluid(x, z) + 1);
        }
        if (y != null) {
            // The height which was asked for is that of the ground floor, not of a cellar
            config.offset = underground ? 0 : Math.min(0, Math.max(config.offset, -10));
            start = y + config.offset;
        }
        boolean fits = adaptation.startsWith("minecraft:beard") || adaptation.startsWith("beard");
        config.level = (! underground) && (fits || (dry && onLand && (config.offset <= 0)));
        new JigsawStructure(files, terrain, config, random).build(out, x, start, z, r, start);
        out.waterlog = waterlog;
        if (! underground) {
            out.floorY -= Math.min(0, config.offset);
        }
    }

    @Override
    public String toString() {
        return displayName;
    }
}
