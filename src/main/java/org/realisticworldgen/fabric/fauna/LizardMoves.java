package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.BaskGoal;

import java.util.function.Predicate;

/** SMALL FAUNA 2.18 (SF-18). What a lizard decides, pure, so the rules are tested on synthetic blocks and numbers with no
 *  entity: the stop-start RHYTHM of its darting, the COVER it runs to, the three-push-up DISPLAY, the tail's REGROWTH.
 *  {@link Lizard} only wires them to a body. */
public final class LizardMoves {
    private LizardMoves() {}

    // ---------------------------------------------------------------- the darting rhythm

    /** A burst is 1 to 3 blocks; the freeze after it 20 to 60 ticks; a series is 1 to 4 bursts and then it rests. */
    public static final int BURST_LEAST=1,BURST_MOST=3,FREEZE_LEAST=20,FREEZE_MOST=60,SERIES_MOST=4;
    /** A burst that has not arrived in this many ticks is over (it freezes where it is). */
    public static final int RUN_LIMIT=30;
    /** Ticks it rests between series, the least and the most added to it. */
    public static final int REST_LEAST=100,REST_SPREAD=200;

    public static int burstBlocks(RandomSource random) {return BURST_LEAST+random.nextInt(BURST_MOST-BURST_LEAST+1);}
    public static int freezeTicks(RandomSource random) {return FREEZE_LEAST+random.nextInt(FREEZE_MOST-FREEZE_LEAST+1);}

    /** The run, freeze, run, freeze beat of one series. The goal moves the body; this says when. */
    public static final class Rhythm {
        public enum Phase {IDLE,RUN,FREEZE}
        private Phase phase=Phase.IDLE;
        private int left,timer;
        private boolean wants;

        public Phase phase() {return phase;}
        public int burstsLeft() {return left;}
        /** Starts a series of 1 to {@link #SERIES_MOST} bursts: it wants its first target at once. */
        public void begin(RandomSource random) {
            left=1+random.nextInt(SERIES_MOST);timer=0;phase=Phase.RUN;wants=true;
        }
        /** Whether it is waiting to be told where its next burst goes (asked once, then cleared). */
        public boolean takeWants() {boolean w=wants;wants=false;return w;}
        /** The target could not be had: the series is over. */
        public void giveUp() {left=0;phase=Phase.IDLE;wants=false;}
        /** One tick. {@code arrived}: the body has got to its target. A burst ends on arrival or after {@link #RUN_LIMIT};
         *  the freeze that follows is {@link #FREEZE_LEAST} to {@link #FREEZE_MOST}; then the next burst, or idle. */
        public Phase tick(boolean arrived,RandomSource random) {
            switch(phase) {
                case RUN -> {
                    timer++;
                    if(arrived||timer>=RUN_LIMIT) {left--;phase=Phase.FREEZE;timer=freezeTicks(random);}
                }
                case FREEZE -> {
                    if(--timer<=0) {
                        timer=0;
                        if(left>0) {phase=Phase.RUN;wants=true;} else phase=Phase.IDLE;
                    }
                }
                default -> {}
            }
            return phase;
        }
    }

    // ---------------------------------------------------------------- the cover

    /** How far from itself a frightened lizard looks for cover, and how far up and down. */
    public static final int COVER_REACH=6,COVER_UP=2;

    /** Whether a lizard can stand at {@code pos} and be hidden: free to stand in, firm ground under it, and either a roof
     *  over it (an overhang), a dead bush on or beside it, or a rock face against it (a rock edge). */
    public static boolean isCover(BaskGoal.Env env,Predicate<BlockState> rock,BlockPos pos) {
        if(!env.passable(pos)||env.water(pos)) return false;
        var floor=pos.below();
        if(env.passable(floor)||env.water(floor)) return false;
        if(!env.passable(pos.above())) return true;
        if(env.state(pos).is(Blocks.DEAD_BUSH)) return true;
        for(Direction side:Direction.Plane.HORIZONTAL) {
            var next=pos.relative(side);
            var state=env.state(next);
            if(state.is(Blocks.DEAD_BUSH)) return true;
            if(!env.passable(next)&&rock.test(state)) return true;
        }
        return false;
    }

    /** The nearest cover within {@link #COVER_REACH} of {@code from} that is not nearer the threat than the lizard already
     *  is (it never runs toward what it fears); the cell it stands in counts. Null for none. */
    public static BlockPos findCover(BaskGoal.Env env,Predicate<BlockState> rock,BlockPos from,Vec3 threat) {
        BlockPos best=null;double bestScore=Double.MAX_VALUE;
        double now=threat==null?0:distSq(from,threat);
        var cursor=new BlockPos.MutableBlockPos();
        for(int dx=-COVER_REACH;dx<=COVER_REACH;dx++) for(int dz=-COVER_REACH;dz<=COVER_REACH;dz++) for(int dy=-COVER_UP;dy<=COVER_UP;dy++) {
            cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
            double score=dx*dx+dz*dz+dy*dy*4.0;
            if(score>=bestScore) continue;
            if(threat!=null&&distSq(cursor,threat)<now) continue;
            if(isCover(env,rock,cursor)) {bestScore=score;best=cursor.immutable();}
        }
        return best;
    }
    private static double distSq(BlockPos pos,Vec3 at) {
        double x=pos.getX()+.5-at.x,y=pos.getY()-at.y,z=pos.getZ()+.5-at.z;
        return x*x+y*y+z*z;
    }

    // ---------------------------------------------------------------- the display

    /** Three head-bob push-ups, 16 ticks each. */
    public static final int PUSH_UPS=3,PUSH_TICKS=16,DISPLAY_TICKS=PUSH_UPS*PUSH_TICKS;
    /** Another lizard within this many blocks starts a display; a lizard that has just displayed waits this long. */
    public static final double DISPLAY_RANGE=4;
    public static final int DISPLAY_REST=600;
    /** The push-up phase 0..1 at tick {@code t} of a display: a triangle, 0 at the start of each push-up, 1 at its top; 0 after
     *  the last. */
    public static float bob(int t) {
        if(t<0||t>=DISPLAY_TICKS) return 0F;
        float phase=(t%PUSH_TICKS)/(float)PUSH_TICKS;
        return phase<.5F?phase*2F:(1F-phase)*2F;
    }

    // ---------------------------------------------------------------- the tail

    /** The tail grows back in 24000 ticks. */
    public static final int REGROW_TICKS=24000;
    /** The sprint after a drop: twice as fast, for 60 ticks. */
    public static final int SPRINT_TICKS=60;
    public static final double SPRINT_SPEED=2.0;
    /** The tail's length 0..1 (0 = a stump) after {@code age} ticks since it was dropped; -1 means it never was (whole). */
    public static float tailLength(int age) {
        if(age<0) return 1F;
        return Math.min(1F,age/(float)REGROW_TICKS);
    }

    // ---------------------------------------------------------------- the day

    /** Lizards move by day: sunrise to a little before dusk (500 to 11500, the hours the basking goal reads). */
    public static boolean day(long clock) {
        long t=Math.floorMod(clock,24000L);
        return t>=500&&t<11500;
    }
}
