# ValkyriaWorlds

Immutable master-map capture and verified offline restoration for Valkyria seasonal worlds. Multiverse-Core remains responsible for loading and registering worlds.

## Downloads and compatibility

| Server target | Java | Final JAR name | Download |
| --- | --- | --- | --- |
| Paper 1.21.11–26.3 | Java 21 baseline; 26.3 requires Java 25 | `ValkyriaWorlds_1.21.11-26.3.jar` | [Download modern JAR](https://github.com/FiveSOCE/Valkyria-Worlds/releases/download/valkyria-modern-1.21.11-26.3/ValkyriaWorlds_1.21.11-26.3.jar) |

**Build status:** v0.1.2 passed ([CI run 47126695693](https://github.com/FiveSOCE/Valkyria-Worlds/actions/runs/47126695693)), source `fe559739df4c840c4f0f00259dab6c7787f126dc`. Both Paper compatibility compilations, offline restore smoke test and release publication passed. Published JAR SHA-256: `f97ea556b8aeefd2d8cf3d105e971c7fca64b00c7dd95a1f6d524bd506f23862`. Live nested-level capture and restoration testing remain outstanding.

[Build status](https://github.com/FiveSOCE/Valkyria-worlds/actions) · [Releases](https://github.com/FiveSOCE/Valkyria-worlds/releases)

## Dependencies

Multiverse-Core required. Paper and matching Java. The supplied Java launcher and offline helper share a FileChannel lock. Server root must be the world container. Supports standalone legacy worlds and a complete 26.1+ level containing exactly the three vanilla dimensions. Custom dimensions or protected dimensions within a selected level block capture. No direct Multiverse API calls.

## Setup

Configure seasonal storage roots in `worlds`: on Paper 26.1+ use `[MiraF]` (your level-name); on older Paper use the standalone world names, e.g. [factions, factions_nether, factions_end]. Default empty. Never register permanent worlds; list them under `protected-worlds`. Primary world names such as MiraF and world are permitted when explicitly selected. Set active-template. Install the guarded launch script at server-root/scripts/start-guarded.sh and ensure every server launch uses it (or an equivalent lock). Stop the server completely before any offline operation.

## Capture

From console: /vworlds template create factions-original exports the explicit target list. Stop the server, then from its root:

```sh
java -jar plugins/ValkyriaWorlds_1.21.11-26.3.jar . capture factions-original
java -jar plugins/ValkyriaWorlds_1.21.11-26.3.jar . verify factions-original
```

Templates cannot be overwritten. Capture skips session.lock, vanilla player records (including the 26.1+ players directory), and paper-world.yml. SHA-256 manifest verifies files before restoration. Upload/custom-map import can be accomplished by loading the map as a standalone world before capture; direct folder import command is not implemented.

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

Restoration stages and verifies copies before swapping directories using same-filesystem atomic renames. The existing live uid.dat and current players, playerdata, stats and advancements directories and paper-world.yml files are preserved in the staged world; Core owns seasonal inventory and XP reset. Template files are never loaded directly. No plugin data, Multiverse configs or portal registrations are modified. Portal destinations and world-specific plugin caches require runtime verification.

## Commands

/vworlds template list, info <name>, select <name>, create <name>, verify <name>; /vworlds reset preview, confirm; /vworlds status; /vworlds reload. Permission valkyriaworlds.admin (OP). Capture/verify instructions and reset commands require console.

## Development status

Manual offline workflow with Seasons integration. Native three-dimension nested layout support is implemented; custom dimensions, direct Multiverse API validation and live server testing remain outstanding. The helper does not establish an OS sandbox; operator must use the guarded launcher and protect template directory permissions.

## Seasons integration (modern build)

Season-bound request and verified completion receipt. After shutdown run `java -jar plugins/ValkyriaWorlds_1.21.11-26.3.jar . season-restore` before restart. The updated launcher uses the same Java FileChannel lock as the offline helper; all server starts must use it for mutual exclusion. On managed hosts without custom startup commands, independently ensure the server is fully stopped and cannot restart during offline operations. Full workflow untested.

Use only on a disposable staging server until full integration testing passes.
