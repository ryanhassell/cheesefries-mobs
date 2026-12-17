package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** SMALL FAUNA (SF-3). The flat sprites' entity types. The earthworm's type is SF-17's; the lizard tail is here because
 *  it is part of the shared sprite. Both are sized as pictures (a pick box a few texels high), tracked to 32 blocks, update
 *  every 100 ticks, and never saved or summoned. */
public final class FlatSpriteContent {
    private FlatSpriteContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    public static final EntityType<LizardTail> LIZARD_TAIL=EntityType.Builder.<LizardTail>of(LizardTail::new,MobCategory.MISC)
            .sized(.35F,.05F).clientTrackingRange(2).updateInterval(100).noSave().noSummon()
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("lizard_tail")));

    /** SF2-5. A burrow mouth decal: a hole on a bank face or the ground, bound to its owner. */
    public static final EntityType<BurrowMouth> BURROW_MOUTH=EntityType.Builder.<BurrowMouth>of(BurrowMouth::new,MobCategory.MISC)
            .sized(.5F,.05F).clientTrackingRange(2).updateInterval(100).noSave().noSummon()
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("burrow_mouth")));

    /** Called from {@code WorldgenContent}, so the in-memory tests see the types too. */
    public static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("lizard_tail"),LIZARD_TAIL);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("burrow_mouth"),BURROW_MOUTH);
    }
}
