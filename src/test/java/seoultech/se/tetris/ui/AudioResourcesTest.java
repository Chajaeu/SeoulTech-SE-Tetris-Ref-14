package seoultech.se.tetris.ui;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.net.URL;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import org.junit.jupiter.api.Test;

/** Confirm that the built JAR contains valid PCM audio resources. */
class AudioResourcesTest {
    @Test
    void allSoundFilesArePresentAndDecodable() throws Exception {
        for (String file : new String[]{ "menu.wav", "battle.wav", "line-clear.wav",
                "attack.wav", "incoming.wav" }) {
            URL resource = AudioManager.class.getResource("/seoultech/se/tetris/ui/audio/" + file);
            assertNotNull(resource, file);
            try (AudioInputStream input = AudioSystem.getAudioInputStream(resource)) {
                assertTrue(input.getFrameLength() > 0, file);
                assertTrue(input.getFormat().getChannels() > 0, file);
            }
        }
    }
}
