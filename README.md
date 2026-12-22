# Ugh! - Compose Multiplatform Remake

This project brings *Ugh!* (Playbyte, 1992) to modern platforms: you are a stone-age cabbie, and
your taxi is a pedal-powered helicopter. The rules, the pictures and the AdLib sound are rebuilt in
Kotlin from the DOS version and checked against it, frame by frame. It runs on Desktop, Web and
Android.

It is playable end to end, alone or as a team of two, from the story to the ending — and in your
browser:

**[ugh.pelotasplus.dev →](https://ugh.pelotasplus.dev/)**

## Features

- All 150 levels: 69 for one player, 81 for two
- The original's rules, step by step at 70 a second: flight, wind, water, cavemen, enemies, stones
- Its opening, cutscenes, menu, passwords and high scores
- Music and effects played live, by the original's sound driver on an emulated AdLib chip
- Everything is read from your own `ugh.exe`; nothing needs converting first
- Touch controls, carved from the game's own rock
- Bugs, bugs, and more bugs. Help me squash them!

Not in the original:

- **Resume**: F5 goes on at the furthest level you reached, with a new score and three lives, as
  typing its password would
- **SUPER EASY**: you can hit things a quarter harder than on EASY, and fuel lasts twice as long
- The menu remembers its settings. It starts with EASY; the original starts with MEDIUM

Missing: joysticks, and with them the original's "F5: CONTROL OPTIONS".

## Platforms

| Platform | Status |
|----------|--------|
| Desktop (JVM) | Played |
| **[Web (Wasm)](https://ugh.pelotasplus.dev/)** | Deployed and played |
| Android | Built, with on-screen touch controls, only briefly tried |
| iOS | The shared code compiles; there is no app yet, and no sound |

### Controls

| Key | Action |
|-----|--------|
| F1–F5 or 1–5, or a click on the line | Menu |
| Arrows or keypad | Fly |
| Space, Ctrl or keypad 0 | Drop the stone |
| P | Pause |
| M | Sound on / off |
| Esc | Give up |

For two players:

| | Fly | Drop the stone |
|---|-----|----------------|
| Player 1 | Arrows | Enter (or right Ctrl, keypad 0) |
| Player 2 | `W` `A` `S` `D` (or keypad) | Space (or left Ctrl, keypad Enter) |

The original has `W Z A S` for player 2. In a browser, mind left Ctrl: with `W` it can close the tab.

On a touch screen, buttons appear with the first touch and go with the first key.

### Saves

The high scores, the menu's settings and the furthest level of each mode are kept on the device:

| Platform | Where |
|----------|-------|
| Desktop | `~/.ugh` |
| Web | The browser's `localStorage`, keys `ugh.*` |
| Android | The app's private storage |

## Getting the game data

The game itself is not in this repository. You need `ugh.exe` from your own copy of the DOS version.
Unpack it once (needs Python 3):

```bash
./unpack-exe.py PATH/TO/ugh.exe
```

The result goes to `game-data/ugh-unpacked.exe`, where the builds below find it.

## Quick Start

```bash
# Run desktop application
./gradlew :desktopApp:run
./gradlew :desktopApp:run --args="--level 5"      # skips the menu

# Run the web build
./gradlew :webApp:wasmJsBrowserDevelopmentRun

# Build for Android
./gradlew :androidApp:assembleDebug
```

### Modules

- `sharedLogic` — reading the exe, rules, pixel drawing, sound. No Compose
- `sharedUI` — the Compose screens, input and sound output. The game is drawn into a 320x200 `Framebuffer`
- `desktopApp`, `webApp`, `androidApp` — start-up, storage and finding the player's file

### Tests

```bash
./gradlew :sharedLogic:jvmTest :sharedLogic:wasmJsBrowserTest :sharedUI:jvmTest :desktopApp:test
```

Tests that need the original skip without it. `local.properties` says where it is:

```properties
# default: game-data; has ugh-unpacked.exe
ugh.game.dir=...
# default: ../Ugh (1992)(Playbyte); has the packed ugh.exe
ugh.original.dir=...
# recordings of the original
ugh.reference.dir=...
```

With everything in place, the rules must match 16 recorded plays field by field, the pictures
screenshots of the original pixel by pixel, the sound driver 466 recorded states, and the AdLib chip
Nuked OPL3 sample by sample.

### The original's bugs

Three of them are fixed. `Game(classic = true)` brings them back; there is no setting for it yet.

## Credits

- **[Spice86](https://github.com/OpenRakis/Spice86)** — a PC emulator built for reverse engineering,
  which ran the DOS game while it was taken apart and recorded what this one is checked against.
- **[Nuked OPL3](https://github.com/nukeykt/Nuked-OPL3)** — the exact emulation of the AdLib's family
  of chips that the sound is tested against. It is not part of the app.

And, of course, **Playbyte**, who made the game in 1992.

## Legal

This is a fan project for educational purposes. The game's own data is not in this repository, not
even in the tests — you need your own copy of the game to run it; see
[Getting the game data](#getting-the-game-data).

*Ugh!* belongs to its owners; this project is not affiliated with or endorsed by any of them.

## License

MIT, covering the code in this repository. See [LICENSE](LICENSE).
