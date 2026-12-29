package org.realisticworldgen.fabric.fauna;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Spots;

/** All anchors are checked against blocks in loaded chunks. Losing the tree releases the animal. */
public abstract class CanopyMob extends PathfinderMob {
    private static final EntityDataAccessor<Integer> POSTURE=SynchedEntityData.defineId(CanopyMob.class,EntityDataSerializers.INT);
    public static final int FREE=0,HANG=1,REACH=2,FLY=3,CLING=4,LAND=5,FEED=6,BROWSE=7;
    public float hanging,hangingO,spread,spreadO,reach,reachO,feed,feedO;
    CanopyMob(EntityType<? extends CanopyMob> type,Level level) {super(type,level);}
    static AttributeSupplier.Builder canopyAttributes(double health,double speed) {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,health).add(Attributes.MOVEMENT_SPEED,speed)
                .add(Attributes.FALL_DAMAGE_MULTIPLIER,0);
    }
    @Override protected void registerGoals() {goalSelector.addGoal(0,new FloatGoal(this));}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(POSTURE,FREE);
    }
    public int posture() {return entityData.get(POSTURE);}
    @Override protected float getSoundVolume() {return .23F;}
    @Override public int getAmbientSoundInterval() {return 465;}
    static boolean wood(LevelAccessor level,BlockPos at) {
        return level.hasChunkAt(at)&&level.getBlockState(at).is(BlockTags.LOGS);
    }
    static boolean branch(LevelAccessor level,BlockPos at) {
        if(!level.hasChunkAt(at))return false;
        var state=level.getBlockState(at);
        return state.is(BlockTags.LOGS)||state.is(BlockTags.LEAVES);
    }
    static boolean ceiling(LevelAccessor level,BlockPos air) {
        return branch(level,air.above())&&level.getBlockState(air).isAir();
    }
    static boolean perch(LevelAccessor level,BlockPos air) {
        var planet=MobSpawns.planet(level);
        return planet!=null&&MobSpawns.gliderWoodColumn(planet,air.getX(),air.getZ())
                &&ceiling(level,air)&&level.getBlockState(air.below()).isAir();
    }
    public static int perchHeight(ServerLevel level,int x,int floor,int z) {
        if(floor==Integer.MIN_VALUE)return floor;
        var p=new BlockPos.MutableBlockPos();
        // The no-leaves heightmap can report a bough above an open understory.
        for(int y=floor-1;y<=floor+20;y++) {
            p.set(x,y,z);
            if(branch(level,p)&&level.getBlockState(p.below()).isAir()&&level.getBlockState(p.below(2)).isAir())
                return y-1;
        }
        return Integer.MIN_VALUE;
    }
    final boolean room(BlockPos p) {return level().hasChunkAt(p)&&level().getBlockState(p).isAir();}
    final Direction trunk(BlockPos air) {
        for(var d:Direction.Plane.HORIZONTAL)if(wood(level(),air.relative(d)))return d;
        return null;
    }
    final void walkToTrunk(BlockPos feet,int radius,double speed) {
        seekTrunk(level(),feet,radius,state->state.is(BlockTags.LOGS),
                p->navigation.moveTo(p.getX()+.5,p.getY(),p.getZ()+.5,speed));
    }

    // Keep the original Manhattan tie order and try another foothold if navigation rejects one.
    static void seekTrunk(LevelReader level,BlockPos feet,int radius,Predicate<BlockState> log,Predicate<BlockPos> move) {
        var ground=new Ground(level,feet,radius);
        var side=new BlockPos.MutableBlockPos();
        for(var p:BlockPos.withinClippedManhattan(feet,radius,0,radius)) {
            var here=ground.at(p);
            if(here==null||!here.isAir())continue;
            for(var d:Direction.Plane.HORIZONTAL) {
                var neighbor=ground.at(side.setWithOffset(p,d));
                if(neighbor==null||!log.test(neighbor))continue;
                if(move.test(p))return;
                break;
            }
        }
    }

    // One horizontal search only. Include the ring one block beyond the possible footholds.
    private static final class Ground {
        private final LevelReader level;
        private final Spots.LoadedColumns chunks;
        private final int x0,z0,width;
        private final BlockState[] cells;

        Ground(LevelReader level,BlockPos feet,int radius) {
            this.level=level;
            chunks=new Spots.LoadedColumns(level,feet.getX(),feet.getZ());
            x0=feet.getX()-radius-1;
            z0=feet.getZ()-radius-1;
            width=2*radius+3;
            cells=new BlockState[width*width];
        }
        BlockState at(BlockPos p) {
            int x=p.getX(),z=p.getZ();
            if(!chunks.loaded(x,z))return null;
            int i=(z-z0)*width+x-x0;
            if(cells[i]==null)cells[i]=level.getBlockState(p);
            return cells[i];
        }
    }

    final void face(Vec3 delta) {
        if(delta.horizontalDistanceSqr()<.00001)return;
        float yaw=(float)(Mth.atan2(delta.z,delta.x)*Mth.RAD_TO_DEG)-90;
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }
    final void pose(int action,Vec3 motion) {
        entityData.set(POSTURE,action);
        if(isNoGravity()!=(action!=FREE))setNoGravity(action!=FREE);
        if(action!=FREE) {
            navigation.stop();
            setDeltaMovement(motion);
        }
    }
    final boolean approach(Vec3 point,double speed,int action) {
        var delta=point.subtract(position());
        face(delta);
        double distance=delta.length();
        pose(action,distance<=speed?delta:delta.scale(speed/distance));
        return distance<=speed;
    }
    /** Test the full width of the body along a planned route before letting go. */
    final boolean corridor(Vec3 from,Vec3 to) {
        int steps=Math.max(1,(int)Math.ceil(from.distanceTo(to)*2.5));
        for(int i=1;i<=steps;i++) {
            var p=from.lerp(to,(double)i/steps);
            if(!level().hasChunkAt(BlockPos.containing(p))||
                    !level().noCollision(this,getBoundingBox().move(p.subtract(position()))))return false;
        }
        return true;
    }
    abstract void moveThroughTrees(ServerLevel level);
    abstract void releaseTree();
    @Override public void aiStep() {
        if(level() instanceof ServerLevel level) {
            if(isLeashed()||isPassenger()||isNoAi()||isInWater()||!isAlive()) {
                releaseTree();
                pose(FREE,Vec3.ZERO);
            } else moveThroughTrees(level);
        }
        super.aiStep();
        if(level().isClientSide()) {
            hangingO=hanging;spreadO=spread;reachO=reach;feedO=feed;
            int p=posture();
            hanging=Mth.approach(hanging,p==HANG||p==REACH||p==FEED?1:0,.11F);
            spread=Mth.approach(spread,p==FLY?1:p==LAND?.4F:0,.13F);
            reach=Mth.approach(reach,p==REACH?1:0,.07F);
            feed=Mth.approach(feed,p==FEED||p==BROWSE?1:0,.08F);
        }
    }
}
