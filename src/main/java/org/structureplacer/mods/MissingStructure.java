package org.structureplacer.mods;

import org.structureplacer.Structure;
import org.structureplacer.StructureType.Group;
import org.structureplacer.gen.Blocks;
import org.structureplacer.gen.Terrain;

/** Stands in for a structure in a world of which the mod has not been added (yet), so that it is not lost. */
final class MissingStructure implements Structure {
    private final String id;

    MissingStructure(String id) {
        this.id = id;
    }

    private String shortId() {
        return id.substring(id.indexOf(':') + 1);
    }

    @Override
    public String getId() {
        return id;
    }

    @Override
    public String getDisplayName() {
        return shortId();
    }

    @Override
    public Group getGroup() {
        return Group.SURFACE;
    }

    @Override
    public String getSource() {
        return "Missing";
    }

    @Override
    public int getColour() {
        return 0x808080;
    }

    @Override
    public int getSize() {
        return 32;
    }

    @Override
    public boolean hasHeightRange() {
        return true;
    }

    @Override
    public String getProblem() {
        String name = shortId();
        return "It is from a mod or datapack (\"" + name.substring(0, Math.max(0, name.indexOf(':'))) + "\") which has not been added. Click \"Mods and datapacks\" in the Structures tool to add it.";
    }

    @Override
    public Blocks generate(Terrain terrain, int x, Integer y, int z, int rotation, long seed, Integer from, Integer to, boolean relative) {
        throw new IllegalStateException(getProblem());
    }

    @Override
    public String toString() {
        return getDisplayName();
    }
}
