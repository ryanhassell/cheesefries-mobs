package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.MuskOx;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.MineralLicks;
import org.realisticworldgen.fabric.mob.Spots;

/** MB-80 / NO-18b. A short step to salt at grazing time. Never divert a herd path or delay a ring. */
public final class MuskOxSalt {
    static final int APPROACH=60;
    private final SaigaRoute.Sites ground;
    private final SaigaRoute.Site site;
    private final Spots.Claims claims;
    private final UUID owner;
    private int elapsed,laps;
    private boolean steering;

    private MuskOxSalt(SaigaRoute.Sites ground,SaigaRoute.Site site,Spots.Claims claims,UUID owner) {
        this.ground=ground;
        this.site=site;
        this.claims=claims;
        this.owner=owner;
    }

    private static boolean free(MuskOx ox) {
        return ox.isAlive()&&!ox.isBaby()&&!ox.isNoAi()&&ox.getScale()==1&&ox.onGround()
                &&!ox.isPassenger()&&!ox.isVehicle()&&!ox.isLeashed()&&!ox.isInLove()
                &&!ox.isInWater()&&!ox.isInLava()&&!ox.isOnFire()&&!ox.isInPowderSnow
                &&!ox.displaying()&&!ox.alarmed()&&!ox.charging()&&ox.getTarget()==null&&ox.hurtTime==0
                &&ox.getNavigation().isDone();
    }

    // The ordinary low head already reaches .15 above the ground. Avoid taller piles.
    static SaigaRoute.Site stance(SaigaRoute.Site s,Vec3 from) {
        if(s==null||s.layers()>1)return null;
        var feet=s.feet();
        double back=s.layers()==0?.15:.43;
        var at=Vec3.atBottomCenterOf(feet).add((feet.getX()-s.salt().getX())*back,0,(feet.getZ()-s.salt().getZ())*back);
        if(Math.abs(at.y-from.y)>.01||at.distanceToSqr(from)>.75*.75)return null;
        return new SaigaRoute.Site(s.salt(),feet,at,s.layers());
    }

    // A broad, level stance and room to turn the horns. Check loaded columns before any block reads.
    static boolean clear(SaigaRoute.Sites ground,SaigaRoute.Site s) {
        var level=ground.level();
        var f=s.feet();
        var front=Direction.getApproximateNearest(s.salt().getX()-f.getX(),0,s.salt().getZ()-f.getZ());
        var a=f.relative(front.getOpposite()).relative(front.getClockWise());
        var b=f.relative(front,2).relative(front.getCounterClockWise());
        for(var p:BlockPos.betweenClosed(a,b)) {
            if(!level.hasChunkAt(p)||(!p.equals(s.salt())&&!level.getBlockState(p).isAir())
                    ||!level.getBlockState(p.above()).isAir())return false;
            if((p.getX()-f.getX())*front.getStepX()+(p.getZ()-f.getZ())*front.getStepZ()>0)continue;
            var floor=p.below();
            var block=level.getBlockState(floor);
            if(!block.isFaceSturdy(level,floor,Direction.UP)||!block.getFluidState().isEmpty()
                    ||block.is(Blocks.MAGMA_BLOCK)||block.is(Blocks.CACTUS))return false;
        }
        return true;
    }

    public static MuskOxSalt find(MuskOx ox) {
        if(ox.level().isClientSide()||!free(ox)||ox.getMoveControl().hasWanted()
                ||ox.getDeltaMovement().horizontalDistanceSqr()>.0004)return null;
        var ground=SaigaRoute.Sites.registered(ox.level());
        if(ground.halite()==null&&ground.pile()==null)return null;
        var book=Spots.Claims.of(ox.level());
        var from=ox.position();
        var id=ox.getUUID();
        long now=ox.level().getGameTime();
        var salt=MineralLicks.faceSpot(new Spots.LevelEnv(ox.level()),
                p->stance(ground.plan(p,from,book,id,now),from)!=null,
                book,id,ox.blockPosition(),3,1,0,ox.getRandom(),now);
        if(salt==null)return null;
        var pick=stance(ground.plan(salt,from,book,id,now),from);
        if(pick==null||!clear(ground,pick)||!book.claim(pick.feet(),SaigaRoute.STAND,id,1,now)) {
            book.release(salt,LooseSpots.LICK,id);
            return null;
        }
        return new MuskOxSalt(ground,pick,book,id);
    }

    public int layers() {return site.layers();}
    public boolean licking() {return laps>0;}

    private boolean ourStep(MuskOx ox) {
        var move=ox.getMoveControl();
        var to=site.stand();
        return steering&&move.getWantedX()==to.x&&move.getWantedY()==to.y&&move.getWantedZ()==to.z;
    }

    public boolean tick(MuskOx ox) {
        if(ox.level()!=ground.level()||!owner.equals(ox.getUUID())||!free(ox)
                ||(licking()?laps>=MuskOx.GRAZE_TICKS:elapsed>=APPROACH))return false;
        var to=site.stand();
        if(ox.getMoveControl().hasWanted()&&!ourStep(ox))return false;
        if(Math.abs(to.y-ox.getY())>.01||ox.position().distanceToSqr(to)>.75*.75||!ground.valid(site))return false;
        long now=ox.level().getGameTime();
        if(elapsed++%10==0&&(!clear(ground,site)||!claims.refresh(site.salt(),LooseSpots.LICK,owner,now)
                ||!claims.refresh(site.feet(),SaigaRoute.STAND,owner,now)))return false;
        double speed=ox.getDeltaMovement().horizontalDistance();
        if(!Spots.arrived(ox,to,.06)) {
            if(licking()||speed>.12)return false;
            if(speed<.035) {
                steering=true;
                ox.getMoveControl().setWantedPosition(to.x,to.y,to.z,.23);
            }
            return true;
        }
        var p=site.salt();
        float yaw=(float)Math.toDegrees(Math.atan2(ox.getX()-p.getX()-.5,p.getZ()+.5-ox.getZ()));
        float facing=Mth.approachDegrees(ox.getYRot(),yaw,12);
        ox.setYRot(facing);
        ox.setYHeadRot(facing);
        ox.setYBodyRot(facing);
        if(speed>.003||Mth.degreesDifferenceAbs(facing,yaw)>1)return !licking();
        if(!licking()&&!clear(ground,site))return false;
        laps++;
        return true;
    }

    public void release(MuskOx ox) {
        site.release(claims,owner);
        var move=ox.getMoveControl();
        if(move.hasWanted()&&ourStep(ox))
            move.setWantedPosition(ox.getX(),ox.getY(),ox.getZ(),0);
    }
}
