package org.structureplacer.mods;

import org.structureplacer.mc.Json;
import org.structureplacer.mc.MinecraftFiles;
import org.structureplacer.mc.StructureFiles;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A mod or datapack which the user has added, and the structures in it. */
public final class ModFiles extends StructureFiles {
    private static final Pattern TOML_NAME = Pattern.compile("(?m)^\\s*displayName\\s*=\\s*(?:\"([^\"]+)\"|'([^']+)')");

    public final String name;
    /** The complete structures, put together the way the mod does. */
    final List<ModStructure> structures = new ArrayList<>();
    /** Every template by itself. */
    final List<ModStructure> pieces = new ArrayList<>();

    ModFiles(File file) throws IOException {
        super(file, true);
        name = findName();
        for (String id: ids("worldgen/structure", ".json")) {
            try {
                ModStructure structure = ModStructure.complete(this, id);
                if (structure != null) {
                    structures.add(structure);
                }
            } catch (RuntimeException e) {
                // One damaged file is no reason to do without the others
            }
        }
        for (String id: ids("structure", ".nbt")) {
            pieces.add(ModStructure.piece(this, id));
        }
        if (structures.isEmpty() && pieces.isEmpty()) {
            throw new IOException(file.getName() + " contains no structure files.\nIf it does add structures to the game, it makes them with code, which this plugin can't use.");
        }
    }

    private String findName() {
        for (String description: new String[] {"fabric.mod.json", "quilt.mod.json"}) {
            if (descriptions.containsKey(description)) {
                try {
                    Map<String, Object> json = Json.object(Json.parse(descriptions.get(description)));
                    Object found = json.get("name");
                    if (found == null) {
                        found = Json.object(Json.object(json.get("quilt_loader")).get("metadata")).get("name");
                    }
                    if ((found instanceof String) && (! ((String) found).contains("${"))) {
                        return (String) found;
                    }
                } catch (RuntimeException e) {
                    // Use the name of the file
                }
            }
        }
        for (String description: new String[] {"META-INF/neoforge.mods.toml", "META-INF/mods.toml"}) {
            Matcher matcher = TOML_NAME.matcher(descriptions.getOrDefault(description, ""));
            if (matcher.find()) {
                String found = (matcher.group(1) != null) ? matcher.group(1) : matcher.group(2);
                if (! found.contains("${")) {
                    return found;
                }
            }
        }
        String fileName = file.getName();
        int p = fileName.lastIndexOf('.');
        return (p > 0) ? fileName.substring(0, p) : fileName;
    }

    /** The other mods and Minecraft are searched too, since many mods use parts of those. */
    @Override
    protected List<StructureFiles> searchPath() {
        List<StructureFiles> path = new ArrayList<>();
        path.add(this);
        for (ModFiles other: ModLibrary.loaded()) {
            if (other != this) {
                path.add(other);
            }
        }
        MinecraftFiles minecraft = MinecraftFiles.get();
        if (minecraft != null) {
            path.add(minecraft);
        }
        return path;
    }

    /** Whether a biome id, or tag starting with '#', is about any of the specified words. */
    boolean biomesMention(Object biomes, String... words) {
        List<Object> list = (biomes instanceof List) ? Json.list(biomes) : Collections.singletonList(biomes);
        for (Object entry: list) {
            if (! (entry instanceof String)) {
                continue;
            }
            Set<String> ids = new HashSet<>();
            ids.add((String) entry);
            if (((String) entry).startsWith("#")) {
                ids.addAll(tag(((String) entry).substring(1), "tags/worldgen/biome"));
            }
            for (String id: ids) {
                for (String word: words) {
                    if (id.contains(word)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    void othersChanged() {
        clearTags();
    }

    @Override
    public String toString() {
        return name;
    }
}
