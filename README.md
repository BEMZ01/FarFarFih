# FarFarFih

**Turn every fishing bite into a skill-based fight.** FarFarFih replaces Minecraft's instant fishing catch with a smooth, cursor-tracking minigame inspired by the game *[Far Far West](https://store.steampowered.com/app/3124540/Far_Far_West/)*.

## Features

- **A focused fishing challenge:** Track a moving target ring with your cursor to fill the catch meter. Slip outside the ring and progress drains.
- **Loot-aware difficulty:** The caught loot is rolled before the minigame starts. Fish, treasure, and junk can have different difficulty, and higher item rarity makes the target smaller and faster.
- **Smooth movement:** The target follows curved, forward-flowing waypoints with frame-rate-independent motion.
- **Reward preview:** See the item you're fighting to catch, displayed inside the moving target.
- **Atmospheric feedback:** A softly blurred world, custom cursor feedback, configurable vanilla sound cues, and splash or line-break particles make each outcome clear.
- **Multiplayer-friendly:** Your bobber stays in the water and other players see you fighting the line. The server handles catch rewards and protects you from damage during the minigame, with a timeout to prevent it being stalled.
- **Configurable:** Adjust progress rates, target size and speed per rarity, sound volume, and optional waypoint debug markers.

## Requirements

- Minecraft **1.21.1**
- **NeoForge** for Minecraft 1.21.1

Install FarFarFih on the client and on the server when playing multiplayer.
Optional: install **Controlify** on the client to steer the minigame cursor with a controller.

## Configuration

After launching the game once, edit `config/farfarfih-server.toml`. The settings are grouped into:

- `[gameplay]` — starting progress, catch/escape rates, and `debugPath`
- `[rarity.common]` through `[rarity.legendary]` — target radius, speed, and turn interval
- `[sounds]` — sound effects and overall volume

Set `gameplay.debugPath = true` to display the three red waypoint markers while playing.

In a loaded singleplayer world, open **Mods → FarFarFih → Config** to open the in-game settings screen. Changes are saved to the active world config when you select **Apply**. Multiplayer settings remain controlled by the server.

Operators can launch a test minigame with `/farfarfih start <player> <rarity>`. Choose `common`, `uncommon`, `rare`, `epic`, or `legendary`. Add `xp <amount>` to award XP on a win, or provide an item reward with `/farfarfih start <player> <rarity> <item> [count] [experience]`; for example, `/farfarfih start Alex rare minecraft:cod 2 5`.

## Datapack and mod item tags

Other mods and datapacks can participate in automatic loot classification with these item tags:

- `#farfarfih:fishing_fish`
- `#farfarfih:fishing_treasure`
- `#farfarfih:fishing_junk`

Vanilla items in `#minecraft:fishes` are also recognised as fish. Enchanted, enchantable, and rare items are automatically treated as treasure. Items not matched to a category remain in the general category.

## Development

This project uses Java 21, Gradle, and NeoForge 21.1.268 for Minecraft 1.21.1. Open the project in IntelliJ IDEA and use the generated Gradle run configurations to launch a development client.

## License

GNU Lesser General Public License v3.0 (LGPL-3.0), as declared by the project.
