package org.structureplacer.mc;

import org.structureplacer.gen.*;

import java.util.*;

/**
 * Puts together a structure such as a village out of Minecraft's templates, by connecting the jigsaw blocks inside
 * them the way Minecraft does.
 */
public final class JigsawStructure {
    /** The settings Minecraft has for a jigsaw structure. */
    public static final class Config {
        public final String pool, anchor;
        public final int depth, reach;
        /** Follow the land, with houses at the height of the road next to them. */
        public final boolean surface;
        public final boolean expand;
        /** Keep every piece below the surface, unless the user asked for an exact height which is not. */
        public boolean buried, exact;
        /** For structures from mods: how far the first piece is above (or below) the land. */
        public int offset;
        /** For structures from mods: whether to follow the rules for those. */
        public boolean mod;
        /** For structures from mods: whether to bring the land level with the buildings. */
        public boolean level;
        /** The id of the structure, for looking up its pool aliases. */
        public final String id;

        public Config buried(boolean exactHeight) {
            buried = true;
            exact = exactHeight;
            return this;
        }

        public Config(String id, String pool, String anchor, int depth, int reach, boolean surface, boolean expand) {
            this.id = id;
            this.pool = pool;
            this.anchor = anchor;
            this.depth = depth;
            this.reach = reach;
            this.surface = surface;
            this.expand = expand;
        }
    }

    private static final class Element {
        String type, location, feature;
        Object processors;
        boolean terrainMatching, legacy;
        Template template;
        List<Element> parts;
        /** How often this can be used, for mods which limit that, and the name under which it is counted. */
        int maxCount = Integer.MAX_VALUE, minDepth;
        String countName;

        List<Template.Jigsaw> jigsaws() {
            return (parts != null) ? parts.get(0).jigsaws() : ((template != null) ? template.jigsaws : Collections.emptyList());
        }

        Box box(int x, int y, int z, int rotation) {
            if (parts != null) {
                Box box = null;
                for (Element part: parts) {
                    Box partBox = part.box(x, y, z, rotation);
                    box = (box == null) ? partBox : box.union(partBox);
                }
                return box;
            }
            return (template != null) ? template.box(x, y, z, rotation) : new Box(x, y, z, x, y, z);
        }

        int height() {
            return box(0, 0, 0, 0).height();
        }
    }

    /** The space which children may be placed in: inside a box, but not overlapping any of the pieces already there. */
    private static final class Space {
        final Box limit;
        final List<Box> taken = new ArrayList<>();

        Space(Box limit) {
            this.limit = limit;
        }

        boolean fits(Box box) {
            if (! limit.contains(box)) {
                return false;
            }
            for (Box other: taken) {
                if (other.intersects(box)) {
                    return false;
                }
            }
            return true;
        }
    }

    private static final class Piece {
        Element element;
        int x, y, z, rotation, depth;
        /** For structures from mods: the height of the land this belongs to. */
        int plane;
        Box box;
        Space space;
        Space inside;
    }

    private static final class Pool {
        final List<Element> weighted = new ArrayList<>();
        String fallback;
        int maxHeight;
    }

    private final StructureFiles files;
    private final Terrain terrain;
    private final Config config;
    private final Random random;
    private final Map<String, Pool> pools = new HashMap<>();
    private final Map<String, String> aliases = new HashMap<>();
    private final List<Piece> pieces = new ArrayList<>();
    private final Map<String, Integer> counts = new HashMap<>();
    private boolean stayBuried;

    public JigsawStructure(StructureFiles files, Terrain terrain, Config config, Random random) {
        this.files = files;
        this.terrain = terrain;
        this.config = config;
        this.random = random;
        addAliases(Json.list(files.structure(config.id).get("pool_aliases")));
    }

    /** Trial chambers pick the theme of their rooms by giving pools different names. */
    private void addAliases(List<Object> bindings) {
        for (Object entry: bindings) {
            Map<String, Object> binding = Json.object(entry);
            switch (Processors.type(binding, "type")) {
                case "direct":
                    aliases.put(Json.string(binding.get("alias"), ""), Json.string(binding.get("target"), ""));
                    break;
                case "random":
                    aliases.put(Json.string(binding.get("alias"), ""), Json.string(weighted(Json.list(binding.get("targets")), random), "minecraft:empty"));
                    break;
                case "random_group":
                    addAliases(Json.list(weighted(Json.list(binding.get("groups")), random)));
                    break;
                default:
                    break;
            }
        }
    }

    static Object weighted(List<Object> entries, Random random) {
        int total = 0;
        for (Object entry: entries) {
            total += (int) Json.number(Json.object(entry).get("weight"), 1);
        }
        int roll = random.nextInt(Math.max(total, 1));
        for (Object entry: entries) {
            roll -= (int) Json.number(Json.object(entry).get("weight"), 1);
            if (roll < 0) {
                return Json.object(entry).get("data");
            }
        }
        return null;
    }

    public void build(Blocks out, int x, Integer y, int z, int rotation, int defaultY) {
        Pool start = pool(config.pool);
        List<Element> candidates = new ArrayList<>(start.weighted);
        candidates.removeIf(e -> e.type.equals("empty_pool_element"));
        if (candidates.isEmpty()) {
            throw new IllegalArgumentException("Structure pool " + config.pool + " not found in " + files.file.getName());
        }
        Piece first = new Piece();
        first.element = candidates.get(random.nextInt(candidates.size()));
        first.rotation = rotation;
        // Centre the first piece, or its anchor if it has one, on the requested location
        Box box = first.element.box(0, 0, 0, rotation);
        int offsetX = (box.x1 + box.x2) / 2, offsetZ = (box.z1 + box.z2) / 2;
        if (config.anchor != null) {
            for (Template.Jigsaw jigsaw: first.element.jigsaws()) {
                if (jigsaw.name.equals(config.anchor)) {
                    offsetX = Template.rotX(jigsaw.x, jigsaw.z, rotation);
                    offsetZ = Template.rotZ(jigsaw.x, jigsaw.z, rotation);
                }
            }
        }
        first.x = x - offsetX;
        first.z = z - offsetZ;
        first.y = (y != null) ? y : ((config.surface && (! config.mod)) ? terrain.surface(x, z) : defaultY);
        first.plane = first.y - config.offset;
        count(first.element);
        first.box = first.element.box(first.x, first.y, first.z, rotation);
        if (config.buried) {
            if (! config.exact) {
                // Move it down as far as needed for the first piece to be covered
                int excess = first.box.y2 - highestAllowed(first.box);
                if (excess > 0) {
                    first.y = Math.max(first.y - excess, terrain.minY() + 2);
                    first.box = first.element.box(first.x, first.y, first.z, rotation);
                }
            }
            // An exact height which is above ground is respected
            stayBuried = (! config.exact) || (first.box.y2 <= highestAllowed(first.box));
            if (stayBuried && (first.box.y2 > highestAllowed(first.box))) {
                int needed = first.box.height() + 4;
                throw new TooShallowException("This structure", highestAllowed(first.box) + 2 - terrain.minY(), needed);
            }
        }
        first.space = new Space(new Box(x - config.reach, terrain.minY() + 1, z - config.reach, x + config.reach, terrain.maxY(), z + config.reach));
        first.space.taken.add(first.box);
        pieces.add(first);

        PriorityQueue<long[]> queue = new PriorityQueue<>((a, b) -> (a[0] != b[0]) ? Long.compare(b[0], a[0]) : Long.compare(a[1], b[1]));
        queue.add(new long[] {0, 0});
        while (! queue.isEmpty()) {
            addChildren(pieces.get((int) queue.remove()[1]), queue);
        }

        // Bring the land level with the buildings before placing anything, since the roads follow the land
        for (Piece piece: pieces) {
            if (piece.element.feature == null) {
                out.outline.add(piece.box);
                if (config.mod) {
                    // Only what stands on the land counts, not cellars and upper floors
                    if (config.level && (! piece.element.terrainMatching) && (piece.box.x2 > piece.box.x1) && (piece.box.z2 > piece.box.z1)
                            && (piece.box.y1 <= piece.plane + 1) && (piece.box.y2 > piece.plane)) {
                        out.pad(new Box(piece.box.x1, piece.plane, piece.box.z1, piece.box.x2, piece.box.y2, piece.box.z2), piece.plane);
                    }
                } else if (config.surface && (! piece.element.terrainMatching) && (piece.box.x2 > piece.box.x1) && (piece.box.z2 > piece.box.z1)
                        && isOutermost(piece)) {
                    out.pad(piece.box, piece.y);
                }
            }
        }
        Terrain levelled = new LevelledTerrain(terrain, out.pads);
        for (Piece piece: pieces) {
            place(out, piece.element, piece, config.surface ? levelled : terrain);
        }
        out.floorY = first.y;
    }

    /** The highest y a piece may reach while leaving two blocks of ground on top of it everywhere. */
    private int highestAllowed(Box box) {
        int lowest = Integer.MAX_VALUE;
        for (int x = box.x1; x <= box.x2; x++) {
            for (int z = box.z1; z <= box.z2; z++) {
                lowest = Math.min(lowest, terrain.ground(x, z));
            }
        }
        return lowest - 2;
    }

    /** Whether a piece stands on the land, rather than being inside or on top of another one. */
    private boolean isOutermost(Piece piece) {
        for (Piece other: pieces) {
            if ((other != piece) && (! other.element.terrainMatching) && (other.element.feature == null) && (other.box.y1 < piece.box.y1)
                    && other.box.intersects(new Box(piece.box.x1, other.box.y1, piece.box.z1, piece.box.x2, other.box.y1, piece.box.z2))) {
                return false;
            }
        }
        return true;
    }

    private Pool pool(String id) {
        return pools.computeIfAbsent(aliases.getOrDefault(id, id), k -> {
            Pool pool = new Pool();
            Map<String, Object> json = files.pool(k);
            pool.fallback = Json.string(json.get("fallback"), "minecraft:empty");
            for (Object entry: Json.list(json.get("elements"))) {
                Element element = element(Json.object(Json.object(entry).get("element")));
                for (int i = (int) Json.number(Json.object(entry).get("weight"), 1); i > 0; i--) {
                    pool.weighted.add(element);
                }
                if ((element.template != null) || (element.parts != null)) {
                    pool.maxHeight = Math.max(pool.maxHeight, element.height());
                }
            }
            return pool;
        });
    }

    private Element element(Map<String, Object> json) {
        if (json.get("delegate") instanceof Map) {
            // Some mods wrap an element to limit how often it is used
            Element element = element(Json.object(json.get("delegate")));
            limit(element, json);
            return element;
        }
        Element element = new Element();
        limit(element, json);
        element.type = Processors.type(json, "element_type");
        if (element.type.isEmpty()) {
            element.type = "empty_pool_element";
        }
        element.processors = json.get("processors");
        element.terrainMatching = "terrain_matching".equals(Json.string(json.get("projection"), ""));
        element.legacy = element.type.startsWith("legacy");
        if (element.type.equals("list_pool_element")) {
            element.parts = new ArrayList<>();
            for (Object part: Json.list(json.get("elements"))) {
                element.parts.add(element(Json.object(part)));
            }
        } else if (element.type.equals("feature_pool_element")) {
            element.feature = Json.string(json.get("feature"), "");
        } else if (! element.type.equals("empty_pool_element")) {
            element.location = Json.string(json.get("location"), "");
            // Minecraft itself refers to a few templates which do not exist, and ignores them
            element.template = files.hasTemplate(element.location) ? files.template(element.location) : null;
        }
        return element;
    }

    /** Whether some of the pieces are finished by code of the mod, which this plugin does not have. */
    public static boolean needsCode(StructureFiles files, String startPool) {
        Set<String> seen = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        Set<Object> processors = new HashSet<>();
        queue.add(startPool);
        seen.add(startPool);
        while (! queue.isEmpty()) {
            Map<String, Object> json = files.pool(queue.remove());
            List<Object> elements = new ArrayList<>(Json.list(json.get("elements")));
            Set<String> pools = new HashSet<>();
            pools.add(Json.string(json.get("fallback"), "minecraft:empty"));
            for (int i = 0; i < elements.size(); i++) {
                Map<String, Object> element = Json.object(elements.get(i));
                for (String key: new String[] {"element", "delegate"}) {
                    if (element.get(key) instanceof Map) {
                        element = Json.object(element.get(key));
                    }
                }
                elements.addAll(Json.list(element.get("elements")));
                Object list = element.get("processors");
                if ((list != null) && processors.add(list) && Processors.needsCode(files, list)) {
                    return true;
                }
                String location = Json.string(element.get("location"), "");
                if ((! location.isEmpty()) && files.hasTemplate(location)) {
                    files.template(location).jigsaws.forEach(jigsaw -> pools.add(jigsaw.pool));
                }
            }
            pools.forEach(pool -> {
                if (seen.add(pool)) {
                    queue.add(pool);
                }
            });
        }
        return false;
    }

    private static void limit(Element element, Map<String, Object> json) {
        for (String key: new String[] {"max_count", "limit", "count"}) {
            if (json.get(key) instanceof Double) {
                element.maxCount = (int) Json.number(json.get(key), 0);
                element.countName = Json.string(json.get("name"), Json.string(json.get("id"), Json.string(Json.object(json.get("delegate")).get("location"), Json.string(json.get("location"), "?"))));
            }
        }
        element.minDepth = Math.max(element.minDepth, (int) Json.number(json.getOrDefault("min_required_depth", json.get("min_depth")), 0));
    }

    private static int stepX(String direction) {
        return direction.equals("east") ? 1 : (direction.equals("west") ? -1 : 0);
    }

    private static int stepY(String direction) {
        return direction.equals("up") ? 1 : (direction.equals("down") ? -1 : 0);
    }

    private static int stepZ(String direction) {
        return direction.equals("south") ? 1 : (direction.equals("north") ? -1 : 0);
    }

    private static final String[][] OPPOSITES = {{"up", "down"}, {"north", "south"}, {"east", "west"}};

    private static boolean opposite(String a, String b) {
        for (String[] pair: OPPOSITES) {
            if ((pair[0].equals(a) && pair[1].equals(b)) || (pair[0].equals(b) && pair[1].equals(a))) {
                return true;
            }
        }
        return false;
    }

    private void addChildren(Piece parent, Queue<long[]> queue) {
        List<Template.Jigsaw> jigsaws = new ArrayList<>(parent.element.jigsaws());
        Collections.shuffle(jigsaws, random);
        jigsaws.sort((a, b) -> Integer.compare(b.selectionPriority, a.selectionPriority));
        for (Template.Jigsaw jigsaw: jigsaws) {
            String front = Block.rotateDirection(jigsaw.front, parent.rotation), top = Block.rotateDirection(jigsaw.top, parent.rotation);
            int px = parent.x + Template.rotX(jigsaw.x, jigsaw.z, parent.rotation), py = parent.y + jigsaw.y, pz = parent.z + Template.rotZ(jigsaw.x, jigsaw.z, parent.rotation);
            int tx = px + stepX(front), ty = py + stepY(front), tz = pz + stepZ(front);
            Pool pool = pool(jigsaw.pool);
            List<Element> candidates = new ArrayList<>();
            if (parent.depth < config.depth) {
                candidates.addAll(pool.weighted);
                Collections.shuffle(candidates, random);
            }
            List<Element> fallback = new ArrayList<>(pool(pool.fallback).weighted);
            Collections.shuffle(fallback, random);
            candidates.addAll(fallback);

            Space space;
            if (parent.box.contains(tx, ty, tz)) {
                if (parent.inside == null) {
                    parent.inside = new Space(parent.box);
                }
                space = parent.inside;
            } else {
                space = parent.space;
            }
            Set<Element> tried = Collections.newSetFromMap(new IdentityHashMap<>());
            for (Element candidate: candidates) {
                if (candidate.type.equals("empty_pool_element")) {
                    break;
                }
                if ((! tried.add(candidate)) || (parent.depth + 1 < candidate.minDepth)
                        || ((candidate.countName != null) && (counts.getOrDefault(candidate.countName, 0) >= candidate.maxCount))) {
                    continue;
                }
                Piece child = (candidate.feature != null)
                        ? featurePiece(parent, candidate, jigsaw, front, tx, ty, tz)
                        : attach(parent, candidate, jigsaw, front, top, py, tx, ty, tz, space);
                if (child != null) {
                    count(candidate);
                    child.depth = parent.depth + 1;
                    child.space = space;
                    pieces.add(child);
                    if (child.depth <= config.depth) {
                        queue.add(new long[] {jigsaw.placementPriority, pieces.size() - 1});
                    }
                    break;
                }
            }
        }
    }

    private void count(Element element) {
        if (element.countName != null) {
            counts.merge(element.countName, 1, Integer::sum);
        }
    }

    /** Features (hay piles, trees and so on) have a single connection called "bottom", facing down. */
    private Piece featurePiece(Piece parent, Element element, Template.Jigsaw jigsaw, String front, int tx, int ty, int tz) {
        if ((! front.equals("up")) || (! jigsaw.target.equals("minecraft:bottom"))) {
            return null;
        }
        Piece piece = new Piece();
        piece.element = element;
        piece.x = tx;
        piece.y = parent.element.terrainMatching ? (terrain.surface(tx, tz) + 1) : ty;
        piece.z = tz;
        piece.box = new Box(tx, piece.y, tz, tx, piece.y, tz);
        return piece;
    }

    private Piece attach(Piece parent, Element element, Template.Jigsaw jigsaw, String front, String top, int py, int tx, int ty, int tz, Space space) {
        List<Integer> rotations = new ArrayList<>(Arrays.asList(0, 1, 2, 3));
        Collections.shuffle(rotations, random);
        for (int rotation: rotations) {
            List<Template.Jigsaw> childJigsaws = new ArrayList<>(element.jigsaws());
            Collections.shuffle(childJigsaws, random);
            for (Template.Jigsaw childJigsaw: childJigsaws) {
                if ((! jigsaw.target.equals(childJigsaw.name))
                        || (! opposite(front, Block.rotateDirection(childJigsaw.front, rotation)))
                        || (jigsaw.aligned && (! top.equals(Block.rotateDirection(childJigsaw.top, rotation))))) {
                    continue;
                }
                Piece child = new Piece();
                child.element = element;
                child.rotation = rotation;
                child.x = tx - Template.rotX(childJigsaw.x, childJigsaw.z, rotation);
                child.z = tz - Template.rotZ(childJigsaw.x, childJigsaw.z, rotation);
                if ((! config.surface) || ((! parent.element.terrainMatching) && (! element.terrainMatching))) {
                    child.y = ty - childJigsaw.y;
                    child.plane = parent.plane;
                } else {
                    child.plane = terrain.surface(tx - stepX(front), tz - stepZ(front));
                    child.y = terrain.surface(tx - stepX(front), tz - stepZ(front)) + 1 - childJigsaw.y;
                }
                child.box = element.box(child.x, child.y, child.z, rotation);
                if (config.expand && (child.box.height() <= 16)) {
                    // Make sure there is room for whatever will be attached inside this piece, for instance a house on
                    // top of its yard
                    int needed = 0;
                    for (Template.Jigsaw inner: element.jigsaws()) {
                        String innerFront = Block.rotateDirection(inner.front, rotation);
                        int ix = child.x + Template.rotX(inner.x, inner.z, rotation) + stepX(innerFront);
                        int iz = child.z + Template.rotZ(inner.x, inner.z, rotation) + stepZ(innerFront);
                        if (child.box.contains(ix, child.y + inner.y + stepY(innerFront), iz)) {
                            Pool innerPool = pool(inner.pool);
                            needed = Math.max(needed, Math.max(innerPool.maxHeight, pool(innerPool.fallback).maxHeight));
                        }
                    }
                    if (needed > 0) {
                        Box b = child.box;
                        child.box = new Box(b.x1, b.y1, b.z1, b.x2, b.y1 + Math.max(needed + 1, b.height() - 1), b.z2);
                    }
                }
                if (space.fits(child.box) && ((! stayBuried) || (child.box.y2 <= highestAllowed(child.box)))) {
                    space.taken.add(child.box);
                    return child;
                }
            }
        }
        return null;
    }

    private void place(Blocks out, Element element, Piece piece, Terrain land) {
        if (element.parts != null) {
            for (Element part: element.parts) {
                place(out, part, piece, land);
            }
            return;
        }
        if (element.template == null) {
            pile(out, element.feature, piece, land);
            return;
        }
        TemplatePlacer.place(out, files, element.template, piece.x, piece.y, piece.z, piece.rotation, element.processors,
                element.legacy, element.terrainMatching ? land : null, terrain, random, null);
    }

    private void pile(Blocks out, String feature, Piece piece, Terrain land) {
        if (feature == null) {
            return;
        }
        Block block;
        switch (feature.substring(feature.indexOf(':') + 1)) {
            case "pile_hay": block = Block.of("hay_block", "axis", "y"); break;
            case "pile_melon": block = Block.of("melon"); break;
            case "pile_pumpkin": block = Block.of("pumpkin"); break;
            case "pile_snow": block = Block.of("snow_block"); break;
            case "pile_ice": block = Block.of("packed_ice"); break;
            default: return; // Trees and flowers are left to WorldPainter
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                double distance = Math.sqrt(dx * dx + dz * dz) + random.nextDouble() * 0.8;
                for (int dy = 0; dy < 2.6 - distance; dy++) {
                    int x = piece.x + dx, z = piece.z + dz, y = land.surface(x, z) + 1 + dy;
                    if ((out.get(x, y, z) == null) && (Math.abs(y - piece.y) <= 3)) {
                        out.set(x, y, z, block, Blocks.IF_OPEN);
                    }
                }
            }
        }
    }
}
