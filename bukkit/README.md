# WIGO server plugin

Relays shared WIGO menus on Paper, Spigot, Purpur and Folia. Players need the WIGO client mod to share or view panels. Players without WIGO can join by default and receive no WIGO data.

## Installation

1. Put `wigo-bukkit-1.1.1.jar` in the server's `plugins` folder.
2. Restart the server. Install the WIGO mod for the matching Minecraft version on participating clients.
3. Open **F8 > Settings** to configure sharing and panel appearance.

NeoForge for Minecraft 1.20.2 and 1.20.3 cannot join these servers with WIGO. It sends an invalid channel list and the server disconnects it. Use NeoForge 1.20.4, Forge or Fabric instead.

Use either the WIGO server mod or this plugin on a server. The plugin supports Java 8 or newer. Use the Java version required by your server software.

## Commands

Both commands need the `wigo.admin` permission, which operators have by default.

- `/wigo status` shows connected players, incompatible WIGO versions and configuration errors.
- `/wigo reload` applies `wigo-server.toml` immediately.

Players hidden by a vanish plugin through the Bukkit API are not counted as observers. Their menus are not sent to players who cannot see them.

## Configuration

Settings are stored in `plugins/WIGO/wigo-server.toml`. Descriptions are placed above each setting. Individual menu rules are at the bottom. Valid edits reload within five seconds.

- Set `allow_clients_without_mod = false` to require WIGO. Players who do not connect to the plugin within ten seconds are disconnected with installation instructions.
- Distance, sharing sides, player lists, observer counter rules and smooth-mode restrictions are enforced by the server.
- `"wigo:experimental" = false` in `[menus]` blocks experimental mod screens. Client experimentation is disabled by default independently of this server rule.

Experimental screens require the owner and observer to enable the option in their respective F8 tabs. When viewing is enabled, the observer sends the server a list of installed mod IDs. The server forwards a mod screen only to observers with a matching ID. WIGO displays it using local resources. Custom backgrounds and icons generated at runtime may be missing.

Folia uses each player's entity scheduler for player access. The relay works with immutable position snapshots.

## Build

Use JDK 17 from the repository root:

```sh
./bukkit/gradlew -p bukkit build
```

The installable JAR is `bukkit/build/libs/wigo-bukkit-1.1.1.jar`. The `-slim` JAR is not an installable distribution.
