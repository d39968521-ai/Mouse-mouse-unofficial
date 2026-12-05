<div align="center">
  <img src="common/src/main/resources/mouse_logo.png" width="144" alt="Mouse-mouse Unofficial Logo">

  <h1>Mouse-mouse Unofficial</h1>

  <p><strong>Community-maintained unofficial fork of <a href="https://github.com/kafei520-CN/Mouse-mouse">Mouse-mouse</a> by mckafei</strong></p>
  <p>Multi-instance mouse &amp; keyboard input splitter for Minecraft — kept alive, bugs fixed</p>

  <p>
    <img alt="Minecraft" src="https://img.shields.io/badge/Minecraft-1.21.1-62B47A?style=for-the-badge">
    <img alt="NeoForge" src="https://img.shields.io/badge/NeoForge-21.1.x-EF6F3E?style=for-the-badge">
    <img alt="Fabric" src="https://img.shields.io/badge/Fabric-0.16.x-B9C4D4?style=for-the-badge">
    <img alt="Platform" src="https://img.shields.io/badge/Platform-Windows%20Only-0078D6?style=for-the-badge">
    <img alt="License" src="https://img.shields.io/badge/License-GPL--3.0-2E3440?style=for-the-badge">
  </p>
</div>

---

## Why this repository exists

The original mod ([kafei520-CN/Mouse-mouse](https://github.com/kafei520-CN/Mouse-mouse)) had several
open bugs that broke the mod for many players. This unofficial fork exists to **keep the mod alive**:
fixes are merged here, new versions are published in
[Releases](../../releases), and players who hit these bugs don't have to wait.

This is **not** an official project. All credit for the original mod goes to **mckafei**. The mod is
licensed under GPL-3.0-only, and this fork is distributed under the same license.

## Fixed in 1.0.3 (compared to original 1.0.2)

| Original issue | Problem | Status |
| --- | --- | --- |
| [#2](https://github.com/kafei520-CN/Mouse-mouse/issues/2) | Spontaneous movement/clicks; "ESC loop" that instantly re-opens crafting tables and furnaces | Fixed |
| [#3](https://github.com/kafei520-CN/Mouse-mouse/issues/3) | Virtual cursor never visible — neither in the main menu nor in inventories | Fixed |
| [#4](https://github.com/kafei520-CN/Mouse-mouse/issues/4) | Fabric release jar was not remapped and crashed on launch (`NoClassDefFoundError`) | Fixed |

Details in [CHANGELOG.md](CHANGELOG.md).

## What does this mod do?

Mouse-mouse solves one specific problem: **two people playing Minecraft simultaneously on the same PC**.

When two Minecraft windows are open on the same machine, they compete for the same mouse and keyboard — only the focused window receives input normally. This mod captures raw input at the system level via Windows Raw Input and routes each device's events to its assigned Minecraft instance, so both windows run independently without interfering with each other.

## Features

- **Per-instance device selection** — each window picks its own mouse and keyboard, no conflicts
- **Virtual cursor** — menus use a software cursor for clicks, drags, and scrolling, isolated from the physical mouse
- **Input isolation** — events from unassigned devices are blocked so they don't affect the game
- **Safety chord `Alt + F8`** — opens the device selection screen at any time and temporarily releases mouse capture
- **No config files** — device selection is stored only in memory; nothing is written to disk
- **Multi-instance cooperation** — both instances share one splitter process; duplicate launches are detected and skipped automatically

## Installation

> **Windows only.** This mod relies on the Windows Raw Input API and does not work on Linux or macOS.

### Step 1 — Download splitter.exe

Download `splitter.exe` from the [original repository's releases](https://github.com/kafei520-CN/Mouse-mouse/releases/tag/exe)
(the same file is also bundled in our releases) and place it in your Minecraft instance's `mods/` folder:

```
.minecraft/mods/
├── Mouse-mouse-unofficial-NeoForge-1.0.3+mc1.21.1.jar   ← mod jar
└── splitter.exe                                          ← required, download separately
```

> `splitter.exe` is the Raw Input capture process. The mod launches it automatically on startup. If it is missing from `mods/`, the mod will not function.

### Step 2 — Install the mod

1. Install **NeoForge** or **Fabric** for Minecraft 1.21.1
2. Drop the mod `.jar` (from [Releases](../../releases)) into your `mods/` folder
3. **(Fabric only)** Also install [Fabric API](https://modrinth.com/mod/fabric-api)
4. Confirm `splitter.exe` is present in `mods/`
5. Launch the game, then press `Alt + F8` in-game or on a screen to open the device selection UI

> **Note:** keep `mod_id = mouse` unchanged if you want configs and keybinds from the original mod to
> carry over. Do **not** install the original Mouse-mouse and this fork together — they are the same
> mod id and will conflict.

## Usage

### Two players, one PC

1. Start the first Minecraft instance
2. Start the second Minecraft instance
3. In the first window, press `Alt + F8`, select the first set of devices, click **Save**
4. In the second window, press `Alt + F8`, select the second set of devices, click **Save**
5. Both windows now respond independently to their assigned devices

### Safety chord `Alt + F8`

| Situation | Effect |
| --- | --- |
| Want to change devices | Opens the device selection screen |
| Mouse is captured and can't leave the window | Temporarily releases mouse capture |
| Wrong device selected | Re-enter the screen to reassign or deselect |

## Compatibility

| | Requirement |
| --- | --- |
| Minecraft | 1.21.1 |
| NeoForge | 21.1.x |
| Fabric Loader | 0.16.x or later |
| Fabric API | Required |
| Java | 21 |
| OS | **Windows only** |
| Local port | `127.0.0.1:19091` (localhost, not exposed externally) |

## Building from source

```bash
./gradlew :neoforge:build :fabric:build
```

The jars land in `build/libs/`:

- `Mouse-mouse-unofficial-NeoForge-<version>+mc1.21.1.jar`
- `Mouse-mouse-unofficial-Fabric-<version>+mc1.21.1.jar`

Requires Java 21. Releases are built automatically by GitHub Actions on every tag push.

## Contributing

Found a bug? Please [open an issue](../../issues/new/choose) — a crash log
(`logs/latest.log`) and your Minecraft + loader versions help a lot.
Pull requests are welcome; see [CONTRIBUTING.md](CONTRIBUTING.md).

## How It Works

```
Physical devices A / B
        │
        ▼
  splitter.exe  (Windows Raw Input)
        │ IPC: 127.0.0.1:19091
        ▼
  Minecraft instance A ←── input from device A
  Minecraft instance B ←── input from device B
```

On startup, the mod launches `splitter.exe`, which enumerates physical input devices via Windows Raw Input and opens an IPC channel. Each Minecraft instance claims the devices it wants; the Java side then receives raw events from those devices and injects them into Minecraft's input pipeline via Mixin. Menu interaction is handled through a per-instance virtual cursor, so the physical mouse position does not directly affect GUI state.

## License

GPL-3.0-only — see [LICENSE](LICENSE) for the full terms.

Original mod: [Mouse-mouse](https://github.com/kafei520-CN/Mouse-mouse) by mckafei.
This fork carries the same GPL-3.0-only license; source changes made here are published in this repository as required by the license.

<sub>Русская версия: [README.ru.md](README.ru.md)</sub>
