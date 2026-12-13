# Changelog

## 1.4.1

No changes for server owners. Same plugin as 1.4.0, now also listed for Minecraft 26.4.

## 1.4.0

### Removed
- The `show-kick-reason` option. It replaced the proxy's message with the server's kick message whenever a kicked player was disconnected, so a player whose server stopped saw `Server closed` when no fallback server was found. Server Connection 1.2.2 and later show the server's reason when every server refuses a joining player, for example a ban message. A player kicked from the server they are on with no fallback server left, for example banned while playing on the only lobby, now sees server-connection's `kick.no-fallback-servers` instead of the kick message. You can delete `show-kick-reason` from `config.yml`.

## 1.3.1

### Changed
- Requests to the SimpleCloud controller now include the plugin name, so the controller logs show which plugin sent them.

### Fixed
- Creating or updating a group no longer logs an error. Changes to a group, such as its join state, are picked up right away again instead of only after the next resync, and running servers follow a changed group join state again.
- `version.slots.enabled: false` in a layout now keeps the max players that the proxy, or another plugin, puts in the server list. Before, it showed the same max players as `type: REAL` and overwrote that value.

## 1.3.0

### Added
- A `<smallcaps>` tag that writes the text inside it in small capital letters, for example `<smallcaps>My Network</smallcaps>` shows `ᴍʏ ɴᴇᴛᴡᴏʀᴋ`.

### Changed
- The default tab list header shows the network's display name from `SIMPLECLOUD_NETWORK_DISPLAY_NAME`, and `SimpleCloud` when the variable isn't set. Existing `config.yml` files keep their header.

## 1.2.1

### Fixed
- The old `proxy-essentials-velocity` or `proxy-essentials-bungeecord` folder is now moved to `plugins/simplecloud-proxy-essentials` instead of copied. Before, the old folder stayed next to the new one, and edits to it were ignored by the automatic reload and `/scproxy reload`.

## 1.2.0

Compared to 0.0.14, the last version on Modrinth.

### Breaking changes
- Built against SimpleCloud API Plugin `0.1.0-platform.61`. Update the API plugin together with this plugin.
- Java 25 is required (was Java 21). Update the Java version of your proxy groups.
- The plugin is now called `simplecloud-proxy-essentials` on both Velocity (plugin ID) and BungeeCord (plugin name). Remove the old `proxy-velocity.jar` / `proxy-bungeecord.jar` so the plugin isn't loaded twice.
- The data folder moved to `plugins/simplecloud-proxy-essentials`. On the first start, the old `proxy-essentials-velocity` or `proxy-essentials-bungeecord` folder is copied over if the new folder is empty. Rename the folder in your templates so your edits land in the folder that is used.
- Join state commands now take a target type (`group` or `ps`): `/scproxy joinstate info <group|ps> <target> [id]` and `/scproxy joinstate set <group|ps> <target> <joinstate> [id]`. The old forms `joinstate set <group> [id] <joinstate>` and `joinstate info <group> [id]` no longer work.
- `/scproxy reload` now needs `simplecloud.proxy-essentials.command.reload` instead of `simplecloud.proxy-essentials.command.help`.
- `placeholder.yml` is no longer read. Move your ping colors to `format.ping-colors` in `messages.yml`. The date and time formats are now `format.date` and `format.time`.
- The `whitelist` in `config.yml` is now enforced. Listed players skip the join state permission and full network checks. Older default configs had it enabled with `Notch` on the list, so review or disable it.
- In an existing `messages.yml`, `<error>` in `command.reload.failure` is now a color tag. Use `<reason>` for the error text. In `command.join-state.list.states.entry`, rename `<joinPermission>` to `<join_permission>`.
- For developers: the `ConfigureTagResolversEvent` on Velocity and BungeeCord was removed, so other plugins can no longer add placeholders to proxy-essentials texts.

### Added
- `external-server-joinstates` in `config.yml` sets join states for servers that SimpleCloud doesn't manage. The keys are server names and are not case-sensitive.
- `player-count.network` shows the online players of the whole network instead of the sum of the configured groups and persistent servers.
- Tab list groups take an optional `server-name-matcher` (`STARTS_WITH`, `ENDS_WITH`, `CONTAINS`, `EQUALS`, `REGEX`, `PATTERN`, with `negate`) for picking servers.
- `/scproxy joinstate list` lists the configured join states with their join permission.
- `/scproxy joinstate info` without arguments shows the join state of every group and persistent server.
- Help pages are clickable and show a description on hover. They list only the commands you have permission for. Descriptions are set in `command.*.help.descriptions`.
- `messages.yml` has a `palette` of named colors (for example `<brand>`, `<success>`, `<error>`). Every entry in `variables` becomes a tag. Both work in all texts: messages, kick messages, MOTD, tab list and server list.
- New `<time>` placeholder. `<date>` and `<time>` use `format.date` and `format.time`, and `<date:'pattern'>` sets a different format for one text.
- You can now change the messages for wrong command usage, missing permissions and invalid arguments (`command.exception`), as well as `command.failure`, `command.target-not-found`, `command.invalid-target-type` and `command.persistent-server-id`.
- MiniMessage now works in the server list hover lines (`player-list`) and in `version.name.text`.

### Changed
- Config files are still reloaded automatically when you save them, now within a few seconds. A file with YAML errors is reported in the console and the previous version stays active.
- New default look for messages, kick messages, MOTD layouts and the tab list. Your existing files are kept. To get the new defaults, delete `messages.yml` or the layout files, or copy the parts you want from a fresh install.
- On new installs, the whitelist is disabled and empty by default.
- When `version.name.enabled` is on, the version text is now always shown in the server list. Before, only players on a different Minecraft version saw it.
- If a server's join state doesn't exist in `config.yml`, players are now denied with `kick.no-join-state` instead of being handled with `initial-state`.
- `update-time: 0` on a tab list group now always shows its first entry. Before, it turned off tab list updates.
- `player-count.update-time: 0` now counts players once on startup. Before, it turned off counting other servers.

### Fixed
- Each tab list group now rotates at its own `update-time`. Before, every group used the fastest interval.
- On Velocity, the tab list now appears as soon as a player joins or switches servers, not on the next update.
- The server icon, player count and version text are now applied even when `motd.enabled` is `false` in a layout.
- `motd.update-time` in layouts is now used. Without it, the MOTD entry changes on every ping.
