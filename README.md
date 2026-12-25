# ClearLag for Fabric 26.4.1

Removes dropped items on a timer. Only the server needs it; players need no mod.

## Build
1. Install JDK 25.
2. In this folder run `./gradlew build` (Windows: `gradlew.bat build`). The first run downloads Minecraft and takes a while.
3. Copy `build/libs/clearlag-1.0.0.jar` and Fabric API into your server's `mods` folder.

No JDK? Upload this folder, including the hidden `.github` folder, to a GitHub repository.
The Actions tab builds it, and the jar is in the run's Artifacts download.

## Commands
`/clearlag time` works for everyone. The rest need operator (gamemaster) permission.

| Command | Does |
| --- | --- |
| `/clearlag now` | Clear immediately |
| `/clearlag settings` | Show all settings |
| `/clearlag enabled true/false` | Auto-clear on or off |
| `/clearlag interval 5m` | 1s to 24h, e.g. `30s`, `1h30m` |
| `/clearlag warnings true/false` | Warnings on or off |
| `/clearlag warntimes add/remove 15s` | Edit countdown times |
| `/clearlag message warning <text>` | `{time}` is replaced |
| `/clearlag message clear <text>` | `{items}` and `{stacks}` are replaced |
| `/clearlag memory true/false` | Memory report on or off |
| `/clearlag memorycooldown 30` | Minimum seconds between measurements |
| `/clearlag messagecooldown 10` | Minimum seconds between clear messages |
| `/clearlag whitelist add <item>` | `*` is a wildcard |
| `/clearlag whitelist hand` | Protect the item you are holding |
| `/clearlag whitelist remove <item>` | Remove an entry |
| `/clearlag whitelist list` | Show entries |
| `/clearlag reload` | Re-read `config/clearlag.json` |

Default whitelist: netherite items, ancient debris, elytra, totems, shulker boxes.

## Good to know
- Only loaded chunks are cleared.
- The MB figure is the drop in total Java heap use after a forced garbage collection. It includes
  other garbage, not only the removed items, so treat it as a rough indicator.
- The forced collection can cause a short stutter. Turn it off with `/clearlag memory false`.
- With `-XX:+DisableExplicitGC` (part of Aikar's flags) memory cannot be measured.
- Protecting an item type protects every stack of it.
