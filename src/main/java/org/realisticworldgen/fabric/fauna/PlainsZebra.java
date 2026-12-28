package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A protective turn presents the hind hooves. The stamp is a warning and does no damage. */
public final class PlainsZebra extends SavannaGrazer implements ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;
    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }
    @Override public void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput in) {
        freshCoat=false;
        super.readAdditionalSaveData(in);
    }

    private static final EntityDataAccessor<Byte> POSE=SynchedEntityData.defineId(PlainsZebra.class,EntityDataSerializers.BYTE);
    private int nextAlarm;
    private Graze grazeGoal;
    public float guard,guardO,graze,grazeO;
    public int stamp;

    public PlainsZebra(EntityType<? extends PlainsZebra> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return createAnimalAttributes().add(Attributes.MAX_HEALTH,26).add(Attributes.MOVEMENT_SPEED,.285);
    }
    @Override public float getAgeScale() {return isBaby()?.62F:1F;}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(POSE,(byte)0);
    }
    public boolean guarding() {return entityData.get(POSE)==1;}
    public boolean sheltering() {return entityData.get(POSE)==2;}
    public boolean grazing() {return entityData.get(POSE)==3;}
    @Override protected SoundEvent getAmbientSound() {return guarding()?null:BigFaunaCall.PLAINS_ZEBRA_BARK.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.PLAINS_ZEBRA_BRAY.event();}
    @Override protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(2,new Protect());
        goalSelector.addGoal(6,grazeGoal=new Graze());
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            guardO=guard;
            grazeO=graze;
            guard=Mth.approach(guard,guarding()?1:0,.12F);
            graze=Mth.approach(graze,grazing()?1:0,.073F);
            stamp=guarding()?stamp+1:0;
        }
    }
    private final class Protect extends Goal {
        private int check;
        private double x,z,fromX,fromZ;
        Protect() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private boolean gather() {
            if(isInWater()||isPassenger())return false;
            var danger=danger(10);
            if(danger==null)return false;
            double sx=0,sz=0;
            int adults=0,foals=0;
            for(var zebra:level().getEntitiesOfClass(PlainsZebra.class,getBoundingBox().inflate(13,4,13))) {
                if(!zebra.isAlive())continue;
                if(zebra.isBaby())foals++;
                else {adults++;sx+=zebra.getX();sz+=zebra.getZ();}
            }
            if(adults==0||foals==0)return false;
            x=sx/adults;
            z=sz/adults;
            fromX=danger.getX();
            fromZ=danger.getZ();
            return true;
        }
        @Override public boolean canUse() {
            if(tickCount<check)return false;
            check=tickCount+8;
            return gather();
        }
        @Override public boolean canContinueToUse() {
            if(isBaby()!=sheltering()||isInWater())return false;
            if(tickCount<check)return true;
            check=tickCount+8;
            if(!gather())return false;
            if(isBaby())closeRanks();
            return true;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            getNavigation().stop();
            entityData.set(POSE,(byte)(isBaby()?2:1));
            if(isBaby())closeRanks();
            else if(tickCount>=nextAlarm) {
                nextAlarm=tickCount+170;
                playSound(BigFaunaCall.PLAINS_ZEBRA_SNORT.event(),.23F,getVoicePitch());
            }
        }
        private void closeRanks() {
            if(distanceToSqr(x,getY(),z)>1.25)getNavigation().moveTo(x,getY(),z,1.32);
            else getNavigation().stop();
        }
        @Override public void tick() {
            if(isBaby())return;
            float away=(float)(Mth.atan2(getZ()-fromZ,getX()-fromX)*180/Math.PI)-90;
            setYRot(Mth.approachDegrees(getYRot(),away,17));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
        }
        @Override public void stop() {
            getNavigation().stop();
            entityData.set(POSE,(byte)0);
        }
    }
    /** One invitation per adult grazing bout. No inherited parent ID or extra meal. */
    record Lesson(UUID adult,long began) {
        static final int WAIT=14,LATEST=19,DURATION=30,COOLDOWN=1200;
        boolean ready(long now) {return now>=began+WAIT&&now<=began+LATEST;}
        boolean sameBout(long start,long now) {return start==began&&now>=began+WAIT&&now<began+LATEST+DURATION;}
        static boolean near(Vec3 adult,Vec3 foal) {
            double gap=adult.distanceToSqr(foal);
            // Even face to face, leave space for both muzzles. At three
            // blocks the ordinary follow-parent goal can take over.
            return Math.abs(adult.y-foal.y)<.25&&gap>=2.25*2.25&&gap<3*3;
        }
        static boolean clear(Vec3 feet,float yaw,Predicate<BlockPos> turf,Predicate<BlockPos> open) {
            if(Math.abs(feet.y-Math.rint(feet.y))>.002)return false;
            double angle=Math.toRadians(yaw);
            Vec3 facing=new Vec3(-Math.sin(angle),0,Math.cos(angle));
            if(!turf.test(BlockPos.containing(feet.add(facing.scale(.61)).add(0,-.1,0))))return false;
            // A foal turning its head as it lowers can sweep .45 blocks to
            // either side, even though the resting muzzle is much narrower.
            var sweep=new AABB(feet.add(0,.01,0),feet.add(facing).add(0,1.15,0)).inflate(.47,0,.47);
            for(var p:BlockPos.betweenClosed(BlockPos.containing(sweep.minX,sweep.minY,sweep.minZ),
                    BlockPos.containing(sweep.maxX,sweep.maxY,sweep.maxZ)))
                if(!open.test(p))return false;
            return true;
        }
    }

    private boolean settled() {
        return isAlive()&&!isNoAi()&&onGround()&&!isInWater()&&!isInLava()&&!isOnFire()&&hurtTime==0
                &&!isInLove()&&!isPassenger()&&!isVehicle()&&!isLeashed()&&!guarding()&&!sheltering()
                &&getNavigation().isDone()&&getDeltaMovement().horizontalDistanceSqr()<.0004;
    }

    // Grass blocks are separate from the dirt tag in 26.4.1.
    private static boolean grazingGround(BlockState ground) {
        return ground.is(Blocks.GRASS_BLOCK)||ground.is(BlockTags.DIRT);
    }

    /** Check the ground under the foal's lips, not just the block under its feet. */
    private boolean canDip() {
        return isBaby()&&settled()&&getScale()==1&&Lesson.clear(position(),yBodyRot,grass->{
            if(!level().isLoaded(grass))return false;
            var ground=level().getBlockState(grass);
            return grazingGround(ground)&&ground.isFaceSturdy(level(),grass,Direction.UP);
        },cell->level().isLoaded(cell)&&level().getBlockState(cell).getCollisionShape(level(),cell).isEmpty()
                &&level().getFluidState(cell).isEmpty());
    }

    private final class Graze extends Goal {
        private int finish;
        private long started,nextLesson;
        private Lesson lesson;
        private boolean copying;
        Graze() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}

        private void invite() {
            if(started<nextLesson||!settled())return;
            PlainsZebra nearest=null;
            double best=9;
            for(var foal:level().getEntitiesOfClass(PlainsZebra.class,getBoundingBox().inflate(3),PlainsZebra::isBaby)) {
                var goal=foal.grazeGoal;
                double d=distanceToSqr(foal);
                if(d>=best||!Lesson.near(position(),foal.position())||goal==null||started<goal.nextLesson||foal.grazing()
                        ||goal.lesson!=null&&started<=goal.lesson.began+Lesson.LATEST
                        ||!foal.canDip()||!foal.hasLineOfSight(PlainsZebra.this))continue;
                nearest=foal;
                best=d;
            }
            if(nearest!=null&&danger(10)==null) {
                nearest.grazeGoal.lesson=new Lesson(getUUID(),started);
                nextLesson=started+Lesson.COOLDOWN;
            }
        }

        private boolean watching(long now) {
            return lesson!=null&&level() instanceof ServerLevel level&&level.getEntity(lesson.adult) instanceof PlainsZebra adult
                    &&!adult.isBaby()&&adult.grazing()&&adult.grazeGoal!=null&&lesson.sameBout(adult.grazeGoal.started,now)
                    &&Lesson.near(adult.position(),position())&&adult.settled()&&canDip()&&hasLineOfSight(adult);
        }

        @Override public boolean canUse() {
            if(!isBaby())return onGround()&&random.nextInt(85)==0&&getNavigation().isDone()
                    &&grazingGround(level().getBlockState(blockPosition().below()));
            if(lesson==null)return false;
            long now=level().getGameTime();
            if(now>lesson.began+Lesson.LATEST) {lesson=null;return false;}
            return lesson.ready(now)&&watching(now)&&danger(10)==null;
        }
        @Override public boolean canContinueToUse() {
            return tickCount<finish&&onGround()&&!isInWater()&&isBaby()==copying
                    &&(!copying||watching(level().getGameTime()));
        }
        @Override public void start() {
            started=level().getGameTime();
            copying=isBaby();
            finish=tickCount+(copying?Lesson.DURATION:63+random.nextInt(36));
            entityData.set(POSE,(byte)3);
            if(copying)nextLesson=started+Lesson.COOLDOWN;
            else invite();
        }
        @Override public void stop() {
            lesson=null;
            entityData.set(POSE,(byte)0);
        }
    }
}
