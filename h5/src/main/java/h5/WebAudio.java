package h5;

import com.badlogic.gdx.audio.*;
import com.badlogic.gdx.backends.headless.mock.audio.*;
import com.badlogic.gdx.files.FileHandle;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;

final class WebAudio extends MockAudio {
    private final AtomicLong serial = new AtomicLong();
    private final ConcurrentLinkedQueue<Object[]> effects = new ConcurrentLinkedQueue<>();
    private volatile Track current;
    private String previous = "";

    @Override public Sound newSound(FileHandle file) {
        return new MockSound() {
            @Override public long play(float volume, float pitch, float pan) {
                effects.add(new Object[]{file.path(),volume,pitch,pan});
                return serial.incrementAndGet();
            }
        };
    }

    @Override public Music newMusic(FileHandle file) {
        current = new Track(file.path(), (int)serial.incrementAndGet());
        return current;
    }

    private static final class Track extends MockMusic {
        final String path;
        final int id;
        volatile float volume;
        volatile boolean playing, loop;
        volatile OnCompletionListener listener;
        Track(String path,int id) { this.path=path; this.id=id; }
        @Override public void play() { playing = true; }
        @Override public void stop() { playing = false; }
        @Override public void pause() { playing = false; }
        @Override public void dispose() { stop(); }
        @Override public boolean isPlaying() { return playing; }
        @Override public void setLooping(boolean value) { loop=value; }
        @Override public boolean isLooping() { return loop; }
        @Override public void setVolume(float value) { volume=value; }
        @Override public float getVolume() { return volume; }
        @Override public void setOnCompletionListener(OnCompletionListener value) { listener=value; }
    }

    void ended(int id) {
        Track t = current;
        if (t != null && t.id == id && t.listener != null) t.listener.onCompletion(t);
    }

    void flush(WebGL gl) {
        for (Object[] e; (e=effects.poll()) != null;) gl.command(40,e);
        Track t = current;
        if (t == null) return;
        String state = t.id + ":" + t.playing + ":" + t.volume + ":" + t.loop;
        if (!state.equals(previous)) {
            gl.command(41,t.id,t.path,t.playing,t.volume,t.loop);
            previous = state;
        }
    }
}
