package org.realisticworldgen.fabric.fauna;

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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.EnumSet;

public final class Tapir extends BankWalker {
    private static final EntityDataAccessor<Boolean> BROWSE=SynchedEntityData.defineId(Tapir.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> REST=SynchedEntityData.defineId(Tapir.class,EntityDataSerializers.BOOLEAN);
    public float wet,wetO,ford,fordO,browse,browseO,rest,restO;
    public Tapir(EntityType<? extends Tapir> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,27).add(Attributes.MOVEMENT_SPEED,.258);
    }
    @Override protected float getSoundVolume() {return .17F;}
    @Override public int getAmbientSoundInterval() {return 512;}
    @Override protected SoundEvent getAmbientSound() {return browsing()||resting()?null:BigFaunaCall.TAPIR_SNUFFLE.event();}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(BROWSE,false);
        data.define(REST,false);
    }
    public boolean browsing() {return entityData.get(BROWSE);}
    public boolean resting() {return entityData.get(REST);}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.TAPIR_SQUEAK.event();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            wetO=wet;
            fordO=ford;
            browseO=browse;
            restO=rest;
            wet=Mth.approach(wet,isInWater()?1:0,.14F);
            ford=Mth.approach(ford,stage()==WATER?1:0,.13F);
            browse=Mth.approach(browse,browsing()&&stage()==LAND&&onGround()&&!isInWater()?1:0,.09F);
            rest=Mth.approach(rest,resting()&&stage()==LAND&&onGround()&&!isInWater()?1:0,.06F);
        }
    }
    @Override protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(3,new Browse());
        goalSelector.addGoal(3,new CanopyRest());
    }

    static boolean browsePlant(BlockState state) {
        return state.is(Blocks.FERN)||state.is(Blocks.LARGE_FERN)||state.is(Blocks.SHORT_GRASS)||state.is(Blocks.TALL_GRASS);
    }
    static float bearing(Vec3 feet,BlockPos plant) {
        var delta=Vec3.atBottomCenterOf(plant).subtract(feet);
        return (float)(Mth.atan2(-delta.x,delta.z)*Mth.RAD_TO_DEG);
    }
    /** Cover both ends of the turn, including the space beyond the fern as the nose rises. */
    static boolean reachable(LevelReader level,Vec3 feet,BlockPos plant,float yaw) {
        var delta=Vec3.atBottomCenterOf(plant).subtract(feet);
        double d=delta.horizontalDistance();
        if(Math.abs(delta.y)>.04||d<.97||d>1.50||!level.hasChunkAt(plant)
                ||!browsePlant(level.getBlockState(plant)))return false;
        var soil=plant.below();
        if(!level.getBlockState(soil).isFaceSturdy(level,soil,Direction.UP))return false;
        float start=yaw*Mth.DEG_TO_RAD;
        var before=feet.add(-Mth.sin(start)*1.66,0,Mth.cos(start)*1.66);
        var after=feet.add(delta.scale(1.66/d));
        // Allow .24 for the snout and .09 for the arc between headings up to 36 degrees apart.
        var sweep=new AABB(feet,before).minmax(new AABB(feet,after)).inflate(.33,0,.33);
        int y=plant.getY();
        for(var p:BlockPos.betweenClosed(Mth.floor(sweep.minX),y,Mth.floor(sweep.minZ),
                Mth.floor(sweep.maxX),y+1,Mth.floor(sweep.maxZ))) {
            if(!level.hasChunkAt(p))return false;
            var block=level.getBlockState(p);
            if(!block.isAir()&&!browsePlant(block)&&!block.is(Blocks.LEAF_LITTER))return false;
        }
        return true;
    }

    /** A short stop at plants already within reach. No pathfinding, harvest or terrain change. */
    final class Browse extends Goal {
        static final int HOLD=56;
        private BlockPos plant;
        private int next,turned,held;
        Browse() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private boolean calm() {
            return isAlive()&&stage()==LAND&&onGround()&&!alarmed()&&hurtTime==0&&!isOnFire()
                    &&!isInWater()&&!isInLava()&&!isPassenger()&&!isVehicle()&&!isLeashed()
                    &&getDeltaMovement().horizontalDistanceSqr()<.025*.025;
        }
        @Override public boolean canUse() {
            if(tickCount<next||!calm()||!navigation.isDone())return false;
            next=tickCount+50+random.nextInt(40);
            var from=blockPosition();
            var claims=Spots.Claims.of(level());
            long now=level().getGameTime();
            float best=36;
            BlockPos chosen=null;
            for(var p:BlockPos.betweenClosed(from.offset(-2,0,-2),from.offset(2,0,2))) {
                if(!level().hasChunkAt(p)||!browsePlant(level().getBlockState(p)))continue;
                float turn=Math.abs(Mth.wrapDegrees(bearing(position(),p)-getYRot()));
                if(turn<best&&reachable(level(),position(),p,getYRot())&&claims.free(p,LooseSpots.GRAZE,getUUID(),1,now)) {
                    best=turn;
                    chosen=p.immutable();
                }
            }
            if(chosen==null||!claims.claim(chosen,LooseSpots.GRAZE,getUUID(),1,now))return false;
            plant=chosen;
            return true;
        }
        @Override public void start() {navigation.stop();turned=held=0;}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return plant!=null&&calm()&&turned<10&&held<HOLD&&reachable(level(),position(),plant,getYRot());
        }
        @Override public void tick() {
            if(!canContinueToUse()||!Spots.Claims.of(level()).refresh(plant,LooseSpots.GRAZE,getUUID(),level().getGameTime())) {
                stop();
                return;
            }
            float target=bearing(position(),plant);
            float yaw=Mth.approachDegrees(getYRot(),target,7);
            setYRot(yaw);
            setYHeadRot(yaw);
            setYBodyRot(yaw);
            if(Math.abs(Mth.wrapDegrees(target-yaw))>.5F) {turned++;return;}
            if(++held==1)entityData.set(BROWSE,true);
            if(held==14)playSound(BigFaunaCall.TAPIR_SNUFFLE.event(),.19F,.94F+random.nextFloat()*.12F);
        }
        @Override public void stop() {
            if(plant==null)return;
            Spots.Claims.of(level()).release(plant,LooseSpots.GRAZE,getUUID());
            plant=null;
            entityData.set(BROWSE,false);
            next=tickCount+(held==HOLD?320:100)+random.nextInt(100);
        }
    }

    /** Check the first overhead cover and the space from rump to snout, in place on a dry bank. */
    static boolean restSpot(LevelReader level,Vec3 feet,float yaw) {
        var here=BlockPos.containing(feet);
        if(Math.abs(feet.y-here.getY())>.04||!level.hasChunkAt(here))return false;
        boolean shade=false;
        for(int height=2;height<=10;height++) {
            var roof=level.getBlockState(here.above(height));
            if(roof.isAir())continue;
            shade=roof.getBlock() instanceof LeavesBlock||roof.is(BlockTags.LEAVES);
            break;
        }
        if(!shade)return false;
        var facing=Vec3.directionFromRotation(0,yaw);
        var area=new AABB(feet.subtract(facing.scale(.80)),feet.add(facing.scale(1.65))).inflate(.36,0,.36);
        int y=here.getY();
        for(var p:BlockPos.betweenClosed(Mth.floor(area.minX),y,Mth.floor(area.minZ),
                Mth.floor(area.maxX),y,Mth.floor(area.maxZ))) {
            if(!level.hasChunkAt(p))return false;
            var floor=p.below();
            var soil=level.getBlockState(floor);
            if(!soil.isFaceSturdy(level,floor,Direction.UP)||!soil.getFluidState().isEmpty()
                    ||soil.is(Blocks.MAGMA_BLOCK))return false;
            var at=level.getBlockState(p);
            if(!at.isAir()&&!browsePlant(at)&&!at.is(Blocks.LEAF_LITTER))return false;
            var above=level.getBlockState(p.above());
            if(!above.isAir()&&!browsePlant(above))return false;
        }
        return true;
    }

    /** A short daytime pause, below escape and swimming. No trip to a distant bed. */
    final class CanopyRest extends Goal {
        private Vec3 bed;
        private int next,until,recheck;
        CanopyRest() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        private boolean calm() {
            return stage()==LAND&&isAlive()&&onGround()&&!isInWater()&&!isInLava()&&!isInPowderSnow
                    &&!alarmed()&&hurtTime==0&&!isOnFire()&&!browsing()&&!isLeashed()&&!isPassenger()
                    &&!isVehicle()&&navigation.isDone()&&!getMoveControl().hasWanted()
                    &&getDeltaMovement().horizontalDistanceSqr()<.025*.025
                    &&!SmallFaunaStock.Rules.night(level().getDefaultClockTime());
        }
        @Override public boolean canUse() {
            if(tickCount<next||!calm())return false;
            next=tickCount+100+random.nextInt(60);
            return restSpot(level(),position(),yBodyRot);
        }
        @Override public void start() {
            bed=position();
            until=tickCount+160+random.nextInt(81);
            recheck=tickCount+10;
            entityData.set(REST,true);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return bed!=null&&tickCount<until&&position().distanceToSqr(bed)<.01&&calm();
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            if(tickCount>=recheck) {
                recheck=tickCount+10;
                if(!restSpot(level(),position(),yBodyRot))stop();
            }
        }
        @Override public void stop() {
            if(bed==null)return;
            bed=null;
            entityData.set(REST,false);
            next=tickCount+600+random.nextInt(301);
        }
    }

    @Override Trip journey() {return new Crossing();}
    private final class Crossing extends Trip {
        @Override boolean hours(ServerLevel level) {return alarmed();}
        @Override boolean plan(BlockPos edge,Direction direction) {
            // A shallow bed with a clear far bank leaves time to surface before the next breath.
            for(int i=1;i<=12;i++) {
                var p=edge.relative(direction,i);
                if(dry(p)) {
                    if(i<5)return false;
                    finish=p;
                    return true;
                }
                if(!clear(p)||!water(p.below())||!water(p.below(2))
                        ||!level().getBlockState(p.below(3)).isFaceSturdy(level(),p.below(3),Direction.UP))return false;
            }
            return false;
        }
        @Override public void tick() {
            age++;
            if(stage()==ENTER&&isInWater())stage(WATER);
            if(stage()==WATER&&range(finish)<2.18)stage(LEAVE);
            if(stage()==LEAVE) {
                if(isInWater()&&getY()<finish.getY()-.79)steer(finish,.073,.165);
                else {
                    land();
                    if(stage()==LAND)playSound(BigFaunaCall.TAPIR_EXHALE.event(),.21F,.97F);
                }
            } else steer(finish,.134,isInWater()?-.144:getDeltaMovement().y);
        }
    }
}
