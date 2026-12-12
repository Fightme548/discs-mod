# Throwing Discs & the God Disc (Fabric 1.20.1)

UNTESTED: written without being able to compile.

## Build
Upload this folder (including .github) to a GitHub repo, open Actions -> "Build mod jar" -> Run workflow,
download the "discs-mod-jar" artifact. Or locally with Java 17: `gradle build` (Gradle 8.5), jar in build/libs.
Install the jar plus Fabric API 0.92.2+1.20.1 in the mods folder.

## Use
- Right-click throws a disc; it drops back as an item where it lands.
- Each material disc = ring of 4 material (planks/cobble/copper/iron/gold/diamond/emerald/amethyst shard/netherite ingot).
- God Disc: wood, stone, copper / gold, iron, emerald / diamond, amethyst, netherite.
- G (rebindable) toggles God Disc banning. Kills with the God Disc run /ban.
- /gamerule uniqueDiscs true|false (default true).
