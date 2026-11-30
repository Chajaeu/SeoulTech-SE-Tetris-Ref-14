# Team14 Audio Demo — optional battle-effects branch

## Features
- Custom-generated original menu and battle music, looped during relevant scenes.
- Separate line-clear, attack-sent and incoming-attack audio cues.
- `SOUND ON` / `SOUND OFF` button at the top-right of menu, single-play and versus screens. The mute state survives scene changes within the running app.
- All sounds use WAV + the standard Java Sound API (`javax.sound.sampled`); **no new Gradle or third-party dependency** is needed.
- Audio I/O executes on a daemon worker so failure to open a sound device does not block JavaFX gameplay or network handling.
- All WAV assets are original synthesized sounds generated for this patch. No commercial music is bundled.

## Expected behavior
1. Start game: original menu tune loops (sound ON by default).
2. Start single player, local versus or P2P match: battle tune loops.
3. Clear a line: chime. Create an attack: rising signal. Receive an attack: warning.
4. Click `SOUND ON` to mute both music and effects; button becomes `SOUND OFF`.
5. Return to menu or P2P lobby: menu tune resumes.

## Mac setup / testing
```
./gradlew clean test jacocoTestReport
./gradlew run
```

## Deployment
`src/main/resources/seoultech/se/tetris/ui/audio/*.wav` is packaged by Gradle's standard resources/JAR process. Mac `jpackage` and Windows GitHub Actions portable ZIP should be rebuilt from a revision containing the patch. Do not use older distribution ZIPs.

For a Windows demo on a separate branch containing the existing Windows packaging workflow, cherry-pick the audio-enhanced effects commit. Make sure GitHub Actions is building that branch. The standalone battle-effects branch need not be merged into `main` for a demo.

## Scope and limitations
- Only UI classes and new sound/resources/tests are changed; Core, P2P protocol and gameplay rules are untouched.
- This is a demo effect. The sound availability depends on the machine's audio hardware and operating-system volume/mute state.
- This patch was built against the previously verified `feature/demo-battle-effects` source snapshot. Always use `git apply --check` before applying to a subsequently modified branch.
