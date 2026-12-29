package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Spots;

/** MB-80 / NO-18b. An idle adult can visit a nearby dry pile or exposed halite on a stroll. */
final class RedDeerSalt extends WaterAvoidingRandomStrollGoal {
    static final int RETRY=200,LIMIT=120,STAY=96,COOLDOWN=2400;
    private final RedDeer deer;
    private final Supplier<SaigaRoute.Sites> ground;
    private SaigaRoute.Sites sites;
    private SaigaRoute.Site site;
    private Spots.Claims book;
    private Spots.Approach walk;
    private boolean shortStep;
    private int elapsed,licking;
    private long next;

    RedDeerSalt(RedDeer deer,Supplier<SaigaRoute.Sites> ground) {
        super(deer,.7,120);
        this.deer=deer;
        this.ground=ground;
    }

    int layers() {return licking==0?-1:site.layers();}

    // Put the forehooves behind the edge of the pile and leave room for the rack to sweep forward.
    static SaigaRoute.Site stance(SaigaRoute.Site pick) {
        return stance(pick,pick.feet());
    }
    private static SaigaRoute.Site stance(SaigaRoute.Site pick,BlockPos f) {
        var point=Vec3.atBottomCenterOf(f).add(.16*(f.getX()-pick.salt().getX()),0,.16*(f.getZ()-pick.salt().getZ()));
        return new SaigaRoute.Site(pick.salt(),f,point,pick.layers());
    }

    static boolean room(SaigaRoute.Sites sites,SaigaRoute.Site s) {
        var f=s.feet();
        var front=Direction.getApproximateNearest(s.salt().getX()-f.getX(),0,s.salt().getZ()-f.getZ());
        var back=f.relative(front.getOpposite());
        var level=sites.level();
        if(!level.hasChunkAt(back))return false;
        var floor=level.getBlockState(back.below());
        if(!floor.isFaceSturdy(level,back.below(),Direction.UP)||!floor.getFluidState().isEmpty()
                ||floor.is(Blocks.MAGMA_BLOCK)||floor.is(Blocks.CACTUS))return false;
        for(var p:BlockPos.betweenClosed(back.relative(front.getClockWise()),f.relative(front,2).relative(front.getCounterClockWise()))) {
            if(!level.hasChunkAt(p)||(!p.equals(s.salt())&&!level.getBlockState(p).isAir())
                    ||!level.getBlockState(p.above()).isAir()||!level.getBlockState(p.above(2)).isAir())return false;
        }
        return true;
    }

    // Keep the loosely chosen salt face. Its closest standing cell may lack rack or hind-foot
    // clearance. Only then check the other three sides, without another search or random roll.
    static SaigaRoute.Site reserve(SaigaRoute.Sites terrain,Vec3 from,Spots.Claims claims,UUID who,RandomSource random,long now) {
        return reserve(terrain,from,claims,who,random,now,false);
    }
    static SaigaRoute.Site reserve(SaigaRoute.Sites terrain,Vec3 from,Spots.Claims claims,UUID who,RandomSource random,long now,boolean nearby) {
        // Three rings cover the full second ring within Spots' 36-column budget.
        var pick=terrain.reserve(from,claims,who,random,now,nearby?3:SaigaRoute.SEARCH_RADIUS);
        if(pick==null)return null;
        var initial=stance(pick);
        if(nearby&&!Spots.arrived(from,initial.stand(),Spots.NEAR)) {
            pick.release(claims,who);
            return null;
        }
        if(room(terrain,pick))return initial;

        claims.release(pick.feet(),SaigaRoute.STAND,who);
        var centre=pick.salt().atY(pick.feet().getY());
        SaigaRoute.Site best=null;
        for(var side:Direction.Plane.HORIZONTAL) {
            var feet=centre.relative(side);
            if(feet.equals(pick.feet())||!claims.free(feet,SaigaRoute.STAND,who,1,now))continue;
            var candidate=stance(pick,feet);
            if(nearby&&!Spots.arrived(from,candidate.stand(),Spots.NEAR))continue;
            if(best!=null&&candidate.stand().distanceToSqr(from)>=best.stand().distanceToSqr(from))continue;
            if(terrain.valid(candidate)&&room(terrain,candidate))best=candidate;
        }
        if(best!=null&&claims.claim(best.feet(),SaigaRoute.STAND,who,1,now))return best;
        claims.release(pick.salt(),LooseSpots.LICK,who);
        return null;
    }

    private boolean visit() {
        var level=deer.level();
        long now=level.getGameTime();
        if(level.isClientSide()||now<next||deer.tickCount<40+80*deer.individual()||!deer.freeForSalt()
                ||!deer.getNavigation().isDone()||deer.getMoveControl().hasWanted())return false;
        next=now+RETRY+(int)(80*deer.individual());
        var terrain=ground.get();
        if(terrain.halite()==null&&terrain.pile()==null)return false;
        var claims=Spots.Claims.of(level);
        boolean alone=deer.mind().wants(Mind.Need.COMPANY);
        var pick=reserve(terrain,deer.position(),claims,deer.getUUID(),deer.getRandom(),now,alone);
        if(pick==null)return false;
        shortStep=alone;
        site=pick;
        book=claims;
        sites=terrain;
        return true;
    }

    @Override public boolean canUse() {return visit()||super.canUse();}
    @Override public boolean requiresUpdateEveryTick() {return site!=null;}
    @Override public void start() {
        if(site==null) {super.start();return;}
        elapsed=licking=0;
        walk=Spots.approach(deer,site.stand(),.55);
    }
    @Override public boolean canContinueToUse() {
        if(site==null)return super.canContinueToUse();
        if(deer.level()!=sites.level()||!deer.freeForSalt())return false;
        // Never turn a short visit into a path request, even if nudged out of reach.
        if((shortStep||deer.mind().wants(Mind.Need.COMPANY))
                &&(!deer.getNavigation().isDone()||!Spots.arrived(deer,site.stand(),Spots.NEAR)
                ||deer.getMoveControl().hasWanted()&&!ourMove()))return false;
        return (licking>0?licking<STAY:elapsed<LIMIT)
                &&deer.position().distanceToSqr(site.stand())<9*9&&walk.state()!=Spots.State.GAVE_UP
                &&(walk.state()!=Spots.State.ARRIVED||deer.getNavigation().isDone())&&sites.valid(site);
    }
    @Override public void tick() {
        if(site==null)return;
        long now=deer.level().getGameTime();
        if(!canContinueToUse()||elapsed++%10==0&&(!room(sites,site)
                ||!book.refresh(site.salt(),LooseSpots.LICK,deer.getUUID(),now)
                ||!book.refresh(site.feet(),SaigaRoute.STAND,deer.getUUID(),now))) {quitSalt();return;}
        if(walk.state()==Spots.State.MOVING) {
            var f=site.feet();
            if(!deer.level().hasChunksAt(Math.min(deer.getBlockX(),f.getX()),Math.min(deer.getBlockZ(),f.getZ()),
                    Math.max(deer.getBlockX(),f.getX()),Math.max(deer.getBlockZ(),f.getZ()))) {quitSalt();return;}
            if(walk.tick()!=Spots.State.ARRIVED)return;
        }
        var stand=site.stand();
        double speed=deer.getDeltaMovement().horizontalDistance();
        if(deer.position().distanceToSqr(stand)>.16||Math.abs(stand.y-deer.getY())>.01) {quitSalt();return;}
        if(!Spots.arrived(deer,stand,.07)) {
            if(licking>0)quitSalt();
            else if(speed<.03)deer.getMoveControl().setWantedPosition(stand.x,stand.y,stand.z,.15);
            return;
        }
        var face=site.salt();
        float yaw=(float)Math.toDegrees(Math.atan2(deer.getX()-face.getX()-.5,face.getZ()+.5-deer.getZ()));
        deer.setYRot(Mth.approachDegrees(deer.getYRot(),yaw,15));
        deer.setYHeadRot(deer.getYRot());
        deer.setYBodyRot(deer.getYRot());
        if(Mth.degreesDifferenceAbs(yaw,deer.getYRot())>2||speed>.003) {
            if(licking>0)quitSalt();
            return;
        }
        if(licking==0) {
            if(!room(sites,site)) {quitSalt();return;}
            next=now+COOLDOWN;
        }
        licking++;
    }

    private boolean ourMove() {
        var move=deer.getMoveControl();
        var stand=site.stand();
        return move.getWantedX()==stand.x&&move.getWantedY()==stand.y&&move.getWantedZ()==stand.z;
    }

    void quitSalt() {
        if(site==null)return;
        site.release(book,deer.getUUID());
        if(deer.level()==sites.level()&&!deer.isPassenger()) {
            if(deer.getNavigation().isDone()&&deer.getMoveControl().hasWanted()&&ourMove())
                deer.getMoveControl().setWait();
            if(!shortStep&&walk!=null&&walk.state()==Spots.State.MOVING)deer.getNavigation().stop();
        }
        site=null;
        book=null;
        sites=null;
        walk=null;
        shortStep=false;
        licking=0;
    }
    @Override public void stop() {
        if(site==null)super.stop();
        else quitSalt();
    }
}
