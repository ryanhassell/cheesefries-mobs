package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import org.realisticworldgen.fabric.mob.Meat;
import org.realisticworldgen.fabric.mob.ScavengeGoal;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.EnumSet;

/** BIG FAUNA BF-B9 (1.10). THE CONDOR AT MEAT: meat lying on land within {@link #REACH} (48) of a hungry condor, by day, brings it down
 *  beside the piece ({@link CondorSpots#findLanding}: a claimed cell within five blocks, two birds to a cell) and it feeds as the wolf
 *  and the bear do ({@link ScavengeGoal}: a piece off the ground, in its bill, eaten where it stands). THE CARCASS RULE: meat lying on
 *  the ground only; there are no corpses, so a dead animal is not food until it drops its meat. It is sated for a day after a meal
 *  ({@link Condor#SATED_FOR}). It never kills.
 *
 *  The goal flies the bird in by the base's flight, and hands the last walk and the eating to a {@link ScavengeGoal} of its own (reach
 *  {@link #AT_FEET}) that it drives itself: that goal asks the world only once in 60 to 80 ticks, which is a long time to stand beside
 *  a piece the bird has just landed at, so on landing the countdown is spent in one go ({@link #drain}). The look for meat is a
 *  countdown of {@link #LOOK_EVERY} ticks. */
public final class CondorMeatGoal extends Goal {
    public static final int REACH=48,LOOK_EVERY=40,AT_FEET=12,PATIENCE=240;
    private enum Phase {FLY,WAIT,EAT,OVER}

    private final Condor bird;
    private final ScavengeGoal eat;
    private int look,patience;
    private BlockPos land;
    private Phase phase=Phase.OVER;
    private boolean eating;

    public CondorMeatGoal(Condor bird) {
        this.bird=bird;
        this.eat=new ScavengeGoal(bird,1.0,AT_FEET,true,()->!bird.isBaby(),bird::fed);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    /** Whether meat is sought: a hungry adult by day. */
    static boolean willing(boolean baby,boolean sated,boolean night) {return !baby&&!sated&&!night;}
    /** Whether a piece this far off is within its look. */
    static boolean inReach(double distance) {return distance<=REACH;}
    private boolean willing() {
        return willing(bird.isBaby(),bird.sated(),Condor.night(bird.level().getDefaultClockTime()));
    }

    @Override public boolean canUse() {
        if(bird.level().isClientSide()||bird.isBaby()) return false;
        if(--look>0) return false;
        look=LOOK_EVERY+bird.getRandom().nextInt(20);
        if(!willing()||!(bird.level() instanceof ServerLevel level)||!Meat.any(level)) return false;
        return meatNear(level)!=null;
    }
    private net.minecraft.world.entity.item.ItemEntity meatNear(ServerLevel level) {
        return Meat.nearest(level,bird.blockPosition(),REACH,m->Meat.takeable(m)&&Meat.onLand(m));
    }
    @Override public boolean canContinueToUse() {return phase!=Phase.OVER&&!bird.level().isClientSide();}
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void start() {
        phase=Phase.OVER;eating=false;land=null;patience=PATIENCE;
        if(!(bird.level() instanceof ServerLevel level)) return;
        var meat=meatNear(level);
        if(meat==null) return;
        bird.setWork(Condor.Work.IDLE);
        land=CondorSpots.findLanding(new CondorSpots.LevelWorld(level),Spots.Claims.of(level),bird.getUUID(),meat.blockPosition(),bird.getRandom(),
                level.getGameTime());
        if(land==null) return;
        boolean near=Math.hypot(bird.getX()-meat.getX(),bird.getZ()-meat.getZ())<=AT_FEET&&Math.abs(bird.getY()-meat.getY())<=3;
        if(near) {phase=Phase.WAIT;return;}
        bird.flyToCell(land);
        phase=Phase.FLY;
    }

    @Override public void tick() {
        if(phase==Phase.OVER) return;
        if(!(bird.level() instanceof ServerLevel level)) return;
        if(land!=null) Spots.Claims.of(level).refresh(land,CondorSpots.LAND,bird.getUUID(),level.getGameTime());
        switch(phase) {
            case FLY->{
                if(!bird.flight().flying()) {phase=Phase.WAIT;patience=PATIENCE;}
            }
            case WAIT->{
                // On the ground by the piece: spend the goal's look countdown at once, and start it if it finds the piece.
                if(drain()) {
                    eat.start();
                    eating=true;
                    phase=Phase.EAT;
                    BigFaunaCall.ANDEAN_CONDOR_CLACK.say(bird);
                }
                else if(--patience<=0) phase=Phase.OVER;
            }
            case EAT->{
                eat.tick();
                if(!eat.canContinueToUse()) phase=Phase.OVER;
            }
            default->{}
        }
    }
    /** Asks {@link ScavengeGoal#canUse} until its countdown is spent (at most 100 asks, 60 to 80 are needed). */
    private boolean drain() {
        for(int i=0;i<100;i++) if(eat.canUse()) return true;
        return false;
    }

    @Override public void stop() {
        if(eating) eat.stop();
        eating=false;
        if(land!=null&&bird.level()!=null) Spots.Claims.of(bird.level()).release(land,CondorSpots.LAND,bird.getUUID());
        land=null;phase=Phase.OVER;
        bird.perchAgain();
    }

    /** Test seam: where it was sent to land. */
    BlockPos landing() {return land;}
}
