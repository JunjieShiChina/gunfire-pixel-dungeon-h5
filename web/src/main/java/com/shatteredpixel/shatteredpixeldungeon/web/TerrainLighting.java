package com.shatteredpixel.shatteredpixeldungeon.web;

import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.levels.Terrain;
import com.shatteredpixel.shatteredpixeldungeon.tiles.DungeonTileSheet;
import com.shatteredpixel.shatteredpixeldungeon.Assets;

/** Small, linearly filtered lighting field. No game state or RNG changes. */
final class TerrainLighting {
    private static final int SCALE = 4;
    private static final byte FLOOR = 0, WALL = 1, SCONCE = 2, WATER = 3, PROP = 4;
    private byte[] cells, pixels, ambient;
    private boolean lava;
    private int width, height;
    private int[] source;
    private long nextCheck;

    private static byte material(Level level, int i) {
        // Don't let hidden doors or undiscovered light sources give away the map.
        if (!level.visited[i] && !level.mapped[i] && !level.heroFOV[i]) return FLOOR;
        int t = level.map[i];
        if (t == Terrain.WALL_DECO && i + level.width() < level.length()
                && !DungeonTileSheet.wallStitcheable(level.map[i + level.width()])
                && !DungeonTileSheet.doorTile(level.map[i + level.width()])) return SCONCE;
        if (DungeonTileSheet.wallStitcheable(t)) return WALL;
        if (t == Terrain.WATER) return WATER;
        if (t == Terrain.DOOR || t == Terrain.LOCKED_DOOR || t == Terrain.CRYSTAL_DOOR
                || t == Terrain.STATUE || t == Terrain.STATUE_SP || t == Terrain.BARRICADE) return PROP;
        return FLOOR;
    }

    @org.teavm.jso.JSBody(params={"w","h","data"},script="if(window.dungeonLight) window.dungeonLight.upload(w,h,new Uint8Array(data));")
    private static native void upload(int w,int h,byte[] data);

    void update(Level level, long now) {
        boolean dirty = source != level.map || width != level.width() || height != level.height();
        if (!dirty && now < nextCheck) return;
        nextCheck = now + 100_000_000L;
        if (dirty) {
            source = level.map;
            width = level.width();
            height = level.height();
            cells = new byte[width * height];
            pixels = new byte[cells.length * SCALE * SCALE * 4];
            lava = Assets.Environment.WATER_HALLS.equals(level.waterTex());
            // Broad patches of reflected skylight, continuous across tile boundaries.
            // Computed once per map, with no dependence on the game's random stream.
            ambient = new byte[cells.length * SCALE * SCALE];
            int stride = width * SCALE;
            for (int y=0; y<height*SCALE; y++) for (int x=0; x<stride; x++) {
                double sky = .91 + .055*Math.cos((x + 1.6*y + width)*.134)
                        + .035*Math.sin((x - .63*y + height)*.273);
                ambient[y*stride+x] = (byte)Math.round(255*sky);
            }
        }
        for (int i = 0; i < cells.length; i++) {
            byte value = material(level, i);
            if (cells[i] != value) {
                cells[i] = value;
                dirty = true;
            }
        }
        if (!dirty) return;
        bake();
        upload(width * SCALE, height * SCALE, pixels);
    }

    private float occlusion(int i) {
        return switch (cells[i]) {
            case WALL, SCONCE -> 1f;
            case PROP -> .7f;
            default -> 0f;
        };
    }

    // RGBA = ambient, sconce intensity, liquid bounce, phase-weighted sconce.
    // Interpolating the weighted component keeps different lamps in phase locally.
    private void bake() {
        int stride = width * SCALE;
        for (int i = 0; i < cells.length; i++) {
            int x = i % width, y = i / width;
            float n = y > 0 ? occlusion(i-width) : 0;
            float nw = x > 0 && y > 0 ? occlusion(i-width-1) : 0;
            float w = x > 0 ? occlusion(i-1) : 0;
            float e = x+1 < width ? occlusion(i+1) : 0;
            float s = y+1 < height ? occlusion(i+width) : 0;
            boolean wet = cells[i] == WATER;
            boolean wall = cells[i] == WALL || cells[i] == SCONCE;
            for (int v = 0; v < SCALE; v++) for (int u = 0; u < SCALE; u++) {
                float a = (u+.5f) / SCALE, b = (v+.5f) / SCALE;
                // Top-left key light. Cast a soft diagonal shadow around exposed
                // corners instead of darkening the entire first row of tiles.
                float corner = (1-a)*(1-b);
                float shade = wall ? .24f*b*b :
                        .56f*n*(1-b)*(1-b) + .40f*w*(1-a)*(1-a)
                        + .24f*e*a*a*a + .18f*s*b*b*b
                        + .43f*nw*corner*(1-Math.max(w,n));
                int offset = ((y*SCALE+v)*stride + x*SCALE+u)*4;
                pixels[offset] = (byte)((ambient[offset/4]&255) * Math.max(.36f, 1-shade));
                pixels[offset+1] = 0;
                pixels[offset+2] = (byte)(wet ? (lava ? 155 : 105) : 0);
                pixels[offset+3] = 0;
            }
        }
        for (int i = 0; i < cells.length; i++) {
            boolean torch = cells[i] == SCONCE;
            if (!torch && cells[i] != WATER) continue;
            int phase = 12 + ((i % width * 149 + i / width * 97) % 232);
            int cx = i % width * SCALE + SCALE / 2, cy = i / width * SCALE + SCALE / 2;
            int radius = torch ? 12 : lava ? 7 : 5;
            for (int y = Math.max(0, cy-radius); y < Math.min(height*SCALE, cy+radius); y++) {
                for (int x = Math.max(0, cx-radius); x < Math.min(stride, cx+radius); x++) {
                    float dx = x+.5f-cx, dy = y+.5f-cy;
                    float vertical = torch && dy < 0 ? dy*2.6f : dy;
                    float k = 1 - (dx*dx + vertical*vertical)/(radius*radius);
                    if (k <= 0) continue;
                    int offset = (y*stride+x)*4 + (torch ? 1 : 2);
                    // Reduce spill through masonry and closed doors.
                    float transmission = 1;
                    if (torch && (dx*dx+dy*dy)>16) {
                        for (int step=1; step<4; step++) {
                            int cell = ((int)(cy+dy*step*.25f)/SCALE)*width
                                    + (int)(cx+dx*step*.25f)/SCALE;
                            if (cell!=i) transmission = Math.min(transmission,1-.85f*occlusion(cell));
                        }
                    }
                    int value = (int)(k*k*transmission*(torch ? 239 : lava ? 205 : 150));
                    if (value > (pixels[offset]&255)) {
                        pixels[offset] = (byte)value;
                        if (torch) pixels[offset+2] = (byte)(value*phase/255);
                    }
                }
            }
        }
    }
}
