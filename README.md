# ValkyriaWorlds

Immutable master-map capture and verified offline restoration for Valkyria seasonal worlds. Multiverse-Core remains responsible for loading and registering worlds.

## Downloads and compatibility

| Server target | Java | Final JAR name | Download |
| --- | --- | --- | --- |
| Paper 1.21.11–26.3 | Java 21 baseline; 26.3 requires Java 25 | `ValkyriaWorlds_1.21.11-26.3.jar` | [Download modern JAR](https://github.com/FiveSOCE/Valkyria-Worlds/releases/download/valkyria-modern-1.21.11-26.3/ValkyriaWorlds_1.21.11-26.3.jar) |

**Build status:** v0.1.0 has passed Paper 1.21.11 and 26.3 API compilation checks and the release verification job. Published as an experimental prerelease. In-game runtime testing remains outstanding. Offline capture, restoration, rollback and integrity smoke tests passed.

[Build status](https://github.com/FiveSOCE/Valkyria-worlds/actions) · [Releases](https://github.com/FiveSOCE/Valkyria-worlds/releases)

## Dependencies

Multiverse-Core required. Paper and matching Java. Linux guarded launcher requires flock; alternative host launchers must implement the same exclusive lock and block startup while a reset request or restore journal exists. Server root must also be the world container. Only standalone secondary world directories are supported; primary world and default dimension names are intentionally excluded. No direct Multiverse API calls; offline restore leaves its registrations and configuration untouched.

## Setup

Configure the exact loaded seasonal world names in worlds: e.g. [factions, factions_nether, factions_end]. Default empty. Never register permanent worlds. Set active-template. Install the guarded launch script at server-root/scripts/start-guarded.sh and ensure every server launch uses it (or an equivalent lock). Stop the server completely before any offline operation.

## Capture

From console: /vworlds template create factions-original exports the explicit target list. Stop the server, then from its root:

```sh
java -jar plugins/ValkyriaWorlds_1.21.11-26.3.jar . capture factions-original
java -jar plugins/ValkyriaWorlds_1.21.11-26.3.jar . verify factions-original
```

Templates cannot be overwritten. Capture skips session.lock and vanilla playerdata, stats and advancements. SHA-256 manifest verifies files before restoration. Upload/custom-map import can be accomplished by loading the map as a standalone world before capture; direct folder import command is not implemented.

## Reset

Select a template, use console /vworlds reset preview then /vworlds reset confirm with no connected players. The plugin writes the reset request and shuts down. With the server stopped, run:

```sh
java -jar plugins/ValkyriaWorlds_1.21.11-26.3.jar . restore factions-original
```

Use the exact selected template. Verify the resulting worlds and retained directories before acknowledging the completed journal:

```sh
java -jar plugins/ValkyriaWorlds_1.21.11-26.3.jar . finish
rm plugins/ValkyriaWorlds/reset-request.txt
```

Start with guarded launcher. Retired worlds are retained for operator review and manual cleanup; no recursive deletion is implemented. If interrupted, keep the server stopped and use the offline rollback command instead of finish, then review the request before removing it. Do not run an unguarded server during any operation.

Restoration stages and verifies copies before swapping directories using same-filesystem atomic renames. The existing live uid.dat is preserved. Template files are never loaded directly. No plugin data, Multiverse configs or portal registrations are modified. Portal destinations and world-specific plugin caches require runtime verification.

## Commands

/vworlds template list, info <name>, select <name>, create <name>, verify <name>; /vworlds reset preview, confirm; /vworlds status; /vworlds reload. Permission valkyriaworlds.admin (OP). Capture/verify instructions and reset commands require console.

## Development status

Initial manual offline workflow only. Automatic launcher orchestration, direct Seasons reset-handler integration, direct Multiverse API validation, nested dimension layout support and live server testing are outstanding. The helper does not establish an OS sandbox; operator must use the guarded launcher and protect template directory permissions.
