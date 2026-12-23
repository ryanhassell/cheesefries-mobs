package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;

public final class FrostlingContent {
    private FrostlingContent() {}
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"frostling");
    private static final Identifier EGG_ID=ID.withSuffix("_spawn_egg");
    public static final EntityType<Frostling> TYPE=EntityType.Builder.of(Frostling::new,MobCategory.MISC)
            .sized(.57F,.55F).eyeHeight(.28F).clientTrackingRange(5)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,ID));
    public static final Item EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,EGG_ID)).spawns(TYPE).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    static void register() {
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(ID))return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,ID,TYPE);
        Registry.register(BuiltInRegistries.ITEM,EGG_ID,EGG);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(EGG));
        SpawnPlacements.register(TYPE,SnowCountry.GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (type,level,reason,pos,rng)->reason==EntitySpawnReason.NATURAL||reason==EntitySpawnReason.CHUNK_GENERATION
                        ? SnowCountry.natural("frostling",level,pos)
                        : level.getBlockState(pos).isAir());
        MoreFaunaRows.bind("frostling",TYPE);
    }
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(TYPE,Frostling.createAttributes());
    }
}
