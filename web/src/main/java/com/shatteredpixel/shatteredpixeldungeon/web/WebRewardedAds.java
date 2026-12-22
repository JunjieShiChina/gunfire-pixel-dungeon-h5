package com.shatteredpixel.shatteredpixeldungeon.web;

import com.shatteredpixel.shatteredpixeldungeon.services.RewardedAds;
import com.watabou.noosa.Game;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;

final class WebRewardedAds implements RewardedAds.Provider {
    @JSFunctor interface Done extends JSObject { void accept(String status); }

    @JSBody(script = "return !!(window.gunfireRewarded && window.gunfireRewarded.available());")
    private static native boolean supported();

    @JSBody(params = "done", script = "window.gunfireRewarded.show(done);")
    private static native void play(Done done);

    @Override public boolean available() { return supported(); }

    @Override public void show(RewardedAds.Callback callback) {
        play(status -> Game.runOnRenderThread(() -> callback.finish(
            "completed".equals(status) ? RewardedAds.Result.COMPLETED :
            "closed".equals(status) ? RewardedAds.Result.CLOSED_EARLY : RewardedAds.Result.UNAVAILABLE)));
    }
}
