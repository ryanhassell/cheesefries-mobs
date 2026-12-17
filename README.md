# Cheesefries' Mobs

Bring wildlife to finite planet worlds. Watch beavers build dams, sea otters forage along the coast and herds move through open country. The mod adds animal behaviors, food webs, habitat rules, spawn eggs, drops and volcanic creatures.

Mobs works with the base pair's vanilla biome palette. Install Biomes as well for species that depend on custom habitats. A species can only spawn where its habitat exists.

## Elephants and hippos

Version 0.3.1 restores the detailed coats for both adults and calves from the November Big Fauna artwork. The elephant has subtle shoulder folds and lighter ear rims. The hippo has a warm brown back and a pink belly.

## Sea otters

Sea otters float on their backs and hold prey between their forepaws.
Look for a pale face against a dark coat, broad hind flippers and golden pups.
The [editable model and both skins](art/sea_otter) are included with the source.

## Woodland squirrels

Squirrels pause on all fours, flick their curled tails and lift their forepaws to eat.
Kits have lighter coats and shorter tails. The [editable model and textures](art/squirrel)
are included with the source.

## Install 0.3.1

Download [`cheesefries-mobs-0.3.1.jar`](https://github.com/ryanhassell/cheesefries-mobs/releases/download/v0.3.1/cheesefries-mobs-0.3.1.jar) and place it in the instance’s `mods` folder. Install [Core](https://github.com/ryanhassell/cheesefries-core/releases/tag/v0.1.0) and [World Generator](https://github.com/ryanhassell/cheesefries-worldgen/releases/tag/v0.1.0) at **0.1.0**. Biomes 0.1.0 remains optional. Use Minecraft Java Edition **26.3**, Java **25**, Fabric Loader **0.19.5** and Fabric API **0.160.5+26.3**.

Use the same versions and mod selection on the client and dedicated server. Remove the old combined Realistic Worldgen jar. Start a new world and keep its mod selection fixed. Back up any old saves before testing. Migration from development builds is unverified.

Open **Create New World → World** and choose a Planet type. Medium is the default. For a dedicated server use a fresh level name and set `level-type=realistic_worldgen:small` in `server.properties`. The other supported suffixes are `medium`, `large` and `very_large`.

## Compatibility

Animal sound coverage varies by species. Some creatures use shared sounds or lack distinct hurt and death calls.

## Build from source

With JDK 25, run `./gradlew build` or `.\gradlew.bat build` on Windows. The installable jar is in `build/libs/`. The build runs the tests and checks the packaged Fabric metadata.

Gradle fetches the matching Cheesefries dependencies from their GitHub releases. For local development, put their versioned jars in one folder and pass `-PlocalMods=/absolute/path/to/jars` to Gradle.

## Related mods

[Core](https://github.com/ryanhassell/cheesefries-core/releases/tag/v0.1.0) · [World Generator](https://github.com/ryanhassell/cheesefries-worldgen/releases/tag/v0.1.0) · [Biomes](https://github.com/ryanhassell/cheesefries-biomes/releases/tag/v0.1.0)

Released under the [MIT license](LICENSE).
