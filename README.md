# LostSky

## Version

This source builds **Minecraft 26.2** and needs JDK 25. A separate source build targets
Minecraft 1.21.11 (JDK 21).

The injector window is compiled to Java 8 bytecode, so double-clicking the jar or running
`java -jar` opens the process picker on Java 8 and newer, whatever the game version. Use a JDK
rather than a bare JRE 8 for the attach API.

AMOLED black and silver, top to bottom: the click GUI, the HUD, the editor and the injector window
share one palette (true-black surfaces, hairline silver edges, one silver accent) and the injector
opens with a large silver LOSTSKY wordmark. The bundled Better Fonts 32x textures keep the big
header and labels crisp.

Two ways to use the same jar:

1. **As a mod** – drop `LostSky-1.1.0.jar` into `.minecraft/mods` (Fabric, Fabric API
   installed) and start the game.
2. **Inject into a running game** – keep the game open and either double click the jar or run
   `java -jar LostSky-1.1.0.jar`. A small window lists the running game processes; pick one
   and press Inject (or double click it). `--pid <pid>` preselects a process, `--cli` skips the
   window. The injector finds the game's JVM, attaches to it and loads the client. Close the game to
   unload it again.

Use one or the other, not both at once (the injector skips itself if the mod is already loaded).

## Keys

Keys are read from the game window directly, not through Minecraft's key bindings, so they do not
show up in Options > Controls and work the same way after an injection. Every key can be changed in
the menu itself:

- Menu: Client > Menu > Keybind (default **Right Shift**)
- Lunge: Movement > Lunge > Keybind (default **N**)
- Pearl Catch: Movement > Pearl Catch > Keybind (default **Z** toggles it). While it is on, hold a fishing rod. It aims at the nearest ender pearl (32 blocks), casts, reels when the hook grabs that pearl, and recasts if the hook misses for 30 ticks.
- Triggerbot toggle: Combat > Triggerbot > Keybind (default none)
- Self destruct: SelfDestruct tab > Keybind (default none)

Right click a module (or press the `+`) to open its settings, then click the keybind row and press
the new key or mouse button (Escape or Backspace clears it). Mouse buttons work too, including the
middle mouse button.

## Navigation

The bar on top holds the tabs and the HUD actions:

- **Modules** – every module, grouped in columns
- **Config** – the config manager
- **Move HUD / Reset HUD** – open the HUD editor / put every element back in its corner
- **Save** – write the current settings to the active config (changes are saved automatically too)
- **SelfDestruct** – its options and the button

## Configs

The Config tab manages named configs, all stored in `config/lostsky/configs.json`.
Every change is written to the active config immediately, and the active config is restored on the
next start. A config from an older version (`lostsky.properties`) is moved into a `Default`
config once.

- Click a config (or its arrow) to load it; the active one is highlighted
- Pencil – rename, trash – delete (deleting the active one loads the next config)
- Create – save the current settings as a new config
- Import – paste a config from the clipboard (a single settings object or a whole `configs.json`)

The config file is only wiped by a self destruct with **Full reset config** on.

## Ghost

- **Render > Ghost HUD** – on by default; hides the whole HUD so nothing is drawn over the game.
  Turn it off to get the watermark, coords, keystrokes and lists back exactly as they were.
- **Combat > Triggerbot > Humanize / Reaction** – adds a random reaction delay (default 0-60 ms,
  slider up to 200 ms) before the first hit on a new target and spreads CPS clicks by ±15 %, so
  clicks never land on an exact rhythm. Miss chance and the cooldown range still apply.
- No Minecraft key bindings are registered, so nothing appears in Options > Controls, and the mod
  hides itself from Mod Menu (`config/modmenu.json`).
- A full self destruct with the jar removed also drops our id from `modmenu.json` and deletes the
  config, leaving no reference to the client behind.

## Self destruct

SelfDestruct tab:

- Keybind – optional panic key, fires immediately
- Mode – `Full` removes files, `Light` only switches everything off
- Remove loader – deletes this jar from the mods folder (or wherever it was run from)
- Clear explorer (unstable) – Windows: clears the recent files list / Explorer history
- Save config – write the switched-off state to the active config (on by default)
- Full reset config – deletes every saved config (Full mode only, takes priority over Save config)

Firing it leaves nothing running: every module is off, the HUD element is unregistered, both tick
listeners are removed from Fabric's event, so the menu key (Right Shift) and all other keys stop
answering. In an injected game the client's class loader reference is dropped and the loader closed,
so the jar is released and the client classes can be collected; a mods-folder install keeps the
classes in the JVM until the game restarts, but none of them run any more.
The SelfDestruct button asks twice.

## Build

Windows: run `build.bat`, the jar ends up in `build/libs`.
