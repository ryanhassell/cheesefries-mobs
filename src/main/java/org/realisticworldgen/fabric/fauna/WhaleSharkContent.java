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
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobSpawns;

public final class WhaleSharkContent {
    private WhaleSharkContent() {}
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"whale_shark");
    private static final Identifier EGG_ID=ID.withSuffix("_spawn_egg");
    public static final EntityType<WhaleShark> TYPE=EntityType.Builder.of(WhaleShark::new,MobCategory.MISC)
            .sized(1.8F,1.5F).eyeHeight(.78F).clientTrackingRange(10)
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
                        ? WhaleSharkHabitat.reefEdgeColumn(MobSpawns.planet(level),pos.getX(),pos.getZ())&&clearWater(level,pos)
                        : level.getFluidState(pos).is(FluidTags.WATER));
        MoreFaunaRows.bind("whale_shark",TYPE);
    }
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(TYPE,WhaleShark.createAttributes());
    }

    static boolean open(LevelAccessor level,BlockPos p) {
        return level.hasChunkAt(p)&&level.getFluidState(p).is(FluidTags.WATER)
                &&level.getBlockState(p).getCollisionShape(level,p).isEmpty();
    }

    /** Stock samples an arbitrary depth before assigning yaw. Require clearance for every heading
     *  across the top two layers, including the tail behind the pivot. Never load a neighboring chunk. */
    static boolean clearWater(LevelAccessor level,BlockPos p) {
        if(!open(level,p))return false;
        BlockPos top=p;
        while(top.getY()-p.getY()<=60&&open(level,top.above()))top=top.above();
        if(top.getY()-p.getY()>60||!level.getBlockState(top.above()).isAir())return false;
        for(int i=1;i<20;i++)if(!open(level,top.below(i)))return false;
        var at=top.mutable();
        for(int x=-6;x<=6;x++)for(int z=-6;z<=6;z++) {
            if(x*x+z*z>40)continue;
            at.setWithOffset(top,x,0,z);
            if(!open(level,at)||!open(level,at.below())||!level.getBlockState(at.above()).isAir())return false;
        }
        return true;
    }
}
