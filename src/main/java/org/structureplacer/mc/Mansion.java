package org.structureplacer.mc;

import org.jnbt.CompoundTag;
import org.jnbt.ListTag;
import org.jnbt.Tag;
import org.structureplacer.gen.*;

import java.util.*;

/**
 * A woodland mansion. The rooms, walls and roofs are Minecraft's own templates; how they are laid out is worked out
 * here.
 *
 * <p>The mansion is a grid of cells of eight by eight blocks. The rooms are the seven by seven blocks in the north east
 * of each cell (local x 1 to 7, z 0 to 6), and the walls are on the lines in between (x 0 and z 7).
 */
public final class Mansion {
    private static final int OUTSIDE = 0, CORRIDOR = -1, ENTRANCE = -2;
    /** East, south, west, north: the same order as clockwise quarter turns. */
    private static final int[] DX = {1, 0, -1, 0}, DZ = {0, 1, 0, -1};
    private static final Block PLANKS = Block.of("dark_oak_planks"), FLOOR = Block.of("birch_planks"), COBBLE = Block.of("cobblestone"),
            WALL = Block.of("cobblestone_wall", "east", "none", "north", "none", "south", "none", "west", "none", "up", "true", "waterlogged", "false"),
            RED = Block.of("red_carpet"), WHITE = Block.of("white_carpet"), LOG = Block.of("dark_oak_log", "axis", "y");

    private static final class RoomSpec {
        int door = -1;      // The direction of the door, or -1 for a secret room
        int doorI, doorJ;   // The cell which has the door
        int minI, minJ, sizeI, sizeJ, rotation;
        String type;
    }

    private final Blocks out;
    private final MinecraftFiles files;
    private final Terrain terrain;
    private final Random random;
    private final int width, height;
    /** What is in each cell of each floor: OUTSIDE, CORRIDOR, ENTRANCE or the number of a room. */
    private final int[][][] cells;
    private final List<List<RoomSpec>> rooms = new ArrayList<>();
    private int originX, originZ, bottom, rotation;

    private Mansion(Blocks out, MinecraftFiles files, Terrain terrain, Random random) {
        this.out = out;
        this.files = files;
        this.terrain = terrain;
        this.random = random;
        width = 7 + random.nextInt(2);
        height = 7 + random.nextInt(2);
        cells = new int[3][width][height];
        for (int floor = 0; floor < 3; floor++) {
            rooms.add(new ArrayList<>());
        }
    }

    public static void build(Blocks out, MinecraftFiles files, Terrain terrain, Random random, int x, Integer y, int z, int rotation) {
        new Mansion(out, files, terrain, random).build(x, y, z, rotation);
    }

    private void build(int x, Integer y, int z, int rotation) {
        this.rotation = rotation;
        layOut();
        int middleX = width * 4, middleZ = height * 4;
        originX = x - Template.rotX(middleX, middleZ, rotation);
        originZ = z - Template.rotZ(middleX, middleZ, rotation);
        if (y != null) {
            bottom = y - 1;
        } else {
            Box area = box(0, 0, 0, width * 8, 0, height * 8);
            bottom = terrain.averageGround(area.x1, area.z1, area.x2, area.z2) + 1;
        }
        clear();
        for (int floor = 0; floor < 3; floor++) {
            rooms(floor);
            corridors(floor);
            innerWalls(floor);
        }
        entrance();
        for (int floor = 0; floor < 3; floor++) {
            outerWalls(floor);
        }
        roof(16, cells[1], cells[2]);
        roof(27, cells[2], null);
        out.floorY = bottom + 1;
    }

    // Layout

    private void layOut() {
        final int entranceJ = 1 + random.nextInt(height - 5), row = entranceJ + 2, column = 2 + random.nextInt(width - 5);
        int[][] ground = cells[0];
        for (int i = 0; i < width; i++) {
            for (int j = 0; j < height; j++) {
                ground[i][j] = (((j == row) || (i == column))) ? CORRIDOR : 1000;
            }
        }
        for (int i = width - 2; i < width; i++) {
            ground[i][entranceJ] = ground[i][entranceJ + 1] = ENTRANCE;
        }
        // Cut pieces out of the corners, so that it is not just a rectangle
        for (int corner = 0; corner < 4; corner++) {
            boolean east = (corner & 1) == 1, south = (corner & 2) == 2;
            int maxI = east ? (width - 1 - column) : column, maxJ = south ? (height - 1 - row) : (east ? entranceJ : row);
            int cutI = Math.min(random.nextInt(4), maxI - 1), cutJ = Math.min(random.nextInt(4), maxJ - 1);
            for (int i = 0; i < cutI; i++) {
                for (int j = 0; j < cutJ; j++) {
                    ground[east ? (width - 1 - i) : i][south ? (height - 1 - j) : j] = OUTSIDE;
                }
            }
        }
        for (int i = 0; i < width; i++) {
            cells[1][i] = ground[i].clone();
        }

        // The second floor is smaller, and contains the top of the staircase, which is next to the long corridor
        boolean west = random.nextBoolean();
        int stairsI = west ? (column - 1) : (column + 1);
        List<Integer> options = new ArrayList<>();
        for (int j = 0; j < height - 1; j++) {
            if ((ground[stairsI][j] == 1000) && (ground[stairsI][j + 1] == 1000)) {
                options.add(j);
            }
        }
        if (options.isEmpty()) {
            west = ! west;
            stairsI = west ? (column - 1) : (column + 1);
            for (int j = 0; j < height - 1; j++) {
                if ((ground[stairsI][j] == 1000) && (ground[stairsI][j + 1] == 1000)) {
                    options.add(j);
                }
            }
        }
        if (! options.isEmpty()) {
            int stairsJ = options.get(random.nextInt(options.size()));
            RoomSpec stairs = new RoomSpec();
            stairs.type = "1x2_c_stairs";
            stairs.minI = stairsI;
            stairs.minJ = stairsJ;
            stairs.sizeI = 1;
            stairs.sizeJ = 2;
            stairs.doorI = stairsI;
            stairs.door = west ? 0 : 2;
            stairs.rotation = stairs.door;
            stairs.doorJ = west ? stairsJ : (stairsJ + 1);
            addRoom(1, stairs);

            int i1 = Math.max(0, column - 1 - random.nextInt(2)), i2 = Math.min(width - 1, column + 1 + random.nextInt(2));
            int j1 = Math.max(0, stairsJ - 1 - random.nextInt(2)), j2 = Math.min(height - 1, stairsJ + 2 + random.nextInt(2));
            for (int i = i1; i <= i2; i++) {
                for (int j = j1; j <= j2; j++) {
                    cells[2][i][j] = ((ground[i][j] == OUTSIDE) || (ground[i][j] == ENTRANCE)) ? OUTSIDE : ((i == column) ? CORRIDOR : 1000);
                }
            }
            keepTidy(cells[2], column);
            // Its door on this floor is at the other end
            RoomSpec landing = new RoomSpec();
            landing.minI = stairsI;
            landing.minJ = stairsJ;
            landing.sizeI = 1;
            landing.sizeJ = 2;
            landing.doorI = stairsI;
            landing.door = stairs.door;
            landing.doorJ = west ? (stairsJ + 1) : stairsJ;
            addRoom(2, landing);
        }
        for (int floor = 0; floor < 3; floor++) {
            divide(floor);
        }
    }

    /** Remove cells which only touch the rest at a corner or stick out on their own. */
    private void keepTidy(int[][] grid, int column) {
        boolean changed;
        do {
            changed = false;
            for (int i = 0; i < width; i++) {
                for (int j = 0; j < height; j++) {
                    if ((grid[i][j] == 1000) && (i != column) && (at(grid, i + ((i < column) ? 1 : -1), j) == OUTSIDE)) {
                        grid[i][j] = OUTSIDE;
                        changed = true;
                    }
                }
            }
        } while (changed);
    }

    private int at(int[][] grid, int i, int j) {
        return ((i < 0) || (j < 0) || (i >= width) || (j >= height)) ? OUTSIDE : grid[i][j];
    }

    private void addRoom(int floor, RoomSpec room) {
        rooms.get(floor).add(room);
        for (int i = room.minI; i < room.minI + room.sizeI; i++) {
            for (int j = room.minJ; j < room.minJ + room.sizeJ; j++) {
                cells[floor][i][j] = rooms.get(floor).size();
            }
        }
    }

    /** Divide the space along the corridors into rooms. */
    private void divide(int floor) {
        int[][] grid = cells[floor];
        List<int[]> order = new ArrayList<>();
        for (int i = 0; i < width; i++) {
            for (int j = 0; j < height; j++) {
                order.add(new int[] {i, j});
            }
        }
        Collections.shuffle(order, random);
        // First the rooms which reach away from the corridor, then whatever fits
        for (int pass = 0; pass < 3; pass++) {
            for (int[] cell: order) {
                int i = cell[0], j = cell[1];
                if (grid[i][j] != 1000) {
                    continue;
                }
                for (int door = 0; door < 4; door++) {
                    if (at(grid, i + DX[door], j + DZ[door]) != CORRIDOR) {
                        continue;
                    }
                    int back = (door + 2) & 3, side = (door + 1) & 3;
                    boolean backFree = free(grid, i, j, back), sideFree = free(grid, i, j, side);
                    RoomSpec room = null;
                    if (backFree && sideFree && (at(grid, i + DX[back] + DX[side], j + DZ[back] + DZ[side]) == 1000) && ((pass > 0) || random.nextBoolean())) {
                        room = room(floor, "2x2", door, i, j, i + DX[back] + DX[side], j + DZ[back] + DZ[side], door);
                    } else if (backFree && ((pass > 0) || (random.nextInt(3) != 0))) {
                        // The door is at the short end; these templates have it in the south
                        room = room(floor, "front", door, i, j, i + DX[back], j + DZ[back], door - 1);
                    } else if (sideFree && (pass > 0) && random.nextBoolean()) {
                        room = room(floor, "side", door, i, j, i + DX[side], j + DZ[side], door);
                    } else if (pass == 2) {
                        room = room(floor, "single", door, i, j, i, j, door);
                    }
                    if (room != null) {
                        addRoom(floor, room);
                        break;
                    }
                }
            }
        }
        // What can't be reached from a corridor becomes a secret room
        for (int[] cell: order) {
            int i = cell[0], j = cell[1];
            if (grid[i][j] == 1000) {
                RoomSpec room = null;
                for (int d = 0; (d < 2) && (room == null); d++) {
                    if (free(grid, i, j, d)) {
                        room = room(floor, "secret2", -1, i, j, i + DX[d], j + DZ[d], (d == 0) ? 1 : 0);
                    }
                }
                addRoom(floor, (room != null) ? room : room(floor, "secret1", -1, i, j, i, j, random.nextInt(4)));
            }
        }
    }

    private boolean free(int[][] grid, int i, int j, int direction) {
        return at(grid, i + DX[direction], j + DZ[direction]) == 1000;
    }

    private RoomSpec room(int floor, String kind, int door, int i1, int j1, int i2, int j2, int rotation) {
        RoomSpec room = new RoomSpec();
        room.door = door;
        room.doorI = i1;
        room.doorJ = j1;
        room.minI = Math.min(i1, i2);
        room.minJ = Math.min(j1, j2);
        room.sizeI = Math.abs(i1 - i2) + 1;
        room.sizeJ = Math.abs(j1 - j2) + 1;
        room.rotation = rotation & 3;
        boolean ground = floor == 0;
        String pattern;
        switch (kind) {
            case "2x2": pattern = ground ? "2x2_a\\d" : "2x2_b\\d"; break;
            case "front": pattern = ground ? "1x2_b\\d" : "1x2_d\\d"; break;
            case "side": pattern = ground ? "1x2_a\\d" : "1x2_c\\d"; break;
            case "single": pattern = ground ? "1x1_a\\d" : "1x1_b\\d"; break;
            case "secret2": pattern = ground ? "1x2_s\\d" : "1x2_se\\d"; break;
            default: pattern = "1x1_as\\d"; break;
        }
        List<String> ids = files.templates("woodland_mansion", pattern);
        String id = ids.get(random.nextInt(ids.size()));
        room.type = id.substring(id.indexOf('/') + 1);
        return room;
    }

    // Construction, in local coordinates which are rotated along with the mansion

    private int wx(int x, int z) {
        return originX + Template.rotX(x, z, rotation);
    }

    private int wz(int x, int z) {
        return originZ + Template.rotZ(x, z, rotation);
    }

    private Box box(int x1, int y1, int z1, int x2, int y2, int z2) {
        return new Box(wx(x1, z1), bottom + y1, wz(x1, z1), wx(x2, z2), bottom + y2, wz(x2, z2));
    }

    private void set(int x, int y, int z, Block block) {
        out.set(wx(x, z), bottom + y, wz(x, z), block.rotate(rotation));
    }

    private Block get(int x, int y, int z) {
        return out.get(wx(x, z), bottom + y, wz(x, z));
    }

    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                for (int y = y1; y <= y2; y++) {
                    set(x, y, z, block);
                }
            }
        }
    }

    private static int floorY(int floor) {
        return (floor == 0) ? 0 : ((floor == 1) ? 8 : 19);
    }

    private static int ceilingY(int floor) {
        return (floor == 0) ? 7 : ((floor == 1) ? 18 : 29);
    }

    private void place(String name, int x, int y, int z, int turn, boolean ignoreAir) {
        Template template = files.template("woodland_mansion/" + name);
        final int r = (rotation + turn) & 3;
        TemplatePlacer.place(out, files, template, wx(x, z), bottom + y, wz(x, z), r, null, ignoreAir, null, terrain, random, (marker, mx, my, mz) -> marker(marker, mx, my, mz, r));
    }

    private void marker(String name, int x, int y, int z, int r) {
        if (name.startsWith("Chest")) {
            String facing = Block.rotateDirection(name.substring(5).toLowerCase(Locale.ROOT), r);
            out.set(x, y, z, Block.of("chest", "facing", facing, "type", "single", "waterlogged", "false"), Nbt.lootChest("woodland_mansion"));
            return;
        }
        String mob = name.equals("Mage") ? "evoker" : (name.equals("Warrior") ? "vindicator" : (name.contains("Allay") ? "allay" : null));
        if (mob == null) {
            return;
        }
        for (int i = mob.equals("allay") ? (1 + random.nextInt(3)) : 1; i > 0; i--) {
            Map<String, Tag> nbt = Nbt.map("id", "minecraft:" + mob, "PersistenceRequired", (byte) 1);
            if (mob.equals("vindicator")) {
                nbt.put("HandItems", new ListTag<>("HandItems", CompoundTag.class, Arrays.asList(
                        new CompoundTag("", Nbt.map("id", "minecraft:iron_axe", "Count", (byte) 1)), new CompoundTag("", new HashMap<>()))));
            }
            out.mob(x + 0.5, y, z + 0.5, nbt);
        }
    }

    private void clear() {
        for (int floor = 0; floor < 3; floor++) {
            for (int i = 0; i < width; i++) {
                for (int j = 0; j < height; j++) {
                    if (cells[floor][i][j] == OUTSIDE) {
                        continue;
                    }
                    int x = i * 8, z = j * 8 - 1, y = floorY(floor);
                    fill(x, y, z, x + 8, y, z + 8, FLOOR);
                    fill(x, y + 1, z, x + 8, ceilingY(floor), z + 8, Block.AIR);
                    if (floor == 0) {
                        Box cell = box(x, 0, z, x + 8, 30, z + 8);
                        out.outline.add(cell);
                        out.pad(cell, bottom - 1);
                        for (int bx = cell.x1; bx <= cell.x2; bx++) {
                            for (int bz = cell.z1; bz <= cell.z2; bz++) {
                                out.pillar(bx, bottom - 1, bz, 70, COBBLE);
                            }
                        }
                    }
                }
            }
        }
    }

    private void rooms(int floor) {
        for (RoomSpec room: rooms.get(floor)) {
            if (room.type == null) {
                continue; // The top of the staircase
            }
            Template template = files.template("woodland_mansion/" + room.type);
            // Work out where to put it for the rotated template to end up exactly inside the walls
            Box rotated = template.box(0, 0, 0, room.rotation);
            place(room.type, room.minI * 8 + 1 - rotated.x1, floorY(floor), room.minJ * 8 - rotated.z1, room.rotation, false);
        }
        if ((floor == 2) && (! rooms.get(2).isEmpty()) && (rooms.get(2).get(0).type == null)) {
            // The floor was laid over the stairwell, so put that back
            RoomSpec stairs = rooms.get(1).get(0);
            fill(stairs.minI * 8 + 1, 18, stairs.minJ * 8, stairs.minI * 8 + 7, 19, stairs.minJ * 8 + 14, Block.AIR);
            Box rotated = files.template("woodland_mansion/" + stairs.type).box(0, 0, 0, stairs.rotation);
            place(stairs.type, stairs.minI * 8 + 1 - rotated.x1, 8, stairs.minJ * 8 - rotated.z1, stairs.rotation, false);
        }
    }

    private boolean isCorridor(int floor, int i, int j) {
        return at(cells[floor], i, j) == CORRIDOR;
    }

    private void corridors(int floor) {
        final int y = floorY(floor), top = ceilingY(floor);
        for (int i = 0; i < width; i++) {
            for (int j = 0; j < height; j++) {
                if (! isCorridor(floor, i, j)) {
                    continue;
                }
                int x = i * 8, z = j * 8;
                place("corridor_floor", x + 1, y, z, 0, true);
                boolean[] open = new boolean[4];
                for (int d = 0; d < 4; d++) {
                    open[d] = isCorridor(floor, i + DX[d], j + DZ[d]);
                }
                // Let the carpet run on into the next cell
                for (int a = -1; a <= 1; a++) {
                    if (open[0]) {
                        carpet(x + 6, x + 9, z + 3 + a, z + 3 + a, y + 1);
                    }
                    if (open[1]) {
                        carpet(x + 4 + a, x + 4 + a, z + 5, z + 8, y + 1);
                    }
                }
                // Archways between the cells of the corridor
                if (open[0]) {
                    arch(x + 8, y, z, false, top);
                }
                if (open[1]) {
                    arch(x + 1, y, z + 7, true, top);
                }
                // Light, which corridors otherwise do not have
                if (((i + j) & 1) == 0) {
                    fill(x + 4, top - 1, z + 3, x + 4, top, z + 3, Block.of("dark_oak_fence", "north", "false", "south", "false", "east", "false", "west", "false", "waterlogged", "false"));
                    set(x + 4, top - 2, z + 3, Block.of("lantern", "hanging", "true", "waterlogged", "false"));
                }
            }
        }
    }

    private void carpet(int x1, int x2, int z1, int z2, int y) {
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                Block there = get(x, y, z);
                if ((there == null) || there.isAir() || (there == WHITE)) {
                    set(x, y, z, RED);
                }
            }
        }
    }

    private void arch(int x, int y, int z, boolean alongX, int top) {
        for (int a = 0; a < 7; a++) {
            int ax = alongX ? (x + a) : x, az = alongX ? z : (z + a);
            if ((a == 0) || (a == 6)) {
                fill(ax, y + 1, az, ax, top, az, LOG);
            } else {
                fill(ax, y + 6, az, ax, top, az, PLANKS);
            }
        }
    }

    /** Walls between rooms, and between rooms and corridors, with a door where a room has one. */
    private void innerWalls(int floor) {
        int[][] grid = cells[floor];
        final int y = floorY(floor);
        final String suffix = (floor == 0) ? "_1" : "_2";
        for (int i = 0; i < width; i++) {
            for (int j = 0; j < height; j++) {
                for (int d = 0; d < 2; d++) {
                    int a = at(grid, i, j), b = at(grid, i + DX[d], j + DZ[d]);
                    // The entrance hall has its own walls in the south and west
                    if ((a == OUTSIDE) || (b == OUTSIDE) || (a == b) || (a == ENTRANCE) || ((b == ENTRANCE) && (d == 0))) {
                        continue;
                    }
                    String name = (hasDoor(floor, a, i, j, d) || hasDoor(floor, b, i + DX[d], j + DZ[d], d + 2)) ? "indoors_door" : "indoors_wall";
                    if (d == 0) {
                        place(name + suffix, i * 8 + 8, y, j * 8, 0, false);
                    } else {
                        place(name + suffix, i * 8 + 7, y, j * 8 + 7, 1, false);
                    }
                }
            }
        }
        // Posts where walls meet
        for (int i = 0; i <= width; i++) {
            for (int j = 0; j <= height; j++) {
                Block there = get(i * 8, y + 1, j * 8 - 1);
                if ((there != null) && (at(grid, i, j) != OUTSIDE) && (at(grid, i - 1, j) != OUTSIDE) && (at(grid, i, j - 1) != OUTSIDE) && (at(grid, i - 1, j - 1) != OUTSIDE)
                        && ((at(grid, i, j) != at(grid, i - 1, j)) || (at(grid, i, j - 1) != at(grid, i - 1, j - 1)))) {
                    fill(i * 8, y + 1, j * 8 - 1, i * 8, ceilingY(floor), j * 8 - 1, LOG);
                }
            }
        }
    }

    private boolean hasDoor(int floor, int number, int i, int j, int direction) {
        if (number <= 0) {
            return false;
        }
        RoomSpec room = rooms.get(floor).get(number - 1);
        return (room.door == direction) && (room.doorI == i) && (room.doorJ == j);
    }

    private void entrance() {
        for (int i = 0; i < width; i++) {
            for (int j = 0; j < height; j++) {
                if (cells[0][i][j] == ENTRANCE) {
                    int x = i * 8, z = j * 8;
                    place("entrance", x, 0, z, 0, false);
                    Box porch = box(x + 17, 0, z + 3, x + 20, 6, z + 12);
                    out.pad(porch, bottom - 1);
                    out.outline.add(porch);
                    return;
                }
            }
        }
    }

    /** Place a piece of outer wall, first only the trim on the outside and later the wall itself. */
    private void wall(String name, int i, int j, int y, int direction, boolean trim) {
        int x, z;
        switch (direction) {
            case 0: x = i * 8 + 8; z = j * 8; break;
            case 1: x = i * 8 + 7; z = j * 8 + 7; break;
            case 2: x = i * 8; z = j * 8 + 6; break;
            default: x = i * 8 + 1; z = j * 8 - 1; break;
        }
        Template template = files.template("woodland_mansion/" + name);
        for (Template.Cell cell: template.cells) {
            Block block = template.palettes.get(0)[cell.state];
            if (((cell.x > 0) == trim) && (! block.isAir())) {
                set(x + Template.rotX(cell.x, cell.z, direction), y + cell.y, z + Template.rotZ(cell.x, cell.z, direction), block.rotate(direction));
            }
        }
    }

    private boolean entranceFront(int[][] grid, int i, int j, int direction) {
        // The entrance hall comes with its own front, and with a wall in the south
        return (grid[i][j] == ENTRANCE) && ((direction == 0) || (direction == 1));
    }

    private void outerWalls(int floor) {
        int[][] grid = cells[floor];
        int y = floorY(floor);
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < width; i++) {
                for (int j = 0; j < height; j++) {
                    for (int d = 0; (grid[i][j] != OUTSIDE) && (d < 4); d++) {
                        if ((at(grid, i + DX[d], j + DZ[d]) == OUTSIDE) && (! entranceFront(grid, i, j, d))) {
                            wall((floor == 0) ? "wall_flat" : "wall_window", i, j, y, d, pass == 0);
                        }
                    }
                }
            }
        }
        corners(grid, y, y + 7);
    }

    /** Cobblestone pillars on the outer corners. */
    private void corners(int[][] grid, int y1, int y2) {
        for (int i = 0; i <= width; i++) {
            for (int j = 0; j <= height; j++) {
                int turn = corner(grid, i, j, true);
                if (turn >= 0) {
                    pillar(i, j, turn, y1, y2);
                }
            }
        }
    }

    private void pillar(int i, int j, int turn, int y1, int y2) {
        for (int a = 0; a < 2; a++) {
            for (int b = 0; b < 2; b++) {
                int x = i * 8 + Template.rotX(a, b, turn), z = j * 8 - 1 + Template.rotZ(a, b, turn);
                fill(x, y1, z, x, y2, z, ((a & b) == 1) && (y2 > y1) ? WALL : COBBLE);
                set(x, y1, z, COBBLE);
            }
        }
    }

    /**
     * Determine whether a crossing of the grid is an outer (or inner) corner.
     *
     * @return The number of turns from the corner being in the south east (or the open side being in the north east), or
     * -1 if it is not that kind of corner.
     */
    private int corner(int[][] grid, int i, int j, boolean outer) {
        // In the order of the turns: the cells north west, north east, south east and south west of the crossing
        boolean[] house = {at(grid, i - 1, j - 1) != OUTSIDE, at(grid, i, j - 1) != OUTSIDE, at(grid, i, j) != OUTSIDE, at(grid, i - 1, j) != OUTSIDE};
        int count = 0, which = -1;
        for (int k = 0; k < 4; k++) {
            if (house[k]) {
                count++;
            }
        }
        if (count != (outer ? 1 : 3)) {
            return -1;
        }
        for (int k = 0; k < 4; k++) {
            if (house[k] == outer) {
                which = k;
            }
        }
        return outer ? which : ((which + 3) & 3);
    }

    /** @param above The floor on top of this one, where there is no roof, or null. */
    private void roof(int y, int[][] grid, int[][] above) {
        for (int i = 0; i < width; i++) {
            for (int j = 0; j < height; j++) {
                if ((grid[i][j] == OUTSIDE) || ((above != null) && (above[i][j] != OUTSIDE))) {
                    continue;
                }
                fill(i * 8, y + 3, j * 8 - 1, i * 8 + 8, y + 3, j * 8 + 7, PLANKS);
            }
        }
        for (int i = 0; i < width; i++) {
            for (int j = 0; j < height; j++) {
                for (int d = 0; (grid[i][j] != OUTSIDE) && (d < 4); d++) {
                    if (at(grid, i + DX[d], j + DZ[d]) != OUTSIDE) {
                        continue;
                    }
                    if ((above != null) && (above[i][j] != OUTSIDE)) {
                        wall("small_wall", i, j, y, d, true);
                        wall("small_wall", i, j, y, d, false);
                        continue;
                    }
                    int x, z;
                    switch (d) {
                        case 0: x = i * 8 + 7; z = j * 8; break;
                        case 1: x = i * 8 + 7; z = j * 8 + 6; break;
                        case 2: x = i * 8 + 1; z = j * 8 + 6; break;
                        default: x = i * 8 + 1; z = j * 8; break;
                    }
                    place("roof_front", x, y, z, d, true);
                }
            }
        }
        for (int i = 0; i <= width; i++) {
            for (int j = 0; j <= height; j++) {
                int turn = corner(grid, i, j, true);
                if (turn >= 0) {
                    boolean covered = (above != null) && ((at(above, i - 1, j - 1) != OUTSIDE) || (at(above, i, j - 1) != OUTSIDE) || (at(above, i, j) != OUTSIDE) || (at(above, i - 1, j) != OUTSIDE));
                    if (covered) {
                        pillar(i, j, turn, y, y + 2);
                    } else {
                        roofCorner("roof_corner", i, j, y, turn, 1, 1);
                    }
                }
                turn = corner(grid, i, j, false);
                if (turn >= 0) {
                    roofCorner("roof_inner_corner", i, j, y, turn, 1, 2);
                }
            }
        }
    }

    /** Place a roof corner with its local position px,pz at a crossing of the grid. */
    private void roofCorner(String name, int i, int j, int y, int turn, int px, int pz) {
        place(name, i * 8 - Template.rotX(px, pz, turn), y, j * 8 - 1 - Template.rotZ(px, pz, turn), turn, true);
    }
}
