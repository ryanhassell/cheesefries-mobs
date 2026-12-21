package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MineralLicks;
import org.realisticworldgen.fabric.mob.Spots;

/** PT-4. A short step to an exposed lick, sharing the face and stance claims with the smaller grazers. */
final class MooseSaltGoal extends Goal {
    static final int DURATION=80,RETRY=320,COOLDOWN=2400;
    private final Moose moose;
    private final Supplier<SaigaRoute.Sites> ground;
    private SaigaRoute.Sites terrain;
    private SaigaRoute.Site site;
    private Spots.Claims claims;
    private long next;
    private int elapsed,licking;

    MooseSaltGoal(Moose moose,Supplier<SaigaRoute.Sites> ground) {
        this.moose=moose;
        this.ground=ground;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    // A lowered adult nose reaches 1.21–1.23 blocks forward. Leave the forehooves on level ground
    // just behind the pile, with room for the splayed legs, the rear feet and the rack's downward arc.
    static SaigaRoute.Site stance(SaigaRoute.Site s) {
        var feet=s.feet();
        var stand=Vec3.atBottomCenterOf(feet).add((feet.getX()-s.salt().getX())*.43,0,(feet.getZ()-s.salt().getZ())*.43);
        return new SaigaRoute.Site(s.salt(),feet,stand,s.layers());
    }
    static boolean clear(SaigaRoute.Sites sites,SaigaRoute.Site s) {
        var level=sites.level();
        var feet=s.feet();
        var front=Direction.getApproximateNearest(s.salt().getX()-feet.getX(),0,s.salt().getZ()-feet.getZ());
        var corner=feet.relative(front.getOpposite()).relative(front.getClockWise());
        var far=feet.relative(front,2).relative(front.getCounterClockWise());
        for(var p:BlockPos.betweenClosed(corner,far)) {
            if(!level.hasChunkAt(p))return false;
            if((!p.equals(s.salt())&&!level.getBlockState(p).isAir())
                    ||!level.getBlockState(p.above()).isAir()||!level.getBlockState(p.above(2)).isAir())return false;
            int forward=(p.getX()-feet.getX())*front.getStepX()+(p.getZ()-feet.getZ())*front.getStepZ();
            if(forward<=0) {
                var floor=p.below();
                var state=level.getBlockState(floor);
                if(!state.isFaceSturdy(level,floor,Direction.UP)||!state.getFluidState().isEmpty()
                        ||state.is(Blocks.MAGMA_BLOCK)||state.is(Blocks.CACTUS))return false;
            }
        }
        return true;
    }

    private boolean ready() {
        return moose.isAlive()&&!moose.isBaby()&&!moose.isNoAi()&&moose.getScale()==1&&moose.freeForSalt()
                &&moose.onGround()&&!moose.isInWater()&&!moose.isInLava()&&!moose.isOnFire()&&!moose.isInPowderSnow
                &&!moose.isPassenger()&&!moose.isVehicle()&&!moose.isLeashed()&&!moose.isInLove()&&moose.hurtTime==0
                &&moose.getTarget()==null&&moose.getNavigation().isDone()&&moose.mind().need()==Mind.Need.NONE
                &&moose.mind().fear()<.2F&&moose.mind().awake(moose)>.5;
    }
    @Override public boolean canUse() {
        var level=moose.level();
        long now=level.getGameTime();
        if(level.isClientSide()||now<next||moose.tickCount<40+80*moose.individual()
                ||moose.getMoveControl().hasWanted()||!ready())return false;
        next=now+RETRY+moose.getRandom().nextInt(100);
        var sites=ground.get();
        if(sites.halite()==null&&sites.pile()==null)return false;
        var book=Spots.Claims.of(level);
        var id=moose.getUUID();
        var from=moose.position();
        // A radius-four scan covers the full third ring within the shared column budget.
        // The moose only takes a step of at most sqrt(2) blocks and never starts a path.
        var salt=MineralLicks.faceSpot(new Spots.LevelEnv(level),p->{
            var candidate=sites.plan(p,from,book,id,now);
            return candidate!=null&&stance(candidate).stand().distanceToSqr(from)<=2;
        },book,id,moose.blockPosition(),4,1,0,moose.getRandom(),now);
        if(salt==null)return false;
        var chosen=sites.plan(salt,from,book,id,now);
        if(chosen==null||!clear(sites,chosen)||!book.claim(chosen.feet(),SaigaRoute.STAND,id,1,now)) {
            book.release(salt,LooseSpots.LICK,id);
            return false;
        }
        site=stance(chosen);
        terrain=sites;
        claims=book;
        return true;
    }
    @Override public void start() {elapsed=licking=0;}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {
        return site!=null&&moose.level()==terrain.level()&&ready()&&licking<DURATION&&(licking>0||elapsed<60)
                &&moose.position().distanceToSqr(site.stand())<=2&&terrain.valid(site);
    }
    @Override public void tick() {
        long now=moose.level().getGameTime();
        if(!canContinueToUse()||elapsed++%5==0&&(!clear(terrain,site)
                ||!claims.refresh(site.salt(),LooseSpots.LICK,moose.getUUID(),now)
                ||!claims.refresh(site.feet(),SaigaRoute.STAND,moose.getUUID(),now))) {stop();return;}
        var stand=site.stand();
        double speed=moose.getDeltaMovement().horizontalDistance();
        if(Math.abs(moose.getY()-stand.y)>.005) {stop();return;}
        double gap=moose.position().distanceTo(stand);
        if(gap>.055) {
            if(licking>0)stop();
            else if(speed<.028||gap>.35)moose.getMoveControl().setWantedPosition(stand.x,stand.y,stand.z,Math.min(.48,gap*1.25));
            return;
        }
        var face=Vec3.atBottomCenterOf(site.salt()).add(0,site.layers()==0?1:site.layers()*.125,0);
        float yaw=(float)Math.toDegrees(Math.atan2(moose.getX()-face.x,face.z-moose.getZ()));
        moose.getLookControl().setLookAt(face.x,face.y,face.z);
        moose.setYRot(Mth.approachDegrees(moose.getYRot(),yaw,12));
        moose.setYBodyRot(moose.getYRot());
        if(Math.abs(Mth.wrapDegrees(moose.getYRot()-yaw))>1||speed>.003) {
            if(licking>0)stop();
            return;
        }
        if(licking++==0) {
            moose.salt(site.layers());
            next=now+COOLDOWN;
        }
    }
    @Override public void stop() {
        if(site==null)return;
        var move=moose.getMoveControl();
        var stand=site.stand();
        if(move.hasWanted()&&moose.getNavigation().isDone()&&move.getWantedX()==stand.x
                &&move.getWantedY()==stand.y&&move.getWantedZ()==stand.z)move.setWait();
        site.release(claims,moose.getUUID());
        moose.salt(-1);
        site=null;
        claims=null;
        terrain=null;
    }
}
