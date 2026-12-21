package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Shoal;
import org.realisticworldgen.planet.PlanetModel;

/** Sweep the outside of a shoal, raise the sail, then fold it for a dash through the ball. */
public final class Sailfish extends PelagicFish {
    private static final EntityDataAccessor<Integer> TURN=SynchedEntityData.defineId(Sailfish.class,EntityDataSerializers.INT);
    private int rest,elapsed,side;
    private Shoal school;
    private boolean gathered;
    public float fan,fanO,bank,bankO;
    public Sailfish(EntityType<? extends Sailfish> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return fishAttributes(21);}
    static boolean range(PlanetModel p,int x,int z) {
        return p!=null&&(MobSpawns.coldSeaColumn(p,x,z)||offshore(p,x,z,20));
    }
    static boolean water(LevelAccessor level,BlockPos p) {
        return column(level,p,3,3)&&p.getY()>=level.getSeaLevel()-21;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(TURN,0);
    }
    public int turn() {return entityData.get(TURN);}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.SAILFISH_RIPPLE.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.SAILFISH_KICK.event();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            int target=isInWater()?turn():0;
            fanO=fan;
            bankO=bank;
            fan=Mth.approach(fan,target==0?0:1,.13F);
            bank=Mth.approach(bank,target,.09F);
        }
    }
    private static boolean wild(Herring fish) {
        return fish.isAlive()&&fish.isInWater()&&!fish.isPassenger()&&!fish.isLeashed()
                &&!fish.fromBucket()&&!fish.hasCustomName()&&!SmallFaunaStock.persistent(fish);
    }
    private void search(ServerLevel level) {
        var nearby=level.getEntitiesOfClass(Herring.class,getBoundingBox().inflate(16,9,16),Sailfish::wild);
        nearby.sort(java.util.Comparator.comparingDouble(f->distanceToSqr(f)));
        for(var fish:nearby) {
            var group=fish.realisticWorldgen$shoal();
            if(group!=null&&group.size()>Shoal.END&&!group.over()&&group.fish().stream()
                    .allMatch(m->m instanceof Herring h&&wild(h))) {
                school=group;
                break;
            }
        }
        if(school==null) {
            var free=nearby.stream().filter(f->!f.inShoal()).toList();
            if(free.size()<=Shoal.END)return;
            var lead=free.getFirst();
            var cluster=free.stream().filter(f->f.distanceToSqr(lead)<100).limit(12).toList();
            if(cluster.size()<=Shoal.END)return;
            school=Shoal.adopt(level,cluster,random.nextLong());
            gathered=school!=null;
        }
        side=random.nextBoolean()?1:-1;
        elapsed=0;
    }
    private void breakOff() {
        if(gathered&&school!=null&&!school.over())school.scatter();
        gathered=false;
        school=null;
        rest=280;
        entityData.set(TURN,0);
        steer(getYRot()+side*56);
    }
    /** Bank in while the sail is up, fold before accelerating, then hold one heading
     *  through the school. A blocked swim redirects cruise(), cancelling the fast pass. */
    private boolean pass(Vec3 line,double radius,double lift) {
        if(elapsed<=SailfishPass.DASH) {
            if(!SailfishPass.ready(elapsed,turn(),radius,line.y,school.balled(),horizontalCollision)) return false;
            float aim=bearing(line);
            if(elapsed<SailfishPass.DASH) {
                if(elapsed<=SailfishPass.LAST_BANK) school.hunted(this);
                else entityData.set(TURN,0);
                swim(aim,SailfishPass.speed(elapsed),lift,1.9);
                return true;
            }
            steer(aim);
        }
        float course=cruise();
        if(!SailfishPass.aligned(getYRot(),course,horizontalCollision)) return false;
        swim(course,SailfishPass.speed(elapsed),lift,2.5);
        return true;
    }

    @Override void swimTick(ServerLevel level) {
        if(rest>0)rest--;
        if(disturbed(3)) {
            if(school!=null)breakOff();
            rest=Math.max(rest,50);
        }
        if(school==null&&rest==0&&tickCount%16==0)search(level);
        if(school!=null) {
            Vec3 line=school.centre().subtract(position());
            if(school.over()||school.size()<=Shoal.END||line.lengthSqr()>28*28||++elapsed>SailfishPass.LAST_TICK
                    ||school.fish().stream().anyMatch(m->!(m instanceof Herring h)||!wild(h))) {
                breakOff();
            } else {
                double radius=line.horizontalDistance();
                double lift=Math.clamp(line.y*.12,-.16,.16);
                if(elapsed<=SailfishPass.LAST_SWEEP) {
                    if(radius>SailfishPass.REACH) swim(bearing(line),.28,lift,2);
                    else {
                        if(turn()==0)playSound(BigFaunaCall.SAILFISH_SWEEP.event(),.18F,1.06F);
                        entityData.set(TURN,side);
                        school.hunted(this);
                        float tangent=90+Math.clamp((float)(3.8-radius)*13,-35,35);
                        swim(bearing(line)+side*tangent,.21,lift,1.9);
                    }
                    return;
                }
                if(pass(line,radius,lift)) return;
                breakOff();
            }
        }
        var p=blockPosition();
        swim(cruise(),rest>230?.20:.11,!open(level,p.above(3))?-.08:
                !open(level,p.below(3))?.08:.014*Math.sin(.06*tickCount),2.1);
    }
}
