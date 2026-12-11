package duskis.ui;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

/**
 * Lightweight retro sound synthesizer using only the standard JDK audio API.
 * Silently no-ops when muted or when no audio device is available.
 */
final class SoundEffects {
    private static final float SAMPLE_RATE = 22050f;

    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "ball-breaker-audio");
        thread.setDaemon(true);
        return thread;
    });

    private volatile boolean muted;

    void setMuted(boolean muted) {
        this.muted = muted;
    }

    boolean isMuted() {
        return muted;
    }

    void playPaddleHit() {
        playTone(320, 45, 0.25);
    }

    void playBrickBreak(int combo) {
        double frequency = 440 + Math.min(combo, 8) * 55;
        playTone(frequency, 55, 0.22);
    }

    void playLifeLost() {
        playTone(170, 180, 0.28);
    }

    void playWin() {
        if (muted) {
            return;
        }
        executor.execute(() -> {
            writeTone(523.25, 90, 0.25);
            writeTone(659.25, 90, 0.25);
            writeTone(783.99, 160, 0.28);
        });
    }

    private void playTone(double frequencyHz, int durationMillis, double volume) {
        if (muted) {
            return;
        }
        executor.execute(() -> writeTone(frequencyHz, durationMillis, volume));
    }

    private static void writeTone(double frequencyHz, int durationMillis, double volume) {
        AudioFormat format = new AudioFormat(SAMPLE_RATE, 8, 1, true, false);
        int sampleCount = (int) (SAMPLE_RATE * durationMillis / 1000.0);
        byte[] buffer = new byte[sampleCount];
        for (int i = 0; i < sampleCount; i++) {
            double progress = (double) i / sampleCount;
            double envelope = 1.0 - progress;
            double angle = 2.0 * Math.PI * i * frequencyHz / SAMPLE_RATE;
            buffer[i] = (byte) (Math.sin(angle) * 127.0 * volume * envelope);
        }
        try (SourceDataLine line = AudioSystem.getSourceDataLine(format)) {
            line.open(format);
            line.start();
            line.write(buffer, 0, buffer.length);
            line.drain();
        } catch (LineUnavailableException | IllegalArgumentException expected) {
            // Audio device unavailable (e.g. headless environment); ignore quietly.
        }
    }
}
