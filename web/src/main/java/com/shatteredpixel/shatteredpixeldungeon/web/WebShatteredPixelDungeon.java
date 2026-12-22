/*
 * Magic Ling Pixel Dungeon
 * Browser lifecycle adjustments which should not change native game behavior.
 */

package com.shatteredpixel.shatteredpixeldungeon.web;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.Statistics;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.GamesInProgress;
import com.shatteredpixel.shatteredpixeldungeon.SPDSettings;
import com.shatteredpixel.shatteredpixeldungeon.ShatteredPixelDungeon;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.messages.Languages;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;

import com.watabou.noosa.Game;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Light;
import com.watabou.utils.FileUtils;
import com.watabou.utils.PlatformSupport;

import java.io.IOException;

/**
 * Browser lifecycle adjustments which should not change native game behavior.
 */
public class WebShatteredPixelDungeon extends ShatteredPixelDungeon {

	private static final long AUTO_SAVE_INTERVAL_MS = 1_500;
	private long nextAutoSaveAt;
	private float savedDuration = -1;

	// fixTime transfers whole turns from Actor.now() into Statistics.duration
	// during a save. Reading only duration misses turns spent on the same tile.
	private static float elapsedTurns() {
		return Statistics.duration + Actor.now();
	}
	private int savedPosition = -1;
	private Object savedLevel;
	private boolean firstFrame = true;
	private TerrainLighting lighting;
	@org.teavm.jso.JSBody(params={"x","y","w","h","torch"},script="if(window.dungeonLight) window.dungeonLight.lamp(x,y,w,h,torch);")
	private static native void lamp(float x,float y,float w,float h,float torch);

    private void light() {
        if (lighting == null) return;
        var level = Dungeon.level;
        if (!(Game.scene() instanceof GameScene) || level == null || Dungeon.hero == null
                || Dungeon.hero.sprite == null) {
            lamp(0f, 0f, 0f, 0f, 0f);
            return;
        }
        lighting.update(level, System.nanoTime());
        var center = Dungeon.hero.sprite.center();
        lamp(center.x / 16f, center.y / 16f + .22f,
                1f / level.width(), 1f / level.height(), Dungeon.hero.buff(Light.class) == null ? 0f : 1f);
    }

	@org.teavm.jso.JSBody(script = "window.gameReady();")
	private static native void ready();

	@Override
	public void finish() {
		pause();
		showExit();
	}

	@org.teavm.jso.JSBody(script = "window.gameExit();")
	private static native void showExit();

	public WebShatteredPixelDungeon(PlatformSupport platform) {
		super(platform);
	}

	@Override
	public void create() {
		com.shatteredpixel.shatteredpixeldungeon.services.RewardedAds.install(new WebRewardedAds());
		// Preferences are unavailable to the constructor until IndexedDB is ready.
		if (SPDSettings.getString(SPDSettings.KEY_LANG, null) == null) {
			SPDSettings.language(Languages.CHI_SMPL);
		}
		if (Messages.lang() != SPDSettings.language()) Messages.setup(SPDSettings.language());
		// A tab can be reloaded before the first-run tutorial is completed. The
		// normal intro flow always opens a new slot, so recover the existing run.
		if (SPDSettings.intro() && hasSavedGame()) {
			SPDSettings.intro(false);
		}
		if (!WebLoadingScreen.lowQuality()) lighting = new TerrainLighting();
		super.create();
	}

	@org.teavm.jso.JSBody(script = "return window.gameHidden === true;")
	private static native boolean hidden();
	private boolean sleeping;

	@Override
	public void render() {
		if (hidden()) {
			if (!sleeping) pause();
			sleeping = true;
			return;
		}
		if (sleeping) { resume(); sleeping = false; }
		WebLoadingScreen.checkLanguage();
		light();
		super.render();
		if (!(Game.scene() instanceof GameScene)) savedLevel = null;
		if (firstFrame) {
			ready();
			firstFrame = false;
		}

		// IndexedDB writes triggered by pagehide may be cancelled by a reload.
		// Save stable turns periodically so refreshing loses at most a few seconds.
		if (Game.realTime >= nextAutoSaveAt
				&& Game.scene() instanceof GameScene
				&& Dungeon.hero != null
				&& Dungeon.hero.ready && Dungeon.level != null
				&& (savedLevel != Dungeon.level || savedPosition != Dungeon.hero.pos
				|| savedDuration != elapsedTurns())) {
			nextAutoSaveAt = Game.realTime + AUTO_SAVE_INTERVAL_MS;
			try {
				Dungeon.saveAll();
				savedLevel = Dungeon.level;
				savedPosition = Dungeon.hero.pos;
				savedDuration = elapsedTurns();
			} catch (IOException e) {
				reportException(e);
			}
		}
	}

	private boolean hasSavedGame() {
		for (int slot = 1; slot <= GamesInProgress.MAX_SLOTS; slot++) {
			if (FileUtils.fileLength(GamesInProgress.gameFile(slot)) > 1) {
				return true;
			}
		}
		return false;
	}
}

