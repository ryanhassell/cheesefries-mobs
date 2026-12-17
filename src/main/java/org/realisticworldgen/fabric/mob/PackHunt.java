package org.realisticworldgen.fabric.mob;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/** R312, R366. The arithmetic a wolf pack hunts a herd by, with no entity, no level and no goal in it.
 *
 *  This class is PURE on purpose, and it is the reason the census in the report can be believed. "How often does a hunt
 *  actually happen, and how does it end" is a question about the decisions -- whether a pack is big enough to commit,
 *  which animal it picks, whether a ring holds, whether a quarry outruns it -- and every one of those decisions is a
 *  function here. {@link PackHuntGoal} calls them with entities; the offline report calls them with numbers; there is
 *  no second copy for either to drift from.
 *
 *  THE SHAPE OF A HUNT, which is R312's own sentence turned into six phases:
 *  <ol>
 *  <li>{@link Phase#GATHER} -- a wolf finds a herd and HOWLS; the pack comes to the howl. A lone wolf does not hunt a
 *      herd: {@link #MIN_PACK} is the whole difference between a wolf milling about and a pack.</li>
 *  <li>{@link Phase#TEST} -- the pack stands off at {@link #TEST_RANGE} and moves along the herd. It is not attacking;
 *      it is making the herd show what it has. The herd answers here, and this is the part a player watches.</li>
 *  <li>{@link Phase#SINGLE} -- the weakest reachable animal is chosen ({@link #weakness}), and only if the pack is big
 *      enough to commit to it ({@link #commits}).</li>
 *  <li>{@link Phase#RUN} -- for a herd that scatters. The quarry runs and the pack runs it. {@link #caught} says
 *      whether a run ends in a kill, and it ends in one only because the quarry was young, hurt or tiring.</li>
 *  <li>{@link Phase#PRESS} -- for a herd that rings. The pack works round the outside looking for a gap
 *      ({@link #gap}); a ring of grown animals does not give one.</li>
 *  <li>{@link Phase#LEAVE} -- {@link #PRESS_TICKS} of a ring that holds, or {@link #RUN_TICKS} of a quarry that is
 *      still ahead, and the pack gives up and goes. This is a real outcome and the commonest one against musk oxen,
 *      which is exactly what R312 asks for.</li>
 *  </ol>
 */
public final class PackHunt {
    private PackHunt() {}

    /** Where a pack is in a hunt. */
    public enum Phase {NONE,GATHER,TEST,SINGLE,RUN,PRESS,LEAVE}
    /** How a hunt ended, which is what the census counts. */
    public enum Outcome {
        /** A quarry was pulled down. */ KILL,
        /** The ring held and the pack went away. */ RING_HELD,
        /** The quarry outran the pack. */ OUTRAN,
        /** The pack was never big enough, or found nothing worth committing to. */ NO_COMMIT,
        /** The herd or the pack came apart before it was settled -- an animal wandered out of range. */ BROKEN_OFF
    }

    // ---------------------------------------------------------------- the numbers

    /** Under this many wolves within a howl there is no pack and no hunt. One wolf tests nothing. */
    public static final int MIN_PACK=2;
    /** How far a wolf looks for a herd at all, and how far its howl gathers the rest of the pack. The look is the
     *  expensive one and is gated behind {@link #FIND_EVERY}. */
    public static final double FIND=26,GATHER_LOOK=40;
    /** How often a wolf with nothing to do looks for a herd. Three seconds: a pack that found a herd half a second
     *  later than it might have is not a thing a player can see, and a box query every tick is. */
    public static final int FIND_EVERY=60;
    /** How far off the herd the pack stands while it tests, and how close it has to get before a test counts. */
    public static final double TEST_RANGE=13,TEST_CLOSE=18;
    /** How long the gathering, the testing and the giving-up take, in ticks. The test is five seconds because that is
     *  long enough for a player who has just noticed the wolves to turn round and watch it. */
    public static final int GATHER_TICKS=60,TEST_TICKS=100,PRESS_TICKS=400,RUN_TICKS=600,LEAVE_TICKS=120;
    /** How long a pack leaves a herd alone after it has given up on it. Without this a pack that cannot break a ring
     *  tests it again on the next tick for ever, which reads as milling about -- the exact thing R312 is against. */
    public static final int COOLDOWN=2400;
    /** MORE FAUNA MF-G0h (G0.md 1.4). How long a pack that has pulled a quarry down leaves every herd alone: a day, the
     *  satiety of a real pack that has fed. Any other end (a ring that held, a quarry that outran, a pack that broke up)
     *  still rests only {@link #COOLDOWN}. The wolf eats what it killed on the spot and a full pack is not hunting, which
     *  is also what spares the next herd animal of the same kind: one kill a day per pack, not one per ring. */
    public static final int FED=24000;
    /** How long the pack rests after a hunt ended: {@link #FED} after a kill, {@link #COOLDOWN} after anything else. Pure,
     *  called by {@link PackHuntGoal#stop()} and by the kill watch of a handed-over quarry. */
    public static int restAfter(boolean killed) {return killed?FED:COOLDOWN;}
    /** The rest a pack still owes when the quarry it handed to the melee goals has since died: a kill is {@link #FED}
     *  whatever cooldown had been set when the hand-over ended the goal, and a quarry that merely lived (or vanished)
     *  changes nothing. */
    public static int restWhile(int cooldownLeft,boolean quarryDied) {return quarryDied?Math.max(cooldownLeft,restAfter(true)):cooldownLeft;}
    /** How often the ring is tried for a gap while the pack presses it, and how often a run is re-judged. */
    public static final int PRESS_EVERY=20;

    /** What one wolf is worth against a herd animal's {@link Herd#stand}. A grown musk ox stands at 4.2, so five wolves
     *  will face one and four will not; a musk ox calf stands at .8 and any pack will take it if it can reach it. */
    public static final double WOLF=1.0;
    /** How much a run takes out of the animal being run, as a share of its speed over the whole of {@link #RUN_TICKS}.
     *  A wolf pack does not out-sprint a reindeer; it out-lasts one, and this number is that sentence.
     *
     *  It is .18 and not more, and the number was chosen by working the arithmetic backwards from the outcome R312
     *  asks for. A grown reindeer in good health gallops at .52 against a pack making .39; a fifth off that over half a
     *  minute still leaves it in front, so IT GETS AWAY, and it should. A calf gallops at .36 and is behind from the
     *  first stride. A hurt adult is scaled down by its own health and drops under the pack somewhere in the middle of
     *  the run, which is the hunt worth watching. Set this any higher and every chase ends in a kill, which is both
     *  wrong about wolves and duller. */
    public static final double TIRES=.18;
    /** The shortest a chase can be before the pack is allowed to close, in ticks. Without it a calf -- which is slower
     *  than the pack from the first stride -- is handed to the attack goal on the tick the run starts, and the whole of
     *  R312's "singles out the weak or the young AND RUNS IT" is a frame long.
     *
     *  It is SEVEN SECONDS and not two. Two was enough to stop the kill being instantaneous and nothing else: the
     *  quarry was down before the herd had finished scattering, so {@link #loses} hardly ever got a chance to fire and
     *  three chases in five ended in a kill, which is not a wolf hunt. Seven seconds is long enough for a player who
     *  has heard the howl to get somewhere he can watch from, which is what R312 asks for in as many words, and long
     *  enough for the run to be genuinely decided by whether the pack can keep the animal separated. */
    public static final int MIN_RUN=140;

    // ---------------------------------------------------------------- choosing

    /** How good a quarry an animal is, higher better, and NEGATIVE for one a pack will not look at.
     *
     *  R312 says "singles out the weak or the young", and this is those two words and one more: the animal on the
     *  OUTSIDE. A pack takes what is reachable, and the reachable animal is the one that has drifted off the edge of
     *  the herd -- which is also why the herd's answer to being tested is to close up.
     *
     *  @param stand    the animal's own {@link Herd#stand}.
     *  @param baby     whether it is a calf.
     *  @param health   its health as a share of its maximum, 0 to 1.
     *  @param fromMiddle how far it is from the middle of its own herd, in blocks.
     *  @param sheltered whether it is inside a ring that is closed, which puts it out of reach however weak it is. */
    public static double weakness(double stand,boolean baby,double health,double fromMiddle,boolean sheltered) {
        if(sheltered) return -1;
        double score=3.0-stand;
        if(baby) score+=3.0;
        score+=(1-Mth.clamp(health,0,1))*2.5;
        // The edge counts, but it saturates: an animal twelve blocks out and one thirty blocks out are both simply
        // separated, and treating thirty as worth two and a half times twelve sent packs past a lame calf at their feet
        // to chase a healthy bull that happened to be grazing furthest away.
        score+=Math.min(fromMiddle,12)*.12;
        return score;
    }
    /** The same, read off a live animal and its herd's middle. A calf inside a closed ring is SHELTERED and scores
     *  below nothing however weak it is -- that is what the ring is for, and it is why a pack that has closed a musk ox
     *  herd finds nothing worth taking and ends up pressing rather than choosing. */
    public static double weakness(Herd herd,LivingEntity animal,double middleX,double middleZ) {
        double dx=animal.getX()-middleX,dz=animal.getZ()-middleZ;
        return weakness(herd.stand(),animal.isBaby(),animal.getHealth()/Math.max(1,animal.getMaxHealth()),
                Math.sqrt(dx*dx+dz*dz),herd.holding()&&animal.isBaby());
    }

    /** How weak an animal has to look before a pack will actually go after it. A pack that commits to every grown
     *  animal it can physically reach is not testing a herd, it is queueing at it -- and R312's word is TESTS.
     *
     *  2.6 is set where a grown reindeer standing in the middle of its herd, in health, scores UNDER it and the same
     *  animal drifted eight blocks off the edge scores over it. So the commonest end to an encounter with a tight herd
     *  of healthy adults is that the pack looks at it and declines, which is what a real one does and is the outcome
     *  the first version of this census was missing entirely. */
    public static final double WORTH=2.6;

    /** One animal as the singling-out reads it: how hard it stands, how weak it looks ({@link #weakness}), and whose it is
     *  ({@link WildPrey.Traits}). */
    public record Option(double stand,double weakness,WildPrey.Traits traits) {}
    /** The index of the best quarry among the options, or -1 when the pack takes none. MF-G0h: an animal that is somebody's
     *  (named, tamed, owned, leashed, a villager: {@link WildPrey#ok}) is never singled out however weak it looks, so a
     *  name-tagged calf stays in the herd and the wolves go on to the next. */
    public static int choose(List<Option> options,int pack) {
        int best=-1;double bestScore=0;
        for(int i=0;i<options.size();i++) {
            var o=options.get(i);
            if(!WildPrey.ok(o.traits())) continue;
            if(o.weakness()>bestScore&&commits(pack,o.stand(),o.weakness())) {bestScore=o.weakness();best=i;}
        }
        return best;
    }

    /** Whether a pack of this size will commit to an animal that stands this hard and looks this weak. A pack that will
     *  not commit does not attack and get beaten off -- it declines, which is what keeps a musk ox herd a wall rather
     *  than a pile of dead wolves. */
    public static boolean commits(int packSize,double stand,double weakness) {
        return packSize>=MIN_PACK&&packSize*WOLF>=stand&&weakness>=WORTH;
    }
    /** Whether the pack could take the animal at all, leaving aside how weak it looks: the half of the question a ring
     *  answers. */
    public static boolean commits(int packSize,double stand) {
        return packSize>=MIN_PACK&&packSize*WOLF>=stand;
    }

    /** Whether the pack LOSES the quarry back into the herd, checked every {@link #PRESS_EVERY} ticks through the first
     *  half of a run.
     *
     *  Singling an animal out is not choosing it, it is SEPARATING it, and the herd is what a pack is separating it
     *  from: a calf that runs with its mother is a calf among four adults, and four adults are four animals a pack has
     *  to keep track of. So the more grown animals are still about, the likelier the quarry is lost -- and once the run
     *  is half over the quarry is genuinely alone and out of sight of its herd, and the pack is committed.
     *
     *  Without this a chase was decided the instant it began, by speed alone, and every reindeer herd with a calf in it
     *  lost the calf. That is not a wolf hunt; it is a queue. */
    public static final double LOSES=.040;
    public static boolean loses(int adults,int ran,double roll) {
        double half=RUN_TICKS*.5;
        if(ran>=half) return false;
        return roll<LOSES*Math.min(4,adults)*(1-ran/half);
    }

    // ---------------------------------------------------------------- the ring

    /** Whether a press finds a gap in the ring this time, given how many grown animals are holding it, how many calves
     *  are inside and how many wolves are working round the outside. Called once every {@link #PRESS_EVERY} ticks.
     *
     *  A RING OF GROWN ANIMALS DOES NOT OPEN. Four adults or more and the answer is no whatever the pack does, which is
     *  why R312's musk oxen "hold it" and why the commonest end to a hunt on them is the pack leaving. What CAN be
     *  broken is a ring too thin to close: two animals cannot face six ways at once, and a pack that outnumbers the
     *  ring works round behind it. That is the one way a musk ox calf is ever taken, and it should be rare enough that
     *  a player who sees it remembers it.
     *
     *  @param roll a uniform 0 to 1. */
    public static boolean gap(int adults,int calves,int packSize,double roll) {
        if(calves<=0) return false;
        if(adults>=4) return false;
        // How far the pack outnumbers the wall. Two adults against five wolves is three spare wolves; four against
        // three is none.
        double spare=packSize*.5-adults;
        if(spare<=0) return false;
        return roll<Math.min(.35,spare*.035);
    }
    /** Whether the pack has pressed long enough to give up on a ring it cannot open. */
    public static boolean givesUpOnRing(int pressed) {return pressed>=PRESS_TICKS;}

    // ---------------------------------------------------------------- the run

    /** Whether a chase has closed, given how fast the quarry can actually run, how fast the pack runs, and how long it
     *  has been running. The quarry TIRES and the pack does not, which is the whole of how a wolf pack takes a deer:
     *  a healthy adult reindeer is faster than a wolf at the start and still faster at the end, so it gets away; a calf
     *  is slower at the start; a hurt animal is slower by the end.
     *
     *  @param gallop     the quarry's {@link Herd#gallop}, blocks a tick.
     *  @param packSpeed  what the wolves make over the ground, blocks a tick.
     *  @param ran        how long the chase has gone on, in ticks. */
    public static boolean caught(double gallop,double packSpeed,int ran) {
        if(ran<MIN_RUN) return false;
        double tired=gallop*(1-TIRES*Mth.clamp(ran/(float)RUN_TICKS,0,1));
        return tired<=packSpeed;
    }
    /** Whether the quarry is away and the pack should give up on the chase. */
    public static boolean outran(int ran) {return ran>=RUN_TICKS;}

    /** How the hunt ended, given what phase it was in when it stopped and whether anything was killed. Written once so
     *  the goal and the census agree on what "it ended in a ring holding" means. */
    public static Outcome ended(Phase phase,boolean killed,boolean committed) {
        if(killed) return Outcome.KILL;
        return switch(phase) {
            case PRESS->Outcome.RING_HELD;
            case RUN->Outcome.OUTRAN;
            case GATHER,TEST,SINGLE->committed?Outcome.BROKEN_OFF:Outcome.NO_COMMIT;
            default->Outcome.BROKEN_OFF;
        };
    }
}
