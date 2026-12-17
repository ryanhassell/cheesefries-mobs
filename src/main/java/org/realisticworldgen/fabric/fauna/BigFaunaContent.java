package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.mob.SiteLedger;

/** BIG FAUNA BF-G1 (2.8). The one place the big animals are registered from, beside {@link SmallFaunaContent}: {@link #register()}
 *  is called from {@code WorldgenContent.register()} and {@link #registerAttributes()} from {@code RealisticWorldgen}, so the
 *  in-memory tests see the entities too.
 *
 *  Both are EMPTY of animals. Each behaviour card (BF-B1 and the rest) appends ONE line to each, in its own hunk (a call to the
 *  animal's own {@code <Animal>Content.register()} / {@code registerAttributes()}), and the integrator resolves append
 *  conflicts, never logic ones. The MORE-FAUNA program appends its own lines the same way.
 *
 *  The one thing {@link #register()} does itself is start the {@link SiteLedger}'s clock, which every block change an animal
 *  makes depends on to be undone. */
public final class BigFaunaContent {
    private BigFaunaContent() {}

    /** Called from {@code WorldgenContent.register()}. */
    public static void register() {
        SiteLedger.register();
        BigFaunaCall.register();
        // One line per animal, appended by its behaviour card.
        BisonContent.register();

        // BF-B2: the moose.
        MooseContent.register();

        // BF-B3: the snow leopard.
        SnowLeopardContent.register();
        // BF-B4: the grey seal.
        GreySealContent.register();
        // BF-B5: the saiga.
        SaigaContent.register();
        // BF-B8: the crocodile.
        CrocodileContent.register();
        // BF-B7: the hippo.
        HippoContent.register();
        // BF-B6: the elephant.
        ElephantContent.register();
        // BF-B9: the Andean condor.
        CondorContent.register();
        // BF-B10: the marine iguana.
        MarineIguanaContent.register();
        // PF-D1c: the marmot.
        MarmotContent.register();
        // LF2-B1: the giraffe.
        GiraffeContent.register();
        // LF2-B2: the white rhinoceros.
        RhinoContent.register();

        // LF2-B3: the wildebeest.
        WildebeestContent.register();
        LionContent.register();

        // LF2-B5: the ostrich (a runner; stock row only, no spawn-list entry).
        OstrichContent.register();
    }
    /** Called from {@code RealisticWorldgen}'s initializer. */
    public static void registerAttributes() {
        // One line per animal, appended by its behaviour card.
        BisonContent.registerAttributes();

        // BF-B2: the moose's attributes.
        MooseContent.registerAttributes();

        // BF-B3: the snow leopard's attributes.
        SnowLeopardContent.registerAttributes();
        // BF-B4: the grey seal's attributes.
        GreySealContent.registerAttributes();
        // BF-B5: the saiga's attributes.
        SaigaContent.registerAttributes();
        // BF-B8: the crocodile's attributes.
        CrocodileContent.registerAttributes();
        // BF-B7: the hippo's attributes.
        HippoContent.registerAttributes();
        // BF-B6: the elephant's attributes.
        ElephantContent.registerAttributes();
        // BF-B9: the condor's attributes.
        CondorContent.registerAttributes();
        // BF-B10: the marine iguana's attributes.
        MarineIguanaContent.registerAttributes();
        // PF-D1c: the marmot's attributes.
        MarmotContent.registerAttributes();
        // LF2-B1: the giraffe attributes.
        GiraffeContent.registerAttributes();
        // LF2-B2: the white rhinoceros's attributes.
        RhinoContent.registerAttributes();

        // LF2-B3: the wildebeest's attributes (no biome list: the stock row only).
        WildebeestContent.registerAttributes();
        LionContent.registerAttributes();

        // LF2-B5: the ostrich's attributes (no biome list: it has no spawn-list entry).
        OstrichContent.registerAttributes();
    }
    /** Called from {@code RealisticWorldgen}'s initializer, after {@link #registerAttributes()}: the biome lists (Fabric's biome
     *  modification reaches vanilla's biomes at data load, so it belongs to the initializer and has no in-memory form). */
    public static void registerSpawns() {
        // One line per animal, appended by its behaviour card.

        // BF-B2: the moose's biome list.
        MooseContent.registerSpawns();

        // BF-B3: the snow leopard's biome list.
        SnowLeopardContent.registerSpawns();
        // BF-B4: the grey seal's biome list.
        GreySealContent.registerSpawns();
        // BF-B5: the saiga's biome list.
        SaigaContent.registerSpawns();
        // BF-B8: the crocodile's biome list.
        CrocodileContent.registerSpawns();
        // BF-B7: the hippo's biome list.
        HippoContent.registerSpawns();
        // BF-B6: the elephant's biome list.
        ElephantContent.registerSpawns();
        // BF-B9: the condor's biome list.
        CondorContent.registerSpawns();
        // BF-B10: the marine iguana's biome list.
        MarineIguanaContent.registerSpawns();
    }
}
