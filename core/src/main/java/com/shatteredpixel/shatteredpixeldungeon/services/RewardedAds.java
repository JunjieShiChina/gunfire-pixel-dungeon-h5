package com.shatteredpixel.shatteredpixeldungeon.services;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.ui.Icons;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndRewardedChoice;
import com.watabou.noosa.Game;

import java.io.IOException;

public final class RewardedAds {

    public enum Result { COMPLETED, CLOSED_EARLY, UNAVAILABLE }

    public interface Callback {
        void finish(Result result);
    }

    public interface Provider {
        boolean available();
        void show(Callback callback);
    }

    private static Provider provider;

    private RewardedAds() {}

    public static void install(Provider service) {
        provider = service;
    }

    public static boolean canOfferRevival(Hero hero) {
        return hero != null && Dungeon.hero == hero
                && RevivalPolicy.eligible(hero.lvl, hero.hasUsedRewardedRevival(), Dungeon.daily, Dungeon.dailyReplay)
                && provider != null && provider.available();
    }

    public static void show(Callback callback) {
        if (Dungeon.hero != null && Dungeon.hero.rewardedRevivePending() && canOfferRevival(Dungeon.hero)) {
            provider.show(callback);
        } else {
            callback.finish(Result.UNAVAILABLE);
        }
    }

    public static void offerRevival(Hero hero) {
        if (Dungeon.hero != hero || !hero.rewardedRevivePending()) return;
        if (!canOfferRevival(hero)) {
            hero.resolveRewardedDeath(false);
            return;
        }
        saveProgress();
        GameScene.show(new WndRewardedChoice(Icons.WARNING.get(),
                () -> hero.resolveRewardedDeath(true), () -> hero.resolveRewardedDeath(false)));
    }

    public static void saveProgress() {
        try {
            Dungeon.saveAll();
        } catch (IOException e) {
            Game.reportException(e);
        }
    }
}
