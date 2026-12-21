package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** A calf tucks in behind its mother's near shoulder during a quiet haul-out.
 * Only the calf walks. Both temporarily yield their ordinary heap movement. */
final class WalrusShelter extends Goal {
    static final int REST=160,APPROACH=178,COOLDOWN=720;
    static final double SIDE=1.19,BACK=1.14;
    private final Walrus self;
    private Walrus candidate;
    private WalrusShelter partner;
    private int side,retry,again,started,rest;
    private float yaw;
    private Vec3 anchor,origin,behind;
    private MoveControl<?> steering;
    private Vec3 destination;
    private double approachSpeed;

    WalrusShelter(Walrus self) {
        this.self=self;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    boolean paired() {return partner!=null;}
    // Let the nine-tick lean unwind before the heap turns two muzzles together.
    boolean mayHeap() {return !paired()&&self.tickCount>=again-COOLDOWN+10;}
    private boolean free() {return !paired()&&self.tickCount>=again&&self.canRestWithFamily();}

    @Override public boolean canUse() {
        if(!self.isBaby()||!free()||--retry>0) return false;
        retry=12;
        var cow=self.motherOf();
        if(cow==null||cow.isBaby()||cow.level()!=self.level()||!cow.shelter().free()
                ||!cow.getNavigation().isDone()||self.distanceToSqr(cow)>20||Math.abs(cow.getY()-self.getY())>.02
                ||cow.getDeltaMovement().horizontalDistanceSqr()>.0064) return false;
        yaw=cow.yBodyRot;
        var ahead=Vec3.directionFromRotation(0,yaw);
        var across=new Vec3(ahead.z,0,-ahead.x);
        var delta=self.position().subtract(cow.position());
        double lateral=delta.dot(across);
        // Never cross her face or try to squeeze through her body to reach the far side.
        if(Math.abs(lateral)<.65||delta.dot(ahead)>0) return false;
        side=lateral>0?1:-1;
        origin=cow.position();
        anchor=origin.subtract(ahead.scale(BACK)).add(across.scale(SIDE*side));
        // Turn in from behind. Walking straight towards the shoulder would put
        // a sideways calf's snout through the flank for the last few steps.
        behind=lateral*side>SIDE+.20||delta.dot(ahead)>-.95?anchor.subtract(ahead.scale(.96)):null;
        if(!clear(cow)) return false;
        candidate=cow;
        return true;
    }

    // A short straight approach over continuous, dry ground. No path around an
    // obstacle, step off a ledge, swim across a channel or squeeze past another animal.
    private boolean clear(Walrus cow) {
        var level=self.level();
        var lane=new AABB(self.position(),anchor);
        if(behind!=null) lane=lane.minmax(new AABB(behind,behind));
        lane=lane.inflate(.48,0,.48);
        int floor=Mth.floor(anchor.y-.01);
        var low=BlockPos.containing(lane.minX,floor,lane.minZ);
        var high=BlockPos.containing(lane.maxX,floor+1,lane.maxZ);
        if(!level.hasChunksAt(low,high)) return false;
        for(var p:BlockPos.betweenClosed(low,high)) {
            var state=level.getBlockState(p);
            if(p.getY()==floor) {
                if(!state.isFaceSturdy(level,p,Direction.UP)||state.is(Blocks.MAGMA_BLOCK)
                        ||!state.getFluidState().isEmpty()) return false;
            } else if(!state.isAir()) return false;
        }
        if(rest>0&&rest%10!=0) return true;
        return level.getEntitiesOfClass(LivingEntity.class,lane.expandTowards(0,.85,0),
                e->e!=self&&e!=cow&&e.isAlive()&&!e.isSpectator()).isEmpty();
    }

    @Override public void start() {
        partner=candidate.shelter();
        candidate=null;
        partner.partner=this;
        started=self.tickCount;
        partner.started=partner.self.tickCount;
        partner.yaw=yaw;
        rest=0;
        self.getNavigation().stop();
    }

    void checkPair() {
        var other=partner.self;
        if(!self.canRestWithFamily()||!other.canRestWithFamily()||self.level()!=other.level()
                ||self.isBaby()==other.isBaby()||self.distanceToSqr(other)>21
                ||Math.abs((self.tickCount-started)-(other.tickCount-partner.started))>3) {
            release();
            return;
        }
        if(!self.isBaby()) turn(yaw);
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {return paired();}
    @Override public void stop() {release();}
    void release() {
        if(!paired()) return;
        var other=partner;
        stopApproach();
        other.stopApproach();
        partner=null;
        other.partner=null;
        rest=other.rest=0;
        self.leanTo(0);
        other.self.leanTo(0);
        again=self.tickCount+COOLDOWN;
        other.again=other.self.tickCount+COOLDOWN;
    }

    // Either animal may release the pair. Only retire the calf's own last approach order.
    private void stopApproach() {
        if(steering==null) return;
        if(steering.hasWanted()&&steering.getSpeedModifier()==approachSpeed&&steering.getWantedX()==destination.x
                &&steering.getWantedY()==destination.y&&steering.getWantedZ()==destination.z) steering.setWait();
        steering=null;
        destination=null;
    }

    private void turn(float yaw) {
        self.setYRot(Mth.approachDegrees(self.getYRot(),yaw,12));
        self.setYHeadRot(Mth.approachDegrees(self.getYHeadRot(),yaw,12));
        self.setYBodyRot(Mth.approachDegrees(self.yBodyRot,yaw,12));
    }

    @Override public void tick() {
        if(!paired()) return;
        // The selector can tick us before either animal's post-AI check. Bound the lane before scanning.
        checkPair();
        if(!paired()) return;
        var cow=partner.self;
        double gap=self.position().distanceTo(anchor);
        if(self.motherOf()!=cow||!cow.getNavigation().isDone()||cow.distanceToSqr(origin)>.0016||!clear(cow)) {
            release();
            return;
        }
        if(rest>0) {
            if(++rest>=REST||gap>.14) {release();return;}
        } else {
            if(self.tickCount-started>=APPROACH) {release();return;}
            // Brace with the front paddles before turning or stopping. On ice the
            // last stride otherwise carries the calf past its berth and it circles.
            if(self.distanceToSqr(behind==null?anchor:behind)<.4*.4)
                self.setDeltaMovement(self.getDeltaMovement().multiply(.80,1,.80));
            if(behind!=null&&self.distanceToSqr(behind)<.055*.055) behind=null;
            if(behind!=null||gap>.05) {
                var to=behind!=null?behind:anchor;
                var delta=to.subtract(self.position());
                float heading=(float)(Mth.atan2(delta.z,delta.x)*Mth.RAD_TO_DEG)-90;
                if(Mth.degreesDifferenceAbs(self.getYRot(),heading)>14) turn(heading);
                else {
                    steering=self.getMoveControl();
                    destination=to;
                    approachSpeed=Math.clamp(.55+.8*delta.length(),.9,1.20);
                    steering.setWantedPosition(to.x,to.y,to.z,approachSpeed);
                }
                return;
            }
            stopApproach();
        }
        turn(yaw);
        if(rest==0&&Mth.degreesDifferenceAbs(self.yBodyRot,yaw)<5&&self.getDeltaMovement().horizontalDistanceSqr()<.0004) {
            rest=1;
            self.leanTo(-side);
            cow.leanTo(side);
        }
    }
}
