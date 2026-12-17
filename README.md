# Cheesefries' Mobs

Bring wildlife to finite planet worlds. Watch beavers build dams, sea otters forage along the coast and herds move through open country. The mod adds animal behaviors, food webs, habitat rules, spawn eggs, drops and volcanic creatures.

Mobs works with the base pair's vanilla biome palette. Install Biomes as well for species that depend on custom habitats. A species can only spawn where its habitat exists.

## Wildebeest river crossings in 0.8.0

Watch a migrating herd at a river. Animals spread along the bank and mill for five to fifteen seconds. One plunges in, the others follow in a staggered wave, and the herd runs clear of the far bank. Crocodiles can ambush swimmers where their habitats meet.

[Replay a five-animal crossing](https://github.com/ryanhassell/cheesefries-mobs/releases/download/v0.8.0/Wildebeest-crossing-0.8.0.html). Open the downloaded HTML file in a browser to scrub through the test with studio renders and recorded timing.

Brown bear cubs could stop just short of a sleeping spot beside their mother. Cubs now walk the last few steps to their own spot when the path ends early.

This update keeps generation 238. You can continue a 0.7.0 world with the same Core, World Generator and optional Biomes versions. Update Mobs on the client and server.

## Hollow logs and sable dens in 0.7.0

In sable habitat, one in six fallen trunks on average has an open core. Look for the ring of end grain on spruce, birch, oak, jungle or poplar logs. You can collect them and place them along any axis.

A resting adult sable prefers a hollow to an ordinary fallen log or tree roots. It curls up at the entrance and moves on if the opening is blocked. Shallow snow can cover the doorstep.

**Start a new planet when upgrading from generation 237.** Mobs 0.7.0 and 0.8.0 use generation algorithm 238. Keep the original mods in a separate installation to play an existing algorithm 237 planet. This release refuses to load older planets to protect their terrain.

[See the sable in its den](art/0.7.0/coverage.md#sable-den).

## Animated field guide

[Download the offline field guide](https://github.com/ryanhassell/cheesefries-mobs/releases/download/v0.7.0/Cheesefries-field-guide-0.7.0.zip). Extract the entire ZIP, then open `index.html`. Search by mob or action and select a movement. Pause and drag the slider to inspect a pose.

All 117 modeled mobs, four animated sprites and 90 additional views have playable clips. The guide includes both full-size sheets. Entry 118 shows the wildebeest plunge in slow motion. The in-game leap is quicker. [See coverage and checks](art/0.7.0/coverage.md).

## Bear dens in 0.6.0

Brown bears lower their noses to sniff on the way into a den. Adults curl up with their muzzle at a hind paw, breathing slowly. Cubs nuzzle into their paws beside their mother.

A lone bear disturbed in its den stretches and shakes its head. A mother guarding cubs rears and snaps her muzzle before charging. The adult and cub keep their original coats and proportions.

[Watch the movements](https://github.com/ryanhassell/cheesefries-mobs/releases/download/v0.6.0/Bear-den-0.6.0.mp4) or [see the pose sheets](art/0.6.0). Update both the client and the server.

## Fishing at waterfalls in 0.5.0

Hungry adult brown bears look for a school of fish below a waterfall. They can stand on the bank of a deep pool, swipe at passing fish, then hold and chew a catch. They remember unproductive spots and give up on blocked routes.

The fennec's ears and tail stay visible at the edge of the screen, including during a pounce or a nap. Its collision size is unchanged.

## Nestlings in 0.4.1

Baby robins and canaries can safely settle into nests. Update both the client and server to avoid a crash when either species is young.

## Wildlife in 0.4.0

The adult snow leopard has a shorter muzzle and softer ears, with its rosettes and large paws intact. This release updates nine adult models and 14 coats. Watch for the different flipper movements when Adélie and emperor penguins walk and call.

Ducks, herons and flamingos can remember up to three feeding areas. Ducks tip up to dabble, herons wait to strike and flamingos sweep for shrimp. Successful meals encourage a return visit. Neighbors pick separate spots, and nesting parents take shorter trips.

## Wildlife fixes in 0.3.2

Anglerfish and sturgeon now share their behavior state with their own AI goals from the first server tick. This fixes two crashes when the fish become active. A provoked adult snow leopard can hiss and swipe once before fleeing. Back away during its warning to avoid the swipe.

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

## Install 0.8.0

Download [`cheesefries-mobs-0.8.0.jar`](https://github.com/ryanhassell/cheesefries-mobs/releases/download/v0.8.0/cheesefries-mobs-0.8.0.jar) and place it in the instance’s `mods` folder. Install [Core](https://github.com/ryanhassell/cheesefries-core/releases/tag/v0.2.0) and [World Generator](https://github.com/ryanhassell/cheesefries-worldgen/releases/tag/v0.2.0).

Requires Core 0.2.0 and World Generator 0.2.0. Biomes 0.2.0 is optional. Use Minecraft Java Edition **26.3**, Java **25**, Fabric Loader **0.19.5** and Fabric API **0.160.5+26.3**.

Use the same versions and mod selection on the client and dedicated server. Remove the old combined Realistic Worldgen jar. Keep the mod selection fixed for each world.

Open **Create New World → World** and choose a Planet type. Medium is the default. For a dedicated server use a fresh level name and set `level-type=realistic_worldgen:small` in `server.properties`. The other supported suffixes are `medium`, `large` and `very_large`.

## Compatibility

Animal sound coverage varies by species. Some creatures use shared sounds or lack distinct hurt and death calls.

## Build from source

With JDK 25, run `./gradlew build` or `.\gradlew.bat build` on Windows. The installable jar is in `build/libs/`. The build runs the tests and checks the packaged Fabric metadata.

Gradle fetches the matching Cheesefries dependencies from their GitHub releases. For local development, put their versioned jars in one folder and pass `-PlocalMods=/absolute/path/to/jars` to Gradle.

## Wildlife game test

On a machine with a display, run `./gradlew -PwildlifeTest runClientGameTest` or `.\gradlew.bat -PwildlifeTest runClientGameTest` on Windows. The test creates a temporary planet, observes a provoked snow leopard and both penguin displays, checks render states for 121 entries, checks all five hollow woods, a sable choosing and leaving its den, the anglerfish lure and young birds, follows a bear through a bank-side catch and meal, checks that a cub joins its mother and that a light wakes the family and a lone bear, then reopens the saved world. The test harness stays out of the release jar.

## Related mods

[Core](https://github.com/ryanhassell/cheesefries-core/releases/tag/v0.2.0) · [World Generator](https://github.com/ryanhassell/cheesefries-worldgen/releases/tag/v0.2.0) · [Biomes](https://github.com/ryanhassell/cheesefries-biomes/releases/tag/v0.2.0)

Released under the [MIT license](LICENSE).
