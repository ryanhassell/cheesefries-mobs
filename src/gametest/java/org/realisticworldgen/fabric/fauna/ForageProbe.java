package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.MoundFinder;

/** An adult on the outskirts of a real colony in Small 847. No mound,
 * food, waypoints or navigation instructions are supplied to the animal. */
public final class ForageProbe {
    private final GiantAnteater animal;
    private final BlockPos start;
    private int last;

    public ForageProbe(ServerLevel level,int x,int z) {
        var planet=MobSpawns.planet(level);
        if(!MobSpawns.anteaterColumn(planet,x,z))throw new AssertionError("Outside anteater range");
        start=new BlockPos(x,level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z),z);
        var type=BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("realistic_worldgen:giant_anteater"));
        animal=(GiantAnteater)type.create(level,EntitySpawnReason.COMMAND);
        animal.setPos(x+.5,start.getY(),z+.5);
        animal.setPersistenceRequired();
        animal.getRandom().setSeed(847);
        if(!level.addFreshEntity(animal))throw new AssertionError("No anteater");
        System.out.println("LIVE_FORAGE start="+start);
    }

    public String observerCommand() {
        return "execute at "+animal.getUUID()+" run tp @a ~ ~8 ~";
    }

    // Survey only after the animal feeds. A prior census would warm the terrain cache.
    private double checkDistance() {
        var planet=MobSpawns.planet((ServerLevel)animal.level());
        int x=start.getX(),z=start.getZ();
        int range=MoundFinder.SEARCH;
        double nearest=Double.POSITIVE_INFINITY;
        for(var mound:planet.termiteMounds().near(x-256,z-256,x+256,z+256))
            nearest=Math.min(nearest,Math.hypot(mound.x()-x-.5,mound.z()-z-.5));
        if(nearest<=range||!Double.isFinite(nearest))throw new AssertionError("Expected remote mound, got "+nearest);
        return nearest;
    }

    public boolean observe() {
        if(animal.tickCount-last>=100) {
            last=animal.tickCount;
            System.out.println("LIVE_FORAGE ticks="+last+" pos="+animal.position()+" hungry="+animal.hungry());
        }
        if(!animal.isAlive()||animal.tickCount>3200)throw new AssertionError("Anteater never reached food "+animal.position());
        if(animal.sips()==0)return false;
        System.out.println("LIVE_FORAGE fed="+animal.sips()+" nearest="+checkDistance()+" ticks="+animal.tickCount+" pos="+animal.position());
        animal.discard();
        return true;
    }
}
