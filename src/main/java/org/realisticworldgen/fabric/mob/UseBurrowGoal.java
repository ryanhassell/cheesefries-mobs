package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** MORE FAUNA MF-B7 (desert tortoise, design/more-fauna/desert_tortoise.md 5). GOING INTO A BURROW AND STAYING IN IT while a reason
 *  holds: the night, the summer midday, the warm band's winter, or (for a juvenile) a threat close ({@link TortoiseBurrow.Reason}).
 *
 *  <p>The animal keeps ONE burrow ({@link MobBehaviour.Keeps}: its chamber). With none it first looks for an OPEN one within
 *  {@link #ADOPT_RANGE} (a juvenile that is frightened: {@link #SAFE_RANGE}), claimed ({@link LooseSpots#BURROW}, two at once) so
 *  twelve tortoises do not take one hole, at most every {@link #ADOPT_EVERY} ticks; only when it finds none does the digging goal
 *  (priority below this one) get its turn. With no burrow at all it rests where it is, withdrawn: a "pallet". In the burrow it
 *  stands in the tunnel cell facing out through the summer midday and in the chamber otherwise, and every
 *  {@link #RENEW_EVERY} ticks it renews the burrow's 30-day revert, so a used burrow stays.
 *
 *  <p>CHEAP: a think every {@link #THINK_EVERY} ticks (one pure rule and a phase read); the adoption ring scan runs only with no
 *  burrow kept and at most every {@link #ADOPT_EVERY} ticks (one bounded scan, {@link Spots#scan}'s own column budget); resting
 *  or brumating costs one counter. */
public final class UseBurrowGoal extends Goal {
    public static final int THINK_EVERY=40,ADOPT_EVERY=600,ADOPT_RANGE=16,SAFE_RANGE=8,RENEW_EVERY=200,GIVE_UP=400;

    /** Why the animal should be in, now, or null. {@code inside} is true while it is already in (the sky over the burrow is then
     *  no reason to come out). */
    @FunctionalInterface public interface Rules {
        TortoiseBurrow.Reason reason(PathfinderMob mob,boolean inside);
    }

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final MobBehaviour.Keeps keeps;
    private final double speed;
    private final Rules rules;
    private TortoiseBurrow.Reason reason;
    private TortoiseBurrow.Layout layout;
    private BlockPos held;
    private Spots.Approach approach;
    private int think,renew,walked;
    private long lastAdopt=Long.MIN_VALUE;
    private boolean settled,done;

    public UseBurrowGoal(PathfinderMob mob,MobBehaviour.Busy busy,MobBehaviour.Keeps keeps,double speed,Rules rules) {
        this.mob=mob;this.busy=busy;this.keeps=keeps;this.speed=speed;this.rules=rules;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    /** Looks for an open burrow within the range and claims it; true and kept when found. Rate-limited like the goal's own look,
     *  and used by the digging goal too (it digs only after this found nothing). */
    public static boolean tryAdopt(PathfinderMob mob,MobBehaviour.Keeps keeps,int radius) {
        if(!(mob.level() instanceof ServerLevel level)) return false;
        var at=(java.util.function.Function<BlockPos,net.minecraft.world.level.block.state.BlockState>)level::getBlockState;
        var found=TortoiseBurrow.adopt(new Spots.LevelEnv(level),at,Spots.Claims.of(level),mob.getUUID(),mob.blockPosition(),radius,
                mob.getRandom(),level.getGameTime());
        if(found==null) return false;
        keeps.keep(found);
        return true;
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()) return false;
        if(--think>0) return false;
        think=THINK_EVERY;
        var why=rules.reason(mob,false);
        if(why==null) return false;
        var level=(ServerLevel)mob.level();
        var at=(java.util.function.Function<BlockPos,net.minecraft.world.level.block.state.BlockState>)level::getBlockState;
        TortoiseBurrow.Layout found=null;
        var kept=keeps.kept();
        if(kept!=null) {
            // A saved chamber can load before its mouth. Defer rather than clearing or claiming a partial home.
            var check=new TortoiseBurrow.Readiness(new Spots.LevelEnv(level));
            found=TortoiseBurrow.layout(at,kept,check);
            if(found==null&&check.pending()) return false;
            if(found==null) keeps.keep(null);   // the hole has fallen in or been filled: it has none
        }
        if(found==null) {
            long now=level.getGameTime();
            boolean scared=why==TortoiseBurrow.Reason.SAFETY;
            if(scared||now-lastAdopt>=ADOPT_EVERY) {
                lastAdopt=now;
                if(tryAdopt(mob,keeps,scared?SAFE_RANGE:ADOPT_RANGE)) found=TortoiseBurrow.layout(at,keeps.kept());
            }
        }
        // A frightened juvenile with nowhere to run has the shell, which is another goal's answer.
        if(found==null&&why==TortoiseBurrow.Reason.SAFETY) return false;
        reason=why;layout=found;
        return true;
    }
    @Override public boolean canContinueToUse() {return !done;}
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void start() {
        approach=null;done=false;settled=false;walked=0;renew=0;held=null;
        if(layout!=null) {
            var level=(ServerLevel)mob.level();
            var claims=Spots.Claims.of(level);
            // The adopted burrow is already claimed; a kept one is claimed now, and a third tortoise is turned away to its pallet.
            if(claims.claim(layout.chamber(),LooseSpots.BURROW,mob.getUUID(),LooseSpots.BURROW_CAPACITY,level.getGameTime())) held=layout.chamber();
            else layout=null;
        }
    }
    @Override public void stop() {
        if(held!=null) Spots.Claims.of(mob.level()).release(held,LooseSpots.BURROW,mob.getUUID());
        held=null;layout=null;reason=null;settled=false;
        busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);
        mob.getNavigation().stop();
    }

    @Override public void tick() {
        var level=(ServerLevel)mob.level();
        if(--think<=0) {
            think=THINK_EVERY;
            var why=rules.reason(mob,settled);
            if(why==null) {done=true;return;}
            reason=why;
        }
        var doing=reason==TortoiseBurrow.Reason.BRUMATE?MobBehaviour.Doing.SLEEP:MobBehaviour.Doing.DEN;
        if(layout==null) {
            // No burrow: it rests where it is, withdrawn.
            mob.getNavigation().stop();
            settled=true;
            busy.setDoing(doing);
            return;
        }
        var stand=TortoiseBurrow.standAt(layout,reason);
        double x=stand.getX()+.5,z=stand.getZ()+.5;
        if(!settled) {
            double dx=x-mob.getX(),dz=z-mob.getZ();
            if(dx*dx+dz*dz>.09||Math.abs(stand.getY()-mob.getY())>1.2) {
                busy.setDoing(MobBehaviour.Doing.IDLE);
                if(++walked>GIVE_UP) {done=true;return;}
                // A change of reason can move the destination from the pallet to the burrow mouth.
                var target=net.minecraft.world.phys.Vec3.atBottomCenterOf(stand);
                if(approach==null||!approach.target().equals(target)) approach=Spots.approach(mob,target,speed);
                if(approach.tick()==Spots.State.GAVE_UP) done=true;
                return;
            }
            settled=true;
            mob.getNavigation().stop();
            renewNow(level);
        }
        // Settled: still, facing the way out, the head at the mouth.
        mob.getNavigation().stop();
        mob.setDeltaMovement(mob.getDeltaMovement().multiply(.1,1,.1));
        float yaw=layout.out().toYRot();
        mob.setYRot(yaw);mob.yBodyRot=yaw;mob.yHeadRot=yaw;
        busy.setDoing(doing);
        busy.setDoingPhase(0);
        if(++renew>=RENEW_EVERY) {
            renew=0;
            renewNow(level);
            if(held!=null) Spots.Claims.of(level).refresh(held,LooseSpots.BURROW,mob.getUUID(),level.getGameTime());
        }
    }
    private void renewNow(ServerLevel level) {
        if(layout!=null) TortoiseBurrow.renew(SiteLedger.of(level),layout,level.getGameTime());
    }

    /** The reason it is in now (tests and the render contract), or null when it is not running. */
    public TortoiseBurrow.Reason reason() {return reason;}
    /** Whether it is settled in the burrow (or on its pallet). */
    public boolean settled() {return settled;}
}
