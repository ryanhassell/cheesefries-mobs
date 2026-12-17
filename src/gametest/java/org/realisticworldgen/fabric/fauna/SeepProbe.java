package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.TagValueInput;
import org.realisticworldgen.fabric.mob.DigSeepGoal;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.NaturalSite;
import org.realisticworldgen.fabric.mob.SiteLedger;

import java.util.TreeMap;

/** Probe real generated ground at the seed 847 survey sites. Supply only the herd and thirst. */
public final class SeepProbe {
    private final Elephant cow;
    private Elephant calf;
    private final long began;
    private final ServerLevel level;
    private int first=-1;
    private boolean dug,cowDrinking,calfDrinking;
    private SiteLedger.Revert seep;

    public SeepProbe(ServerLevel level,int x,int z) {
        this.level=level;
        var planet=MobSpawns.planet(level);
        var fields=DigSeepGoal.fieldsOf(planet);
        var soils=new TreeMap<String,Integer>();
        BlockPos stand=null;
        int possible=0;
        for(int dx=-28;dx<=28;dx++)for(int dz=-28;dz<=28;dz++) {
            int bx=x+dx,bz=z+dz;
            if(!level.hasChunkAt(new BlockPos(bx,100,bz)))continue;
            var p=new BlockPos(bx,level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,bx,bz),bz);
            if(!fields.bed(bx,bz)||!ElephantContent.elephantRangeColumn(planet,bx,bz))continue;
            soils.merge(level.getBlockState(p.below()).getBlock().toString(),1,Integer::sum);
            if(!DigSeepGoal.diggable(level,p,fields)||!NaturalSite.check(level,p.below(),DigSeepGoal.QUOTA).ok())continue;
            possible++;
            for(int dir:new int[]{3,-3}) {
                var q=p.offset(dir,0,0);
                if(!DigSeepGoal.dry(fields,q.getX(),q.getZ())||!ElephantContent.onElephantGround(level,q))continue;
                if(stand==null||q.distSqr(new BlockPos(x,q.getY(),z))<stand.distSqr(new BlockPos(x,stand.getY(),z)))stand=q;
            }
        }
        System.out.println("LIVE_SOIL sites="+possible+" stand="+stand+" "+soils);
        if(stand==null)throw new AssertionError("no dig site");
        cow=ElephantContent.ELEPHANT.create(level,EntitySpawnReason.COMMAND);
        cow.setPos(stand.getX()+.5,stand.getY(),stand.getZ()+.5);
        cow.getRandom().setSeed(429);
        CompoundTag data=new CompoundTag(),needs=new CompoundTag();
        needs.putFloat("Thirst",1);needs.putFloat("Hunger",0);needs.putFloat("Fatigue",0);
        data.put("Mind",needs);
        cow.mind().load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
        if(!level.addFreshEntity(cow))throw new AssertionError("elephant spawn");
        began=level.getGameTime();
    }

    public boolean observe() {
        int age=(int)(level.getGameTime()-began);
        var ledger=SiteLedger.of(level);
        if(first<0&&cow.digTick()>=0) {
            first=age;
            calf=ElephantContent.ELEPHANT.create(level,EntitySpawnReason.COMMAND);
            calf.setAge(-24000);
            calf.setPos(cow.getX()+2,cow.getY()+1,cow.getZ());
            calf.getRandom().setSeed(921);
            CompoundTag data=new CompoundTag(),needs=new CompoundTag();
            needs.putFloat("Thirst",1);needs.putFloat("Hunger",0);needs.putFloat("Fatigue",0);
            data.put("Mind",needs);
            calf.mind().load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
            if(!level.addFreshEntity(calf))throw new AssertionError("calf spawn");
        }
        if(seep==null)for(var r:ledger.reverts())if(r.kind().equals("seep")&&r.at().closerThan(cow.blockPosition(),6)) {
            if(first<0||age-first<40||!DigSeepGoal.sealed(level::getBlockState,r.at())
                    ||!level.getBlockState(r.at()).equals(DigSeepGoal.source())||r.due()-level.getGameTime()<71992)
                throw new AssertionError("seep containment or timing");
            seep=r;
            System.out.println("LIVE_SEEP cut="+age+" start="+first+" original="+r.original()+" hole="+r.at()+" reach="+cow.position().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(r.at())));
        }
        if(cow.digTick()>60)dug=true;
        if(seep!=null) {
            cowDrinking|=cow.work()==Elephant.Work.DRINK;
            calfDrinking|=calf.work()==Elephant.Work.DRINK;
        }
        if(seep!=null&&dug&&cow.mind().thirst()<.1F&&calf.mind().thirst()<.1F) {
            if(!cowDrinking||!calfDrinking)throw new AssertionError("missing drink pose");
            if(cow.nextDig()<began+24000)throw new AssertionError("daily limit");
            ledger.tickDue(level,seep.due()-1);
            if(!level.getBlockState(seep.at()).equals(seep.expected()))throw new AssertionError("early revert");
            ledger.tickDue(level,seep.due());
            if(!level.getBlockState(seep.at()).equals(seep.original()))throw new AssertionError("failed restore");
            if(calf.nextDig()!=cow.nextDig())throw new AssertionError("herd cooldown");
            System.out.println("LIVE_SEEP drank="+age+" calf=true restored=true");
            calf.discard();
            cow.discard();
            return true;
        }
        if(age>900)throw new AssertionError("dig="+first+" seep="+seep+" lead="+cow.leads()+" pos="+cow.position()+" work="+cow.work()+" thirsty="+cow.mind().thirst());
        return false;
    }
}
