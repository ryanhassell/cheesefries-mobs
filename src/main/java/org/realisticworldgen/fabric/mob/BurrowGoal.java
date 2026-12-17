package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.LandRandomPos;

import java.util.EnumSet;

/** R366. Digs into the ground and stays there: a crab burying itself in wet sand, a badger in its sett, a lugworm, a
 *  sand eel. The animal goes down into ground it accepts, sits out whatever sent it there, and comes up again.
 *
 *  Nothing is dug out of the world. The animal SINKS into the block it stands on -- the client draws it going under as
 *  its burrow amount rises, and the mod leaves the terrain alone, which is both cheap and the only version of this that
 *  can be undone when the animal leaves. A goal that carved a hole would leave the beach full of them.
 *
 *  Two ways in. Either the animal was frightened and there is nowhere to run, or it simply wants to be out of the way,
 *  which is what an animal does with most of its day. The first jumps the queue; the second waits for a quiet moment. */
public class BurrowGoal extends Goal {
    private final PathfinderMob mob;
    private final double speed;
    /** How long it stays under once it is down, least and most, and how long it takes to go down and come up. */
    private final int shortest,longest,sink;
    private final int chance;
    private BlockPos into;
    private int under,depth,search;
    private boolean rising;

    public BurrowGoal(PathfinderMob mob,double speed,int shortest,int longest,int sink,int chance) {
        this.mob=mob;this.speed=speed;this.shortest=shortest;this.longest=longest;this.sink=sink;this.chance=chance;
        setFlags(EnumSet.of(Flag.MOVE,Flag.JUMP));
    }

    private boolean diggable(BlockPos pos) {
        return mob instanceof MobBehaviour.Burrower burrower
                &&burrower.canBurrowInto(mob.level().getBlockState(pos.below()))
                &&mob.level().getBlockState(pos).isAir();
    }

    @Override public boolean canUse() {
        if(!(mob instanceof MobBehaviour.Burrower)) return false;
        if(mob.getTarget()!=null||mob.isInWater()) return false;
        boolean wanted=mob instanceof MobBehaviour.Alarmable alarmable&&alarmable.alarmed();
        if(!wanted&&mob.getRandom().nextInt(chance)!=0) return false;
        // Standing on ground it will take is the common case and costs one block read; only then does it look about.
        if(diggable(mob.blockPosition())) {into=mob.blockPosition();return true;}
        if(search>0) {search--;return false;}
        search=MobBehaviour.SEARCH_EVERY;
        // A place it remembers first -- an animal that keeps a burrow goes back to it -- then somewhere near.
        if(mob instanceof MobBehaviour.Keeps keeps&&keeps.kept()!=null&&keeps.kept().closerThan(mob.blockPosition(),24)
                &&diggable(keeps.kept())) {into=keeps.kept();return true;}
        var found=LandRandomPos.getPos(mob,8,3);
        if(found==null) return false;
        var pos=BlockPos.containing(found);
        if(!diggable(pos)) return false;
        into=pos;
        return true;
    }
    @Override public boolean canContinueToUse() {
        return into!=null&&(depth>0||!mob.getNavigation().isDone());
    }
    @Override public boolean isInterruptable() {return false;}
    @Override public void start() {
        rising=false;depth=0;
        under=shortest+mob.getRandom().nextInt(Math.max(1,longest-shortest));
        if(!into.equals(mob.blockPosition())) mob.getNavigation().moveTo(into.getX()+.5,into.getY(),into.getZ()+.5,speed);
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void tick() {
        // requiresUpdateEveryTick: on an odd tick the continue check is skipped, so the tick after the rise ended (into
        // cleared) must not run again.
        if(into==null) return;
        var burrower=(MobBehaviour.Burrower)mob;
        if(!mob.blockPosition().equals(into)) {burrower.setBurrowing(0);return;}
        mob.getNavigation().stop();
        if(!rising) {
            depth=Math.min(sink,depth+1);
            if(depth==sink) {
                if(mob instanceof MobBehaviour.Keeps keeps) keeps.keep(into);
                if(--under<=0) rising=true;
            }
        } else if(--depth<=0) {into=null;depth=0;}
        burrower.setBurrowing(depth/(float)sink);
    }
    @Override public void stop() {
        if(mob instanceof MobBehaviour.Burrower burrower) burrower.setBurrowing(0);
        into=null;depth=0;rising=false;
    }
    /** Whether the animal is down far enough to be treated as hidden, which is what a "leave it alone" check reads. */
    public boolean hidden() {return depth>=sink;}
}
