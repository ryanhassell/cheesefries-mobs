package org.realisticworldgen.fabric.volcanic;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** VOLCANIC-UNDERWORLD VU-M1 and VU-M2. The two undead of the heat under the volcanoes: the {@link Smoldered}, a zombie
 *  variant, and the {@link Embered}, a skeleton variant. Both fire-immune, both vanilla models through vanilla's own
 *  renderers (the client classes are in {@code client/volcanic}).
 *
 *  Spawn rules (the placement predicate, the volcanic darkness, the biome lists) are VU-S1's, in {@link VolcanicUndeadSpawns};
 *  this class only calls them. No spawn eggs (no new art). */
public final class VolcanicUndeadContent {
    private VolcanicUndeadContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** A zombie's box (.6 by 1.95), tracked as far as vanilla tracks one. */
    public static final EntityType<Smoldered> SMOLDERED=EntityType.Builder.of(Smoldered::new,MobCategory.MONSTER)
            .sized(.6F,1.95F).eyeHeight(1.74F).passengerAttachments(2.0125F).ridingOffset(-.7F).fireImmune()
            .clientTrackingRange(8).build(ResourceKey.create(Registries.ENTITY_TYPE,id("smoldered")));
    /** A skeleton's box (.6 by 1.99). */
    public static final EntityType<Embered> EMBERED=EntityType.Builder.of(Embered::new,MobCategory.MONSTER)
            .sized(.6F,1.99F).eyeHeight(1.74F).ridingOffset(-.7F).fireImmune()
            .clientTrackingRange(8).build(ResourceKey.create(Registries.ENTITY_TYPE,id("embered")));

    // The voices are events of ours whose sounds.json entries list vanilla's own files (no new audio).
    public static final SoundEvent SMOLDERED_AMBIENT=event("entity.smoldered.ambient");
    public static final SoundEvent SMOLDERED_HURT=event("entity.smoldered.hurt");
    public static final SoundEvent SMOLDERED_DEATH=event("entity.smoldered.death");
    public static final SoundEvent SMOLDERED_STEP=event("entity.smoldered.step");
    public static final SoundEvent EMBERED_AMBIENT=event("entity.embered.ambient");
    public static final SoundEvent EMBERED_HURT=event("entity.embered.hurt");
    public static final SoundEvent EMBERED_DEATH=event("entity.embered.death");
    public static final SoundEvent EMBERED_STEP=event("entity.embered.step");

    private static SoundEvent event(String path) {return SoundEvent.createVariableRangeEvent(id(path));}

    /** Called from WorldgenContent.register so the in-memory tests, which have no mixins, register the same way the game does. */
    public static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("smoldered"),SMOLDERED);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("embered"),EMBERED);
        for(var sound:new SoundEvent[] {SMOLDERED_AMBIENT,SMOLDERED_HURT,SMOLDERED_DEATH,SMOLDERED_STEP,
                EMBERED_AMBIENT,EMBERED_HURT,EMBERED_DEATH,EMBERED_STEP})
            Registry.register(BuiltInRegistries.SOUND_EVENT,sound.location(),sound);
        VolcanicUndeadSpawns.registerPlacements();
    }

    /** From the mod initializer. */
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(SMOLDERED,Smoldered.createAttributes());
        FabricDefaultAttributeRegistry.register(EMBERED,Embered.createAttributes());
    }
}
