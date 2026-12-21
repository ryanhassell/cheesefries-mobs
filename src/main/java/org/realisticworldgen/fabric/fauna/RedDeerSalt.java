package org.realisticworldgen.fabric.fauna;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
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
        var f=pick.feet();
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

    private boolean visit() {
        var level=deer.level();
        long now=level.getGameTime();
        if(level.isClientSide()||now<next||deer.tickCount<40+80*deer.individual()||!deer.freeForSalt()
                ||!deer.getNavigation().isDone()||deer.getMoveControl().hasWanted())return false;
        next=now+RETRY+(int)(80*deer.individual());
        var terrain=ground.get();
        if(terrain.halite()==null&&terrain.pile()==null)return false;
        var claims=Spots.Claims.of(level);
        var pick=terrain.reserve(deer.position(),claims,deer.getUUID(),deer.getRandom(),now);
        if(pick==null)return false;
        if(!room(terrain,pick)) {
            pick.release(claims,deer.getUUID());
            return false;
        }
        site=stance(pick);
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
        return deer.level()==sites.level()&&deer.freeForSalt()&&(licking>0?licking<STAY:elapsed<LIMIT)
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

    void quitSalt() {
        if(site==null)return;
        site.release(book,deer.getUUID());
        if(deer.level()==sites.level()&&!deer.isPassenger()&&walk!=null&&walk.state()==Spots.State.MOVING)
            deer.getNavigation().stop();
        site=null;
        book=null;
        sites=null;
        walk=null;
        licking=0;
    }
    @Override public void stop() {
        if(site==null)super.stop();
        else quitSalt();
    }
}
