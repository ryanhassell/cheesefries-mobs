package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.Level;
import org.realisticworldgen.fabric.mob.Trees;

/** One individual drums at a tree. Separated group members answer and close the gap. */
public final class Chimpanzee extends PathfinderMob implements SmallFauna {
    private static final EntityDataAccessor<Byte> DISPLAY=SynchedEntityData.defineId(Chimpanzee.class,EntityDataSerializers.BYTE);
    private boolean stocked;
    private int nextSolo,nextReply;
    private Chimpanzee caller;
    public float rise,riseO;
    public int rhythm;

    public Chimpanzee(EntityType<? extends Chimpanzee> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,22).add(Attributes.MOVEMENT_SPEED,.28);
    }
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean value) {stocked=value;}
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this))super.checkDespawn();}
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(DISPLAY,(byte)0);
    }
    private void show(int display) {entityData.set(DISPLAY,(byte)display);}
    public boolean drumming() {return entityData.get(DISPLAY)==1;}
    public boolean answering() {return entityData.get(DISPLAY)==2;}
    @Override protected float getSoundVolume() {return .29F;}
    @Override public int getAmbientSoundInterval() {return 470;}
    @Override protected SoundEvent getAmbientSound() {
        return drumming()||answering()?null:BigFaunaCall.CHIMPANZEE_CHATTER.event();
    }
    @Override protected SoundEvent getHurtSound(DamageSource source) {
        return BigFaunaCall.CHIMPANZEE_SHRIEK.event();
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.39));
        goalSelector.addGoal(2,new Answer());
        goalSelector.addGoal(3,new Drum());
        goalSelector.addGoal(4,new WaterAvoidingRandomStrollGoal(this,.92,95));
        goalSelector.addGoal(5,new RandomLookAroundGoal(this));
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            riseO=rise;
            rise=Mth.approach(rise,drumming()||answering()?1:0,.14F);
            rhythm=drumming()?rhythm+1:0;
        }
    }
    private boolean ready() {
        return level() instanceof ServerLevel server&&!SmallFaunaStock.Rules.night(server.getDefaultClockTime())
                &&hurtTime==0&&!isInWater()&&onGround();
    }
    private final class Drum extends Goal {
        private BlockPos trunk,stance;
        private int until,elapsed;
        Drum() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean canUse() {
            if(tickCount<12||tickCount<nextSolo||!ready())return false;
            nextSolo=tickCount+100+random.nextInt(100);
            var from=blockPosition();
            var tree=Trees.trunkNear(level(),from,6,1);
            if(tree==null)return false;
            trunk=new BlockPos(tree.getX(),from.getY(),tree.getZ());
            if(!wood())return false;
            double nearest=65;
            stance=null;
            for(var side:Direction.Plane.HORIZONTAL) {
                var p=trunk.relative(side);
                if(!level().hasChunkAt(p)||!level().getBlockState(p).isAir()||!level().getBlockState(p.above()).isAir()
                        ||!level().getBlockState(p.below()).isFaceSturdy(level(),p.below(),Direction.UP))continue;
                double distance=from.distSqr(p);
                if(distance<nearest) {nearest=distance;stance=p;}
            }
            return stance!=null;
        }
        private boolean wood() {
            return level().hasChunkAt(trunk)&&Trees.barkAt(level(),trunk)&&Trees.barkAt(level(),trunk.above());
        }
        @Override public void start() {
            elapsed=0;
            until=tickCount+105;
            getNavigation().moveTo(stance.getX()+.5,stance.getY(),stance.getZ()+.5,.9);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return tickCount<until&&elapsed<51&&wood()&&hurtTime==0&&!isInWater()&&caller==null
                    &&(!drumming()||atRoot());
        }
        private boolean atRoot() {
            return distanceToSqr(stance.getX()+.5,stance.getY(),stance.getZ()+.5)<.28;
        }
        @Override public void tick() {
            if(!atRoot()||!onGround())return;
            getNavigation().stop();
            float yaw=(float)(Mth.atan2(trunk.getZ()+.5-getZ(),trunk.getX()+.5-getX())*Mth.RAD_TO_DEG)-90;
            setYRot(yaw);
            yBodyRot=yHeadRot=yaw;
            if(++elapsed==1) {
                show(1);
                until=tickCount+54;
                for(var peer:level().getEntitiesOfClass(Chimpanzee.class,getBoundingBox().inflate(18))) {
                    if(peer==Chimpanzee.this||peer.drumming()||peer.caller!=null)continue;
                    peer.nextSolo=peer.tickCount+640+random.nextInt(460);
                    if(peer.distanceToSqr(Chimpanzee.this)>14) {
                        peer.caller=Chimpanzee.this;
                        peer.nextReply=peer.tickCount+23+random.nextInt(14);
                    }
                }
            }
            int strike=DrumPattern.stroke(elapsed);
            if(strike!=0)playSound(BigFaunaCall.CHIMPANZEE_TREE.event(),.44F,strike<0?1.12F:.95F);
        }
        @Override public void stop() {
            getNavigation().stop();
            if(drumming()) {
                show(0);
                nextSolo=tickCount+1050+random.nextInt(630);
            }
        }
    }
    private final class Answer extends Goal {
        private int end,call;
        Answer() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private boolean nearby() {
            return caller!=null&&caller.isAlive()&&caller.level()==level()&&distanceToSqr(caller)<484;
        }
        @Override public boolean canUse() {
            if(!nearby()||tickCount>nextReply+80) {caller=null;return false;}
            return tickCount>=nextReply&&ready();
        }
        @Override public void start() {
            getNavigation().stop();
            call=tickCount+22;
            end=tickCount+130;
            show(2);
            playSound(BigFaunaCall.CHIMPANZEE_PANT.event(),.33F,.94F+random.nextFloat()*.14F);
        }
        @Override public boolean canContinueToUse() {
            return nearby()&&tickCount<end&&(tickCount<call||distanceToSqr(caller)>8);
        }
        @Override public void tick() {
            getLookControl().setLookAt(caller,40,24);
            if(tickCount>=call) {
                show(0);
                if(getNavigation().isDone()||tickCount%16==0)getNavigation().moveTo(caller,1.1);
            }
        }
        @Override public void stop() {
            getNavigation().stop();
            show(0);
            caller=null;
        }
    }
}
