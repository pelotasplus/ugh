# Ugh!

A Kotlin / Compose Multiplatform reimplementation of *Ugh!* (Playbyte, 1992)
for desktop, web and Android. iOS targets compile; there is no iOS app yet.

**No original game data is included.** The app reads the art, levels, texts and
sound from the `ugh.exe` of your own copy. The file stays on the device.

Players choose their `ugh.exe` in the app. For development, unpack it once:

    ./unpack-exe.py PATH/TO/ugh.exe      # needs Python 3

This writes `game-data/ugh-unpacked.exe`. That folder is git-ignored and must
never be committed. With it, nothing asks for the file:

- Desktop reads `./game-data`, or `--data-dir DIR`.
- Web: the development server serves it. A distribution does not have it and
  asks the player.
- Android: debug builds include it, so do not hand them out. Release builds do
  not have it and ask the player.

## State

The menu and all levels are playable, alone and as a team, from the story to
"bad luck" or the ending.

| Key | |
|---|---|
| F1..F5, or 1..5, or a click on the line | menu |
| arrows or keypad | fly |
| space, Ctrl or keypad 0 | drop the stone |
| P | pause (the music goes on, as in the original) |
| M | sound on, off |
| Esc | give up |

In team mode:

| | Fly | Drop the stone |
|---|---|---|
| Player 1 | arrows | Enter (or right Ctrl, keypad 0) |
| Player 2 | W A S D (or keypad) | space (or left Ctrl, keypad Enter) |

The original has W Z A S for up, down, left and right, and only the Ctrl and
keypad keys for the stone. In a browser, left Ctrl with W closes the tab.

On a touch screen, buttons appear with the first touch and go with the first key.

It opens with the original's four pictures; on the web the last one waits for a
click, since browsers allow no sound before it.

Left alone, it shows the logo, the credits, the high scores and the menu in
turn, as the original does. Any key or tap leads to the menu; in the original
only Esc does.

The high scores start with the original's. They, the menu's settings and the
furthest level of each mode are kept in `~/.ugh`, the app's own files (Android)
or the browser's storage.

Ours in the menu, besides the original:

- F5 goes on at the furthest level reached, with a new score and three lives, as
  its password would.
- SUPER EASY: a crash takes a hit a quarter harder than on EASY, and the fuel
  lasts twice as long.
- It starts with EASY; the original starts with MEDIUM.

Missing: joysticks, and with them the original's "F5: CONTROL OPTIONS".

`Game(classic = true)` brings back three bugs of the original (`../ugh.chani`,
THE CLASSIC SWITCH). Default: off. There is no setting for it yet.

## Build

    ./gradlew :desktopApp:run                          # or --args="--level 5 --data-dir DIR"; --level skips the menu
    ./gradlew :webApp:wasmJsBrowserDevelopmentRun
    ./gradlew :androidApp:assembleDebug

## Modules

- `sharedLogic`: importer, rules, pixel drawing, sound (AdLib chip and the original's driver). No Compose.
- `sharedUI`: Compose screens and the sound output (`Speaker`; silent on iOS). The game is drawn into a 320x200 `Framebuffer`.
- `desktopApp`, `webApp`, `androidApp`: start-up and finding the player's file.

## Tests

    ./gradlew :sharedLogic:jvmTest :sharedLogic:wasmJsBrowserTest :sharedUI:jvmTest :desktopApp:test

The tests against the original are skipped unless they find it. In `local.properties`:

    ugh.game.dir=...        # default: game-data; has ugh-unpacked.exe
    ugh.original.dir=...    # default: ../Ugh (1992)(Playbyte); has the packed ugh.exe
    ugh.reference.dir=...   # made by ../tools/export.py write DIR

The rules must match 16 recorded plays field by field, and the picture
screenshots of the original pixel by pixel. The AdLib chip must equal Nuked OPL3
1.8 sample by sample, the sound driver 466 recorded states of the original. All of that is only the answer key;
the app never uses it.

MIT, see [LICENSE](LICENSE). Applies to this code only.
