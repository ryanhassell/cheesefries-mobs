package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.WallowGoal;

import java.util.EnumSet;
import java.util.UUID;

/** A calf that saw a roll can have one turn on the same patch after the adult vacates it.
 * The adult supplies the event, so idle calves never scan for wallows or for teachers. */
final class BisonCalfWallowGoal extends Goal {
    static final double WATCH=7,CLEAR=2.5,STAY=9;
    static final int WAIT=200,APPROACH=100;
    private final Bison animal;
    // Adult side. A completed lesson belongs to just the calf that watched the kick.
    private BlockPos patch;
    private UUID witness;
    // Calf side. Do not hold entity references or resume a roll from saved data.
    record Turn(UUID adult,BlockPos spot,long offered) {
        boolean recent(long now) {return now>=offered&&now-offered<=WAIT;}
        boolean reserve(Spots.Claims claims,UUID calf,long now) {
            return recent(now)&&claims.claim(spot,WallowGoal.CLAIM,calf,WallowGoal.CAPACITY,now);
        }
        boolean retain(Spots.Claims claims,UUID calf,long now) {
            return claims.refresh(spot,WallowGoal.CLAIM,calf,now);
        }
        void release(Spots.Claims claims,UUID calf) {claims.release(spot,WallowGoal.CLAIM,calf);}
        boolean together(Vec3 calf,Vec3 teacher) {
            return teacher.distanceToSqr(calf)<=STAY*STAY&&teacher.distanceToSqr(Vec3.atBottomCenterOf(spot))<=STAY*STAY
                    &&Math.abs(teacher.y-spot.getY())<=1.25;
        }
        boolean clearOfAdult(Vec3 teacher) {
            return teacher.subtract(Vec3.atBottomCenterOf(spot)).horizontalDistanceSqr()>=CLEAR*CLEAR;
        }
    }
    private Turn turn;
    private Spots.Claims claims;
    private long nextTurn;
    private int walking,roll;

    BisonCalfWallowGoal(Bison animal) {
        this.animal=animal;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    /** WallowGoal can stop within sqrt(1.8) of its target. Recover only this adult's
     * existing reservation, at its own elevation, even on the edge of a dirt patch. */
    static BlockPos reserved(Spots.Claims claims,UUID owner,Vec3 feet,long now) {
        BlockPos centre=BlockPos.containing(feet);
        for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) {
            var cell=centre.offset(x,0,z);
            if(Vec3.atBottomCenterOf(cell).distanceToSqr(feet)<=1.81
                    &&claims.refresh(cell,WallowGoal.CLAIM,owner,now)) return cell;
        }
        return null;
    }

    static boolean finished(int previous,int tick) {
        return previous==WallowGoal.TOTAL-1&&tick==-1;
    }

    void adultTick(ServerLevel level,int previous,int tick) {
        long now=level.getGameTime();
        if(tick==0) {
            patch=reserved(Spots.Claims.of(level),animal.getUUID(),animal.position(),now);
            witness=null;
        }
        if(patch==null) return;
        if(!fit(animal)||animal.position().distanceToSqr(Vec3.atBottomCenterOf(patch))>1.81
                ||!dryDay(level,patch)) {
            patch=null;
            return;
        }
        if(tick==WallowGoal.ROLL_END&&safe(level,patch)) {
            double best=Double.POSITIVE_INFINITY;
            for(var calf:level.getEntitiesOfClass(Bison.class,animal.getBoundingBox().inflate(WATCH),Bison::isBaby)) {
                double distance=animal.distanceToSqr(calf);
                if(distance<best&&canWatch(calf,now)) {
                    best=distance;
                    witness=calf.getUUID();
                }
            }
        }
        // The last tick and -1 are written in the same server tick. An interruption also
        // writes -1, but must never invite a calf to the unfinished roll.
        if(tick<0) {
            if(finished(previous,tick)&&witness!=null&&level.getEntity(witness) instanceof Bison calf
                    &&canWatch(calf,now)&&safe(level,patch)) {
                calf.calfWallow().turn=new Turn(animal.getUUID(),patch,now);
            }
            patch=null;
            witness=null;
        }
    }

    private static boolean fit(Bison bison) {
        return bison.isAlive()&&!bison.isNoAi()&&bison.calm()&&bison.onGround()
                &&!bison.isInWater()&&!bison.isInLava()&&!bison.isOnFire()&&!bison.isPassenger()&&!bison.isVehicle();
    }

    static boolean available(boolean young,boolean calm,Mind.Need need,MobBehaviour.Doing doing,long now,long next) {
        return young&&calm&&need==Mind.Need.NONE&&doing==MobBehaviour.Doing.IDLE&&now>=next;
    }

    private boolean ready(long now) {
        return available(animal.isBaby(),fit(animal),animal.mind().need(),animal.doing(),now,nextTurn);
    }

    static boolean closeEnough(Vec3 calf,Vec3 adult) {return adult.distanceToSqr(calf)<=WATCH*WATCH;}

    private boolean canWatch(Bison calf,long now) {
        var goal=calf.calfWallow();
        return goal.turn==null&&goal.ready(now)&&closeEnough(calf.position(),animal.position())
                &&lane(animal.level(),calf.position(),patch)
                &&sightLoaded(animal.level(),calf.blockPosition(),animal.blockPosition())&&calf.hasLineOfSight(animal);
    }

    // At seven blocks the view crosses at most two chunks in each direction. A diagonal
    // line of sight can cross a different chunk than the walk to the centre of the bath.
    static boolean sightLoaded(LevelReader level,BlockPos a,BlockPos b) {
        return level.hasChunkAt(a)&&level.hasChunkAt(b)
                &&level.hasChunkAt(new BlockPos(a.getX(),a.getY(),b.getZ()))
                &&level.hasChunkAt(new BlockPos(b.getX(),b.getY(),a.getZ()));
    }

    private static boolean dryDay(ServerLevel level,BlockPos spot) {
        return level.isBrightOutside()&&level.hasChunkAt(spot)&&!level.isRainingAt(spot);
    }

    private static boolean clear(LevelReader level,BlockPos p) {
        var s=level.getBlockState(p);
        return s.isAir()||s.is(Blocks.SHORT_GRASS)||s.is(Blocks.TALL_GRASS);
    }

    private static boolean dry(LevelReader level,BlockPos feet) {
        if(!level.hasChunkAt(feet)) return false;
        var soil=level.getBlockState(feet.below());
        return (soil.is(Blocks.DIRT)||soil.is(Blocks.COARSE_DIRT)||soil.is(Blocks.GRASS_BLOCK))
                &&clear(level,feet)&&clear(level,feet.above());
    }

    /** Room for the calf to roll over, including its muzzle and the tops of the feet. */
    static boolean safe(LevelReader level,BlockPos spot) {
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++)
            if(!dry(level,spot.offset(dx,0,dz))) return false;
        return true;
    }

    /** A short, flat walk only. Check the width of the calf as well as the centre line.
     * No path search into neighbouring chunks or jump across water to reach an adult. */
    static boolean lane(LevelReader level,Vec3 from,BlockPos spot) {
        var to=Vec3.atBottomCenterOf(spot);
        if(Math.abs(from.y-to.y)>.08||from.distanceToSqr(to)>STAY*STAY) return false;
        int steps=Math.max(1,Mth.ceil(from.distanceTo(to)*2));
        double radius=Bison.WIDE*Bison.CALF_SCALE*.5;
        // Sweep the whole hoof width between samples. At a diagonal a corner can touch
        // water between two otherwise clear half-block steps.
        var prev=from;
        for(int i=1;i<=steps;i++) {
            var v=from.lerp(to,i/(double)steps);
            int x0=Mth.floor(Math.min(prev.x,v.x)-radius),x1=Mth.floor(Math.max(prev.x,v.x)+radius);
            int z0=Mth.floor(Math.min(prev.z,v.z)-radius),z1=Mth.floor(Math.max(prev.z,v.z)+radius);
            for(int x=x0;x<=x1;x++)
                for(int z=z0;z<=z1;z++)
                    if(!dry(level,new BlockPos(x,spot.getY(),z))) return false;
            prev=v;
        }
        return true;
    }

    private Bison adult(ServerLevel level) {
        if(!ready(level.getGameTime())||!dryDay(level,turn.spot)||!(level.getEntity(turn.adult) instanceof Bison adult)
                ||adult.isBaby()||!fit(adult)||adult.wallowTick()>=0
                ||!turn.together(animal.position(),adult.position())) return null;
        return adult;
    }

    private boolean empty(ServerLevel level) {
        return level.getEntitiesOfClass(LivingEntity.class,new AABB(turn.spot).inflate(.48,0,.48),
                e->e!=animal&&e.isAlive()&&!e.isSpectator()).isEmpty();
    }

    @Override public boolean canUse() {
        if(turn==null||!(animal.level() instanceof ServerLevel level)) return false;
        long now=level.getGameTime();
        Bison adult=adult(level);
        if(adult==null||!turn.recent(now)) {turn=null;return false;}
        // Wait without holding movement, a claim or any other animal's goals.
        if(!turn.clearOfAdult(adult.position())||!empty(level)) return false;
        if(!safe(level,turn.spot)||!lane(level,animal.position(),turn.spot)) {turn=null;return false;}
        claims=Spots.Claims.of(level);
        if(turn.reserve(claims,animal.getUUID(),now)) return true;
        turn=null;
        claims=null;
        return false;
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void start() {
        animal.getNavigation().stop();
        walking=0;
        roll=-1;
    }

    @Override public boolean canContinueToUse() {
        if(turn==null||!(animal.level() instanceof ServerLevel level)||roll>=WallowGoal.TOTAL) return false;
        Bison adult=adult(level);
        return adult!=null&&turn.clearOfAdult(adult.position())&&(roll>=0||walking<APPROACH);
    }

    @Override public void tick() {
        if(turn==null) return;
        var level=(ServerLevel)animal.level();
        var spot=turn.spot;
        if(!canContinueToUse()||!turn.retain(claims,animal.getUUID(),level.getGameTime())
                ||!safe(level,spot)||!empty(level)) {stop();return;}
        var target=Vec3.atBottomCenterOf(spot);
        if(animal.position().distanceToSqr(target)>.25*.25) {
            if(roll>=0||!lane(level,animal.position(),spot)) {stop();return;}
            animal.getLookControl().setLookAt(target.x,target.y,target.z);
            float yaw=(float)Math.toDegrees(Math.atan2(animal.getX()-target.x,target.z-animal.getZ()));
            animal.setYRot(Mth.approachDegrees(animal.getYRot(),yaw,24));
            if(Math.abs(Mth.wrapDegrees(yaw-animal.getYRot()))<20) {
                double speed=animal.position().distanceToSqr(target)<1?Bison.WALK*.45:Bison.WALK;
                animal.getMoveControl().setWantedPosition(target.x,target.y,target.z,speed);
            }
            walking++;
            return;
        }
        if(roll<0) {
            if(animal.getDeltaMovement().horizontalDistance()>.025) {walking++;return;}
            roll=0;
        }
        animal.setCalfWallowTick(roll);
        if((roll==WallowGoal.PATCH_AT||roll==WallowGoal.ROLL_END+15)
                &&level.hasNearbyAlivePlayer(target.x,target.y,target.z,WallowGoal.DUST_NEAR)) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,level.getBlockState(spot.below())),
                    target.x,target.y+.1,target.z,4,.3,.06,.3,.02);
        }
        if(++roll==WallowGoal.TOTAL) nextTurn=level.getGameTime()+WallowGoal.DAY_TICKS;
    }

    @Override public void stop() {
        if(turn==null) return;
        turn.release(claims,animal.getUUID());
        animal.getNavigation().stop();
        animal.setCalfWallowTick(-1);
        turn=null;
        claims=null;
    }
}
