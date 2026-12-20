package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Trees;
import org.realisticworldgen.fabric.mob.WildlifeGround;
import org.realisticworldgen.planet.PlanetModel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.server.level.WorldGenRegion;

public final class RingTailedLemurContent {
    private RingTailedLemurContent() {}
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"ring_tailed_lemur");
    private static final Identifier EGG_ID=ID.withSuffix("_spawn_egg");
    public static final EntityType<RingTailedLemur> TYPE=EntityType.Builder.of(RingTailedLemur::new,MobCategory.MISC)
            .sized(.62F,.94F).eyeHeight(.72F).clientTrackingRange(5)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,ID));
    public static final Item EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,EGG_ID)).spawns(TYPE).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    static void register() {
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(ID))return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,ID,TYPE);
        Registry.register(BuiltInRegistries.ITEM,EGG_ID,EGG);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(EGG));
        SpawnPlacements.register(TYPE,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (type,level,reason,pos,rng)->reason==EntitySpawnReason.NATURAL
                        ? MobSpawns.planet(level)!=null&&range(MobSpawns.planet(level),pos.getX(),pos.getZ())&&shelter(level,pos)
                        : level.getBlockState(pos).isAir());
        MoreFaunaRows.bind("ring_tailed_lemur",TYPE);
    }
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(TYPE,RingTailedLemur.createAttributes());
    }

    static boolean range(PlanetModel planet,int x,int z) {
        return MobSpawns.hotSavannaColumn(planet,x,z)||MobSpawns.galleryColumn(planet,x,z);
    }
    static boolean shelter(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        return planet!=null&&range(planet,pos.getX(),pos.getZ())&&MobSpawns.freeCell(level,pos)
                &&WildlifeGround.dirtOrGrass(level.getBlockState(pos.below()))
                &&Trees.trunkNear(level,pos,8,2,level instanceof WorldGenRegion)!=null;
    }
}
