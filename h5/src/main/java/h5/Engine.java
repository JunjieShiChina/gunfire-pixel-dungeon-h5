package h5;

import com.badlogic.gdx.*;
import com.badlogic.gdx.backends.headless.*;
import com.badlogic.gdx.backends.headless.mock.graphics.MockGraphics;
import com.badlogic.gdx.backends.headless.mock.input.MockInput;
import com.badlogic.gdx.controllers.Controllers;
import com.badlogic.gdx.utils.Clipboard;
import com.shatteredpixel.shatteredpixeldungeon.*;
import com.shatteredpixel.shatteredpixeldungeon.scenes.StartScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Light;
import com.watabou.noosa.Game;
import com.watabou.utils.FileUtils;

import java.io.*;
import java.util.*;

public final class Engine extends HeadlessApplication {
    private static final DataOutputStream output = new DataOutputStream(new BufferedOutputStream(System.out));
    private static final WebGL gl = new WebGL();
    private static String saves;
    private static TerrainLighting lighting;

    public static void main(String[] args) throws IOException {
        System.setOut(System.err); // stdout is the binary frame pipe
        saves = args[0] + File.separator;
        Properties version = new Properties();
        try (InputStream in = Engine.class.getResourceAsStream("/version.properties")) {
            version.load(in);
        }
        Game.version = version.getProperty("name");
        Game.versionCode = Integer.parseInt(version.getProperty("code"));
        Locale.setDefault(Locale.SIMPLIFIED_CHINESE);
        Controllers.preferredManager = "com.badlogic.gdx.controllers.ControllerManagerStub";
        FileUtils.setDefaultFileProperties(Files.FileType.Absolute, saves);
        if (args.length < 2 || args[1].equals("hd")) lighting = new TerrainLighting();
        new Engine(args.length < 2 || !args[1].equals("classic"));
    }

    private Engine(boolean hd) { super(new ShatteredPixelDungeon(new BrowserPlatform(gl, hd))); }

    private static void light() {
        if (lighting == null) return;
        var level = Dungeon.level;
        if (!(Game.scene() instanceof GameScene) || level == null || Dungeon.hero == null
                || Dungeon.hero.sprite == null) {
            gl.command(44, 0f, 0f, 0f, 0f, 0f);
            return;
        }
        lighting.update(level, gl, System.nanoTime());
        var center = Dungeon.hero.sprite.center();
        gl.command(44, center.x / 16f, center.y / 16f + .22f,
                1f / level.width(), 1f / level.height(), Dungeon.hero.buff(Light.class) == null ? 0f : 1f);
    }

    private static final class Screen extends MockGraphics {
        int w, h;
        @Override public int getWidth() { return w; }
        @Override public int getHeight() { return h; }
        @Override public int getBackBufferWidth() { return w; }
        @Override public int getBackBufferHeight() { return h; }
        @Override public float getPpiX() { return 160; }
        @Override public float getPpiY() { return 160; }
        @Override public DisplayMode getDisplayMode() { return new DisplayMode(w,h,60,32) {}; }
    }

    private static final class Controls extends MockInput {
        private InputProcessor processor;
        @Override public void setInputProcessor(InputProcessor p) { processor = p; }
        @Override public InputProcessor getInputProcessor() { return processor; }
        @Override public boolean isPeripheralAvailable(Peripheral p) { return p == Peripheral.HardwareKeyboard; }
    }

    private static final Clipboard clipboard = new Clipboard() {
        String text = "";
        public boolean hasContents() { return !text.isEmpty(); }
        public String getContents() { return text; }
        public void setContents(String value) { text = value; }
    };
    @Override public Clipboard getClipboard() { return clipboard; }

    @Override protected void mainLoop() {
        int status = 0;
        try {
            play();
        } catch (Throwable error) {
            error.printStackTrace();
            status = 1;
        } finally {
            System.exit(status); // this process belongs to one browser session
        }
    }

    private void play() throws IOException {
        Screen screen = new Screen();
        WebAudio sound = new WebAudio();
        Gdx.graphics = screen;
        Gdx.audio = sound;
        Gdx.input = new Controls();
        Gdx.gl = Gdx.gl20 = gl.create();
        SPDSettings.set(new HeadlessPreferences(Gdx.files.absolute(saves + SPDSettings.DEFAULT_PREFS_FILE)));
        var in = new DataInputStream(new BufferedInputStream(System.in));
        boolean created = false;
        try {
            while (running) {
                int length;
                try { length = in.readInt(); } catch (EOFException closed) { break; }
                if (length < 8 || (length-8)%20 != 0) throw new IOException("Invalid input size");
                int width = in.readInt(), height = in.readInt();
                if (Math.min(width,height)<320 || Math.max(width,height)>2560) throw new IOException("Invalid size");
                if (screen.w != width || screen.h != height) {
                    screen.w = width;
                    screen.h = height;
                    if (!created) {
                        listener.create();
                        created = true;
                        // A reload during the tutorial would otherwise prompt for another
                        // hero even when an in-progress tutorial was successfully saved.
                        if (SPDSettings.intro() && SPDSettings.version() == Game.versionCode
                                && !GamesInProgress.checkAll().isEmpty()) {
                            Game.switchScene(StartScene.class);
                        }
                    }
                    listener.resize(width,height);
                }
                var p = Gdx.input.getInputProcessor();
                for (int i=8; i<length; i+=20) {
                    int kind=in.readInt(), x=in.readInt(), y=in.readInt(), id=in.readInt(), button=in.readInt();
                    switch (kind) {
                        case 0 -> p.mouseMoved(x,y);
                        case 1 -> p.touchDown(x,y,id,button);
                        case 2 -> p.touchDragged(x,y,id);
                        case 3 -> p.touchUp(x,y,id,button);
                        case 4 -> p.touchCancelled(x,y,id,button);
                        case 5 -> p.scrolled(x,y);
                        case 6 -> p.keyDown(x);
                        case 7 -> p.keyUp(x);
                        case 8 -> p.keyTyped((char)x);
                        case 9 -> sound.ended(x);
                        case 10 -> { if (Game.scene()!=null) Game.scene().onPause(); }
                    }
                }
                executeRunnables();
                screen.incrementFrameId();
                screen.updateTime();
                light();
                if (running) listener.render();
                else gl.command(42);
                sound.flush(gl);
                gl.send(output);
            }
        } finally {
            if (created) {
                listener.pause();
                listener.dispose();
            }
        }
    }
}
