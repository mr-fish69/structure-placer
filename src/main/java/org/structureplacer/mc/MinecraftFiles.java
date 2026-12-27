package org.structureplacer.mc;

import org.jnbt.CompoundTag;
import org.jnbt.NBTInputStream;
import org.jnbt.Tag;
import org.structureplacer.gen.Block;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.prefs.Preferences;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The structure templates of the user's own Minecraft installation, read from its version jar. The files are read into
 * memory once and the jar is then closed again, so Minecraft and its launcher are never prevented from using it.
 */
public final class MinecraftFiles {
    private static final String KEY_JAR = "minecraftJar";
    private static final Pattern RELEASE = Pattern.compile("1\\.(\\d+)(?:\\.(\\d+))?|(2\\d)\\.(\\d+)(?:\\.(\\d+))?");
    private static final String PREFERRED = "1.20.1";
    private static MinecraftFiles instance;

    public final File file;
    private final Map<String, byte[]> entries = new HashMap<>();
    private final Map<String, Template> templates = new ConcurrentHashMap<>();
    private final Map<String, Object> jsons = new ConcurrentHashMap<>();
    private final Map<String, Set<String>> tags = new ConcurrentHashMap<>();

    public MinecraftFiles(File file) throws IOException {
        this.file = file;
        try (ZipFile zip = new ZipFile(file)) {
            for (Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements(); ) {
                ZipEntry entry = e.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || (! name.startsWith("data/")) || name.startsWith("data/minecraft/datapacks/")) {
                    continue;
                }
                // Folder names changed from plural to singular in Minecraft 1.21
                name = name.replaceFirst("^(data/[^/]+)/structures/", "$1/structure/").replace("/tags/blocks/", "/tags/block/");
                if (name.contains("/structure/") || name.contains("/worldgen/template_pool/")
                        || name.contains("/worldgen/processor_list/")
                        || name.contains("/worldgen/structure/") || name.contains("/tags/block/")) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        entries.put(name, in.readAllBytes());
                    }
                }
            }
        }
        if (! entries.containsKey("data/minecraft/structure/igloo/top.nbt")) {
            throw new IOException(file.getName() + " does not contain Minecraft's structures");
        }
        if (! entries.containsKey("data/minecraft/worldgen/template_pool/village/plains/town_centers.json")) {
            throw new IOException(file.getName() + " is too old; Minecraft 1.19.3 or later is needed");
        }
    }

    /** The configured Minecraft files, or null if none have been chosen and none could be found. */
    public static synchronized MinecraftFiles get() {
        if (instance == null) {
            String path = Preferences.userNodeForPackage(MinecraftFiles.class).get(KEY_JAR, null);
            List<File> candidates = new ArrayList<>();
            if (path != null) {
                candidates.add(new File(path));
            }
            candidates.addAll(find());
            for (File candidate: candidates) {
                if (candidate.isFile()) {
                    try {
                        instance = new MinecraftFiles(candidate);
                        break;
                    } catch (IOException | RuntimeException e) {
                        // Try the next one
                    }
                }
            }
        }
        return instance;
    }

    public static synchronized void set(File file) throws IOException {
        instance = new MinecraftFiles(file);
        Preferences.userNodeForPackage(MinecraftFiles.class).put(KEY_JAR, file.getAbsolutePath());
    }

    /** Find the jars of the installed Minecraft releases, the most suitable one first. */
    public static List<File> find() {
        String home = System.getProperty("user.home"), appData = System.getenv("APPDATA");
        List<File> roots = new ArrayList<>();
        if (appData != null) {
            roots.add(new File(appData, ".minecraft/versions"));
            roots.add(new File(appData, "PrismLauncher/libraries/com/mojang/minecraft"));
            roots.add(new File(appData, "ModrinthApp/meta/versions"));
        }
        roots.add(new File(home, "curseforge/minecraft/Install/versions"));
        roots.add(new File(home, ".minecraft/versions"));
        roots.add(new File(home, "Library/Application Support/minecraft/versions"));
        Map<String, File> found = new LinkedHashMap<>();
        for (File root: roots) {
            File[] dirs = root.listFiles(File::isDirectory);
            if (dirs == null) {
                continue;
            }
            for (File dir: dirs) {
                if (! RELEASE.matcher(dir.getName()).matches()) {
                    continue;
                }
                for (String name: new String[] {dir.getName() + ".jar", "minecraft-" + dir.getName() + "-client.jar"}) {
                    File jar = new File(dir, name);
                    if (jar.isFile() && (jar.length() > 1_000_000)) {
                        found.putIfAbsent(dir.getName(), jar);
                    }
                }
            }
        }
        List<String> versions = new ArrayList<>(found.keySet());
        versions.sort(Comparator.comparing((String v) -> ! v.equals(PREFERRED)).thenComparing(Comparator.comparing(MinecraftFiles::order).reversed()));
        List<File> result = new ArrayList<>();
        versions.forEach(v -> result.add(found.get(v)));
        return result;
    }

    private static int order(String version) {
        Matcher m = RELEASE.matcher(version);
        if (! m.matches()) {
            return 0;
        }
        int major = Integer.parseInt((m.group(1) != null) ? m.group(1) : m.group(3));
        String minor = (m.group(1) != null) ? m.group(2) : m.group(4);
        return major * 100 + ((minor != null) ? Integer.parseInt(minor) : 0);
    }

    private static String path(String id, String folder, String extension) {
        int p = id.indexOf(':');
        return "data/" + ((p == -1) ? "minecraft" : id.substring(0, p)) + "/" + folder + "/" + id.substring(p + 1) + extension;
    }

    public boolean hasPool(String id) {
        return entries.containsKey(path(id, "worldgen/template_pool", ".json"));
    }

    public boolean hasTemplate(String id) {
        return entries.containsKey(path(id, "structure", ".nbt"));
    }

    public Template template(String id) {
        return templates.computeIfAbsent(path(id, "structure", ".nbt"), path -> {
            byte[] data = entries.get(path);
            if (data == null) {
                throw new IllegalArgumentException("Structure " + id + " not found in " + file.getName());
            }
            try (NBTInputStream in = new NBTInputStream(new GZIPInputStream(new ByteArrayInputStream(data)))) {
                Tag tag = in.readTag();
                return new Template(((CompoundTag) tag).getValue());
            } catch (IOException e) {
                throw new RuntimeException("Could not read structure " + id, e);
            }
        });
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
        byte[] data = entries.get(path);
        if (data == null) {
            return Collections.emptyMap();
        }
        return Json.object(jsons.computeIfAbsent(path, k -> Json.parse(new String(data, StandardCharsets.UTF_8))));
    }

    /** Whether a block matches a block id, or a block tag if it starts with '#'. */
    public boolean matches(Block block, String idOrTag) {
        if (idOrTag.startsWith("#")) {
            Set<String> set = tags.get(idOrTag);
            if (set == null) {
                set = new HashSet<>();
                collectTag(idOrTag.substring(1), set, new HashSet<>());
                tags.put(idOrTag, set);
            }
            return set.contains(block.name);
        }
        return block.name.equals((idOrTag.indexOf(':') == -1) ? ("minecraft:" + idOrTag) : idOrTag);
    }

    private void collectTag(String id, Set<String> blocks, Set<String> visited) {
        if (! visited.add(id)) {
            return;
        }
        for (Object value: Json.list(json(path(id, "tags/block", ".json")).get("values"))) {
            String entry = (value instanceof String) ? (String) value : Json.string(Json.object(value).get("id"), "");
            if (entry.startsWith("#")) {
                collectTag(entry.substring(1), blocks, visited);
            } else {
                blocks.add(entry);
            }
        }
    }
}
