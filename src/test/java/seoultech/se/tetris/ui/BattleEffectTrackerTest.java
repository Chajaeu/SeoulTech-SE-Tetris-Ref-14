package seoultech.se.tetris.ui;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BattleEffectTrackerTest {
    @Test void detectsOnlyNewClearedLines() {
        BattleEffectTracker tracker = new BattleEffectTracker(0);
        assertEquals(0, tracker.consumeClearedLines(0));
        assertEquals(2, tracker.consumeClearedLines(2));
        assertEquals(0, tracker.consumeClearedLines(2));
        assertEquals(1, tracker.consumeClearedLines(3));
    }

    @Test void resetDoesNotGenerateSpuriousCombo() {
        BattleEffectTracker tracker = new BattleEffectTracker(10);
        assertEquals(0, tracker.consumeClearedLines(0));
        assertEquals(3, tracker.consumeClearedLines(3));
    }

    @Test void invalidValuesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new BattleEffectTracker(-1));
        BattleEffectTracker tracker = new BattleEffectTracker(0);
        assertThrows(IllegalArgumentException.class, () -> tracker.consumeClearedLines(-1));
    }
}
