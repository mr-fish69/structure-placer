package org.structureplacer.mods;

import org.structureplacer.Structure;
import org.structureplacer.StructureType;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/** The mods and datapacks which the user has added, remembered between sessions, and all structures there are. */
public final class ModLibrary {
    private static final String KEY_PIECES = "singlePieces";

    /** A file in the list, which may have been moved or damaged since it was added. */
    public static final class Entry {
        public final File file;
        /** The contents, or null if there is a problem. */
        public final ModFiles files;
        public final String problem;

        Entry(File file, ModFiles files, String problem) {
            this.file = file;
            this.files = files;
            this.problem = problem;
        }

        public int getStructureCount() {
            return (files != null) ? files.structures.size() : 0;
        }

        public int getPieceCount() {
            return (files != null) ? files.pieces.size() : 0;
        }
    }

    private static volatile List<Entry> entries;
    private static volatile Map<String, Structure> index = Collections.emptyMap();

    private ModLibrary() {
    }

    private static Preferences preferences() {
        return Preferences.userNodeForPackage(ModLibrary.class).node("files");
    }

    public static synchronized List<Entry> getEntries() {
        if (entries == null) {
            List<Entry> loaded = new ArrayList<>();
            Preferences preferences = preferences();
            for (int i = 0; preferences.get(Integer.toString(i), null) != null; i++) {
                File file = new File(preferences.get(Integer.toString(i), null));
                try {
                    loaded.add(new Entry(file, new ModFiles(file), null));
                } catch (IOException | RuntimeException e) {
                    loaded.add(new Entry(file, null, file.isFile() ? e.getMessage() : "File not found"));
                }
            }
            setEntries(loaded);
        }
        return entries;
    }

    private static void setEntries(List<Entry> newEntries) {
        entries = Collections.unmodifiableList(newEntries);
        Map<String, Structure> newIndex = new HashMap<>();
        for (Entry entry: newEntries) {
            if (entry.files != null) {
                entry.files.othersChanged();
                entry.files.structures.forEach(s -> newIndex.putIfAbsent(s.getId(), s));
                entry.files.pieces.forEach(s -> newIndex.putIfAbsent(s.getId(), s));
            }
        }
        index = newIndex;
    }

    /** The files which could be read. Safe to call while the list itself is still being loaded. */
    static List<ModFiles> loaded() {
        List<Entry> current = entries;
        List<ModFiles> result = new ArrayList<>();
        if (current != null) {
            for (Entry entry: current) {
                if (entry.files != null) {
                    result.add(entry.files);
                }
            }
        }
        return result;
    }

    /** Add a file, or read it again if it is already in the list. */
    public static synchronized Entry add(File file) throws IOException {
        Entry entry;
        try {
            entry = new Entry(file, new ModFiles(file), null);
        } catch (RuntimeException e) {
            throw new IOException(file.getName() + " could not be read (" + e.getMessage() + ")", e);
        }
        List<Entry> changed = new ArrayList<>(getEntries());
        changed.removeIf(e -> e.file.equals(file));
        changed.add(entry);
        setEntries(changed);
        save();
        return entry;
    }

    public static synchronized void remove(Collection<Entry> toRemove) {
        List<Entry> changed = new ArrayList<>(getEntries());
        changed.removeAll(toRemove);
        setEntries(changed);
        save();
    }

    private static void save() {
        Preferences preferences = preferences();
        try {
            preferences.clear();
            for (int i = 0; i < entries.size(); i++) {
                preferences.put(Integer.toString(i), entries.get(i).file.getAbsolutePath());
            }
            preferences.flush();
        } catch (BackingStoreException e) {
            throw new IllegalStateException("The list of mods could not be saved", e);
        }
    }

    public static boolean isShowPieces() {
        return Preferences.userNodeForPackage(ModLibrary.class).getBoolean(KEY_PIECES, false);
    }

    public static void setShowPieces(boolean showPieces) {
        Preferences.userNodeForPackage(ModLibrary.class).putBoolean(KEY_PIECES, showPieces);
    }

    /** Find a structure by the id with which it is stored in worlds, or null if there can be no such structure. */
    public static Structure find(String id) {
        if (id.startsWith(ModStructure.COMPLETE) || id.startsWith(ModStructure.PIECE)) {
            getEntries();
            Structure structure = index.get(id);
            return (structure != null) ? structure : new MissingStructure(id);
        }
        try {
            return StructureType.valueOf(id);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** All structures to offer to the user, in groups by where they are from. */
    public static Map<String, List<Structure>> getGroups() {
        Map<String, List<Structure>> groups = new LinkedHashMap<>();
        for (StructureType.Group group: StructureType.Group.values()) {
            for (StructureType type: StructureType.values()) {
                if (type.group == group) {
                    groups.computeIfAbsent(group.displayName, k -> new ArrayList<>()).add(type);
                }
            }
        }
        final boolean showPieces = isShowPieces();
        Set<String> seen = new HashSet<>();
        for (Entry entry: getEntries()) {
            if (entry.files != null) {
                addGroup(groups, entry.files.name, entry.files.structures, seen);
                // Without complete structures the pieces are all there is
                if (showPieces || entry.files.structures.isEmpty()) {
                    addGroup(groups, entry.files.name + " (single pieces)", entry.files.pieces, seen);
                }
            }
        }
        return groups;
    }

    private static void addGroup(Map<String, List<Structure>> groups, String name, List<ModStructure> structures, Set<String> seen) {
        List<Structure> sorted = new ArrayList<>();
        structures.forEach(s -> {
            if (seen.add(s.getId())) {
                sorted.add(s);
            }
        });
        sorted.sort(Comparator.comparing(Structure::getDisplayName, String.CASE_INSENSITIVE_ORDER));
        if (! sorted.isEmpty()) {
            groups.computeIfAbsent(name, k -> new ArrayList<>()).addAll(sorted);
        }
    }
}
