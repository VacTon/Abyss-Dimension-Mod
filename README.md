# Abyss-Dimension-Mod

A Minecraft (Fabric 1.21.11) mod for the Java OOP course project, built with a 3-tier MVC structure.
It adds a new dimension, **The Abyss**, with its own blocks, a mob, a night-vision item and a
spell book that is backed by an SQLite database.

## What is in the mod

- **The Abyss** - a dimension. You get there by falling into the void of the Nether while holding the
  Opus Tenebrarum (see below).
- **Abyss Zombie** - a mob that drops **Darkness Essence**.
- **Schistostega Goggles** - helmet with a night-vision overlay.
- **Opus Tenebrarum** - a book. It only opens inside the Abyss. Page 1 shows your essence and a
  deposit slot (put Darkness Essence in it and it is added to your balance). Page 2 lists the powers
  you can pay for with essence: Haste, Explosion and Summon.

## How to run

Requirements: **JDK 21** and the repository. Gradle is included (use the wrapper, no install needed).

1. Clone the repository and open it in IntelliJ IDEA (or any IDE with Gradle support).
2. Let Gradle finish importing the project. The first time it downloads Minecraft, so it takes a few minutes.
3. Run the **Minecraft Client** configuration, or from a terminal:
   - Windows: `gradlew.bat runClient`
   - Linux / macOS: `./gradlew runClient`
4. Create a new world (Creative is fine) and open it.

## How to try the features

1. Give yourself the book and some essence:
   `/give @s abyss:opus_tenebrarum` and `/give @s abyss:darkness_essence 64`
2. Right-click the book in the Overworld (it stays shut), near a Nether portal (it wiggles) and in the
   Nether (it shakes). Right-click it a second time in the Nether within 5 seconds to fall into the Abyss.
3. In the Abyss, right-click the book. On page 1, put the essence in the slot. On page 2, press a power.
4. Check that the essence and the cooldowns are kept in the database:
   `<world folder>/abyss/abyss.db` (open it with any SQLite viewer).

## Build a jar

`gradlew build` creates `build/libs/minecraft-abyss-<version>.jar`. To use it outside the IDE, put it
in the `mods` folder of a Minecraft 1.21.11 Fabric installation together with Fabric API.
The SQLite driver is packed inside the jar.

## Project structure (MVC)

| Layer | Packages | Who |
|-------|----------|-----|
| Model / Database | `database`, `model` | Huy |
| View | `client`, `client/view`, assets | Toan |
| Controller | `controller`, `power`, `menu`, `network`, `item`, `registry`, `entity` | Keaton |

The Controller never touches the database on the game thread: `AsyncRunner` runs every database call
on a single background thread, and `EssenceService` / `PowerService` bring the result back to the
game thread. The View only reads a `BookState` that the server sends it.

## Team

Keaton (Controller), Huy (Database), Toan (UI/UX).
