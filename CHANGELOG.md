# Changelog

## 1.1.1

- Fixed menus, titles and viewer counts getting lost after a short server freeze. If sharing rules were lost this way, sharing stopped until you changed a setting.
- Fixed WIGO sometimes not connecting to the server plugin until you rejoined.
- Fixed the plugin disconnecting players from busy servers after a freeze.
- Fixed the update check, which stopped working when the GitHub repository moved. It would also have failed once the project had more releases.
- Fixed a new panel sometimes not appearing with more than eight players sharing nearby.
- Added a key that turns sharing your menus on or off. It has no default key; choose one in Controls.
- Added a chat message when a new WIGO version is available. It appears once per version.

## 1.1.0

- Added Minecraft 26.4 builds for Fabric, Forge and NeoForge.
- Added a server plugin for Paper, Spigot, Purpur and Folia.
- Added `allow_clients_without_mod` to the server mod and plugin configuration. The default allows unmodded players to join.
- Added optional experimental capture of mod screens when both players enable it and the observer has the menu mod. Uses local textures and fonts.
- Fixed panels getting clipped on Minecraft 26.4.
- Fixed menus not appearing on plugin servers for clients up to Minecraft 1.20.4.
- A damaged settings file no longer turns menu sharing back on. WIGO restores a backup or pauses sharing.
- Command blocks, social interactions, the friends list and report screens are now private by default. This also applies once to existing settings.
- Added a list of players whose menus you hide and a limit for the number of panels shown.
- Added a message for new players about menu sharing and a connection status in F8.
- Unreadable network data is now reported in the log.
- Panels behind the camera or out of range are no longer redrawn.
- Plugin: added `/wigo status` and `/wigo reload`, support for vanished players and isolation of invalid menus.

## 1.0.2

- Kept supported vanilla menus visible when other mods add extra controls. Added controls are excluded from shared panels.
- Fixed chat panels drifting when the observer moves or turns the camera.
- Improved cursor alignment with vanilla inventory and chest slots when an addon changes the layout.
- Added separate chat and command sharing controls in My menus. Ordinary chat text is shared by default; commands and unsupported-menu placeholders are hidden by default. Existing saved choices are kept.

## 1.0.1

- Added a live preview beside WIGO settings, showing your skin and panel appearance. Drag to rotate and scroll to zoom.
- Fixed shared Esc menus shifting when other mods add extra buttons.
- Added support for Esc menus modified by Essential.
- Fixed curved WIGO settings panels shifting when viewed from the opposite side.
- Improved text contrast in shared WIGO settings for better readability.
