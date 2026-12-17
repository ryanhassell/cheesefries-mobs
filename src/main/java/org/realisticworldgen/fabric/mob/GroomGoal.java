package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

/** R296 and every animal that keeps its coat: A BOUT OF GROOMING, run by the server and drawn by the client from the
 *  phase it sends.
 *
 *  Grooming was the one behaviour the sea otter's requirement named that it only ever did as client-side idle noise, on a
 *  timer the server knew nothing about -- so two players watching one otter saw it groom at different moments, and
 *  nothing it did could wait for it. Here a bout is a piece of work like any other: it starts when the animal has nothing
 *  better to do and the caller's test allows it, it runs for its own length, and it says how far through it is
 *  ({@link MobBehaviour.Busy#setDoingPhase}), so a model can lay out the bout's movements -- an otter rubs its face, rolls
 *  right over in the water, then works its chest -- and every client sees the same movement at the same moment.
 *
 *  Cheap: one random draw a tick while idle, nothing searched. */
public class GroomGoal extends Goal {
    private final Mob mob;
    private final MobBehaviour.Busy busy;
    private final int shortest,longest,rarity;
    private final BooleanSupplier can;
    private int length,done;

    /** @param shortest the shortest bout, in ticks; {@code longest} the longest.
     *  @param rarity the chance each idle tick of starting one is one in this.
     *  @param can whether the animal is somewhere and in a state it would groom in. */
    public GroomGoal(Mob mob,MobBehaviour.Busy busy,int shortest,int longest,int rarity,BooleanSupplier can) {
        this.mob=mob;this.busy=busy;this.shortest=shortest;this.longest=Math.max(shortest,longest);this.rarity=rarity;this.can=can;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    @Override public boolean canUse() {
        return mob.getRandom().nextInt(rarity)==0&&can.getAsBoolean();
    }
    @Override public boolean canContinueToUse() {return done<length&&can.getAsBoolean();}
    @Override public void start() {
        length=shortest+mob.getRandom().nextInt(longest-shortest+1);
        done=0;
        mob.getNavigation().stop();
        busy.setDoing(MobBehaviour.Doing.GROOM);
        busy.setDoingPhase(0);
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void tick() {
        done++;
        busy.setDoingPhase(done/(float)length);
    }
    @Override public void stop() {
        busy.setDoing(MobBehaviour.Doing.IDLE);
        busy.setDoingPhase(0);
    }
    /** Whether a bout is running, for an entity that wants to know without reading its goal list. */
    public boolean grooming() {return length>0&&done<length;}
}
