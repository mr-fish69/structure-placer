package org.structureplacer.gen;

/** An inclusive block box, in Minecraft coordinates (y is up). */
public final class Box {
    public final int x1, y1, z1, x2, y2, z2;

    public Box(int xa, int ya, int za, int xb, int yb, int zb) {
        x1 = Math.min(xa, xb);
        y1 = Math.min(ya, yb);
        z1 = Math.min(za, zb);
        x2 = Math.max(xa, xb);
        y2 = Math.max(ya, yb);
        z2 = Math.max(za, zb);
    }

    public boolean intersects(Box o) {
        return (x1 <= o.x2) && (x2 >= o.x1) && (y1 <= o.y2) && (y2 >= o.y1) && (z1 <= o.z2) && (z2 >= o.z1);
    }

    public boolean contains(Box o) {
        return (o.x1 >= x1) && (o.x2 <= x2) && (o.y1 >= y1) && (o.y2 <= y2) && (o.z1 >= z1) && (o.z2 <= z2);
    }

    public boolean contains(int x, int y, int z) {
        return (x >= x1) && (x <= x2) && (y >= y1) && (y <= y2) && (z >= z1) && (z <= z2);
    }

    public Box moved(int dx, int dy, int dz) {
        return new Box(x1 + dx, y1 + dy, z1 + dz, x2 + dx, y2 + dy, z2 + dz);
    }

    public Box union(Box o) {
        return new Box(Math.min(x1, o.x1), Math.min(y1, o.y1), Math.min(z1, o.z1), Math.max(x2, o.x2), Math.max(y2, o.y2), Math.max(z2, o.z2));
    }

    /** Horizontal distance from a column to this box; zero when inside it. */
    public double distance(int x, int z) {
        int dx = Math.max(0, Math.max(x1 - x, x - x2)), dz = Math.max(0, Math.max(z1 - z, z - z2));
        return Math.sqrt(dx * dx + dz * dz);
    }

    public int height() {
        return y2 - y1 + 1;
    }

    @Override
    public String toString() {
        return x1 + "," + y1 + "," + z1 + " to " + x2 + "," + y2 + "," + z2;
    }
}
