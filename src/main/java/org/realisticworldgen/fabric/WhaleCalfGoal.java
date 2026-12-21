package org.realisticworldgen.fabric;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.BlowGoal;
import org.realisticworldgen.fabric.mob.LungeGoal;
import org.realisticworldgen.fabric.mob.SwimControl;

/** R319. A calf falls into step just behind its parent's shoulder on an
 * open-water crossing. Breath, food and escape own the higher priorities. */
final class WhaleCalfGoal extends Goal {
    // Allow for the long pectorals of BOTH animals, not just their hitboxes.
    static final double FLANK=8.4,TRAIL=2.8;
    static final int RETRY=24;
    private final Whale calf;
    private Whale adult;
    private int nextTry,side;
    private Vec3 wanted;

    WhaleCalfGoal(Whale calf) {
        this.calf=calf;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override public boolean canUse() {
        if(!calf.isBaby()||calf.parent()==null||calf.tickCount<nextTry
                ||!(calf.level() instanceof ServerLevel sea))return false;
        nextTry=calf.tickCount+RETRY;
        // UUID lookup only sees tracked entities. No search or substitute
        // parent when a family is separated by a dimension or unloaded sea.
        if(!(sea.getEntity(calf.parent()) instanceof Whale parent)||parent==calf
                ||calf.distanceToSqr(parent)>18*18)return false;
        var young=read(calf);
        var guide=read(parent);
        side=nearSide(young.feet,guide,calf.getId());
        if(course(sea,young,guide,side)==null)return false;
        adult=parent;
        return true;
    }
    @Override public void start() {calf.getNavigation().stop();}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {
        return adult!=null&&adult.getUUID().equals(calf.parent())&&adult.level()==calf.level()
                &&calf.isBaby()&&calf.isAlive()&&adult.isAlive()&&!adult.isBaby();
    }
    @Override public void tick() {
        // Running goals can tick between selector passes. Never keep the
        // old order when a breath starts or the next column disappears.
        if(!canContinueToUse()) {stop();return;}
        var young=read(calf);
        var guide=read(adult);
        var order=course(calf.level(),young,guide,side);
        if(order==null) {stop();return;}
        // Only an actual, clear swim order can ask the parent to ease its own crossing.
        // Only an unobstructed order to the recorded parent can start a shared stroke.
        calf.strokes.observe(calf.tickCount,adult.getId(),young,guide);
        adult.rejoin.observe(calf.level().getGameTime(),calf.getUUID(),young,guide);
        wanted=order.point;
        calf.getMoveControl().setWantedPosition(wanted.x,wanted.y,wanted.z,order.speed);
    }
    @Override public void stop() {
        if(adult==null)return;
        calf.strokes.clear();
        adult.rejoin.release(calf.level().getGameTime(),calf.getUUID());
        adult=null;
        nextTry=calf.tickCount+RETRY;
        var control=calf.getMoveControl();
        if(wanted!=null&&control.getWantedX()==wanted.x&&control.getWantedY()==wanted.y
                &&control.getWantedZ()==wanted.z)
            control.setWantedPosition(calf.getX(),calf.getY(),calf.getZ(),0);
        wanted=null;
    }

    record Swimmer(Vec3 feet,Vec3 forward,Vec3 drift,double turn,boolean young,boolean calm,
                   Whale.Work work,BlowGoal.Breath breath,boolean due,LungeGoal.Phase hunt) {
        boolean cruising() {
            return calm&&!due&&breath==BlowGoal.Breath.DOWN&&hunt==LungeGoal.Phase.NONE&&work==Whale.Work.CRUISE;
        }
    }
    static Swimmer read(Whale w) {
        boolean calm=w.isAlive()&&!w.isNoAi()&&w.isInWater()&&w.isUnderWater()&&w.getScale()==1
                &&!w.isPassenger()&&!w.isVehicle()&&!w.horizontalCollision&&!w.verticalCollision
                &&!w.displaying()&&w.hurtTime==0&&w.getLastHurtByMob()==null&&w.getTarget()==null
                &&w.mind().threat()==null&&w.mind().fear()<.3F;
        return new Swimmer(w.position(),Vec3.directionFromRotation(0,w.yBodyRot),w.getDeltaMovement(),
                Math.toRadians(Mth.wrapDegrees(w.yBodyRot-w.yBodyRotO)),w.isBaby(),calm,w.working(),w.blowGoal().breath(),w.blowGoal().canUse(),w.lungeGoal().phase());
    }
    private static Vec3 across(Vec3 forward) {return new Vec3(forward.z,0,-forward.x);}
    static int nearSide(Vec3 feet,Swimmer guide,int id) {
        double offset=feet.subtract(guide.feet).dot(across(guide.forward));
        return offset==0?(id%2==0?1:-1):offset>0?1:-1;
    }

    record Course(Vec3 point,double speed) {}
    static Course course(LevelReader sea,Swimmer young,Swimmer guide,int side) {
        if(!young.young||guide.young||!young.cruising()||!guide.cruising())return null;
        var delta=young.feet.subtract(guide.feet);
        var axis=guide.forward;
        var outward=across(axis).scale(side);
        double off=delta.dot(outward),along=delta.dot(axis);
        double pace=guide.drift.dot(axis)/SwimControl.DRAG;
        if(!(young.drift.lengthSqr()<=.24*.24)||!(delta.lengthSqr()<=20*20)||Math.abs(delta.y)>4
                ||off<0||young.forward.dot(axis)<.45||!(Math.abs(guide.turn)<=.05)
                ||pace<.05||pace>.19||Math.abs(guide.drift.y)>.035||Math.abs(guide.drift.dot(outward))>.04)
            return null;
        // Match forward travel before correcting the gap. A calf in the
        // wake moves out first instead of cutting across the flukes.
        // The outer flank travels farther on a bend. Rotate the offset
        // along with the adult to avoid sliding inward on every turn.
        double bend=side*Math.clamp(guide.turn,-.006,.006);
        double ahead=Math.clamp(pace+FLANK*bend-(TRAIL+along)*.035,.04,.21);
        if(off<FLANK-1&&along< -TRAIL)ahead=Math.min(ahead,pace);
        double lateral=Math.clamp(guide.drift.dot(outward)/SwimControl.DRAG+TRAIL*bend+(FLANK-off)*.04,-.10,.12);
        double lift=Math.clamp(guide.drift.y/SwimControl.DRAG+(.8-delta.y)*.04,-.05,.05);
        var swim=axis.scale(ahead).add(outward.scale(lateral)).add(0,lift,0);
        var point=young.feet.add(swim.normalize().scale(2));
        // Whale.travelInWater keeps 90% of each stroke. The modifier is
        // relative to the same .02 in-water factor as the migration goal.
        double speed=Math.min(1.22,swim.length()*(1-SwimControl.DRAG)/(.02*Whale.SWIM_SPEED));
        return clear(sea,young,guide,point)?new Course(point,speed):null;
    }

    private static boolean clear(LevelReader sea,Swimmer young,Swimmer guide,Vec3 point) {
        var body=new AABB(young.feet,point).inflate(.91,0,.91).expandTowards(0,1.81,0)
                .expandTowards(young.drift.scale(4));
        var pair=body.minmax(new AABB(young.feet,guide.feet).inflate(2,4,2));
        if(!sea.hasChunksAt(BlockPos.containing(pair.minX,pair.minY,pair.minZ),
                BlockPos.containing(pair.maxX,pair.maxY,pair.maxZ)))return false;
        for(var p:BlockPos.betweenClosed(BlockPos.containing(body.minX,body.minY,body.minZ),
                BlockPos.containing(body.maxX,body.maxY,body.maxZ)))
            if(!sea.getBlockState(p).is(Blocks.WATER))return false;
        // Don't pair through a reef wall even when both swimmers have room.
        var from=young.feet.add(0,.9,0);
        var to=guide.feet.add(0,1.7,0);
        int n=(int)Math.ceil(from.distanceTo(to)*2);
        var at=new BlockPos.MutableBlockPos();
        for(int i=0;i<=n;i++) {
            var v=from.lerp(to,i/(double)Math.max(1,n));
            if(!sea.getBlockState(at.set(v.x,v.y,v.z)).is(Blocks.WATER))return false;
        }
        return true;
    }
}
