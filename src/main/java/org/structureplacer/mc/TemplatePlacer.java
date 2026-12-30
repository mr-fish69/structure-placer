package org.structureplacer.mc;

import org.jnbt.StringTag;
import org.jnbt.Tag;
import org.structureplacer.gen.*;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Copies a template into a structure. */
public final class TemplatePlacer {
    private static final Pattern MOB = Pattern.compile("id:\\s*\"([a-z0-9_.-]+:[a-z0-9_./-]+)\"");

    private TemplatePlacer() {
    }

    /** Called for the data markers in some templates, which show where to put loot and mobs. */
    public interface Marker {
        void place(String name, int x, int y, int z);
    }

    /**
     * @param ignoreAir Leave whatever is there where the template has air.
     * @param follow    If not null, move every column of the template to the height of this terrain, as roads do.
     */
    public static void place(Blocks out, StructureFiles files, Template template, int x, int y, int z, int rotation, Object processors,
                             boolean ignoreAir, Terrain follow, Terrain terrain, Random random, Marker marker) {
        Block[] palette = template.palettes.get(random.nextInt(template.palettes.size()));
        List<Processors.Work> blocks = new ArrayList<>(template.cells.size());
        Map<Processors.Work, String> markers = new LinkedHashMap<>();
        for (Template.Cell cell: template.cells) {
            Block block = palette[cell.state];
            Map<String, Tag> nbt = cell.nbt;
            int wx = x + Template.rotX(cell.x, cell.z, rotation), wz = z + Template.rotZ(cell.x, cell.z, rotation);
            int wy = (follow != null) ? (follow.surface(wx, wz) + cell.y) : (y + cell.y);
            if (block.is("structure_block")) {
                if ((marker != null) && Nbt.string(nbt, "mode", "").equals("DATA")) {
                    markers.put(new Processors.Work(wx, wy, wz, null, null), Nbt.string(nbt, "metadata", ""));
                }
                continue;
            } else if (block.is("jigsaw")) {
                String state = Nbt.string(nbt, "final_state", "minecraft:air");
                nbt = null;
                int data = state.indexOf('{');
                if (data >= 0) {
                    // Some mods add the contents of the block. Only the mob in a spawner matters
                    Matcher mob = MOB.matcher(state);
                    state = state.substring(0, data);
                    if (state.endsWith("spawner") && mob.find()) {
                        nbt = Nbt.map("id", "minecraft:mob_spawner", "SpawnData", Nbt.map("entity", Nbt.map("id", mob.group(1))));
                    }
                }
                block = Block.parse(state);
            }
            if (block.is("structure_void") || (ignoreAir && block.isAir())) {
                continue;
            }
            blocks.add(new Processors.Work(wx, wy, wz, block, nbt));
        }
        if (processors != null) {
            new Processors(files, terrain).apply(processors, blocks, random);
        }
        for (Processors.Work work: blocks) {
            if ((work.block == null) || work.block.is("structure_void")) {
                continue;
            }
            Block block = work.block.rotate(rotation);
            if ((work.nbt != null) && work.nbt.containsKey("id")) {
                out.set(work.x, work.y, work.z, block, work.nbt);
            } else {
                String id = blockEntityId(block);
                if (id != null) {
                    Map<String, Tag> nbt = new LinkedHashMap<>((work.nbt != null) ? work.nbt : Collections.emptyMap());
                    nbt.put("id", new StringTag("id", id));
                    out.set(work.x, work.y, work.z, block, nbt);
                } else {
                    out.set(work.x, work.y, work.z, block);
                }
            }
        }
        template.placeEntities(out, x, y, z, rotation);
        markers.forEach((work, name) -> marker.place(name, work.x, work.y, work.z));
    }

    /** The block entity for blocks whose templates do not mention it, but which do not work without it. */
    static String blockEntityId(Block block) {
        String name = block.name.substring(block.name.indexOf(':') + 1);
        if (name.endsWith("_bed")) {
            return "minecraft:bed";
        } else if (name.endsWith("_banner")) {
            return "minecraft:banner";
        }
        switch (name) {
            case "chest": case "trapped_chest": case "barrel": case "furnace": case "blast_furnace": case "smoker": case "brewing_stand":
            case "lectern": case "bell": case "campfire": case "dispenser": case "dropper": case "hopper": case "sculk_sensor":
            case "sculk_shrieker": case "sculk_catalyst": case "decorated_pot": case "vault": case "trial_spawner":
                return "minecraft:" + name;
            case "soul_campfire":
                return "minecraft:campfire";
            case "spawner":
                return "minecraft:mob_spawner";
            default:
                return null;
        }
    }
}
