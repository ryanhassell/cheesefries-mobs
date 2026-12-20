package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.LevelAccessor;
import org.realisticworldgen.planet.PlanetModel;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobSpawns;

public final class GardenEelContent {
    private GardenEelContent() {}
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"spotted_garden_eel");
    private static final Identifier EGG_ID=ID.withSuffix("_spawn_egg");
    public static final EntityType<GardenEel> TYPE=EntityType.Builder.of(GardenEel::new,MobCategory.MISC)
            .sized(.3F,.8F).eyeHeight(.72F).clientTrackingRange(5)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,ID));
    public static final Item EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,EGG_ID)).spawns(TYPE).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    static void register() {
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(ID))return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,ID,TYPE);
        Registry.register(BuiltInRegistries.ITEM,EGG_ID,EGG);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(EGG));
        SpawnPlacements.register(TYPE,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,
                (type,level,reason,pos,rng)->reason==EntitySpawnReason.NATURAL
                        ? warm(MobSpawns.planet(level),pos.getX(),pos.getZ())&&onSand(level,pos)
                        : level.getFluidState(pos).is(FluidTags.WATER));
        MoreFaunaRows.bind("spotted_garden_eel",TYPE);
    }
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(TYPE,GardenEel.createAttributes());
    }

    static boolean warm(PlanetModel planet,int x,int z) {
        return planet!=null&&MobSpawns.reefKelpColumn(planet,x,z)
                &&MobSpawns.thermal(planet,x,z)>=MobSpawns.REEF_WARMEST_BAR;
    }
    static boolean onSand(LevelAccessor level,BlockPos p) {
        if(!GardenEel.burrow(level,p))return false;
        for(int y=1;y<4;y++) {
            var next=p.above(y);
            if(!level.getFluidState(next).is(FluidTags.WATER)
                    ||!level.getBlockState(next).getCollisionShape(level,next).isEmpty())return false;
        }
        return level.getEntitiesOfClass(GardenEel.class,new net.minecraft.world.phys.AABB(p)).isEmpty();
    }
}
