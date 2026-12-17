package org.realisticworldgen.fabric.fauna;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;

import java.util.ArrayList;
import java.util.EnumSet;

/** A controlled 12-block channel in the rendered test world. Only the channel
 * coordinates are supplied. The actual AI drives the animals to the other side. */
public final class CrossingProbe {
    private final ArrayList<Wildebeest> herd=new ArrayList<>();
    private final ArrayList<EnumSet<Wildebeest.Work>> work=new ArrayList<>();
    private final int far;
    private final long start;
    private final ServerLevel level;
    private int landed;

    public CrossingProbe(ServerLevel level,int x,int y,int z) {
        this.level=level;
        start=level.getGameTime();
        far=x+6;
        for(int i=0;i<5;i++) {
            var animal=WildebeestContent.WILDEBEEST.create(level,EntitySpawnReason.COMMAND);
            if(animal==null) throw new AssertionError();
            animal.setPos(x-10.5,y,z+.5+2*i-4);
            animal.setPersistenceRequired();
            animal.getRandom().setSeed(847+i);
            if(!level.addFreshEntity(animal)) throw new AssertionError("spawn");
            herd.add(animal);
            work.add(EnumSet.noneOf(Wildebeest.Work.class));
        }
        var reach=WildebeestCrossingGoal.find(x-11,z,x+10,z,(a,b)->a>=x-6&&a<far);
        if(!herd.getFirst().crossing.invite(level,reach)) throw new AssertionError("no crossing");
    }

    public boolean observe() {
        long elapsed=level.getGameTime()-start;
        for(int i=0;i<herd.size();i++) {
            var animal=herd.get(i);
            var seen=work.get(i);
            if(seen.add(animal.work())) System.out.println("LIVE_WILDEBEEST "+i+" "+elapsed+" "+animal.work()+" "+animal.position());
            if(animal.getX()>=far&&!animal.isInWater()&&animal.onGround()&&animal.work()==Wildebeest.Work.BOLT
                    &&seen.containsAll(EnumSet.of(Wildebeest.Work.MILL,Wildebeest.Work.PLUNGE,Wildebeest.Work.SWIM)))
                landed|=1<<i;
        }
        if(landed==(1<<herd.size())-1) {
            for(var animal:herd) animal.discard();
            System.out.println("LIVE_CROSSING "+herd.size()+" crossed in "+elapsed+" ticks");
            return true;
        }
        if(elapsed>700) throw new AssertionError("crossing "+work+" arrived="+landed+" positions="+herd.stream().map(a->a.position().toString()).toList());
        return false;
    }
}
