package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

/** Paces a rider along a dry wash. ForestBird handles the flapping escape if crowded. */
public final class Roadrunner extends ForestBird {
    private static final EntityDataAccessor<Integer> STEP=SynchedEntityData.defineId(Roadrunner.class,EntityDataSerializers.INT);
    public static final int WALK=0,PACE=1,BRAKE=2;
    public float run,runO,brake,brakeO;
    public Roadrunner(EntityType<? extends Roadrunner> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return birdAttributes(10,.29);}
    public static boolean range(PlanetModel p,int x,int z) {return HornedLizard.range(p,x,z);}
    static boolean ground(LevelAccessor level,BlockPos pos) {
        var p=MobSpawns.planet(level);
        return p!=null&&range(p,pos.getX(),pos.getZ())&&Scree.step(level,pos);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STEP,WALK);
    }
    public int action() {return entityData.get(STEP);}
    @Override Goal displayGoal() {return new Race();}
    @Override SoundEvent alarm() {return BigFaunaCall.GREATER_ROADRUNNER_CLATTER.event();}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.GREATER_ROADRUNNER_COO.event();}
    @Override protected float getSoundVolume() {return .18F;}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            runO=run;
            brakeO=brake;
            run=Mth.approach(run,action()==PACE?1:0,.21F);
            brake=Mth.approach(brake,action()==BRAKE?1:0,.24F);
        }
    }
    private boolean track(BlockPos pos) {
        if(!Scree.step(level(),pos))return false;
        var b=level().getBlockState(pos.below());
        return HornedLizard.loose(level(),pos.below())||b.is(Blocks.GRAVEL)||b.is(Blocks.COARSE_DIRT)
                ||b.is(Blocks.SANDSTONE)||b.is(Blocks.RED_SANDSTONE);
    }
    private final class Race extends Goal {
        private Player rider;
        private int age,ready,halt;
        private Vec3 heading,lastPosition;
        private int watched=-1,sampleTick;
        Race() {setFlags(EnumSet.of(Flag.LOOK,Flag.MOVE,Flag.JUMP));}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        private boolean clear(Vec3 step) {
            return track(BlockPos.containing(position().add(step.scale(.62))))
                    &&track(BlockPos.containing(position().add(step.scale(1.28))));
        }
        @Override public boolean canUse() {
            if(tickCount<ready||!onGround()||isPassenger()||isLeashed())return false;
            ready=tickCount+5;
            if(!track(blockPosition()))return false;
            for(Player player:level().players()) {
                if(player.isSpectator()||!player.isPassenger()||distanceToSqr(player)>144)continue;
                var mount=player.getVehicle();
                if(mount==null||mount.isInWater()||Math.abs(mount.getY()-getY())>1.35)continue;
                // A client-controlled mount can have zero server velocity between packets.
                var motion=mount.getDeltaMovement().multiply(1,0,1);
                if(watched==mount.getId()&&lastPosition!=null&&tickCount-sampleTick<12) {
                    var travel=mount.position().subtract(lastPosition).multiply(1,0,1);
                    if(travel.horizontalDistanceSqr()>.04)motion=travel.scale(1.0/Math.max(1,tickCount-sampleTick));
                }
                watched=mount.getId();
                sampleTick=tickCount;
                lastPosition=mount.position();
                if(motion.horizontalDistanceSqr()<.0016)continue;
                heading=motion.normalize();
                var from=position().subtract(mount.position()).multiply(1,0,1);
                if(from.dot(heading)<1||from.cross(heading).lengthSqr()>25||!clear(heading))continue;
                rider=player;
                return true;
            }
            return false;
        }
        @Override public void start() {
            navigation.stop();
            age=halt=0;
            entityData.set(STEP,PACE);
            playSound(BigFaunaCall.GREATER_ROADRUNNER_DASH.event(),.19F,1);
        }
        @Override public boolean canContinueToUse() {
            return halt<20&&age<130&&!isPassenger()&&!isLeashed()&&onGround()&&!isInWater();
        }
        @Override public void stop() {
            rider=null;
            ready=tickCount+116;
            entityData.set(STEP,WALK);
        }
        @Override public void tick() {
            age++;
            var mount=rider.getVehicle();
            if(halt>0||age>88||horizontalCollision||mount==null||!rider.isAlive()||rider.isSpectator()
                    ||distanceToSqr(rider)>196||!clear(heading)) {
                if(halt++==0)entityData.set(STEP,BRAKE);
                setDeltaMovement(0,-.08,0);
                return;
            }
            var toward=mount.getDeltaMovement().multiply(1,0,1);
            if(toward.horizontalDistanceSqr()>.0016&&toward.dot(heading)>0) {
                var next=heading.lerp(toward.normalize(),.22).normalize();
                if(clear(next))heading=next;
            }
            face(heading);
            double lead=position().subtract(mount.position()).dot(heading);
            double speed=Math.clamp(toward.length()+(8-lead)*.045,.21,.55);
            // Keep downward contact so the next tick can still identify a grounded stride.
            setDeltaMovement(heading.scale(speed).add(0,-.08,0));
        }
    }
}
