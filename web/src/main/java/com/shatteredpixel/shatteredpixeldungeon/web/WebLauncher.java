/*
 * Magic Ling Pixel Dungeon
 * Web launcher: sets up the TeaVM web backend, browser storage and fonts.
 */

package com.shatteredpixel.shatteredpixeldungeon.web;

import com.badlogic.gdx.Files;
import com.github.xpenatan.gdx.teavm.backends.web.WebApplication;
import com.github.xpenatan.gdx.teavm.backends.web.WebApplicationConfiguration;

import com.watabou.noosa.Game;
import com.watabou.utils.FileUtils;

public class WebLauncher {

	@org.teavm.jso.JSBody(script = "return !!window.touchViewport;")
	private static native boolean touchViewport();

	public static void main(String[] args) {

		Game.version = WebVersion.NAME + "-WEB";
		Game.versionCode = WebVersion.CODE;

		// saves go into the browser's IndexedDB-backed local storage
		FileUtils.setDefaultFileProperties(Files.FileType.Local, "gunfire-dungeon/");

		WebApplicationConfiguration config = new WebApplicationConfiguration("canvas");
		config.width = 0;
		config.height = 0;
		config.storagePrefix = "gunfire-dungeon";
		config.showDownloadLogs = false;
		config.useGL30 = false;
		// In physical pixel mode the backend also sets a CSS size, overwriting
		// the safe-area layout on high-DPI mobile browsers.
		config.usePhysicalPixels = !touchViewport();
		config.antialiasing = false;
		config.alpha = false;
		config.stencil = false;
		// load the FreeType implementation shipped by gdx-freetype-teavm before the game starts
		config.preloadListener = assetLoader -> assetLoader.loadScript("freetype.js");

		new WebApplication(new WebShatteredPixelDungeon(new WebPlatformSupport()), new WebLoadingScreen(), config);
	}
}
