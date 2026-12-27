package org.structureplacer.gen;

/** Thrown when there is not enough ground above the bottom of the world for an underground structure. */
public final class TooShallowException extends IllegalArgumentException {
    public TooShallowException(String structure, int available, int needed) {
        super(structure + " needs at least " + needed + " blocks of ground, but there are only " + available + " between the bottom of the world and the surface here.");
    }

    private static final long serialVersionUID = 1L;
}
