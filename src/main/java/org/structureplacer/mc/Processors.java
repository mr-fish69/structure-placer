package org.structureplacer.mc;

import org.jnbt.Tag;
import org.structureplacer.gen.Block;
import org.structureplacer.gen.Nbt;
import org.structureplacer.gen.Terrain;

import java.util.*;

/** Minecraft's structure processors, which age, vary and decorate the blocks of a template. */
public final class Processors {
    /** A block on its way into the world. Setting block to null leaves out the block. */
    public static final class Work {
        public final int x, y, z;
        public Block block;
        public Map<String, Tag> nbt;

        public Work(int x, int y, int z, Block block, Map<String, Tag> nbt) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.block = block;
            this.nbt = nbt;
        }
    }

    private final MinecraftFiles files;
    private final Terrain terrain;

    public Processors(MinecraftFiles files, Terrain terrain) {
        this.files = files;
        this.terrain = terrain;
    }

    /** Apply a processor list, given as the id of a list, an inline list or an object containing one. */
    public void apply(Object processors, List<Work> blocks, Random random) {
        List<Object> list;
        if (processors instanceof String) {
            list = Json.list(files.processors((String) processors).get("processors"));
        } else if (processors instanceof List) {
            list = Json.list(processors);
        } else {
            list = Json.list(Json.object(processors).get("processors"));
        }
        for (Object entry: list) {
            Map<String, Object> processor = Json.object(entry);
            switch (type(processor, "processor_type")) {
                case "rule":
                    for (Work work: blocks) {
                        rule(processor, work, random);
                    }
                    break;
                case "block_rot": {
                    double integrity = Json.number(processor.get("integrity"), 1.0);
                    Object rottable = processor.get("rottable_blocks");
                    for (Work work: blocks) {
                        if ((work.block != null) && ((rottable == null) || matches(work.block, rottable)) && (random.nextDouble() > integrity)) {
                            work.block = null;
                        }
                    }
                    break;
                }
                case "block_ignore":
                    for (Work work: blocks) {
                        for (Object ignored: Json.list(processor.get("blocks"))) {
                            if ((work.block != null) && work.block.name.equals(Json.string(Json.object(ignored).get("Name"), ""))) {
                                work.block = null;
                            }
                        }
                    }
                    break;
                case "capped": {
                    int remaining = (int) sample(processor.get("limit"), random);
                    Map<String, Object> delegate = Json.object(processor.get("delegate"));
                    if (! type(delegate, "processor_type").equals("rule")) {
                        break;
                    }
                    List<Work> shuffled = new ArrayList<>(blocks);
                    Collections.shuffle(shuffled, random);
                    for (Work work: shuffled) {
                        if (remaining <= 0) {
                            break;
                        }
                        if (rule(delegate, work, random)) {
                            remaining--;
                        }
                    }
                    break;
                }
                default:
                    // Others, such as protected_blocks, have no meaning here
                    break;
            }
        }
    }

    private static double sample(Object provider, Random random) {
        if (provider instanceof Double) {
            return (Double) provider;
        }
        Map<String, Object> map = Json.object(provider);
        if (map.get("value") instanceof Map) {
            map = Json.object(map.get("value"));
        }
        int min = (int) Json.number(map.get("min_inclusive"), 1), max = (int) Json.number(map.get("max_inclusive"), min);
        return min + random.nextInt(Math.max(1, max - min + 1));
    }

    static String type(Map<String, Object> object, String key) {
        String type = Json.string(object.get(key), "");
        return type.substring(type.indexOf(':') + 1);
    }

    private boolean matches(Block block, Object idTagOrList) {
        if (idTagOrList instanceof List) {
            for (Object id: Json.list(idTagOrList)) {
                if (files.matches(block, (String) id)) {
                    return true;
                }
            }
            return false;
        }
        return files.matches(block, (String) idTagOrList);
    }

    private boolean rule(Map<String, Object> processor, Work work, Random random) {
        if (work.block == null) {
            return false;
        }
        for (Object entry: Json.list(processor.get("rules"))) {
            Map<String, Object> rule = Json.object(entry);
            if (test(Json.object(rule.get("input_predicate")), work.block, random)
                    && test(Json.object(rule.get("location_predicate")), existing(work), random)) {
                Block output = state(Json.object(rule.get("output_state")));
                work.block = output;
                Map<String, Object> modifier = Json.object(rule.get("block_entity_modifier"));
                String modifierType = type(modifier, "type");
                if (modifierType.equals("append_loot")) {
                    work.nbt = Nbt.map("id", "minecraft:brushable_block", "LootTable", Json.string(modifier.get("loot_table"), ""), "LootTableSeed", 0);
                } else if (! modifierType.equals("passthrough")) {
                    work.nbt = null;
                }
                return true;
            }
        }
        return false;
    }

    /** What was there before; only the distinction between land, water and air matters to Minecraft's rules. */
    private Block existing(Work work) {
        if (work.y <= terrain.ground(work.x, work.z)) {
            return Block.of("stone");
        }
        return (work.y <= terrain.fluid(work.x, work.z)) ? Block.WATER : Block.AIR;
    }

    private boolean test(Map<String, Object> predicate, Block block, Random random) {
        switch (type(predicate, "predicate_type")) {
            case "block_match":
                return files.matches(block, Json.string(predicate.get("block"), ""));
            case "random_block_match":
                return files.matches(block, Json.string(predicate.get("block"), "")) && (random.nextDouble() < Json.number(predicate.get("probability"), 0));
            case "blockstate_match":
                return block == state(Json.object(predicate.get("block_state")));
            case "random_blockstate_match":
                return (block == state(Json.object(predicate.get("block_state")))) && (random.nextDouble() < Json.number(predicate.get("probability"), 0));
            case "tag_match":
                return files.matches(block, "#" + Json.string(predicate.get("tag"), ""));
            default:
                return true;
        }
    }

    static Block state(Map<String, Object> state) {
        Map<String, String> properties = new TreeMap<>();
        Json.object(state.get("Properties")).forEach((key, value) -> properties.put(key, String.valueOf(value)));
        return Block.of(Json.string(state.get("Name"), "minecraft:air"), properties);
    }
}
