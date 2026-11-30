package seoultech.se.tetris.ui;

/**
 * Tracks the change in Core's cumulative cleared-line counter.
 * This is display-only state; it never changes the Game or its scoring rules.
 */
final class BattleEffectTracker {
    private int previousLines;

    BattleEffectTracker(int initialLines) {
        if (initialLines < 0) throw new IllegalArgumentException("initialLines");
        previousLines = initialLines;
    }

    int consumeClearedLines(int totalLines) {
        if (totalLines < 0) throw new IllegalArgumentException("totalLines");
        // A fresh match may replace the Core instance; do not report a false clear.
        if (totalLines < previousLines) {
            previousLines = totalLines;
            return 0;
        }
        int delta = totalLines - previousLines;
        previousLines = totalLines;
        return delta;
    }
}
