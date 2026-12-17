package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.EnumSet;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/** BIRDS 2 (SF2-10, SF2-19). A WALKING BIRD'S GROUND ROUTINE, once, for the robin's run-stop and the ptarmigan's walk-and-browse.
 *
 *  A BOUT is a run of hops, each to a claimed and jittered point of the ground a few blocks off ({@link #hopTarget}: {@link
 *  Spots#choose}, so eight birds on one lawn spread over the lawn and never to one block), each followed by a pause; after a bout
 *  the bird rests (the perch goal, below this one in priority, gets the bird) for a while. Everything a bird does while it stands
 *  is the species' hook ({@code pause}: the robin cocks its head, the ptarmigan bobs and pecks).
 *
 *  Cheap: one scan of at most {@link Spots#K_DEFAULT} cells per hop, none while resting; nothing every tick but the approach. */
public final class GroundStroll extends Goal {
    /** The claim kind byte for a ground spot. */
    public static final byte CLAIM=22;
    public static final int REACH=4,SCAN_DY=1;

    /** How a species walks: hop speed, hops in a run, the pause after a run, and the length of a bout and of the rest after it. */
    public record Gait(double speed,int hopsLeast,int hopsMost,int pauseLeast,int pauseMost,int boutLeast,int boutMost,int restLeast,int restMost) {
        public int hops(RandomSource r) {return hopsLeast+r.nextInt(hopsMost-hopsLeast+1);}
        public int pause(RandomSource r) {return pauseLeast+r.nextInt(pauseMost-pauseLeast+1);}
        public int bout(RandomSource r) {return boutLeast+r.nextInt(boutMost-boutLeast+1);}
        public int rest(RandomSource r) {return restLeast+r.nextInt(restMost-restLeast+1);}
    }

    /** A ground cell is standable: the block is solid under open air two high, and {@code ground} (the species' floor) accepts it. */
    public static boolean standable(LevelReader level,BlockPos cell,BiPredicate<LevelReader,BlockPos> ground) {
        var state=level.getBlockState(cell);
        if(state.isAir()||state.getCollisionShape(level,cell).isEmpty()||!ground.test(level,cell)) return false;
        var up=cell.above();
        return level.getBlockState(up).getCollisionShape(level,up).isEmpty()&&level.getBlockState(up.above()).getCollisionShape(level,up.above()).isEmpty()
                &&level.getFluidState(up).isEmpty();
    }

    /** The next hop of a bird: a claimed cell of {@code valid} within {@link #REACH} and a jittered point of it; null when no cell is free. Pure over its
     *  arguments, so a test drives it on a hand-built world. */
    public static Hop hopTarget(Spots.Env env,Spots.Claims claims,UUID who,BlockPos from,RandomSource random,
                                java.util.function.Predicate<BlockPos> valid,long now) {
        var cell=Spots.choose(env,claims,CLAIM,1,who,from,REACH,SCAN_DY,random,valid,c->0,1.0,now);
        return cell==null?null:new Hop(cell,Spots.jitter(env,cell,random,.4));
    }
    /** One hop: the claimed cell and the exact point of it the bird aims at. */
    public record Hop(BlockPos cell,Vec3 point) {}

    private final PerchBird bird;
    private final Gait gait;
    private final BiPredicate<LevelReader,BlockPos> ground;
    private final BooleanSupplier allowed;
    private final IntConsumer pause;
    private final java.util.function.DoubleSupplier restScale;
    private long restUntil,boutEnd;
    private int hopsLeft,pauseLeft;
    private Spots.Approach walk;
    private BlockPos claimed;

    /** @param ground the species' floor; @param allowed whether it walks now (a freeze, a roost, the hour); @param pause told how many ticks of pause remain, each tick of one */
    public GroundStroll(PerchBird bird,Gait gait,BiPredicate<LevelReader,BlockPos> ground,BooleanSupplier allowed,IntConsumer pause,
                        java.util.function.DoubleSupplier restScale) {
        this.bird=bird;this.gait=gait;this.ground=ground;this.allowed=allowed;this.pause=pause;this.restScale=restScale;
        setFlags(EnumSet.of(Flag.MOVE));
        restUntil=bird.getRandom().nextInt(gait.restLeast()+1);
    }

    private long now() {return bird.level().getGameTime();}

    @Override public boolean canUse() {
        if(bird.level().isClientSide()||now()<restUntil||!bird.onGround()||bird.flight().flying()||bird.nestBusy()) return false;
        if(bird.isBaby()&&bird.pinPoint()!=null) return false;
        return allowed.getAsBoolean();
    }
    @Override public boolean canContinueToUse() {
        return now()<boutEnd&&!bird.flight().flying()&&!bird.nestBusy()&&allowed.getAsBoolean();
    }
    @Override public void start() {
        boutEnd=now()+gait.bout(bird.getRandom());
        hopsLeft=gait.hops(bird.getRandom());pauseLeft=0;walk=null;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void tick() {
        if(pauseLeft>0) {
            bird.getNavigation().stop();
            pause.accept(pauseLeft--);
            if(pauseLeft==0) hopsLeft=gait.hops(bird.getRandom());
            return;
        }
        if(walk!=null) {
            if(walk.tick()==Spots.State.MOVING) return;
            walk=null;
            if(--hopsLeft<=0) {pauseLeft=gait.pause(bird.getRandom());return;}
        }
        var level=bird.level();
        var env=new Spots.LevelEnv(level);
        var claims=Spots.Claims.of(level);
        var target=hopTarget(env,claims,bird.getUUID(),bird.blockPosition(),bird.getRandom(),c->standable(level,c,ground),now());
        if(target==null) {pauseLeft=gait.pause(bird.getRandom());return;}
        if(claimed!=null&&!claimed.equals(target.cell())) claims.release(claimed,CLAIM,bird.getUUID());
        claimed=target.cell();
        walk=Spots.approach(bird,target.point(),gait.speed());
    }

    /** Test seam: puts the goal mid-pause. */
    void endMidPauseForTest(int left) {pauseLeft=left;}

    @Override public void stop() {
        if(claimed!=null) {Spots.Claims.of(bird.level()).release(claimed,CLAIM,bird.getUUID());claimed=null;}
        bird.getNavigation().stop();
        walk=null;
        if(pauseLeft>0) pause.accept(0);   // a bout that ends mid-pause tells the species' hook the pause is over (the robin lowers its cocked head)
        pauseLeft=0;
        long rest=Math.round(gait.rest(bird.getRandom())*restScale.getAsDouble());
        restUntil=now()+rest;
    }
}
