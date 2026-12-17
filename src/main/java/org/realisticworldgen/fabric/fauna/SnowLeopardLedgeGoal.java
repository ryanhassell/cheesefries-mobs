package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.EnumSet;
import java.util.UUID;

/** BIG FAUNA BF-B3 (1.4). THE LEDGE IT SLEEPS ON: after a kill the leopard is sated for two days ({@link SnowLeopardHunt#SATED_FOR}) and
 *  spends them lying up on a rock ledge of its own, tail over its nose. The ledge is a CLAIMED, jittered spot ({@link LooseSpots}
 *  claim kind {@link #LEDGE}, capacity 1): a standing cell with a drop beside it, found by one ring scan, picked by softmax, so
 *  two leopards never take one ledge and twelve do not all walk to the nearest.
 *
 *  <p>It lies up (the model's REST, then SLEEP) for {@link #LIE_MIN} to {@link #LIE_MAX} ticks, wakes if something comes
 *  near, and the goal is asked again every {@link #LOOK_EVERY} ticks while it is sated (only then, or when its mind is tired). */
public final class SnowLeopardLedgeGoal extends Goal {
    /** The claim kind (BF range, 64 and up: 64 wallow, 65 moose feed, 66 this) and its capacity. */
    public static final byte LEDGE=66;
    public static final int CAPACITY=1;
    /** How far it looks for a ledge, how far up and down, and how many columns the scan may read. */
    public static final int REACH=14,DY=4,COLUMNS=120;
    public static final int LOOK_EVERY=60,LOOK_JITTER=40,LIE_MIN=1200,LIE_MAX=3600,SETTLE=80,AFTER=2400;

    /** The blocks the rules read. */
    public interface World {
        /** Whether the cell holds a solid block (something to stand on). */
        boolean solid(BlockPos cell);
        /** Whether a mob can occupy the cell (no collision, no fluid). */
        boolean empty(BlockPos cell);
        Spots.Env env();
    }

    // ---------------------------------------------------------------- the pure rules

    /** A ledge: a cell to stand in (solid under it, two high), with a drop of two or more beside it on at least one side. */
    public static boolean ledge(World world,BlockPos cell) {
        if(!world.empty(cell)||!world.empty(cell.above())||!world.solid(cell.below())) return false;
        for(Direction d:Direction.Plane.HORIZONTAL) {
            var n=cell.relative(d);
            if(world.empty(n)&&world.empty(n.below())&&world.empty(n.below(2))) return true;
        }
        return false;
    }
    /** How good a ledge is: the nearer and the higher the better. */
    public static double score(BlockPos cell,BlockPos from) {
        return -Math.sqrt(cell.distSqr(from))*.25+Math.min(6,cell.getY()-from.getY())*.3;
    }
    /** ONE ring scan from {@code from}: up to eight ledges, one picked by softmax and CLAIMED for {@code who}. Null when none is free. */
    public static BlockPos findSpot(World world,Spots.Claims claims,UUID who,BlockPos from,RandomSource random,long now) {
        var cells=Spots.scan(world.env(),from,REACH,DY,random,c->ledge(world,c),Spots.K_DEFAULT,COLUMNS);
        return LooseSpots.pickClaimed(random,cells,claims,LEDGE,CAPACITY,who,c->score(c,from),LooseSpots.NEAR_TEMP,now);
    }
    /** How long it lies up this time. */
    public static int lie(RandomSource random) {return LIE_MIN+random.nextInt(LIE_MAX-LIE_MIN+1);}
    /** Whether it wants a ledge now: sated by a kill, or its mind says it is tired. */
    public static boolean wants(boolean sated,boolean tired,boolean cub,boolean alarmed) {return !cub&&!alarmed&&(sated||tired);}

    public record LevelWorld(ServerLevel level) implements World {
        @Override public boolean solid(BlockPos cell) {return level.getBlockState(cell).isSolid()&&level.getFluidState(cell).isEmpty();}
        @Override public boolean empty(BlockPos cell) {
            var state=level.getBlockState(cell);
            return state.getCollisionShape(level,cell).isEmpty()&&level.getFluidState(cell).isEmpty();
        }
        @Override public Spots.Env env() {return new Spots.LevelEnv(level);}
    }

    // ---------------------------------------------------------------- the goal

    private final SnowLeopard cat;
    private int look,lying,lieFor,ran;
    private BlockPos spot;
    private Vec3 point;
    private Spots.Approach approach;
    private boolean arrived,gaveUp;
    /** After a lie it walks and hunts for a while before the next (game time). */
    private long again;

    public SnowLeopardLedgeGoal(SnowLeopard cat) {
        this.cat=cat;
        look=cat.getRandom().nextInt(LOOK_EVERY);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    /** Where it is walking to now (for the leap), or null when it is not walking to a ledge. */
    public Vec3 destination() {return spot!=null&&!arrived&&point!=null?new Vec3(point.x,spot.getY(),point.z):null;}

    @Override public boolean canUse() {
        if(cat.level().isClientSide()||--look>0) return false;
        look=LOOK_EVERY+cat.getRandom().nextInt(LOOK_JITTER);
        var level=(ServerLevel)cat.level();
        if(level.getGameTime()<again) return false;
        boolean sated=SnowLeopardHunt.sated(level.getGameTime(),cat.lastKill());
        if(!wants(sated,cat.mind().need()==org.realisticworldgen.fabric.mob.Mind.Need.REST,cat.isBaby(),cat.alarmed())) return false;
        spot=findSpot(new LevelWorld(level),Spots.Claims.of(level),cat.getUUID(),cat.blockPosition(),cat.getRandom(),level.getGameTime());
        return spot!=null;
    }
    @Override public boolean canContinueToUse() {
        return spot!=null&&!gaveUp&&ran<2400+LIE_MAX&&(lying<lieFor)&&!cat.alarmed()&&cat.mind().fear()<.5F;
    }
    @Override public void start() {
        ran=0;lying=0;arrived=false;gaveUp=false;
        lieFor=lie(cat.getRandom());
        var env=new Spots.LevelEnv(cat.level());
        point=Spots.jitter(env,spot,cat.getRandom(),.3);
        approach=Spots.approach(cat,point,.7);
    }
    @Override public void stop() {
        if(spot!=null) Spots.Claims.of(cat.level()).release(spot,LEDGE,cat.getUUID());
        cat.lieUp(false,false);
        cat.setDoing(MobBehaviour.Doing.IDLE);
        spot=null;approach=null;point=null;
        again=cat.level().getGameTime()+AFTER;
        cat.getNavigation().stop();
    }
    @Override public void tick() {
        if(spot==null||approach==null||point==null) return;
        ran++;
        var level=(ServerLevel)cat.level();
        if(ran%20==0) Spots.Claims.of(level).refresh(spot,LEDGE,cat.getUUID(),level.getGameTime());
        if(!arrived) {
            if(approach.tick()==Spots.State.GAVE_UP) {gaveUp=true;return;}
            if(approach.state()==Spots.State.ARRIVED||Spots.arrived(cat.position(),new Vec3(point.x,cat.getY(),point.z),.9)) {
                arrived=true;cat.getNavigation().stop();
            }
            return;
        }
        cat.getNavigation().stop();
        lying++;
        boolean deep=lying>SETTLE;
        cat.lieUp(true,deep);
        cat.setDoing(deep?MobBehaviour.Doing.SLEEP:MobBehaviour.Doing.IDLE);
    }
}
