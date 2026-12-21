package org.realisticworldgen.fabric;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.Beluga;

/** MF-B11. A hunting adult banks along the deep side of a beluga's refuge, then turns out to sea.
 * The turn remembers one water cell. It never follows the animal after the hunt is over. */
final class OrcaBreakoff extends Goal {
    static final int LENGTH=60;
    static final double PACE=.46;
    private final Orca orca;
    private final BooleanSupplier free;
    private final Arc arc=new Arc();
    private Vec3 order;

    OrcaBreakoff(Orca orca,BooleanSupplier free) {
        this.orca=orca;
        this.free=free;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    // The beluga's pod reading is cached. A live column check also protects the last tick of a pass.
    static boolean quarry(LivingEntity animal) {
        return animal instanceof Whale||Beluga.quarry(animal)&&Beluga.harriable(depth(animal.level(),animal.blockPosition()));
    }

    static int depth(LevelReader sea,BlockPos cell) {
        if(!sea.hasChunkAt(cell)||!water(sea,cell)) return 0;
        return Beluga.columnDepth(p->water(sea,p),cell,Beluga.HARRY_SHALLOW+1);
    }

    private static boolean water(LevelReader sea,BlockPos p) {
        var fluid=sea.getBlockState(p).getFluidState();
        return fluid.is(Fluids.WATER);
    }

    void released(LivingEntity last) {
        if(last instanceof Beluga b&&b.isAlive()&&b.level()==orca.level()&&b.isInWater()&&ready())
            arc.offer(orca.level(),b.blockPosition(),orca.position(),orca.tickCount);
    }

    private boolean ready() {
        return free.getAsBoolean()&&eligible(orca.isBaby(),orca.cow(),orca.hurtTime,orca.getAirSupply(),
                orca.getMaxAirSupply(),orca.getScale())&&orca.getLastHurtByMob()==null
                &&!orca.horizontalCollision&&!orca.verticalCollision&&orca.isUnderWater();
    }

    static boolean eligible(boolean calf,boolean cow,int hurt,int air,int full,float scale) {
        return !calf&&!cow&&hurt==0&&air>=full&&scale==1;
    }

    boolean active() {return order!=null;}
    @Override public boolean canUse() {return arc.pending(orca.tickCount)&&ready();}
    @Override public boolean canContinueToUse() {return active()&&ready();}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {orca.getNavigation().stop();}
    @Override public void tick() {
        var move=arc.next(orca.level(),orca.position(),orca.getYRot(),orca.getDeltaMovement(),
                orca.tickCount,orca.getId(),ready());
        if(move==null) {stop();return;}
        order=move.aim;
        if(move.brake) orca.setDeltaMovement(orca.getDeltaMovement().multiply(.76,1,.76));
        orca.getMoveControl().setWantedPosition(order.x,order.y,order.z,PACE);
    }
    @Override public void stop() {
        arc.edge=null;
        if(order==null) return;
        var control=orca.getMoveControl();
        if(control.hasWanted()&&control.getSpeedModifier()==PACE&&control.getWantedX()==order.x
                &&control.getWantedY()==order.y&&control.getWantedZ()==order.z)
            control.setWantedPosition(orca.getX(),orca.getY(),orca.getZ(),0);
        order=null;
    }

    record Turn(Vec3 aim,boolean brake) {}

    static final class Arc {
        private BlockPos edge,low,high;
        private int offered,last,age,side;

        void offer(LevelReader sea,BlockPos cell,Vec3 feet,int tick) {
            edge=null;
            Vec3 d=feet.subtract(Vec3.atCenterOf(cell));
            if(d.horizontalDistanceSqr()<36||d.horizontalDistanceSqr()>225||Math.abs(d.y)>5) return;
            int depth=depth(sea,cell);
            if(depth==0||Beluga.harriable(depth)) return;
            edge=cell.immutable();
            offered=tick;
            age=0;
        }

        boolean pending(int now) {return edge!=null&&age==0&&now-offered>=0&&now-offered<=4;}

        private Turn end() {edge=null;return null;}

        Turn next(LevelReader sea,Vec3 feet,float yaw,Vec3 velocity,int now,int id,boolean ready) {
            if(!ready||edge==null||age>=LENGTH||(age==0?!pending(now):last+1!=now)
                    ||Math.abs(velocity.y)>.08||velocity.horizontalDistanceSqr()>.4*.4) return end();
            Vec3 delta=feet.subtract(Vec3.atCenterOf(edge)).multiply(1,0,1);
            if(delta.lengthSqr()<25||delta.lengthSqr()>324) return end();
            var out=delta.normalize();
            var tangent=new Vec3(-out.z,0,out.x);
            var forward=Vec3.directionFromRotation(0,yaw);
            if(age==0) {
                double dot=forward.dot(tangent);
                if(forward.dot(out)>.7) return end();
                side=Math.abs(dot)<.1?((id&1)==0?1:-1):dot>0?1:-1;
            }
            // Start parallel to the shelf. In the second half the heading gradually opens seaward.
            var course=tangent.scale(side).add(out.scale(.1+Math.max(0,age-24)/25.0));
            float desired=(float)Math.toDegrees(Math.atan2(course.z,course.x))-90;
            float next=Mth.approachDegrees(yaw,desired,6);
            var direction=Vec3.directionFromRotation(0,next);
            var aim=feet.add(direction.scale(1.5));
            if(!sea.hasChunkAt(edge)||!OrcaFamilyRoll.openFlank(sea,feet,aim,2,2)) return end();
            if(age%4==0) {
                int water=depth(sea,edge);
                if(water==0||Beluga.harriable(water)) return end();
            }
            if(!room(sea,feet,direction,velocity)) return end();
            last=now;
            age++;
            return new Turn(aim,Math.abs(Mth.wrapDegrees(desired-yaw))>24);
        }

        // Leave water for the flukes and paddles. A dorsal fin can break the surface but cannot cross ice.
        private boolean room(LevelReader sea,Vec3 feet,Vec3 f,Vec3 velocity) {
            var box=new AABB(feet.subtract(f.scale(5.35)),feet.add(f.scale(3.5)))
                    .inflate(Math.abs(f.z)*2.6,0,Math.abs(f.x)*2.6).expandTowards(velocity.scale(3));
            var min=BlockPos.containing(box.minX,box.minY-.6,box.minZ);
            var max=BlockPos.containing(box.maxX,box.maxY+3.7,box.maxZ);
            if(!sea.hasChunksAt(min,max)) return false;
            // Reuse the checked volume for at most three ticks, never for a newly swept cell.
            if(age%4!=0&&min.getX()>=low.getX()&&min.getY()>=low.getY()&&min.getZ()>=low.getZ()
                    &&max.getX()<=high.getX()&&max.getY()<=high.getY()&&max.getZ()<=high.getZ()) return true;
            low=min;
            high=max;
            for(var p:BlockPos.betweenClosed(low,high)) {
                var state=sea.getBlockState(p);
                if(!state.is(Blocks.WATER)&&!(p.getY()>=feet.y+2&&state.isAir())) return false;
            }
            return true;
        }
    }
}
