package h5;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.g2d.PixmapPacker;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.watabou.utils.PlatformSupport;
import com.watabou.gltextures.SmartTexture;
import com.watabou.gltextures.TextureCache;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.tiles.DungeonTileSheet;
import java.util.HashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Keep the desktop font selection and CJK wrapping rules without depending on LWJGL.
final class BrowserPlatform extends PlatformSupport implements TextureCache.TextureProvider {
    private final WebGL gl;
    private final boolean hd;

    BrowserPlatform(WebGL gl, boolean hd) {
        this.gl = gl;
        this.hd = hd;
    }

    // The first two rows have six unused cells alongside the three floor frames.
    // Disjoint groups for neighbouring coordinates avoid matching adjacent motifs.
    private static final int[][] PAVING = {{0,11,23}, {5,12}, {6,14}, {13,21}};
    // Sewer bridges and lab panels. Chasm frames end at 28 in both atlases.
    private static final int[][] PANELS = {{4,29,31}, {10,30}};

    private static int floorFrame(int frame, int x, int y, int salt, boolean panels) {
        int[] group;
        if (frame == DungeonTileSheet.FLOOR || frame == DungeonTileSheet.FLOOR_ALT_1
                || frame == DungeonTileSheet.FLOOR_ALT_2) {
            group = PAVING[((x & 1) | ((y & 1) << 1)) ^ (salt & 3)];
        } else if (panels && (frame == DungeonTileSheet.FLOOR_SP || frame == DungeonTileSheet.FLOOR_SP_ALT)) {
            group = PANELS[(x ^ y ^ salt) & 1];
        } else return frame;
        int hash = x * 0x1f1f1f1f ^ y * 0x45d9f3b ^ salt ^ frame;
        hash = (hash ^ (hash >>> 16)) * 0x45d9f3b;
        return group[((hash ^ (hash >>> 16)) & 0x7fffffff) % group.length];
    }

    @Override public SmartTexture createTexture(String path, Pixmap logical) {
        if (!hd || logical == null) return new SmartTexture(logical);
        String display = "hd/" + path.replace(".jpg", ".png");
        if (BrowserPlatform.class.getResource("/" + display) == null) return new SmartTexture(logical);
        boolean terrain = path.startsWith("environment/");
        // Match uMaterial in renderer.js. Only repeatable liquid textures may distort UVs.
        int material = Assets.Environment.WATER_HALLS.equals(path) ? 2
                : path.startsWith("environment/water") ? 1
                : Assets.Environment.TILES_HALLS.equals(path) || path.endsWith("/halls_special.png") ? 3 : 0;
        boolean paving = path.startsWith("environment/tiles_");
        boolean panels = Assets.Environment.TILES_SEWERS.equals(path) || Assets.Environment.TILES_LABS.equals(path);
        return new SmartTexture(logical) {
            @Override public int tileFrame(int frame, int x, int y) {
                return paving ? floorFrame(frame, x, y, (int)Dungeon.seed ^ Dungeon.depth
                        ^ Dungeon.branch * 137, panels) : frame;
            }

            @Override public void bitmap(Pixmap source) {
                // Keep original pixels for item sampling, particles and tile layout. Only
                // the GPU gets the dense art. Release the decoded copy after upload.
                if (source != logical) {
                    super.bitmap(source);
                    return;
                }
                Pixmap art = new Pixmap(Gdx.files.internal(display));
                try {
                    if (art.getWidth() * height != art.getHeight() * width)
                        throw new IllegalStateException("Mismatched aspect: " + display);
                    bind();
                    Gdx.gl.glTexImage2D(com.badlogic.gdx.graphics.GL20.GL_TEXTURE_2D, 0, art.getGLInternalFormat(),
                            art.getWidth(), art.getHeight(), 0, art.getGLFormat(),
                            art.getGLType(), art.getPixels());
                    premultiplied = true;
                    if (terrain) gl.command(43, id, material);
                } finally {
                    art.dispose();
                }
            }
        };
    }
    @Override public void updateDisplaySize() {}
    @Override public void updateSystemUI() {}
    @Override public boolean connectedToUnmeteredNetwork() { return false; }
    @Override public boolean supportsVibration() { return false; }
    @Override public boolean openURI(String uri) { return false; }
/* FONT SUPPORT */

	//custom pixel font, for use with Latin and Cyrillic languages
	private static FreeTypeFontGenerator basicFontGenerator;
	//droid sans fallback, for asian fonts
	private static FreeTypeFontGenerator asianFontGenerator;

	@Override
	public void setupFontGenerators(int pageSize, boolean systemfont) {
		//don't bother doing anything if nothing has changed
		if (fonts != null && this.pageSize == pageSize && this.systemfont == systemfont){
			return;
		}
		this.pageSize = pageSize;
		this.systemfont = systemfont;

		resetGenerators(false);
		fonts = new HashMap<>();

		if (systemfont) {
			basicFontGenerator = asianFontGenerator = new FreeTypeFontGenerator(Gdx.files.internal("fonts/droid_sans.ttf"));
		} else {
			basicFontGenerator = new FreeTypeFontGenerator(Gdx.files.internal("fonts/pixel_font.ttf"));
			asianFontGenerator = new FreeTypeFontGenerator(Gdx.files.internal("fonts/droid_sans.ttf"));
		}

		fonts.put(basicFontGenerator, new HashMap<>());
		fonts.put(asianFontGenerator, new HashMap<>());

		packer = new PixmapPacker(pageSize, pageSize, Pixmap.Format.RGBA8888, 1, false);
	}

	private static Matcher asianMatcher = Pattern.compile("\\p{InHangul_Syllables}|" +
			"\\p{InCJK_Unified_Ideographs}|\\p{InCJK_Symbols_and_Punctuation}|\\p{InHalfwidth_and_Fullwidth_Forms}|" +
			"\\p{InHiragana}|\\p{InKatakana}").matcher("");

	@Override
	protected FreeTypeFontGenerator getGeneratorForString( String input ){
		if (asianMatcher.reset(input).find()){
			return asianFontGenerator;
		} else {
			return basicFontGenerator;
		}
	}

	//splits on newline (for layout), chinese/japanese (for font choice), and '_'/'**' (for highlighting)
	private Pattern regularsplitter = Pattern.compile(
			"(?<=\n)|(?=\n)|(?<=_)|(?=_)|(?<=\\*\\*)|(?=\\*\\*)|" +
					"(?<=\\p{InHiragana})|(?=\\p{InHiragana})|" +
					"(?<=\\p{InKatakana})|(?=\\p{InKatakana})|" +
					"(?<=\\p{InCJK_Unified_Ideographs})|(?=\\p{InCJK_Unified_Ideographs})|" +
					"(?<=\\p{InCJK_Symbols_and_Punctuation})|(?=\\p{InCJK_Symbols_and_Punctuation})");

	//additionally splits on spaces, so that each word can be laid out individually
	private Pattern regularsplitterMultiline = Pattern.compile(
			"(?<= )|(?= )|(?<=\n)|(?=\n)|(?<=_)|(?=_)|(?<=\\*\\*)|(?=\\*\\*)|" +
					"(?<=\\p{InHiragana})|(?=\\p{InHiragana})|" +
					"(?<=\\p{InKatakana})|(?=\\p{InKatakana})|" +
					"(?<=\\p{InCJK_Unified_Ideographs})|(?=\\p{InCJK_Unified_Ideographs})|" +
					"(?<=\\p{InCJK_Symbols_and_Punctuation})|(?=\\p{InCJK_Symbols_and_Punctuation})");

	@Override
	public String[] splitforTextBlock(String text, boolean multiline) {
		if (multiline) {
			return regularsplitterMultiline.split(text);
		} else {
			return regularsplitter.split(text);
		}
	}
}
