package org.structureplacer.mc;

import org.jnbt.CompoundTag;
import org.jnbt.NBTInputStream;
import org.structureplacer.gen.Block;

import java.io.*;
import java.lang.ref.SoftReference;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * The structure templates and the data which goes with them from a jar or zip file. The file is read into memory once and
 * then closed again, so nothing is prevented from using it.
 */
public class StructureFiles {
    private static final Pattern DATA = Pattern.compile("(.*/)?(data/[^/]+/(?:structures?/.+\\.nbt"
            + "|(?:worldgen/(?:template_pool|processor_list|structure|configured_structure_feature)|tags/blocks?|tags/worldgen/biome)/.+\\.json))");
    private static final int MAX_NESTING = 3;

    public final File file;
    protected final Map<String, byte[]> entries = new HashMap<>();
    /** Small text files from which the name of a mod can be found. */
    protected final Map<String, String> descriptions = new HashMap<>();
    private final Map<String, SoftReference<Template>> templates = new ConcurrentHashMap<>();
    private final Map<String, Object> jsons = new ConcurrentHashMap<>();
    private final Map<String, Set<String>> tags = new ConcurrentHashMap<>();

    protected StructureFiles(File file, boolean mod) throws IOException {
        this.file = file;
        try (InputStream in = new BufferedInputStream(new FileInputStream(file), 1 << 16)) {
            read(in, mod, 0);
        }
    }

    private void read(InputStream in, boolean mod, int nesting) throws IOException {
        ZipInputStream zip = new ZipInputStream(in);
        for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
            String name = entry.getName().replace('\\', '/');
            if (entry.isDirectory()) {
                continue;
            }
            Matcher matcher = DATA.matcher(name);
            if (matcher.matches()) {
                boolean root = matcher.group(1) == null;
                if ((! root) && (! mod)) {
                    continue;
                }
                // Folder names changed from plural to singular in Minecraft 1.21
                String path = matcher.group(2).replaceFirst("^(data/[^/]+)/structures/", "$1/structure/").replaceFirst("^(data/[^/]+/tags)/blocks/", "$1/block/")
                        .replaceFirst("^(data/[^/]+/worldgen)/configured_structure_feature/", "$1/structure/");
                // Data in the usual place goes before what is in subfolders, such as optional packs, or in bundled mods
                if ((root && (nesting == 0)) || (! entries.containsKey(path))) {
                    entries.put(path, zip.readAllBytes());
                }
            } else if (mod && name.endsWith(".jar") && (nesting < MAX_NESTING)) {
                read(new ByteArrayInputStream(zip.readAllBytes()), true, nesting + 1);
            } else if (mod && (nesting == 0) && (name.equals("fabric.mod.json") || name.equals("quilt.mod.json") || name.equals("META-INF/mods.toml") || name.equals("META-INF/neoforge.mods.toml"))) {
                descriptions.put(name, new String(zip.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
    }

    /** Where to look for things, in order. Always starts with this file itself. */
    protected List<StructureFiles> searchPath() {
        return Collections.singletonList(this);
    }

    private StructureFiles owner(String path) {
        if (entries.containsKey(path)) {
            return this;
        }
        for (StructureFiles files: searchPath()) {
            if (files.entries.containsKey(path)) {
                return files;
            }
        }
        return null;
    }

    protected static String path(String id, String folder, String extension) {
        int p = id.indexOf(':');
        return "data/" + ((p == -1) ? "minecraft" : id.substring(0, p)) + "/" + folder + "/" + id.substring(p + 1) + extension;
    }

    /** The ids of everything in this file itself (not the others on the search path) of a certain kind, sorted. */
    protected List<String> ids(String folder, String extension) {
        Pattern pattern = Pattern.compile("data/([^/]+)/" + folder + "/(.+)" + Pattern.quote(extension));
        List<String> result = new ArrayList<>();
        for (String entry: entries.keySet()) {
            Matcher matcher = pattern.matcher(entry);
            if (matcher.matches()) {
                result.add(matcher.group(1) + ":" + matcher.group(2));
            }
        }
        Collections.sort(result);
        return result;
    }

    public boolean hasPool(String id) {
        return owner(path(id, "worldgen/template_pool", ".json")) != null;
    }

    public boolean hasTemplate(String id) {
        return owner(path(id, "structure", ".nbt")) != null;
    }

    public Template template(String id) {
        String path = path(id, "structure", ".nbt");
        StructureFiles owner = owner(path);
        if (owner == null) {
            throw new IllegalArgumentException("Structure " + id + " not found in " + file.getName());
        }
        // Large mods have thousands of templates, so let the ones which are not in use go when memory runs low
        SoftReference<Template> reference = owner.templates.get(path);
        Template template = (reference != null) ? reference.get() : null;
        if (template == null) {
            template = read(id, owner.entries.get(path));
            owner.templates.put(path, new SoftReference<>(template));
        }
        return template;
    }

    private static Template read(String id, byte[] data) {
        boolean compressed = (data.length > 2) && ((data[0] & 0xFF) == 0x1F) && ((data[1] & 0xFF) == 0x8B);
        InputStream raw = new ByteArrayInputStream(data);
        try (NBTInputStream in = new NBTInputStream(compressed ? new GZIPInputStream(raw) : raw)) {
            return new Template(((CompoundTag) in.readTag()).getValue());
        } catch (IOException | RuntimeException e) {
            throw new IllegalArgumentException("Could not read structure " + id, e);
        }
    }

    /** The ids of all templates in a folder, sorted, optionally only those whose name matches a pattern. */
    public List<String> templates(String folder, String pattern) {
        String prefix = path(folder, "structure", "/");
        List<String> result = new ArrayList<>();
        try (Stream<String> stream = entries.keySet().stream()) {
            stream.filter(e -> e.startsWith(prefix) && e.endsWith(".nbt")).map(e -> e.substring(prefix.length(), e.length() - 4))
                    .filter(e -> e.matches(pattern)).sorted().forEach(e -> result.add(folder + "/" + e));
        }
        return result;
    }

    public Map<String, Object> pool(String id) {
        return json(path(id, "worldgen/template_pool", ".json"));
    }

    public Map<String, Object> processors(String id) {
        return json(path(id, "worldgen/processor_list", ".json"));
    }

    public Map<String, Object> structure(String id) {
        return json(path(id, "worldgen/structure", ".json"));
    }

    private Map<String, Object> json(String path) {
        StructureFiles owner = owner(path);
        if (owner == null) {
            return Collections.emptyMap();
        }
        return Json.object(owner.jsons.computeIfAbsent(path, k -> Json.parse(new String(owner.entries.get(path), StandardCharsets.UTF_8))));
    }

    /** Whether a block matches a block id, or a block tag if it starts with '#'. */
    public boolean matches(Block block, String idOrTag) {
        if (idOrTag.startsWith("#")) {
            Set<String> set = tags.get(idOrTag);
            if (set == null) {
                set = tag(idOrTag.substring(1), "tags/block");
                tags.put(idOrTag, set);
            }
            return set.contains(block.name);
        }
        return block.name.equals((idOrTag.indexOf(':') == -1) ? ("minecraft:" + idOrTag) : idOrTag);
    }

    /** Everything in a tag. Tags are added together if they are in more than one file. */
    protected Set<String> tag(String id, String folder) {
        Set<String> result = new HashSet<>();
        collectTag(id, folder, result, new HashSet<>());
        return result;
    }

    private void collectTag(String id, String folder, Set<String> result, Set<String> visited) {
        if (! visited.add(id)) {
            return;
        }
        String path = path(id, folder, ".json");
        for (StructureFiles files: searchPath()) {
            if (! files.entries.containsKey(path)) {
                continue;
            }
            for (Object value: Json.list(files.json(path).get("values"))) {
                String entry = (value instanceof String) ? (String) value : Json.string(Json.object(value).get("id"), "");
                if (entry.startsWith("#")) {
                    collectTag(entry.substring(1), folder, result, visited);
                } else {
                    result.add(entry);
                }
            }
        }
    }

    /** Forget which blocks are in which tags, for when the search path has changed. */
    protected void clearTags() {
        tags.clear();
    }
}
