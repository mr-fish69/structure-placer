package org.structureplacer.gen;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/** An immutable, interned block state which knows how to rotate itself. */
public final class Block {
    private static final Map<String, Block> CACHE = new ConcurrentHashMap<>();
    private static final String[] HORIZONTAL = {"south", "west", "north", "east"};

    public static final Block AIR = of("air"), CAVE_AIR = of("cave_air"), WATER = of("water", "level", "0"), LAVA = of("lava", "level", "0");

    public final String name;
    public final Map<String, String> properties;
    private final Block[] rotations = new Block[4];

    private Block(String name, Map<String, String> properties) {
        this.name = name;
        this.properties = properties;
    }

    public static Block of(String name, String... properties) {
        TreeMap<String, String> map = new TreeMap<>();
        for (int i = 0; i < properties.length; i += 2) {
            map.put(properties[i], properties[i + 1]);
        }
        return of(name, map);
    }

    public static Block of(String name, Map<String, String> properties) {
        String fullName = (name.indexOf(':') == -1) ? ("minecraft:" + name) : name;
        TreeMap<String, String> sorted = new TreeMap<>(properties);
        return CACHE.computeIfAbsent(fullName + sorted, k -> new Block(fullName.intern(), sorted));
    }

    /** Parse the "minecraft:oak_stairs[facing=east,half=bottom]" notation. */
    public static Block parse(String str) {
        int p = str.indexOf('[');
        if (p == -1) {
            return of(str.trim());
        }
        TreeMap<String, String> map = new TreeMap<>();
        for (String part: str.substring(p + 1, str.lastIndexOf(']')).split(",")) {
            int q = part.indexOf('=');
            if (q > 0) {
                map.put(part.substring(0, q).trim(), part.substring(q + 1).trim());
            }
        }
        return of(str.substring(0, p).trim(), map);
    }

    public Block with(String key, String value) {
        TreeMap<String, String> map = new TreeMap<>(properties);
        map.put(key, value);
        return of(name, map);
    }

    public String get(String key) {
        return properties.get(key);
    }

    public boolean is(String shortName) {
        return name.equals("minecraft:" + shortName);
    }

    public boolean isAir() {
        return is("air") || is("cave_air") || is("void_air");
    }

    /** Is this a block which fences, panes and bars should connect to? */
    public boolean isFullBlock() {
        String n = name.substring(name.indexOf(':') + 1);
        return n.endsWith("planks") || n.endsWith("bricks") || n.endsWith("_log") || n.endsWith("sandstone") || n.endsWith("cobblestone")
                || n.endsWith("bookshelf") || n.equals("stone") || n.endsWith("terracotta");
    }

    /** Rotate by a number of clockwise quarter turns, as seen from above. */
    public Block rotate(int steps) {
        steps &= 3;
        if ((steps == 0) || properties.isEmpty()) {
            return this;
        }
        Block result = rotations[steps];
        if (result == null) {
            result = this;
            for (int i = 0; i < steps; i++) {
                result = result.rotateOnce();
            }
            rotations[steps] = result;
        }
        return result;
    }

    public static String rotateDirection(String direction, int steps) {
        for (int i = 0; i < 4; i++) {
            if (HORIZONTAL[i].equals(direction)) {
                return HORIZONTAL[(i + steps) & 3];
            }
        }
        return direction;
    }

    private Block rotateOnce() {
        TreeMap<String, String> map = new TreeMap<>();
        for (Map.Entry<String, String> e: properties.entrySet()) {
            String key = e.getKey(), value = e.getValue();
            switch (key) {
                case "north": case "east": case "south": case "west":
                    key = rotateDirection(key, 1);
                    break;
                case "facing":
                    value = rotateDirection(value, 1);
                    break;
                case "axis":
                    value = value.equals("x") ? "z" : (value.equals("z") ? "x" : value);
                    break;
                case "rotation":
                    value = Integer.toString((Integer.parseInt(value) + 4) & 15);
                    break;
                case "orientation": {
                    int p = value.indexOf('_');
                    value = rotateDirection(value.substring(0, p), 1) + "_" + rotateDirection(value.substring(p + 1), 1);
                    break;
                }
                case "shape":
                    if (name.endsWith("rail")) {
                        value = rotateRail(value);
                    }
                    break;
                default:
                    break;
            }
            map.put(key, value);
        }
        return of(name, map);
    }

    private static String rotateRail(String shape) {
        switch (shape) {
            case "north_south": return "east_west";
            case "east_west": return "north_south";
            case "ascending_north": return "ascending_east";
            case "ascending_east": return "ascending_south";
            case "ascending_south": return "ascending_west";
            case "ascending_west": return "ascending_north";
            case "south_east": return "south_west";
            case "south_west": return "north_west";
            case "north_west": return "north_east";
            case "north_east": return "south_east";
            default: return shape;
        }
    }

    @Override
    public String toString() {
        return name + properties;
    }
}
