package h5;

import com.shatteredpixel.shatteredpixeldungeon.*;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroClass;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Light;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.npcs.Blacksmith;
import com.shatteredpixel.shatteredpixeldungeon.levels.*;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.InterlevelScene;
import com.watabou.noosa.Game;
import com.watabou.utils.Bundle;
import com.watabou.utils.PlatformSupport;
import java.nio.file.*;
import java.io.IOException;

/** Only used by the isolated visual test host. The shipping engine has no scene selector. */
public final class SceneTour extends ShatteredPixelDungeon {
    private static final Path DIR = Path.of("build/tour");
    private String current = "";
    private long next;
    private int age;
    public SceneTour(PlatformSupport platform) { super(platform); }

    @Override public void render() {
        try {
            long now = System.nanoTime();
            if (now >= next) {
                next = now + 100_000_000L;
                String key = Files.readString(DIR.resolve("select")).trim();
                if (!key.isEmpty() && !key.equals(current)) {
                    current = key;
                    age = 0;
                    switchNoFade(GameScene.class, new SceneChangeCallback() {
                        public void beforeCreate() { generate(key); }
                        public void afterCreate() {}
                    });
                }
            }
            super.render();
            if (Game.scene() instanceof GameScene && ++age == 12) {
                var l = Dungeon.level;
                String info = current+" "+l.getClass().getSimpleName()+" "+l.tilesTex()+" "+l.waterTex()
                        +" "+l.width()+"x"+l.height()+" pos="+Dungeon.hero.pos;
                System.err.println("TOUR "+info);
                Files.writeString(DIR.resolve("ready"), info);
            }
        } catch (IOException e) { throw new IllegalStateException(e); }
    }

    private static void generate(String key) {
        int index = Integer.parseInt(key.split("-")[0]);
        if (index < 1 || index > 41) throw new IllegalArgumentException(key);
        SPDSettings.intro(false);
        SPDSettings.version(Game.versionCode);
        SPDSettings.interfaceSize(0);
        SPDSettings.zoom(1);
        GamesInProgress.curSlot = 1;
        GamesInProgress.selectedClass = HeroClass.WARRIOR;
        Dungeon.seed = 48213;
        Dungeon.init();
        if (index <= 31) Dungeon.depth = index;
        else if (index <= 39) {
            Dungeon.depth = 11 + (index-32)%4;
            Dungeon.branch = 1;
            Bundle save = new Bundle(), smith = new Bundle();
            smith.put("spawned",true);
            smith.put("type",index <= 35 ? Blacksmith.Quest.CRYSTAL : Blacksmith.Quest.GNOLL);
            save.put("blacksmith",smith);
            Blacksmith.Quest.restoreFromBundle(save);
        } else {
            Dungeon.depth = 14;
            Dungeon.branch = index-38;
        }
        InterlevelScene.mode = InterlevelScene.Mode.NONE;
        Level l = Dungeon.newLevel();
        int pos = l.entrance(), best = -1, w = l.width();
        for (int i = 0; i < l.length(); i++) {
            if (!l.passable[i] || l.map[i]!=Terrain.EMPTY || l.invalidHeroPos(i)) continue;
            int water=0, fire=0, open=0, decor=0;
            for (int dy=-4; dy<=4; dy++) for (int dx=-6; dx<=6; dx++) {
                int x=i%w+dx, y=i/w+dy;
                if (x<0 || x>=w || y<0 || y>=l.height()) continue;
                int j=y*w+x;
                if (l.passable[j]) open++;
                if (l.map[j]==Terrain.WATER) water++;
                if (l.map[j]==Terrain.WALL_DECO && dy<0 && Math.abs(dx)<5) fire++;
                if (l.map[j]==Terrain.STATUE || l.map[j]==Terrain.DOOR || l.map[j]==Terrain.PEDESTAL) decor++;
            }
            int score=open+Math.min(20,water)*3+Math.min(3,fire)*22+Math.min(3,decor)*7;
            if (score>best) { pos=i; best=score; }
        }
        if (key.endsWith("-alt")) {
            int first = pos;
            best = Integer.MIN_VALUE;
            for (int i=0; i<l.length(); i++) {
                if (!l.passable[i] || l.invalidHeroPos(i)
                        || (l.map[i]!=Terrain.EMPTY && l.map[i]!=Terrain.EMPTY_SP)) continue;
                int distance = Math.abs(i%w-first%w)+Math.abs(i/w-first/w);
                int score = Math.min(20,distance)*3;
                for (int dy=-3; dy<=3; dy++) for (int dx=-4; dx<=4; dx++) {
                    int x=i%w+dx, y=i/w+dy;
                    if (x<0 || y<0 || x>=w || y>=l.height()) continue;
                    int j=y*w+x;
                    if (l.passable[j]) score++;
                    if (l.map[j]==Terrain.PEDESTAL || l.map[j]==Terrain.EXIT) score+=20;
                    if (l.map[j]==Terrain.WATER && Dungeon.depth>=21) score+=2;
                }
                if (score > best) {pos=i; best=score;}
            }
        }
        if (Dungeon.depth >= 21 && Dungeon.depth <= 25) Buff.affect(Dungeon.hero,Light.class,Light.DURATION);
        Dungeon.switchLevel(l,pos);
    }
}
