package com.shatteredpixel.shatteredpixeldungeon.web;

import com.github.xpenatan.gdx.teavm.backends.web.WebApplication;
import com.github.xpenatan.gdx.teavm.backends.web.WebPreloadApplicationListener;
import org.teavm.jso.JSBody;
import com.github.xpenatan.gdx.teavm.backends.web.assetloader.AssetLoaderListener;
import com.github.xpenatan.gdx.teavm.backends.web.assetloader.AssetLoader;

/** Use the HTML loading screen until the first rendered frame. */
final class WebLoadingScreen extends WebPreloadApplicationListener {
	@JSBody(script = "return window.lowQuality === true;")
	static native boolean lowQuality();

	private static AssetLoader loader;
	private static Runnable pending;
	private static boolean queued;
	private static String locale;
	@JSBody(script="try{return localStorage.getItem('gunfire-ui')||'zh';}catch(e){return 'zh';}")
	private static native String selected();
	@JSBody(params="code",script="try{localStorage.setItem('gunfire-ui',code);}catch(e){}")
	private static native void remember(String code);

	static void language(String code, Runnable ready) {
		if (pending != null) return;
		if (code.isEmpty() || code.equals("zh")) {
			remember(code.isEmpty() ? "en" : code);
			ready.run();
			return;
		}
		if (!code.matches("[a-z]{2}(-hant)?")) return;
		pending = ready;
		locale = code;
		queued = false;
		loader.preload("lang-" + code + ".txt", new AssetLoaderListener<Void>() {
			@Override public void onSuccess(String url, Void unused) { queued = true; }
			@Override public void onFailure(String url) { pending = null; }
		});
	}
	static void checkLanguage() {
		if (pending != null && queued && loader.getQueue() == 0 && !loader.isDownloading()) {
			Runnable action = pending;
			pending = null;
			remember(locale);
			action.run();
		}
	}

	private boolean finished;
	private int total = -1;
	private int remaining() {
		return loader.getQueue() + loader.getDownloadingCount();
	}

	@Override protected void preloadAssets() {
		loader = assetLoader;
		String code = selected();
		if (!code.equals("zh") && !code.equals("en")) language(code, () -> {});
		loader.preload(lowQuality() ? "preload-low.txt" : "preload.txt", new AssetLoaderListener<Void>() {
			@Override public void onSuccess(String url, Void unused) { total = remaining(); }
			@Override public void onFailure(String url) { finished = true; failed(); }
		});
	}

	@Override public void render() {
		if (finished || total < 0) return;
		checkLanguage();
		int left = remaining();
		total = Math.max(total, left);
		progress(total - left, total);
		if (left == 0 && pending == null && !loader.isDownloading()) {
			finished = true;
			WebApplication.get().setPreloadReady();
		}
	}

	@Override public void resize(int width, int height) {}
	@Override public void dispose() {}

	@JSBody(params = {"done", "total"}, script = "window.loadingProgress(done, total);")
	private static native void progress(int done, int total);
	@JSBody(script = "window.fail('游戏资源清单加载失败，请重新加载。');")
	private static native void failed();
}
