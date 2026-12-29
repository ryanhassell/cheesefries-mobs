package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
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
public final class Roadrunner extends ForestBird implements ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    @Override public void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        // An untagged resident saved before field markings must keep the original skin.
        freshCoat=false;
        super.readAdditionalSaveData(input);
    }

    private static final EntityDataAccessor<Integer> STEP=SynchedEntityData.defineId(Roadrunner.class,EntityDataSerializers.INT);
    public static final int WALK=0,PACE=1,BRAKE=2;
    private static final int CHECK_LEFT=3,CHECK_RIGHT=4;
    public float run,runO,brake,brakeO,glance,glanceO;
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
    public int action() {return Math.min(BRAKE,entityData.get(STEP));}
    @Override Goal displayGoal() {return new Race();}
    @Override SoundEvent alarm() {return BigFaunaCall.GREATER_ROADRUNNER_CLATTER.event();}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.GREATER_ROADRUNNER_COO.event();}
    @Override protected float getSoundVolume() {return .18F;}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide())easeRace();
    }
    void easeRace() {
        runO=run;
        brakeO=brake;
        glanceO=glance;
        int step=entityData.get(STEP);
        run=Mth.approach(run,step==PACE?1:0,.21F);
        brake=Mth.approach(brake,step>=BRAKE?1:0,.24F);
        glance=Mth.approach(glance,step==CHECK_LEFT?-1:step==CHECK_RIGHT?1:0,.16F);
    }
    private boolean track(BlockPos pos) {
        if(!Scree.step(level(),pos))return false;
        var b=level().getBlockState(pos.below());
        return HornedLizard.loose(level(),pos.below())||b.is(Blocks.GRAVEL)||b.is(Blocks.COARSE_DIRT)
                ||b.is(Blocks.SANDSTONE)||b.is(Blocks.RED_SANDSTONE);
    }
    private final class Race extends Goal {
        // Keep one previous local observation per rider. No player references between searches.
        private record Sample(int vehicle,int tick,Vec3 at) {}
        private final HashMap<Integer,Sample> samples=new HashMap<>();
        private Player rider;
        private Entity mount;
        private int age,ready,halt,still;
        private boolean resumed;
        private Vec3 heading,lastPosition;
        Race() {setFlags(EnumSet.of(Flag.LOOK,Flag.MOVE,Flag.JUMP));}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        private boolean clear(Vec3 step) {
            return track(BlockPos.containing(position().add(step.scale(.62))))
                    &&track(BlockPos.containing(position().add(step.scale(1.28))));
        }
        private boolean grounded() {
            return isAlive()&&!isNoAi()&&!flyingAway()&&onGround()&&!isInWater()&&!isPassenger()&&!mayBeLeashed();
        }
        private boolean pair(Player player,Entity vehicle,double rangeSqr) {
            return player!=null&&player.isAlive()&&!player.isSpectator()&&player.level()==level()
                    &&!(player instanceof ServerPlayer server&&server.hasDisconnected())&&distanceToSqr(player)<=rangeSqr
                    &&vehicle!=null&&player.getVehicle()==vehicle&&vehicle.isAlive()&&vehicle.level()==level()
                    &&distanceToSqr(vehicle)<=rangeSqr&&!vehicle.isInWater()&&Math.abs(vehicle.getY()-getY())<=1.35;
        }
        @Override public boolean canUse() {
            if(tickCount<ready||level().isClientSide()||!grounded())return false;
            ready=tickCount+5;
            if(!samples.isEmpty())samples.values().removeIf(s->tickCount-s.tick>=12);
            if(!track(blockPosition()))return false;
            for(var player:level().getEntitiesOfClass(Player.class,getBoundingBox().inflate(12),Player::isPassenger)) {
                var vehicle=player.getVehicle();
                if(!pair(player,vehicle,144))continue;
                // A client-controlled mount can have zero server velocity between packets.
                var motion=vehicle.getDeltaMovement().multiply(1,0,1);
                var old=samples.put(player.getId(),new Sample(vehicle.getId(),tickCount,vehicle.position()));
                if(old!=null&&old.vehicle==vehicle.getId()&&tickCount>old.tick) {
                    var travel=vehicle.position().subtract(old.at).multiply(1,0,1);
                    if(travel.horizontalDistanceSqr()>.04)motion=travel.scale(1.0/(tickCount-old.tick));
                }
                double speedSqr=motion.horizontalDistanceSqr();
                if(!(speedSqr>=.0016&&speedSqr<=16))continue;
                heading=motion.normalize();
                var from=position().subtract(vehicle.position()).multiply(1,0,1);
                if(from.dot(heading)<1||from.cross(heading).lengthSqr()>25||!clear(heading))continue;
                rider=player;
                mount=vehicle;
                samples.clear();
                return true;
            }
            return false;
        }
        @Override public void start() {
            if(!grounded()||!pair(rider,mount,196)) {stop();return;}
            navigation.stop();
            age=halt=still=0;
            resumed=false;
            lastPosition=mount.position();
            entityData.set(STEP,PACE);
            playSound(BigFaunaCall.GREATER_ROADRUNNER_DASH.event(),.19F,1);
        }
        @Override public boolean canContinueToUse() {
            return (rider!=null||halt>0)&&halt<20&&age<130&&grounded();
        }
        @Override public void stop() {
            rider=null;
            mount=null;
            halt=0;
            ready=tickCount+116;
            entityData.set(STEP,WALK);
        }
        private void brake(boolean wait) {
            if(!wait) {
                rider=null;
                mount=null;
                entityData.set(STEP,BRAKE);
            } else if(halt==0) {
                var toward=mount.position().subtract(position());
                entityData.set(STEP,heading.x*toward.z-heading.z*toward.x<0?CHECK_LEFT:CHECK_RIGHT);
            }
            halt++;
            setDeltaMovement(0,-.08,0);
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            if(++age>88||rider==null||horizontalCollision||!pair(rider,mount,196)||!clear(heading)) {
                brake(false);
                return;
            }
            var travel=mount.position().subtract(lastPosition);
            lastPosition=mount.position();
            double forward=travel.dot(heading);
            var toward=mount.getDeltaMovement().multiply(1,0,1);
            if(!(travel.horizontalDistanceSqr()<=16&&toward.lengthSqr()<=16)||forward<-.04) {brake(false);return;}
            // A mount can retain its last velocity while stationary. Allow short gaps between actual moves.
            if(halt>0) {
                var from=position().subtract(mount.position()).multiply(1,0,1);
                if(from.dot(heading)<1||from.cross(heading).lengthSqr()>25) {brake(false);return;}
                if(forward<=.04) {brake(true);return;}
                resumed=true;
                halt=still=0;
                entityData.set(STEP,PACE);
            } else if(forward>=.04)still=0;
            else if(++still>=8) {brake(!resumed);return;}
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
