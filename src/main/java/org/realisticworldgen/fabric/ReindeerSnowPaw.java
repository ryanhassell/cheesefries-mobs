package org.realisticworldgen.fabric;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.CraterSnowGoal;

/** R300. Test a dusting with a forehoof. Unlike a feeding crater this never edits the snow,
 * so a transient herd can do it too. The regular deep-snow goal gets first refusal. */
final class ReindeerSnowPaw extends Goal {
    static final int LOWER=8, SWEEP=29, DURATION=2*LOWER+SWEEP;
    private final Reindeer deer;
    private int next,age;
    private BlockPos patch;
    private boolean calf;

    ReindeerSnowPaw(Reindeer deer) {
        this.deer=deer;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
        next=40+Math.floorMod(deer.getId()*37,120);
    }

    static boolean thin(BlockState state) {
        if(!SnowloggedVegetationBlock.isSnowlogged(state))
            return CraterSnowGoal.isSnowLayer(state)&&state.getValue(SnowLayerBlock.LAYERS)==1;
        // Weather stores the grass and its snow together. Only paw the bottom of a
        // one-layer dusting, never the last layer sticking out of a deep powder drift.
        if(state.getValue(SnowloggedVegetationBlock.HALF)!=DoubleBlockHalf.LOWER
                ||SnowloggedVegetationBlock.layers(state)!=1)return false;
        var grass=state.getValue(SnowloggedVegetationBlock.ORIGINAL);
        return grass==SnowloggedVegetationBlock.Original.SHORT_GRASS
                ||grass==SnowloggedVegetationBlock.Original.TALL_GRASS;
    }

    // Mid-scrape location of thigh0's hoof. Calves have a shorter barrel as well as their own scale.
    static Vec3 hoof(Vec3 feet,float yaw,boolean calf) {
        double a=Math.toRadians(yaw),sin=Math.sin(a),cos=Math.cos(a);
        double side=calf?.13:.24,forward=calf?.29:.60;
        return feet.add(side*cos-forward*sin,0,side*sin+forward*cos);
    }

    private static Vec3 point(Reindeer deer) {
        return hoof(deer.position(),deer.yBodyRot,deer.isBaby());
    }

    private static boolean dusting(Reindeer deer,BlockPos pos) {
        // A layer across a slab edge could be well below the hoof.
        if(Math.abs(deer.position().y-pos.getY())>.04)return false;
        var chunk=deer.level().getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if(chunk==null)return false;
        var cover=chunk.getBlockState(pos);
        if(!thin(cover))return false;
        // A broken tall plant may keep its lower half until thaw. Check its mate in this chunk.
        return !SnowloggedVegetationBlock.isSnowlogged(cover)
                ||!cover.getValue(SnowloggedVegetationBlock.ORIGINAL).tall
                ||SnowloggedVegetationBlock.intactTallPair(cover,chunk.getBlockState(pos.above()));
    }

    private boolean calm() {
        return deer.isAlive()&&deer.onGround()&&!deer.isInWater()&&!deer.isOnFire()&&!deer.isInLava()
                &&!deer.isNoAi()&&!deer.alarmed()&&!deer.runningNow()&&deer.hurtTime==0&&deer.getTarget()==null
                &&!deer.isPassenger()&&!deer.isVehicle()&&!deer.isLeashed()&&!deer.isInLove()
                &&deer.getScale()==1&&deer.getNavigation().isDone()&&deer.getDeltaMovement().horizontalDistanceSqr()<.001;
    }

    @Override public boolean canUse() {
        if(deer.tickCount<next)return false;
        next=deer.tickCount+60;
        if(!calm())return false;
        BlockPos pos=BlockPos.containing(point(deer));
        if(!dusting(deer,pos))return false;
        calf=deer.isBaby();
        patch=pos;
        return true;
    }

    @Override public void start() {
        age=0;
        next=deer.tickCount+800+deer.getRandom().nextInt(801);
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {
        return patch!=null&&age<DURATION&&deer.isBaby()==calf&&calm()&&patch.equals(BlockPos.containing(point(deer)));
    }

    @Override public void tick() {
        // Running-only selector ticks can omit canContinueToUse.
        if(!canContinueToUse()||!dusting(deer,patch)){stop();return;}
        age++;
    }

    @Override public void stop() {patch=null;age=0;}

    // Positive DIG values remain the crater's percentage. Hold one negative value through the
    // sweep to avoid dirtying entity metadata every tick while the head stays down.
    byte phase() {
        if(age>0&&deer.isNoAi())stop();
        return (byte)-(age>=LOWER&&age<LOWER+SWEEP?LOWER:age);
    }
    static float strength(int phase) {
        if(phase>=0)return phase/100F;
        float t=Math.clamp(Math.min(-phase,DURATION+phase)/(float)LOWER,0F,1F);
        return t*t*(3-2*t);
    }

    // Client pose only. A completed crater resets from 100 to 0 in one tick.
    // Let the neck return at the pace of the existing thin-snow lift.
    static float recover(float previous,float live) {
        return live>0?live:Math.max(0,previous-1F/LOWER);
    }

    static boolean strike(int phase,int tick) {
        if(-phase<LOWER||-phase>=LOWER+SWEEP)return false;
        // ReindeerModel's foreleg comes down and sweeps back at beat pi.
        return Math.floor((tick*.42+Math.PI)/(2*Math.PI))!=Math.floor(((tick-1)*.42+Math.PI)/(2*Math.PI));
    }

    static void powder(Reindeer deer,int phase) {
        if(!strike(phase,deer.tickCount)||!deer.isAlive()||deer.hurtTime>0||deer.alarmed()||deer.runningNow()||!deer.onGround()||deer.isInWater())return;
        Vec3 toe=point(deer);
        BlockPos pos=BlockPos.containing(toe);
        if(!dusting(deer,pos))return;
        double yaw=Math.toRadians(deer.yBodyRot),sin=Math.sin(yaw),cos=Math.cos(yaw);
        for(int i=-1;i<=1;i++)deer.level().addParticle(ParticleTypes.SNOWFLAKE,
                toe.x+i*.07*cos,pos.getY()+.16,toe.z+i*.07*sin,.05*sin,.045,-.05*cos);
    }
}
