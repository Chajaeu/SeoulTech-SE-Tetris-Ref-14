package seoultech.se.tetris.ui;

import java.io.IOException;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.UnsupportedAudioFileException;

/**
 * Optional background music and sound effects. All audio I/O happens off the
 * JavaFX thread; audio device failures must never stop the game or P2P play.
 * The sounds are original PCM WAV files bundled in the application JAR.
 */
final class AudioManager {
    private enum Track { MENU, BATTLE }

    private static final ExecutorService AUDIO = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "team14-audio");
        thread.setDaemon(true);
        return thread;
    });
    private static final String AUDIO_PATH = "/seoultech/se/tetris/ui/audio/";
    private static final boolean ENABLED = !Boolean.getBoolean("team14.audio.disabled")
            && System.getProperty("org.gradle.test.worker") == null;
    private static volatile boolean muted;
    private static volatile Track desiredTrack = Track.MENU;
    private static volatile boolean closed;
    private static Clip menuMusic;
    private static Clip battleMusic;
    private static Clip clearEffect;
    private static Clip attackEffect;
    private static Clip incomingEffect;
    private static boolean audioUnavailable;

    private AudioManager() {}

    static void playMenu() { select(Track.MENU); }
    static void playBattle() { select(Track.BATTLE); }

    private static void select(Track track) {
        desiredTrack = track;
        schedule(AudioManager::updateMusic);
    }

    static boolean isMuted() { return muted; }

    static boolean toggleMute() {
        muted = !muted;
        schedule(AudioManager::updateMusic);
        return muted;
    }

    static void playClear() { playEffect("line-clear.wav"); }
    static void playAttack() { playEffect("attack.wav"); }
    static void playIncoming() { playEffect("incoming.wav"); }

    private static void playEffect(String fileName) {
        if (muted) return;
        schedule(() -> {
            if (muted || audioUnavailable) return;
            Clip effect = switch (fileName) {
                case "line-clear.wav" -> {
                    if (clearEffect == null) clearEffect = load(fileName, 0.55);
                    yield clearEffect;
                }
                case "attack.wav" -> {
                    if (attackEffect == null) attackEffect = load(fileName, 0.65);
                    yield attackEffect;
                }
                default -> {
                    if (incomingEffect == null) incomingEffect = load(fileName, 0.55);
                    yield incomingEffect;
                }
            };
            if (effect != null) {
                effect.stop();
                effect.setFramePosition(0);
                effect.start();
            }
        });
    }

    private static void updateMusic() {
        if (audioUnavailable) return;
        stop(menuMusic);
        stop(battleMusic);
        if (muted) return;
        Track selected = desiredTrack;
        if (selected == Track.MENU && menuMusic == null) menuMusic = load("menu.wav", 0.20);
        if (selected == Track.BATTLE && battleMusic == null) battleMusic = load("battle.wav", 0.24);
        Clip music = selected == Track.MENU ? menuMusic : battleMusic;
        if (music != null) {
            music.setFramePosition(0);
            music.loop(Clip.LOOP_CONTINUOUSLY);
        }
    }

    private static void stop(Clip clip) {
        if (clip != null && clip.isRunning()) clip.stop();
    }

    private static Clip load(String filename, double volume) {
        URL url = AudioManager.class.getResource(AUDIO_PATH + filename);
        if (url == null) {
            System.err.println("[Audio] Sound resource missing: " + filename);
            return null;
        }
        try (AudioInputStream input = AudioSystem.getAudioInputStream(url)) {
            Clip clip = AudioSystem.getClip();
            try {
                clip.open(input);
                if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                    FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
                    float decibels = (float) (20 * Math.log10(volume));
                    gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), decibels)));
                }
                return clip;
            } catch (Exception ex) {
                clip.close();
                throw ex;
            }
        } catch (UnsupportedAudioFileException | IOException | LineUnavailableException
                | RuntimeException ex) {
            // Headless CI, a machine without a sound card, and unsupported mixers
            // should still run the game normally.
            System.err.println("[Audio] Sound unavailable (game continues): " + ex.getMessage());
            audioUnavailable = true;
            return null;
        } catch (Exception ex) {
            System.err.println("[Audio] Sound unavailable (game continues): " + ex.getMessage());
            audioUnavailable = true;
            return null;
        }
    }

    private static void schedule(Runnable action) {
        if (closed || !ENABLED) return;
        try {
            AUDIO.execute(() -> {
                if (closed) return;
                try { action.run(); }
                catch (RuntimeException ex) {
                    audioUnavailable = true;
                    System.err.println("[Audio] Playback disabled (game continues): " + ex.getMessage());
                }
            });
        } catch (RuntimeException ignored) {
            // The executor is already shutting down.
        }
    }

    static void shutdown() {
        closed = true;
        AUDIO.shutdownNow();
        for (Clip clip : new Clip[] { menuMusic, battleMusic, clearEffect, attackEffect, incomingEffect }) {
            if (clip != null) clip.close();
        }
    }
}
