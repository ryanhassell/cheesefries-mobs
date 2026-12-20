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
import org.realisticworldgen.planet.PlanetModel;

public final class MantaRayContent {
    private MantaRayContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** 1.4 by .4 (the wings reach out of it), MISC like every stocked animal: the stock puts it down and it despawns behind a player. */
    public static final EntityType<MantaRay> MANTA_RAY=EntityType.Builder.of(MantaRay::new,MobCategory.MISC)
            .sized(MantaRay.WIDE,MantaRay.TALL).eyeHeight(MantaRay.EYES).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("manta_ray")));
    public static final Item MANTA_RAY_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("manta_ray_spawn_egg"))).spawns(MANTA_RAY).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    // ---------------------------------------------------------------- the column rule

    /** Ocean 4 to 30 deep (the manta's own bounds), a bay 3 deep or more, a reef within the ring. */
    public static final int MANTA_LEAST=4,MANTA_MOST=30,RING=16,BAY_LEAST=3;
    /** The eight points of the ring at {@link #RING}: the compass points and the diagonals (11 + 11 is 16 on the diagonal). */
    public static final int[][] RING_POINTS={{16,0},{-16,0},{0,16},{0,-16},{11,11},{11,-11},{-11,11},{-11,-11}};

    /** The field the rule reads, so a test hands it a fake: depth of water over the bed (0 or less on land), the thermal value, whether the
     *  column is a reef or a kelp forest ({@code MobSpawns.reefKelpColumn}) and whether it is a bay with water {@link #BAY_LEAST} deep
     *  ({@code MobSpawns.bioBayColumn}). */
    public interface Field {
        double depth(int x,int z);
        double thermal(int x,int z);
        boolean reefKelp(int x,int z);
        boolean bay(int x,int z);
    }
    /** The rule, pure: a bioluminescent bay 3 deep or more; or open ocean 4 to 30 deep, warm enough for coral (thermal at or over the
     *  reef bar), with a reef at this column or at one of the eight points {@link #RING} away (the drop-off just off the reef). */
    public static boolean warmReef(Field f,int x,int z) {
        if(f.bay(x,z)&&f.depth(x,z)>=BAY_LEAST) return true;
        double depth=f.depth(x,z);
        if(depth<MANTA_LEAST||depth>MANTA_MOST) return false;
        if(f.thermal(x,z)<MobSpawns.REEF_WARMEST_BAR) return false;
        if(f.reefKelp(x,z)) return true;
        for(int[] o:RING_POINTS) if(f.reefKelp(x+o[0],z+o[1])) return true;
        return false;
    }
    /** The rule on the planet model. Registered as the stock row's domain. */
    public static boolean warmReefColumn(PlanetModel planet,int blockX,int blockZ) {
        return warmReef(new Field() {
            @Override public double depth(int x,int z) {return planet.config.seaLevel()-planet.column(x,z).height();}
            @Override public double thermal(int x,int z) {return MobSpawns.thermal(planet,x,z);}
            @Override public boolean reefKelp(int x,int z) {return MobSpawns.reefKelpColumn(planet,x,z);}
            @Override public boolean bay(int x,int z) {return MobSpawns.bioBayColumn(planet,x,z);}
        },blockX,blockZ);
    }

    private static boolean water(LevelAccessor level,BlockPos pos) {return level.getFluidState(pos).is(FluidTags.WATER);}
    /** The block half: water at the spot and two cells above it (the 1.4-wide body and the krill's 2 by 1 box), at least 4 deep; and
     *  either a bioluminescent bay, or the water cell over the bed (a walk down of at most 30) is a coral reef ({@code MobSpawns.inReefKelp})
     *  in a warm column. */
    public static boolean inWarmReef(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null||!water(level,pos)||!water(level,pos.above())||!water(level,pos.above(2))) return false;
        if(MobSpawns.inBioBay(level,pos)) return true;
        if(MobSpawns.waterDepth(level,pos,MANTA_LEAST)<MANTA_LEAST) return false;
        if(MobSpawns.thermal(planet,pos.getX(),pos.getZ())<MobSpawns.REEF_WARMEST_BAR) return false;
        var bed=pos.mutable();
        for(int i=0;i<30&&water(level,bed.below());i++) bed.move(0,-1,0);
        return MobSpawns.inReefKelp(level,bed.immutable());
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@link MoreFaunaContent#register()}. Idempotent: a test that boots the registries and registers again must not hit the
     *  frozen registry. */
    static void register() {
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("manta_ray"))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("manta_ray"),MANTA_RAY);
        Registry.register(BuiltInRegistries.ITEM,id("manta_ray_spawn_egg"),MANTA_RAY_SPAWN_EGG);
        // The egg is in the creative tab only once the manta is live (an install card lists it).
        if(MoreFaunaContent.live("manta_ray"))
            CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(MANTA_RAY_SPAWN_EGG));
        // Placed in water by the stock; an egg or a command may put it in any water.
        SpawnPlacements.register(MANTA_RAY,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,MantaRay::checkSpawnRules);
        // Its stock row and the krill swarm's reef row, live or dark (a dark row is simply not in the stock table).
        MoreFaunaRows.bind("manta_ray",MANTA_RAY);
        MoreFaunaRows.bind("krill_swarm",KrillContent.KRILL_SWARM);
    }
    /** Called from {@link MoreFaunaContent#registerAttributes()}. */
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(MANTA_RAY,MantaRay.createAttributes());
    }
    /** Called from {@link MoreFaunaContent#registerSpawns()}: nothing. The manta adds no biome spawn (the stock places it, gated on
     *  {@link MoreFaunaContent#live(String)} through its row); the hook is here so every B card has its three calls. */
    static void registerSpawns() {
        // no BiomeModifications.addSpawn: see the class comment
    }
}
