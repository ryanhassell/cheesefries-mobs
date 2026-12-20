package org.realisticworldgen.fabric.fauna;

import java.util.Comparator;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.realisticworldgen.fabric.mob.MobSpawns;

/** Partners share a world tick so their leaps stay together even when the goals start on different ticks. */
public final class Crane extends ForestBird {
    public static final int FREE=0,BOW=1,TOSS=2,LEAP=3;
    private static final EntityDataAccessor<Integer> STEP=SynchedEntityData.defineId(Crane.class,EntityDataSerializers.INT);
    private Crane partner;
    private long startAt,restUntil;
    public float bow,bowO,lift,liftO;
    public Crane(EntityType<? extends Crane> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return birdAttributes(15,.21);}
    static boolean bank(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null||!MobSpawns.freshMarginColumn(planet,pos.getX(),pos.getZ())
                ||!level.getBlockState(pos).isAir()||!level.getBlockState(pos.below()).isSolid())return false;
        for(var p:BlockPos.withinManhattan(pos.below(),7))
            if(Math.abs(p.getY()-pos.getY())<=2&&PoolLife.water(level,p)&&level.getBlockState(p.above()).isAir())return true;
        return false;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STEP,FREE);
    }
    public int step() {return entityData.get(STEP);}
    @Override SoundEvent alarm() {return BigFaunaCall.RED_CROWNED_CRANE_ALARM.event();}
    @Override protected SoundEvent getAmbientSound() {return step()==FREE?BigFaunaCall.RED_CROWNED_CRANE_BUGLE.event():null;}
    @Override Goal displayGoal() {return new Dance();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            bowO=bow;
            liftO=lift;
            bow=Mth.approach(bow,step()==BOW?1:0,step()==TOSS?.36F:.105F);
            lift=Mth.approach(lift,step()==LEAP?1:0,.18F);
        }
    }
    private boolean available() {
        return isAlive()&&!isLeashed()&&!isPassenger()&&!isNoAi()&&!isInWater()&&!flyingAway()
                &&hurtTime==0&&level().getGameTime()>=restUntil;
    }
    private boolean room() {
        return level().noCollision(this,getBoundingBox().expandTowards(0,2.4,0));
    }
    private final class Dance extends Goal {
        private int next;
        private Crane chosen;
        Dance() {setFlags(EnumSet.of(Flag.LOOK,Flag.MOVE,Flag.JUMP));}
        private boolean candidate(Crane other) {
            return other!=null&&other!=Crane.this&&other.partner==null&&other.level()==level()
                    &&other.available()&&other.onGround()&&distanceToSqr(other)<64&&other.room()&&hasLineOfSight(other);
        }
        @Override public boolean canUse() {
            chosen=null;
            if(!available()||!onGround())return false;
            if(partner!=null) {
                if(canContinueToUse())return true;
                stop();
                return false;
            }
            if(tickCount<next)return false;
            next=tickCount+25;
            chosen=level().getEntitiesOfClass(Crane.class,getBoundingBox().inflate(8,1,8),this::candidate).stream()
                    .min(Comparator.comparingDouble(c->distanceToSqr(c))).orElse(null);
            return chosen!=null&&room();
        }
        @Override public void start() {
            if(partner==null) {
                // An invitation can be withdrawn or the candidate can pair elsewhere before this start.
                if(!available()||!onGround()||!candidate(chosen)||!room())return;
                partner=chosen;
                partner.partner=Crane.this;
                partner.startAt=startAt=level().getGameTime()+9;
                partner.navigation.stop();
            }
            navigation.stop();
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return partner!=null&&partner.partner==Crane.this&&available()&&partner.available()
                    &&level()==partner.level()&&distanceToSqr(partner)<81&&hasLineOfSight(partner)
                    &&level().getGameTime()-startAt<104;
        }
        @Override public void stop() {
            if(partner!=null&&partner.partner==Crane.this) {
                partner.partner=null;
                partner.restUntil=level().getGameTime()+430;
                partner.entityData.set(STEP,FREE);
            }
            chosen=partner=null;
            restUntil=level().getGameTime()+430;
            navigation.stop();
            entityData.set(STEP,FREE);
        }
        @Override public void tick() {
            if(!canContinueToUse())return;
            var delta=partner.position().subtract(position());
            face(delta);
            int age=(int)(level().getGameTime()-startAt);
            if(age<0)return;
            if(age<16&&delta.horizontalDistanceSqr()>13) {
                if(age%5==0)navigation.moveTo(partner,.92);
                return;
            }
            navigation.stop();
            int beat=(age-16)%44;
            if(beat<0)return;
            entityData.set(STEP,beat<16?BOW:beat<22?TOSS:beat<36?LEAP:FREE);
            if(beat==19&&level() instanceof ServerLevel server) {
                var p=position().add(delta.multiply(1,0,1).normalize().scale(.82));
                var grass=new ItemParticleOption(ParticleTypes.ITEM,Items.SHORT_GRASS);
                for(int i=0;i<5;i++)server.sendParticles(grass,p.x,getY()+1.18,p.z,0,
                        random.nextDouble()*.1-.05,.25+random.nextDouble()*.1,random.nextDouble()*.1-.05,1);
            }
            if(beat==22&&onGround()&&room()) {
                setDeltaMovement(0,.55,0);
                if(getId()<partner.getId())playSound(BigFaunaCall.RED_CROWNED_CRANE_DUET.event(),.23F,1);
            }
        }
    }
}
