package com.shatteredpixel.shatteredpixeldungeon.web;

import com.badlogic.gdx.audio.Music;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;

/** Stream the selected track from the bundle, avoiding a heap copy of every song. */
final class WebMusic implements Music {
    @JSFunctor interface End extends JSObject { void run(); }
    interface Track extends JSObject {
        void play();
        void pause();
        void stop();
        boolean playing();
        boolean loop();
        void loop(boolean value);
        void volume(float value);
        float volume();
        void seek(float value);
        float seek();
        void unload();
    }
    private final Track song;
    private OnCompletionListener listener;

    @JSBody(params={"path","ended"}, script="return new Howl({src:['assets/'+path.replace(/\\.ogg$/,window.musicExtension||'.ogg')],html5:true,onend:ended});")
    private static native Track open(String path, End ended);

    WebMusic(String path) {
        song = open(path, () -> { if (listener != null) listener.onCompletion(this); });
    }
    @Override public void play() { if (!song.playing()) song.play(); }
    @Override public void pause() { song.pause(); }
    @Override public void stop() { song.stop(); }
    @Override public boolean isPlaying() { return song.playing(); }
    @Override public void setLooping(boolean value) { song.loop(value); }
    @Override public boolean isLooping() { return song.loop(); }
    @Override public void setVolume(float value) { song.volume(value); }
    @Override public float getVolume() { return song.volume(); }
    @Override public void setPan(float pan, float volume) { setVolume(volume); }
    @Override public void setPosition(float value) { song.seek(value); }
    @Override public float getPosition() { return song.seek(); }
    @Override public void setOnCompletionListener(OnCompletionListener value) { listener = value; }
    @Override public void dispose() { listener = null; song.unload(); }
}
