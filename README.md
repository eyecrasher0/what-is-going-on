# What is going on (WIGO)

WIGO displays nearby players' open menus as panels beside them in the world. You can watch another player's menu without controlling it. Panels use your own textures and fonts.

## Features

- View inventories, containers, crafting, trading, books, chat drafts and supported game screens.
- See item icons, stack counts, cursor movements and tooltips.
- Choose which menus to share, who can view them, viewing sides and distance. Optional observer counter and cursor styles.
- Adjust panel size, transparency, manual or automatic brightness, height, tilt and curvature. Preview changes beside the settings.
- Set server limits for shared menus, distance, observer counts and display modes.

## Requirements

- For Paper, Spigot, Purpur or Folia servers, use the [server plugin](bukkit/README.md). Participating clients still need the WIGO mod.
- Select the build for your exact Minecraft version and loader (Fabric, Forge or NeoForge) from [Releases](https://github.com/EyeCrasher07/what-is-going-on/releases).
- Fabric builds also need Fabric API and a compatible Fabric Loader.
- Use the Java runtime required by your Minecraft version. For Minecraft releases through 1.20.4, WIGO needs Java 17. The Forge build for Minecraft 1.16.5 also supports Java 8.

Experimental mod screens are off by default. Both players need the menu mod. The owner enables sharing in **My menus** and the observer enables viewing in **Other players' menus**. When viewing is enabled, WIGO sends the server a list of installed mod IDs to check compatibility. Some custom icons and backgrounds may be missing.

## Getting started

1. Put WIGO in the `mods` folder on each participating client and on the modded server or LAN host. For Paper, Spigot, Purpur or Folia, install the server plugin in `plugins` instead. Players without WIGO can join unless the administrator sets `allow_clients_without_mod = false` in `wigo-server.toml`.
2. Join the same world and open a supported menu. The default sharing distance is 8 blocks.
3. Press **F8**, then **Settings**. **My menus** controls sharing; **Other players' menus** changes how you see panels.

Ordinary chat text is shared by default. Commands are hidden. You can change both in **My menus**. Unsupported-screen placeholders are hidden by default.

## Build

To build Fabric 26.4, use JDK 25 and run these commands from the repository root:

```sh
cd fabric/26.4
./gradlew build
```

The JAR is saved in `fabric/26.4/build/libs/`.

## License

[GPL-3.0-only](https://github.com/EyeCrasher07/what-is-going-on/blob/main/LICENSE).

[Source code](https://github.com/EyeCrasher07/what-is-going-on) · [Issues](https://github.com/EyeCrasher07/what-is-going-on/issues) · [Modrinth](https://modrinth.com/project/what-is-going-on) · [CurseForge](https://www.curseforge.com/minecraft/mc-mods/what-is-going-on-wigo) · [Contact](https://guns.lol/eyecrasher)
