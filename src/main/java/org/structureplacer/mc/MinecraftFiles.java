package org.structureplacer.mc;


import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.prefs.Preferences;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The structure templates of the user's own Minecraft installation, read from its version jar. The files are read into
 * memory once and the jar is then closed again, so Minecraft and its launcher are never prevented from using it.
 */
public final class MinecraftFiles extends StructureFiles {
    private static final String KEY_JAR = "minecraftJar";
    private static final Pattern RELEASE = Pattern.compile("1\\.(\\d+)(?:\\.(\\d+))?|(2\\d)\\.(\\d+)(?:\\.(\\d+))?");
    private static final String PREFERRED = "1.20.1";
    private static MinecraftFiles instance;

    public MinecraftFiles(File file) throws IOException {
        super(file, false);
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
}
