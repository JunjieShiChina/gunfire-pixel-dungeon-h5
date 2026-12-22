package h5;

import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.levels.Terrain;
import com.shatteredpixel.shatteredpixeldungeon.Assets;
import java.io.*;
import java.nio.*;
import java.util.Arrays;

public final class TerrainLightingCheck {
    private static final class Room extends Level {
        boolean lava;
        @Override public String waterTex() {
            return lava ? Assets.Environment.WATER_HALLS : Assets.Environment.WATER_SEWERS;
        }
        Room() {
            width = height = 5;
            length = width * height;
            map = new int[length];
            Arrays.fill(map, Terrain.EMPTY);
            visited = new boolean[length];
            mapped = new boolean[length];
            heroFOV = new boolean[length];
            Arrays.fill(visited, true);
        }
        protected boolean build() { return true; }
        protected void createMobs() {}
        protected void createItems() {}
    }

    private static final TerrainLighting lights = new TerrainLighting();
    private static final WebGL gl = new WebGL();

    private static byte[] render(Room room, long now) throws IOException {
        lights.update(room, gl, now);
        var bytes = new ByteArrayOutputStream();
        gl.send(new DataOutputStream(bytes));
        var data = ByteBuffer.wrap(bytes.toByteArray());
        if (data.getInt() == 0) return new byte[0];
        data.order(ByteOrder.LITTLE_ENDIAN);
        if (data.getInt()!=45 || data.getInt()!=20 || data.getInt()!=20 || data.getInt()!=1600)
            throw new AssertionError("Unexpected light texture packet");
        byte[] pixels = new byte[1600];
        data.get(pixels);
        return pixels;
    }

    public static void main(String[] args) throws IOException {
        Room room = new Room();
        long step = 100_000_001L;
        room.map[7] = Terrain.WALL;
        byte[] wall = render(room, step);
        if (render(room, 2*step).length != 0) throw new AssertionError("Idle upload");
        room.map[7] = Terrain.SECRET_DOOR;
        if (render(room, 3*step).length != 0) throw new AssertionError("Revealed secret door");
        room.map[7] = Terrain.OPEN_DOOR;
        if (render(room, 3*step+1).length != 0) throw new AssertionError("Update throttle");
        byte[] open = render(room, 4*step);
        int floor = 4*(8*20+10);
        if ((wall[floor]&255) >= (open[floor]&255)) throw new AssertionError("Missing wall shadow");
        room.map[7] = Terrain.WALL_DECO;
        room.visited[7] = false;
        if (render(room, 5*step).length != 0) throw new AssertionError("Unseen light source");
        room.heroFOV[7] = true;
        room.map[12] = Terrain.WATER;
        byte[] wet = render(room, 6*step);
        if (wet[floor+1] == 0 || wet[floor+2] == 0 || wet[floor+3] == 0)
            throw new AssertionError("Missing sconce or water");
        if (render(new Room(), 6*step+1).length == 0) throw new AssertionError("Stale level");
        Room edge = new Room();
        edge.map[2] = Terrain.WALL_DECO;
        byte[] free = render(edge, 7*step);
        edge.map[7] = Terrain.WALL;
        byte[] blocked = render(edge, 8*step);
        if ((free[floor+1]&255) <= (blocked[floor+1]&255))
            throw new AssertionError("Sconce bleed through wall");
        Room lamps = new Room();
        lamps.map[6] = lamps.map[8] = Terrain.WALL_DECO;
        byte[] phases = render(lamps, 9*step);
        int left = 4*(6*20+6), right = 4*(6*20+14);
        if (phases[left+1]==0 || phases[right+1]==0 || phases[left+3]==phases[right+3])
            throw new AssertionError("Synchronized lamp weights");
        for (int j=0; j<phases.length; j+=4)
            if ((phases[j+3]&255) > (phases[j+1]&255)) throw new AssertionError("Invalid phase");
        Room pool = new Room(), lava = new Room();
        lava.lava = true;
        pool.map[12] = lava.map[12] = Terrain.WATER;
        byte[] cool = render(pool, 10*step), hot = render(lava, 11*step);
        if ((cool[floor+2]&255)>=(hot[floor+2]&255) || hot[floor+1]!=0 || hot[floor+3]!=0)
            throw new AssertionError("Liquid was mistaken for a lamp");
        if (render(lava, 50*step).length!=0) throw new AssertionError("Animation uploaded a light map");
    }
}
