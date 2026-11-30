# Team14 Tetris — Battle Effects Demo (Optional Branch)

## What changes
- UI-only decorative effects for local 2-player and P2P: floating `ATTACK +N` / `ATTACK!`, `INCOMING +N`, and `COMBO xN!` / `LINE CLEAR!`.
- Brief spark/outline effects are on a **mouse-transparent sibling overlay**, so the board can still be redrawn every frame.
- Uses `Game.getLines()` and `Game.getCombo()`; does **not** change Core scoring, line deletion, damage, network payloads, or protocol.
- P2P attack is reported **only when the existing coordinator actually captures an outgoing attack**. The existing Core `attack()` buffer is consumed only once.
- Animations are stopped and detached when a match view is disposed.

## Demo plan
1. Keep the stable `main` version intact. Work on `feature/demo-battle-effects`.
2. Run local versus. Clear a single line for `LINE CLEAR!`, then clear lines consecutively for `COMBO x2!`.
3. Clear two or more lines at once for `ATTACK +N` and the opponent's `INCOMING +N` warning.
4. In P2P, clear two or more lines to see `ATTACK!`; incoming attacks show `INCOMING +N` when the pending queue gains lines.
5. Ensure movement, score, attack patterns, Ready, game-over and rematch are unchanged.

## Build / verify on Mac
```bash
./gradlew test --tests 'seoultech.se.tetris.ui.BattleEffectTrackerTest'
./gradlew clean test jacocoTestReport
./gradlew run
```

## Important
- The source snapshot for preparing this patch was the uploaded project ZIP from November 29 plus the v7 UI wiring patch. If Git reports a patch conflict against newer `main`, stop and compare; do not overwrite another teammate's UI source with an older ZIP.
- The UI visuals require an actual JavaFX desktop session. Source compilation alone does not validate the animation's appearance.
- Official optional challenge features are to remain in a separate branch until final evaluation, per the requirements document. Do not merge this demo branch without the team's review and requirement check.
