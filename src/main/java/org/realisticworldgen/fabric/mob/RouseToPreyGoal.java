package org.realisticworldgen.fabric.mob;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** R291, R292, R366. THE SIT-AND-WAIT HUNTER, ROUSED.
 *
 *  An ambusher is not a predator with a slow walk. It is an animal that does nothing at all until something comes
 *  within reach, and then moves ONCE. So this goal does no hunting: it looks, at the cheapest rate it can, for one kind
 *  of animal within a short reach; if there is one it goes to it and takes it; and then it stops and goes back to doing
 *  nothing. There is no chase, no re-target and no giving up half way across a cave -- the reach is the reach, and prey
 *  that leaves it was never this animal's.
 *
 *  <h2>Why the reach is short and the search is rare</h2>
 *  Both because the animal is. A cave olm that searched a wide box often would cost more per animal than anything else
 *  in this mod, for an animal the player is meant hardly ever to meet. One query of a small box every
 *  {@link MobBehaviour#SEARCH_EVERY} ticks, and none at all while it is already going somewhere.
 *
 *  <h2>The thing this makes possible</h2>
 *  It is what joins R291 to R292. A blind cave fish is common and can be carried in a bucket; a cave olm is rare and
 *  hard to find. Pour the bucket into a still pool and any olm within {@link #reach} blocks comes out of the dark to
 *  take it -- so a player who has worked out what an olm eats has a way of FINDING one, instead of swimming cave pools
 *  until one happens to be there. That is R292's "rare, hard to find, and worth the search" turned into a search a
 *  player can actually make. */
public class RouseToPreyGoal extends Goal {
    /** How close it has to get to take one, and how long the take lasts, so the strike is seen and not instant. */
    public static final double AT=1.1;
    public static final int TAKE=24;

    private final PathfinderMob mob;
    private final Class<? extends LivingEntity> prey;
    private final double reach,speed;
    private LivingEntity quarry;
    private int search,take;

    public RouseToPreyGoal(PathfinderMob mob,Class<? extends LivingEntity> prey,double reach,double speed) {
        this.mob=mob;this.prey=prey;this.reach=reach;this.speed=speed;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(--search>0) return false;
        search=MobBehaviour.SEARCH_EVERY;
        quarry=nearest();
        return quarry!=null;
    }
    // An unnamed fish released from a bucket is an intentional lure. Names and
    // ownership still protect both kinds of prey, including during the take.
    private boolean huntable(LivingEntity animal) {
        return animal.isAlive()&&animal.level()==mob.level()&&WildPrey.ok(animal);
    }
    private LivingEntity nearest() {
        LivingEntity best=null;double closest=reach*reach;
        for(var entity:mob.level().getEntitiesOfClass(prey,mob.getBoundingBox().inflate(reach),this::huntable)) {
            double d=entity.distanceToSqr(mob);
            if(d<closest) {closest=d;best=entity;}
        }
        return best;
    }
    @Override public boolean canContinueToUse() {
        return quarry!=null&&huntable(quarry)&&mob.distanceToSqr(quarry)<=reach*reach*4;
    }
    @Override public boolean requiresUpdateEveryTick() {return false;}

    @Override public void start() {
        take=0;
        mob.getNavigation().moveTo(quarry,speed);
        if(mob instanceof MobBehaviour.Busy busy) busy.setDoing(MobBehaviour.Doing.FISH);
    }
    @Override public void tick() {
        if(!canContinueToUse()) {quarry=null;return;}
        mob.getLookControl().setLookAt(quarry,30,30);
        if(mob.distanceToSqr(quarry)>AT*AT) {
            if(mob.getNavigation().isDone()) mob.getNavigation().moveTo(quarry,speed);
            if(mob instanceof MobBehaviour.Busy busy) busy.setDoingPhase(0);
            return;
        }
        mob.getNavigation().stop();
        take++;
        if(mob instanceof MobBehaviour.Busy busy) busy.setDoingPhase(Math.min(1,take/(float)TAKE));
        if(take<TAKE) return;
        // Taken. The damage is the mob's own, so anything watching -- loot, statistics, another predator -- sees a kill
        // rather than an animal that quietly ceased to exist.
        var level=MobBehaviour.serverLevel(mob);
        quarry.hurtServer(level,damage(level),Float.MAX_VALUE);
        took(quarry);
        quarry=null;
    }
    /** The damage a take does. Separate so an animal that bites rather than swallows can say so. */
    protected DamageSource damage(ServerLevel level) {return level.damageSources().mobAttack(mob);}
    /** What taking one does to the hunter: healing, growing, going to sleep for an hour. Empty by default. */
    protected void took(LivingEntity taken) {}

    @Override public void stop() {
        quarry=null;take=0;
        mob.getNavigation().stop();
        if(mob instanceof MobBehaviour.Busy busy) {busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);}
    }
    /** How far it looks, which an animal may want to report. */
    public double reach() {return reach;}
}
