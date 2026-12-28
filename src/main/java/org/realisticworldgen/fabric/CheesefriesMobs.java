package org.realisticworldgen.fabric;

import net.fabricmc.api.ModInitializer;

/** Optional animal registries, spawning, and server events. Invoked after the terrain registries. */
public final class CheesefriesMobs implements ModInitializer {
    static void registerContent() {
        org.realisticworldgen.fabric.fauna.FaunaMinecraftia.register();
        org.realisticworldgen.fabric.fauna.NaturalistTable.register();
        org.realisticworldgen.fabric.fauna.NaturalistProfession.register();
        org.realisticworldgen.fabric.fauna.ShinyCharm.register();
        WildlifeSounds.register();
        AnimalHabitats.install(new MobHabitats());
        SaltedFoods.registerAnimals(org.realisticworldgen.fabric.fauna.MoreFaunaContent::live);
        JellyfishContent.register();
        SeaOtterMob.register();
        SavannaLife.register();
        ShoreLife.register();
        HeronContent.register();
        // R391. The duck of the prairie potholes, the waterfowl the ponds are for.
        DuckContent.register();
        // R362. The penguin of the polar shores, whose nest is made of stolen pebbles.
        PenguinContent.register();
        // R363, R364. The walrus and the narwhal of the frozen sea, and the sea bed a walrus ploughs.
        PackIceLife.register();
        // R331. The ibex of the crags above the treeline, and the horn it drops.
        CragLife.register();
        // R291, R292. The blind cave fish and the cave olm of the dark water under the ground, and the bucket and the
        // bottle that are what a player takes away from them.
        CaveWaterLife.register();
        // R319, R333. Whales and orcas. The base generator also places whale falls on the sea floor.
        GreatWhales.register();
        // R293. The giant isopod of the deep floor, round the brine pools and the vent fields.
        DeepFloorLife.register();
        // R306, R307. The squirrel and the woodpecker that live in the hollows.
        WoodlandLife.register();
        // R298, R300. The musk ox and the reindeer of the cold north, and the coarse wool the first of them drops.
        HerdContent.register();
        org.realisticworldgen.fabric.sled.SledContent.register();
        BrownBearContent.register();
        PlatypusContent.register();
        org.realisticworldgen.fabric.mercury.MercuryContent.register();
        // R301, R365. The beaver and the river otter of a wooded stream, and everything a colony and a family leave in
        // it: the gnawed stump, the chips, the dam, the lodge, the raft and the holt.
        StreamLife.register();
        // CRAYFISH. The freshwater crayfish of the stream bed, and the stream's current's opinion of it.
        CrayfishContent.register();
        // VOLCANIC UNDERWORLD VU-F1. The blind squat lobster of the lava tubes' still water.
        org.realisticworldgen.fabric.fauna.SquatLobsterContent.register();
        // SMALL FAUNA. The slots of the program's seventeen animals, and the one stock that puts them down.
        org.realisticworldgen.fabric.fauna.SmallFaunaContent.register();
        // BIG FAUNA (and MORE-FAUNA). The slots of the big animals, and the site ledger their block changes are booked in.
        org.realisticworldgen.fabric.fauna.BigFaunaContent.register();
        // MORE FAUNA. The slots of the twenty MORE-FAUNA animals (dark until their install card lists them live).
        org.realisticworldgen.fabric.fauna.MoreFaunaContent.register();
        // VOLCANIC-UNDERWORLD VU-M1, VU-M2. The Smoldered and the Embered, the fire-proof undead of the volcanic heat.
        org.realisticworldgen.fabric.volcanic.VolcanicUndeadContent.register();
        // VU-F2. The cave woodrat of the lava tubes: type, spawn egg, sounds.
        org.realisticworldgen.fabric.fauna.CaveWoodratContent.register();
        org.realisticworldgen.fabric.fauna.CaveCricketContent.register();
        org.realisticworldgen.fabric.fauna.OuterFaunaContent.register();
        org.realisticworldgen.fabric.fauna.LavaLizardContent.register();
        // SMALL FAUNA SF-3. The flat sprites (the lizard's dropped tail; the earthworm's type joins in SF-17).
        org.realisticworldgen.fabric.fauna.FlatSpriteContent.register();
        // SMALL FAUNA SF-21. The mod's raw fish join vanilla's fishing table by water class.
        org.realisticworldgen.fabric.fauna.FishingWater.register();
        // R401. The sugar glider of the warm wooded country: the one animal here that lives off the ground.
        GliderContent.register();
        OpenOceanContent.register();
    }

    @Override public void onInitialize() {
        SpawnRates.load();
        registerContent();
        JellyfishContent.registerAttributes();
        // Attributes and biome spawn lists require mixins. Tests can call registerContent() on its own.
        OpenOceanContent.registerAttributes();
        OpenOceanContent.registerSpawns();
        SeaOtterMob.registerAttributes();
        ShoreLife.registerAttributes();
        ShoreLife.addSpawns();
        // R314. The heron of the fresh margins, whose biome list and attributes reach vanilla's own tables.
        HeronContent.registerAttributes();
        HeronContent.registerSpawns();
        // R391. The duck's attributes; its biomes are the pothole plain's own spawn table and need no modification.
        DuckContent.registerAttributes();
        // R362. The penguin, at the cold end of the same coast rule again.
        PenguinContent.registerAttributes();
        PenguinContent.registerSpawns();
        // R363, R364. The walrus and the narwhal: the shallow and the deep halves of one frozen sea.
        PackIceLife.registerAttributes();
        PackIceLife.registerSpawns();
        // R319, R333. Whale and orca spawns.
        GreatWhales.registerAttributes();
        GreatWhales.registerSpawns();
        // R331. The ibex of the crags above the treeline.
        CragLife.registerAttributes();
        CragLife.registerSpawns();
        // R291, R292. The two animals of the dark water. Their own biomes -- the subterranean river and the anchialine
        // cave -- carry them in their own spawner lists; the biome modification here reaches VANILLA's flooded caves,
        // where the fine rule refuses every column no cave river or anchialine system actually touches.
        CaveWaterLife.registerAttributes();
        CaveWaterLife.registerSpawns();
        // R293. The giant isopod. Both its biomes are this mod's own, so there is no biome modification to make.
        DeepFloorLife.registerAttributes();
        // R298, R300. The herds of the tundra and the boreal north; R312's wolves reach them through PlanetWolfMixin.
        HerdContent.registerAttributes();
        HerdContent.registerSpawns();
        // R318, R321. The two animals of the termite mound savanna.
        SavannaLife.registerAttributes();
        SavannaLife.addSpawns();
        // TM-M1. The termite pass: lets bodies out of the nests near a player, by looking at loaded chunks (no index).
        org.realisticworldgen.fabric.fauna.TermiteNests.register();
        // R301, R365. Beaver and river otter attributes and biome lists.
        StreamLife.registerAttributes();
        StreamLife.registerSpawns();
        // CRAYFISH. Its attributes; the stock that places it (CF-3) is not a biome spawn.
        CrayfishContent.registerAttributes();
        // VOLCANIC UNDERWORLD VU-F1. The blind squat lobster's attributes; the lava tubes' biome entry spawns it.
        org.realisticworldgen.fabric.fauna.SquatLobsterContent.registerAttributes();
        // ABUNDANCE AB-2a. The land top-up stock (look, unload listener, /rwg fauna land); its three mixins are in the json.
        org.realisticworldgen.fabric.mob.LandStock.register();
        // SMALL FAUNA. The attributes of the program's animals (each card fills its own slot).
        org.realisticworldgen.fabric.fauna.SmallFaunaContent.registerAttributes();
        // BIG FAUNA. The attributes of the big animals (each card fills its own line).
        org.realisticworldgen.fabric.fauna.BigFaunaContent.registerAttributes();
        org.realisticworldgen.fabric.fauna.BigFaunaContent.registerSpawns();
        // MORE FAUNA. The attributes of the twenty MORE-FAUNA animals (each B card fills its own line).
        org.realisticworldgen.fabric.fauna.MoreFaunaContent.registerAttributes();
        // MORE FAUNA. The biome lists (each B card fills its own slot; addSpawn behind MoreFaunaContent.live).
        org.realisticworldgen.fabric.fauna.MoreFaunaContent.registerSpawns();
        // VU-F2. The cave woodrat's attributes (its biome list is the lava tubes' JSON).
        org.realisticworldgen.fabric.fauna.CaveWoodratContent.registerAttributes();
        org.realisticworldgen.fabric.fauna.CaveCricketContent.registerAttributes();
        org.realisticworldgen.fabric.fauna.OuterFaunaContent.registerAttributes();
        org.realisticworldgen.fabric.fauna.LavaLizardContent.registerAttributes();
        // R401. Sugar glider attributes and biome list.
        GliderContent.registerAttributes();
        GliderContent.registerSpawns();
        // R304. Brown bear attributes and biome list.
        BrownBearContent.registerAttributes();
        PlatypusContent.registerAttributes();
        BrownBearContent.registerSpawns();
        org.realisticworldgen.fabric.mercury.MercuryContent.registerSpawns();
        // VOLCANIC-UNDERWORLD VU-M1, VU-M2. The attributes of the Smoldered and the Embered (their spawn rules are VU-S1's).
        org.realisticworldgen.fabric.volcanic.VolcanicUndeadContent.registerAttributes();
        // VU-S1. Their biome lists (volcano, caldera); the placement predicate is registered with the types.
        org.realisticworldgen.fabric.volcanic.VolcanicUndeadSpawns.registerSpawns();
        // R306, R307. The woodpecker of the dead wood and the squirrel of the nut wood, which make and live in R303's
        // hollows.
        WoodlandLife.registerAttributes();
        WoodlandLife.registerSpawns();
        // R349. The sea's answer to the run: shoals that ball up when they are hunted, and everything that eats fish
        // drawn to them. By night, and on any level that is not a planet, this is one clock read a second.
        Baitballs.register();
        // R311. Dropped meat: every meat item lying on the planet is indexed as it loads and unloads, so a scavenger's
        // first question -- is there any meat in this level at all -- is one map read.
        org.realisticworldgen.fabric.mob.Meat.register();
        CanaryService.register();
        VanillaBirdSites.install();
        org.realisticworldgen.fabric.fauna.ShinyCharm.install();
        org.realisticworldgen.fabric.fauna.WildlifeJournal.install();
        org.realisticworldgen.fabric.fauna.VanillaWildlife.install();
        org.realisticworldgen.fabric.fauna.WildCompanions.install();
        org.realisticworldgen.fabric.fauna.WildlifeCourtship.install();
    }
}
