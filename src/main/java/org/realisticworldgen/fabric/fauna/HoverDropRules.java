package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** SMALL FAUNA 2.11 (SF2-18). THE BURROWING OWL'S HUNT AND ITS GUARD, as pure rules. {@link BurrowingOwl} only applies these, so every
 *  number here is tested without a world and the entity holds none of its own.
 *
 *  <ul>
 *  <li>WATCH: every {@link #SCAN_EVERY} (20) ticks, in ONE box {@link #BOX_W} x {@link #BOX_H} x {@link #BOX_W} (12 x 6 x 12) about
 *      its feet ({@link #scanBox}), never a radius search over the level.</li>
 *  <li>HOVER-DROP: a low flight to a point {@link #HOVER_UP_LEAST} to {@link #HOVER_UP_MOST} (3 to 4) blocks over the prey, a hold of
 *      {@link #HOVER_HOLD_LEAST} to {@link #HOVER_HOLD_MOST} (20 to 40) ticks, then a drop of {@link #DROP_LEAST} to {@link #DROP_MOST}
 *      ticks onto the prey's place; a prey that moved off takes nothing.</li>
 *  <li>THE TAKE ({@link #strike}): a TAILLESS lizard or an earthworm is taken whole. A lizard with its tail whole sheds it
 *      ({@link Lizard#shed}): the owl takes the tail sprite and the lizard runs; when the world refuses the tail (too many near) the
 *      lizard simply gets away.</li>
 *  <li>GUARD: it stands on the spoil lip of its burrow, bobs when a player is within {@link #BOB_NEAR} (12) and ducks into the burrow when
 *      one is within {@link #DUCK_NEAR} (5), for {@link #BURROW_LEAST} to {@link #BURROW_MOST} (200 to 400) ticks.</li>
 *  <li>HUNGER: it is a predator that gets full; it hunts below {@link #HUNGRY_BELOW}, or at once with young to feed.</li></ul> */
public final class HoverDropRules {
    private HoverDropRules() {}

    public static final int SCAN_EVERY=20,BOX_W=12,BOX_H=6;
    public static final int HOVER_UP_LEAST=3,HOVER_UP_MOST=4,HOVER_HOLD_LEAST=20,HOVER_HOLD_MOST=40;
    public static final int DROP_LEAST=6,DROP_MOST=9;
    /** A drop that ends this close (blocks, level) to the prey's place still reaches it; and this much higher or lower. */
    public static final double REACH=1.0,REACH_Y=1.5;
    /** The duck and the bob distances to a player (blocks). */
    public static final double BOB_NEAR=12,DUCK_NEAR=5;
    public static final int BURROW_LEAST=200,BURROW_MOST=400;
    /** After a stay in the burrow it is out at the mouth this long. */
    public static final int OUT_LEAST=40,OUT_MOST=100;
    /** Stands on its mound for this long before it goes about again. */
    public static final int GUARD_LEAST=200,GUARD_MOST=600;
    /** A deep head-bob while it watches an intruder, and how often another begins. */
    public static final int BOB_EVERY_LEAST=30,BOB_EVERY_MOST=70;
    public static final float HUNGRY_BELOW=.6F,DIGEST=1F/6000F;
    /** The burrow's home range: it goes back to the mound when it is farther than this from it, and looks for a burrow within this. */
    public static final int HOME_NEAR=4,HOME_LOOK=14;
    /** Two owls may stand on one mound (a pair). */
    public static final int STAND_CAPACITY=2;
    /** Claim kinds: a prey being dropped on, and a standing place on a mound. */
    public static final byte CLAIM_PREY=(byte)'O',CLAIM_STAND=(byte)'P';

    // ---------------------------------------------------------------- what it watches

    /** The one box a scan looks in: 12 wide, 6 high about its feet (3 below, 3 above), 12 long. */
    public static AABB scanBox(Vec3 feet) {
        return new AABB(feet.x-BOX_W/2.0,feet.y-BOX_H/2.0,feet.z-BOX_W/2.0,feet.x+BOX_W/2.0,feet.y+BOX_H/2.0,feet.z+BOX_W/2.0);
    }

    public static int hoverUp(RandomSource random) {return HOVER_UP_LEAST+random.nextInt(HOVER_UP_MOST-HOVER_UP_LEAST+1);}
    public static int hoverHold(RandomSource random) {return HOVER_HOLD_LEAST+random.nextInt(HOVER_HOLD_MOST-HOVER_HOLD_LEAST+1);}
    public static int dropTicks(RandomSource random) {return DROP_LEAST+random.nextInt(DROP_MOST-DROP_LEAST+1);}
    public static int burrowStay(RandomSource random) {return BURROW_LEAST+random.nextInt(BURROW_MOST-BURROW_LEAST+1);}
    public static int burrowOut(RandomSource random) {return OUT_LEAST+random.nextInt(OUT_MOST-OUT_LEAST+1);}
    public static int guardFor(RandomSource random) {return GUARD_LEAST+random.nextInt(GUARD_MOST-GUARD_LEAST+1);}
    public static int bobDelay(RandomSource random) {return BOB_EVERY_LEAST+random.nextInt(BOB_EVERY_MOST-BOB_EVERY_LEAST+1);}

    // ---------------------------------------------------------------- the drop

    /** 0..1 through a drop of {@code total} ticks: an ease-in (it falls faster as it goes). */
    public static float dropAt(int tick,int total) {
        if(total<=0) return 1F;
        float t=Mth.clamp(tick/(float)total,0F,1F);
        return t*t;
    }
    /** One tick of the drop: the step that lands on {@code target} when {@code remaining} ticks are left (this one included). */
    public static Vec3 dropStep(Vec3 at,Vec3 target,int remaining) {
        return target.subtract(at).scale(1.0/Math.max(1,remaining));
    }
    /** Whether a prey is still where the drop lands. */
    public static boolean inReach(Vec3 prey,Vec3 landing) {
        double dx=prey.x-landing.x,dz=prey.z-landing.z;
        return dx*dx+dz*dz<=REACH*REACH&&Math.abs(prey.y-landing.y)<=REACH_Y;
    }
    /** The point it holds over a prey: a jittered point of the prey's cell, {@code up} blocks over its top face. */
    public static Vec3 holdPoint(BlockPos cell,double topY,int up,RandomSource random) {
        return new Vec3(cell.getX()+.5+(random.nextDouble()-.5)*.6,topY+up,cell.getZ()+.5+(random.nextDouble()-.5)*.6);
    }

    // ---------------------------------------------------------------- the choice of one prey (loose, claimed)

    /** Picks ONE prey cell from those in the box and CLAIMS it, so eight owls over one meadow take eight different prey. Cells another owl
     *  holds are skipped. Null when every cell is held or none is given. */
    public static BlockPos pickPrey(RandomSource random,List<BlockPos> cells,Spots.Claims claims,UUID who,long now) {
        for(int attempt=0;attempt<3&&!cells.isEmpty();attempt++) {
            var got=Spots.pick(random,cells,c->0,1.0,c->claims.free(c,CLAIM_PREY,who,1,now));
            if(got==null) return null;
            if(claims.claim(got,CLAIM_PREY,who,1,now)) return got;
            cells=new ArrayList<>(cells);cells.remove(got);
        }
        return null;
    }

    /** A standing point on a mound: a jittered point of the burrow's top face, never its centre, at most two owls to a mound. */
    public static Vec3 standPoint(Spots.Env env,Spots.Claims claims,BlockPos burrow,UUID who,RandomSource random,long now) {
        if(!claims.claim(burrow,CLAIM_STAND,who,STAND_CAPACITY,now)) return null;
        return Spots.jitter(env,burrow,random,1.4);
    }

    // ---------------------------------------------------------------- the take

    /** What a strike on a lizard came to. */
    public enum Strike {
        /** A tailless lizard: taken whole. */
        LIZARD,
        /** The tail was shed: the owl takes the tail sprite, the lizard runs. */
        TAIL,
        /** The tail would not come away (too many near): the lizard gets away with it. */
        MISS
    }
    /** THE LIZARD'S ESCAPE: a lizard with its tail whole sheds it ({@link Lizard#shed}) at the first strike, whatever else happens;
     *  a tailless one is taken. {@code sink} puts the tail down (false: the world refuses it). */
    public static Strike strike(Lizard lizard,DamageSource by,Lizard.TailSink sink) {
        if(!lizard.tailWhole()) return Strike.LIZARD;
        return lizard.shed(by,sink)?Strike.TAIL:Strike.MISS;
    }

    // ---------------------------------------------------------------- hunger

    /** Whether it hunts: below {@link #HUNGRY_BELOW}, or at once with young in the nest to feed. */
    public static boolean hunts(float belly,boolean feedingYoung) {return feedingYoung||belly<HUNGRY_BELOW;}
    public static float digest(float belly) {return Math.max(0F,belly-DIGEST);}
    public static float ate(float belly,float worth) {return Math.min(1F,belly+worth);}
    /** Day and the dusk after it: clock 0 to 13500. */
    public static boolean active(long clock) {return Math.floorMod(clock,24000L)<13500L;}
    /** Dusk, when it coos: clock 11500 to 13500. */
    public static boolean dusk(long clock) {long t=Math.floorMod(clock,24000L);return t>=11500L&&t<13500L;}
}
