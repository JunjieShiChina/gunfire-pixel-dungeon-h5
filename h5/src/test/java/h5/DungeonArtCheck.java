package h5;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.headless.HeadlessApplication;
import com.badlogic.gdx.backends.headless.HeadlessPreferences;
import com.shatteredpixel.shatteredpixeldungeon.*;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroClass;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.npcs.Blacksmith;
import com.shatteredpixel.shatteredpixeldungeon.levels.*;
import com.shatteredpixel.shatteredpixeldungeon.tiles.*;
import com.watabou.utils.Bundle;
import com.watabou.utils.FileUtils;
import com.watabou.noosa.Game;
import com.watabou.gltextures.TextureCache;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Exercise the real map generator with disposable preferences and no save slot. */
public final class DungeonArtCheck extends ApplicationAdapter {
    private final Map<String,BufferedImage> sheets = new HashMap<>();
    private int maps, adjacent, waterCells, overlays, totalCells, repeatedBefore;
    private final Path samples = Path.of("build","art-check");
    private static final Set<Integer> FLOORS = Set.of(0,6,12);
    private static final Set<Integer> PAVING = Set.of(0,5,6,11,12,13,14,21,23);
    private static final Set<Integer> PANELS = Set.of(4,10,29,30,31);
    private static final Set<String> PANEL_SHEETS = Set.of(Assets.Environment.TILES_SEWERS, Assets.Environment.TILES_LABS);
    private static class Ground extends DungeonTerrainTilemap { int[] frames() { return data; } }
    private static class Walls extends DungeonWallsTilemap { int[] frames() { return data; } }
    private static class Raised extends RaisedTerrainTilemap { int[] frames() { return data; } }

    public static void main(String[] args) {
        new HeadlessApplication(new DungeonArtCheck());
    }

    @Override public void create() {
        try {
            Path dir = Files.createTempDirectory(Path.of("build"), "dungeon-check-").toAbsolutePath();
            FileUtils.setDefaultFileProperties(com.badlogic.gdx.Files.FileType.Absolute, dir + "/");
            SPDSettings.set(new HeadlessPreferences(Gdx.files.absolute(dir.resolve("prefs").toString())));
            Properties version = new Properties();
            try (var stream = getClass().getResourceAsStream("/version.properties")) {
                version.load(stream);
            }
            Game.version = version.getProperty("name");
            Game.versionCode = Integer.parseInt(version.getProperty("code"));
            WebGL gl = new WebGL();
            Gdx.gl = Gdx.gl20 = gl.create();
            new ShatteredPixelDungeon(new BrowserPlatform(gl, true));
            GamesInProgress.selectedClass = HeroClass.WARRIOR;
            Files.createDirectories(samples);
            for (long seed : new long[]{48213,70429,99607}) run(seed);
            System.out.printf("Checked %d maps, %d cells, %d paving pairs (%d matching before, 0 after), %d shore/water cells, %d custom overlays%n",
                    maps,totalCells,adjacent,repeatedBefore,waterCells,overlays);
            Gdx.app.exit();
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
    }

    private void run(long seed) throws Exception {
        Dungeon.seed = seed;
        Dungeon.init();
        for (int depth=1; depth<=31; depth++) check(depth,0);
        for (int quest : new int[]{Blacksmith.Quest.CRYSTAL, Blacksmith.Quest.GNOLL}) {
            Bundle save = new Bundle(), smith = new Bundle();
            smith.put("spawned",true);
            smith.put("type",quest);
            save.put("blacksmith",smith);
            Blacksmith.Quest.restoreFromBundle(save);
            for (int depth=11; depth<=14; depth++) check(depth,1);
        }
        check(14,2);
        check(14,3);
    }

    private void check(int depth, int branch) throws Exception {
        Dungeon.depth = depth;
        Dungeon.branch = branch;
        Level level = Dungeon.level = Dungeon.newLevel();
        DungeonTileSheet.setupVariance(level.length(), Dungeon.seedCurDepth());
        int[] ground = new Ground().frames(), walls = new Walls().frames(), raised = new Raised().frames();
        String name = level.tilesTex();
        int width = level.width(), height = level.height();
        String tag = Dungeon.seed + "-" + depth + "-" + branch + "-" + name.substring(18,name.length()-4);
        System.out.printf("%d/%d %s %dx%d %s%n",depth,branch,level.getClass().getSimpleName(),width,height,name);
        BufferedImage atlas = sheet(name);
        if (atlas.getWidth()!=512 || atlas.getHeight()!=512) throw new AssertionError(name);
        sheet(level.waterTex());
        var texture = TextureCache.get(name);
        int[] drawn = ground.clone();
        for (int i=0; i<ground.length; i++) {
            int x = i%width, y = i/width;
            drawn[i] = texture.tileFrame(ground[i],x,y);
            if (FLOORS.contains(ground[i])) {
                if (!PAVING.contains(drawn[i])) throw new AssertionError("Paving at "+i);
                if (x>0) pair(i,i-1,ground,drawn);
                if (y>0) pair(i,i-width,ground,drawn);
            } else if (PANEL_SHEETS.contains(name) && (ground[i]==4 || ground[i]==10)) {
                if (!PANELS.contains(drawn[i]) || x>0 && drawn[i]==drawn[i-1]
                        || y>0 && drawn[i]==drawn[i-width]) throw new AssertionError("Panel at "+i);
            } else if (ground[i] != drawn[i]) throw new AssertionError("Changed feature at "+i);
            if (level.map[i]==Terrain.WATER) {
                int mask = (DungeonTileSheet.waterStitcheable(level.map[i-width]) ? 1 : 0)
                        | (DungeonTileSheet.waterStitcheable(level.map[i+1]) ? 2 : 0)
                        | (DungeonTileSheet.waterStitcheable(level.map[i+width]) ? 4 : 0)
                        | (DungeonTileSheet.waterStitcheable(level.map[i-1]) ? 8 : 0);
                if (drawn[i]!=32+mask) throw new AssertionError("Shore at "+i);
                waterCells++;
            }
            for (int index : new int[]{drawn[i],walls[i],raised[i]}) {
                if (index < -1 || index >= 256) throw new AssertionError("Frame "+index+" at "+i);
            }
        }
        for (var group : List.of(level.customTiles, level.customWalls)) for (var tile : group) {
            var map = tile.create();
            for (int y=0; y<tile.tileH; y++) for (int x=0; x<tile.tileW; x++) {
                var image = map.image(x,y);
                if (image==null) continue;
                var uv = image.frame();
                if (uv.left<0 || uv.top<0 || uv.right>1 || uv.bottom>1)
                    throw new AssertionError("Invalid custom UV "+tile.getClass());
            }
            overlays++;
        }
        Arrays.fill(level.heroFOV, true);
        new TerrainLighting().update(level, new WebGL(), 0L);
        maps++;
        totalCells+=level.length();
        if (Dungeon.seed==48213) {
            Files.writeString(samples.resolve(tag+".json"), String.format(
                "{\"width\":%d,\"height\":%d,\"atlas\":\"%s\",\"water\":\"%s\",\"ground\":%s,\"walls\":%s,\"raised\":%s}",
                width,height,name,level.waterTex(),Arrays.toString(drawn),Arrays.toString(walls),Arrays.toString(raised)));
        }
    }

    private void pair(int here, int there, int[] ground, int[] drawn) {
        if (!FLOORS.contains(ground[there])) return;
        adjacent++;
        if (ground[here]==ground[there]) repeatedBefore++;
        if (drawn[here]==drawn[there]) throw new AssertionError("Adjacent duplicate "+here);
    }

    private BufferedImage sheet(String path) throws IOException {
        if (sheets.containsKey(path)) return sheets.get(path);
        var image = ImageIO.read(getClass().getResource("/hd/"+path));
        if (path.contains("/water")) {
            for (int y=0; y<image.getHeight(); y++)
                if (image.getRGB(0,y)!=image.getRGB(image.getWidth()-1,y)) throw new AssertionError(path+" x "+y);
            for (int x=0; x<image.getWidth(); x++)
                if (image.getRGB(x,0)!=image.getRGB(x,image.getHeight()-1)) throw new AssertionError(path+" y "+x);
        } else {
            var original = ImageIO.read(getClass().getResource("/"+path));
            boolean panels = PANEL_SHEETS.contains(path);
            Set<List<Integer>> distinct = new HashSet<>();
            for (int id=0; id<256; id++) {
                boolean variant = PAVING.contains(id) || panels && PANELS.contains(id);
                int left=id%16*32, top=id/16*32;
                List<Integer> pattern = new ArrayList<>();
                for (int y=0; y<32; y++) for (int x=0; x<32; x++) {
                    int pixel = image.getRGB(left+x,top+y);
                    if (variant) {
                        if ((pixel>>>24)!=255) throw new AssertionError(path+" floor hole "+id);
                        pattern.add(pixel);
                    } else if ((original.getRGB((left+x)/2,(top+y)/2)>>>24 == 0) != (pixel>>>24 == 0))
                        throw new AssertionError(path+" changed cutout "+id);
                }
                if (variant && !distinct.add(pattern)) throw new AssertionError(path+" duplicate "+id);
            }
            if (panels) for (int a : PANELS) for (int j=0; j<32; j++) {
                if (image.getRGB(a%16*32+31,a/16*32+j)!=image.getRGB(4*32+31,j)
                        || image.getRGB(a%16*32,a/16*32+j)!=image.getRGB(4*32,j)
                        || (path.equals(Assets.Environment.TILES_LABS)
                            && image.getRGB(a%16*32+j,a/16*32)!=image.getRGB(4*32+j,0))
                        || image.getRGB(a%16*32+j,a/16*32+31)!=image.getRGB(4*32+j,31))
                    throw new AssertionError("Panel edge "+a+" at "+j);
            }
            for (int a : PAVING) for (int b : PAVING) for (int j=0; j<32; j++) {
                if (image.getRGB(a%16*32+j,a/16*32+31)!=image.getRGB(b%16*32+j,b/16*32)
                    || image.getRGB(a%16*32+31,a/16*32+j)!=image.getRGB(b%16*32,b/16*32+j))
                    throw new AssertionError(path+" incompatible edges "+a+"/"+b+" at "+j);
            }
        }
        sheets.put(path,image);
        return image;
    }
}
