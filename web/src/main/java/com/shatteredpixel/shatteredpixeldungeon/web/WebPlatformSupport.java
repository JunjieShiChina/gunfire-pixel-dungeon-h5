/*
 * Magic Ling Pixel Dungeon
 * Web platform support: font generation, text splitting and browser-specific
 * no-ops. Regex-free implementations are used wherever possible because
 * TeaVM's java.util.regex support is limited (no Unicode block properties).
 */

package com.shatteredpixel.shatteredpixeldungeon.web;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.g2d.PixmapPacker;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;

import com.watabou.utils.PlatformSupport;
import com.watabou.gltextures.SmartTexture;
import com.watabou.gltextures.TextureCache;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.messages.Languages;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSObject;
import org.teavm.jso.typedarrays.Int8Array;
import com.shatteredpixel.shatteredpixeldungeon.tiles.DungeonTileSheet;


import java.util.ArrayList;
import java.util.HashMap;

public class WebPlatformSupport extends PlatformSupport implements TextureCache.TextureProvider, Messages.DictionaryProvider {

    @Override public boolean hasLegalNotices() { return true; }
    @Override public void showLegalNotices() { openNotices(); }
    @JSBody(script="window.openGunfireNotices();")
    private static native void openNotices();
    @JSBody(params="data", script="return JSON.parse(new TextDecoder().decode(data));")
    private static native JSObject parseText(Int8Array data);
    @JSBody(params={"dict","key"}, script="return Object.prototype.hasOwnProperty.call(dict,key) ? dict[key] : null;")
    private static native String lookup(JSObject dict, String key);
    private Messages.Dictionary chinese;
    @Override public Messages.Dictionary dictionary(Languages language) {
        if (language != Languages.CHI_SMPL) return null;
        if (chinese == null) {
            JSObject table = parseText(Int8Array.fromJavaArray(Gdx.files.internal("zh.json").readBytes()));
            chinese = key -> lookup(table, key);
        }
        return chinese;
    }
	@Override public void startWorker(Thread worker) {
		Gdx.app.postRunnable(worker);
	}

	@Override public void waitOn(Object monitor, long timeout) {
		throw new IllegalStateException("Browser actors must yield until the next frame");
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

    @Override public SmartTexture createTexture(String path) {
        // Splash framing uses 800x450 coordinates, but only the display atlas
        // is sampled. Avoid retaining a decoded JPEG for every hero and biome.
        if (path.startsWith("splashes/") && path.endsWith(".jpg")) {
            String atlas = "hd/" + path.replace(".jpg", ".png");
            return new SmartTexture(new Pixmap(Gdx.files.internal(atlas))) {
                { width = 800; height = 450; }
                @Override public void bitmap(Pixmap source) {
                    super.bitmap(source);
                    width = 800;
                    height = 450;
                    premultiplied = true;
                }
            };
        }
        return TextureCache.TextureProvider.super.createTexture(path);
    }

    @Override public SmartTexture createTexture(String path, Pixmap logical) {
        if (logical == null || (WebLoadingScreen.lowQuality() && !Assets.Interfaces.BANNERS.equals(path))) return new SmartTexture(logical);
        String display = "hd/" + path.replace(".jpg", ".png");
        if (!Gdx.files.internal(display).exists()) return new SmartTexture(logical);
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
                    if (terrain) markTerrain(material);
                } finally {
                    art.dispose();
                }
            }
        };
    }
    @org.teavm.jso.JSBody(params="type", script="if(window.dungeonLight) window.dungeonLight.mark(type);")
    private static native void markTerrain(int type);



	private static FreeTypeFontGenerator basicFontGenerator;
	private static FreeTypeFontGenerator asianFontGenerator;

	@Override public com.badlogic.gdx.audio.Music openMusic(String track) {
		return new WebMusic(track);
	}

	@Override public void prepareLanguage(String code, Runnable ready) {
		WebLoadingScreen.language(code, ready);
	}

	@Override
	public void updateDisplaySize() {
		// Browser canvas sizing is owned by WebApplicationConfiguration.
	}

	@Override
	public void updateSystemUI() {
		// Browser chrome and fullscreen prompts cannot be controlled like native UI.
	}

	@Override
	public boolean connectedToUnmeteredNetwork() {
		return true;
	}

	@Override
	public boolean supportsVibration() {
		return Gdx.input.isPeripheralAvailable(com.badlogic.gdx.Input.Peripheral.Vibrator);
	}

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

		basicFontGenerator = new FreeTypeFontGenerator(Gdx.files.internal("fonts/pixel_font.ttf"));
		asianFontGenerator = new FreeTypeFontGenerator(Gdx.files.internal("fonts/droid_sans.ttf"));

		fonts.put(basicFontGenerator, new HashMap<>());
		fonts.put(asianFontGenerator, new HashMap<>());

		packer = new PixmapPacker(pageSize, pageSize, Pixmap.Format.RGBA8888, 1, false);
	}

	@Override
	protected FreeTypeFontGenerator getGeneratorForString(String input) {
		for (int i = 0; i < input.length(); i++) {
			if (isAsianChar(input.charAt(i))) {
				return asianFontGenerator;
			}
		}
		return basicFontGenerator;
	}

	@Override
	public String[] splitforTextBlock(String text, boolean multiline) {
		if (text == null || text.length() == 0) return new String[]{""};
		ArrayList<String> pieces = new ArrayList<>();
		StringBuilder current = new StringBuilder();
		for (int i = 0; i < text.length(); i++) {
			char ch = text.charAt(i);
			boolean doubleAsterisk = ch == '*' && i + 1 < text.length() && text.charAt(i + 1) == '*';
			boolean boundary = ch == '\n' || ch == '_' || isAsianChar(ch) || (multiline && ch == ' ');
			if (doubleAsterisk) {
				flushTextPiece(current, pieces);
				pieces.add("**");
				i++;
			} else if (boundary) {
				flushTextPiece(current, pieces);
				pieces.add(String.valueOf(ch));
			} else {
				current.append(ch);
			}
		}
		flushTextPiece(current, pieces);
		return pieces.toArray(new String[0]);
	}

	private static void flushTextPiece(StringBuilder current, ArrayList<String> pieces) {
		if (current.length() > 0) {
			pieces.add(current.toString());
			current.setLength(0);
		}
	}

	private static boolean isAsianChar(char ch) {
		return (ch >= 0xAC00 && ch <= 0xD7AF)      // Hangul Syllables
				|| (ch >= 0x4E00 && ch <= 0x9FFF)  // CJK Unified Ideographs
				|| (ch >= 0x3000 && ch <= 0x303F)  // CJK Symbols and Punctuation
				|| (ch >= 0xFF00 && ch <= 0xFFEF)  // Halfwidth and Fullwidth Forms
				|| (ch >= 0x3040 && ch <= 0x309F)  // Hiragana
				|| (ch >= 0x30A0 && ch <= 0x30FF); // Katakana
	}

}
