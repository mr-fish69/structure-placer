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

    private static final Map<String, Map<String, String>> STAND_INS = new HashMap<>();
    static {
        standIns("leg_processor", "yellow_stained_glass", "stone_bricks", "orange_stained_glass", "stone_bricks");
        standIns("rare_block_processor", "purpur_block", "iron_block");
        standIns("small_dungeon_leg_processor", "yellow_stained_glass", "cobblestone");
        standIns("small_dungeon_ceiling_processor", "orange_stained_glass", "cobblestone");
        standIns("small_dungeon_ceiling_prop_processor", "magenta_stained_glass", "cave_air", "brown_stained_glass", "cave_air");
        standIns("small_dungeon_ceiling_lamp_processor", "cyan_stained_glass", "cave_air");
        standIns("small_nether_dungeon_leg_processor", "orange_terracotta", "nether_bricks");
        standIns("skeleton_dungeon_leg_processor", "blue_stained_glass", "stone_bricks");
        standIns("skeleton_dungeon_ruined_stone_bricks_processor", "yellow_stained_glass", "stone_bricks", "prismarine_brick_slab", "stone_brick_slab");
        standIns("zombie_dungeon_leg_processor", "magenta_stained_glass", "cobblestone", "purpur_slab", "cobblestone_slab");
        standIns("zombie_main_stairs_processor", "warped_stairs", "cobblestone_stairs");
        standIns("zombie_rot_processor", "cyan_terracotta", "cobblestone");
        standIns("zombie_tombstone_spawner_processor", "black_stained_glass", "cave_air");
    }

    private static void standIns(String processor, String... blocks) {
        Map<String, String> map = new HashMap<>();
        for (int i = 0; i < blocks.length; i += 2) {
            map.put(blocks[i], "minecraft:" + blocks[i + 1]);
        }
        STAND_INS.put(processor, map);
    }

    private final StructureFiles files;
    private final Terrain terrain;

    public Processors(StructureFiles files, Terrain terrain) {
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
                            if ((work.block != null) && work.block.name.equals(state(Json.object(ignored)).name)) {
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
                case "reference":
                    // From here on ones which are not Minecraft's own, but which are used by many mods
                    for (Object reference: Json.list(processor.get("processor_lists"))) {
                        apply(reference, blocks, random);
                    }
                    break;
                case "apply_random": {
                    List<Object> options = Json.list(processor.get("processor_lists"));
                    if (! options.isEmpty()) {
                        apply(JigsawStructure.weighted(options, random), blocks, random);
                    }
                    break;
                }
                case "block_swap": {
                    Map<String, Object> swaps = Json.object(processor.get("blocks"));
                    for (Work work: blocks) {
                        Object swap = (work.block != null) ? swaps.get(work.block.name) : null;
                        if (swap instanceof String) {
                            work.block = Block.of((String) swap, work.block.properties);
                        }
                    }
                    break;
                }
                case "random_replace_with_properties_processor":
                case "noise_replace_with_properties_processor":
                case "piece_chance_replace_block_processor": {
                    // Repurposed Structures. Its noise makes patches; replacing part of the blocks comes close enough
                    double probability = Json.number(processor.get("probability"), 0.3);
                    boolean wholePiece = type(processor, "processor_type").startsWith("piece"), chosen = random.nextDouble() < probability;
                    Object output = processor.get("output_block");
                    for (Work work: blocks) {
                        if ((work.block != null) && work.block.name.equals(Json.string(processor.get("input_block"), ""))
                                && (wholePiece ? chosen : (random.nextDouble() < probability))) {
                            work.block = (output instanceof String) ? Block.of((String) output, work.block.properties) : ((output != null) ? state(Json.object(output)) : work.block);
                        }
                    }
                    break;
                }
                case "block_removal_post_processor":
                    for (Work work: blocks) {
                        if ((work.block != null) && Json.list(processor.get("remove_blocks")).contains(work.block.name)) {
                            work.block = Block.AIR;
                        }
                    }
                    break;
                case "leg_processor":
                case "rare_block_processor":
                case "small_dungeon_leg_processor":
                case "small_dungeon_ceiling_processor":
                case "small_dungeon_ceiling_prop_processor":
                case "small_dungeon_ceiling_lamp_processor":
                case "small_nether_dungeon_leg_processor":
                case "skeleton_dungeon_leg_processor":
                case "skeleton_dungeon_ruined_stone_bricks_processor":
                case "zombie_dungeon_leg_processor":
                case "zombie_main_stairs_processor":
                case "zombie_rot_processor":
                case "zombie_tombstone_spawner_processor": {
                    // YUNG's mods, which replace these with code. The coloured blocks should never be seen
                    Map<String, String> replacements = STAND_INS.get(type(processor, "processor_type"));
                    for (Work work: blocks) {
                        String replacement = (work.block != null) ? replacements.get(work.block.name.substring(work.block.name.indexOf(':') + 1)) : null;
                        if (replacement != null) {
                            work.block = Block.of(replacement, work.block.properties);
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
                    && test(Json.object(rule.get("location_predicate")), existing(work), random)
                    && testPosition(Json.object(rule.get("position_predicate")), random)) {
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

    /** Whether a rule which depends on the distance to the start of the piece applies; an average is close enough. */
    private static boolean testPosition(Map<String, Object> predicate, Random random) {
        String type = type(predicate, "predicate_type");
        return type.isEmpty() || type.equals("always_true")
                || (random.nextDouble() < (Json.number(predicate.get("min_chance"), 0) + Json.number(predicate.get("max_chance"), 0)) / 2);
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
            case "always_true":
            case "":
                return true;
            default:
                // A test of some mod's own; not applying the rule is the least likely to do damage
                return false;
        }
    }

    /** Kinds of processors which make no visible difference when they are left out. */
    private static final Set<String> HARMLESS = new HashSet<>(Arrays.asList("structure_void_processor", "waterlogging_when_replacing_water_processor",
            "close_off_fluid_sources_processor", "close_off_air_sources_processor", "tick_blocks_processor", "mineshaft_sky_view_processor",
            "remove_floating_blocks_processor", "condition", "modular_compat", "air_processor", "nop"));
    private static final Set<String> SUPPORTED = new HashSet<>(Arrays.asList("reference", "apply_random", "block_swap", "random_replace_with_properties_processor",
            "noise_replace_with_properties_processor", "piece_chance_replace_block_processor", "block_removal_post_processor"));

    /** Whether a processor list contains processors which only exist as code in a mod, so that the result will not be complete. */
    static boolean needsCode(StructureFiles files, Object processors) {
        List<Object> list = Json.list((processors instanceof List) ? processors
                : ((processors instanceof String) ? files.processors((String) processors) : Json.object(processors)).get("processors"));
        for (Object entry: list) {
            Map<String, Object> processor = Json.object(entry);
            String id = Json.string(processor.get("processor_type"), "minecraft:"), type = type(processor, "processor_type");
            if (id.contains(":") && (! id.startsWith("minecraft:")) && (! HARMLESS.contains(type)) && (! SUPPORTED.contains(type))) {
                return true;
            }
        }
        return false;
    }

    static Block state(Map<String, Object> state) {
        Map<String, String> properties = new TreeMap<>();
        Json.object(state.getOrDefault("Properties", state.get("properties"))).forEach((key, value) -> properties.put(key, String.valueOf(value)));
        return Block.of(Json.string(state.getOrDefault("Name", state.get("id")), "minecraft:air"), properties);
    }
}
