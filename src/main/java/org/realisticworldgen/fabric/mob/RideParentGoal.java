package org.realisticworldgen.fabric.mob;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.UUID;

/** R296 and every animal that carries its young: A YOUNG ANIMAL THAT RIDES ITS PARENT. A sea otter pup on its mother's
 *  chest, a koala or an opossum on its mother's back, a scorpion's brood, a grebe chick under a wing.
 *
 *  The young is a REAL PASSENGER, as {@link RideShoulderGoal}'s glider is: it stays alive, keeps its own animation state
 *  and is drawn by its own renderer, and where it sits is the parent's own passenger point. Two halves, because the
 *  decision belongs to both. The PARENT says whether it will carry ({@link Carrier#willCarry}) -- a mother otter on her
 *  back at the surface will, a mother going down for food will not, and she lets go by simply saying so. The YOUNG goes
 *  to its own parent (remembered by id through {@link Young}, so a pup does not climb onto the nearest adult of the raft
 *  when its mother is two lengths away) and climbs aboard when it is close.
 *
 *  Cheap: the parent is looked up by id, and only when the young is not already riding does it ever search. */
public class RideParentGoal extends Goal {
    public interface Carrier {
        /** Whether this adult can ever be a carrier, regardless of seat occupancy or activity. */
        default boolean canCarryYoung() {return true;}
        /** Whether it will carry this particular young animal now. */
        boolean willCarry(LivingEntity young);
    }
    /** The young one's half: who its parent is. */
    public interface Young {
        UUID parent();
        void setParent(UUID parent);
    }

    private final PathfinderMob young;
    private final double speed,range;
    private LivingEntity parent;
    private int look,repath;

    /** @param range how far the young one will go to its parent, blocks. */
    public RideParentGoal(PathfinderMob young,double speed,double range) {
        this.young=young;this.speed=speed;this.range=range;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    @Override public boolean canUse() {
        if(!young.isAlive()||!young.isBaby()||young.isLeashed()) return false;
        if(young.isPassenger()) {
            parent=young.getVehicle() instanceof LivingEntity riding&&riding instanceof Carrier
                    &&MobBehaviour.sameKind(young,riding)?riding:null;
            return parent!=null;
        }
        if(look>0) {look--;return false;}
        look=MobBehaviour.SEARCH_EVERY/2;
        parent=find();
        return canContinueToUse();
    }
    /** Its own parent by id, or failing that the nearest grown one of its kind that will carry it, which then becomes its
     *  parent: an orphan is taken up. */
    private LivingEntity find() {
        if(young instanceof Young y&&y.parent()!=null&&young.level() instanceof ServerLevel server) {
            Entity own=server.getEntity(y.parent());
            // Preserve a real parent whose seat is temporarily occupied, but do not let an invalid saved
            // link (including a self-link) prevent an orphan from finding an adult.
            if(own instanceof LivingEntity living&&living instanceof Carrier carrier&&carrier.canCarryYoung()
                    &&living.isAlive()&&!living.isBaby()
                    &&MobBehaviour.sameKind(young,living)&&living.distanceToSqr(young)<range*range*4) return living;
        }
        LivingEntity best=null;double closest=range*range;
        for(var e:young.level().getEntities(young,young.getBoundingBox().inflate(range),
                e->e instanceof LivingEntity l&&MobBehaviour.sameKind(young,l)&&!l.isBaby())) {
            double d=e.distanceToSqr(young);
            if(d<closest&&ready((LivingEntity)e)) {closest=d;best=(LivingEntity)e;}
        }
        if(best!=null&&young instanceof Young y) y.setParent(best.getUUID());
        return best;
    }
    private boolean ready(LivingEntity p) {
        return p.isAlive()&&p instanceof Carrier carrier&&carrier.willCarry(young)&&(p.getPassengers().isEmpty()||p.hasPassenger(young));
    }

    @Override public boolean canContinueToUse() {
        if(parent==null||!parent.isAlive()||parent.level()!=young.level()||!young.isAlive()||!young.isBaby()||young.isLeashed()) return false;
        if(young.isPassenger()) return young.getVehicle()==parent&&parent instanceof Carrier carrier&&carrier.willCarry(young);
        if(young instanceof Young y&&!parent.getUUID().equals(y.parent())) return false;
        return parent.distanceToSqr(young)<range*range&&ready(parent);
    }
    @Override public void start() {repath=0;}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void tick() {
        if(parent==null||young.isPassenger()) return;
        // This goal also ticks between selector checks. Boarding a newly leashed pup would drop its lead.
        if(!canContinueToUse()) {young.getNavigation().stop();return;}
        young.getLookControl().setLookAt(parent,30,30);
        if(young.distanceToSqr(parent)<1.6*1.6) {
            young.getNavigation().stop();
            young.startRiding(parent,true,true);
            return;
        }
        if(--repath<=0) {repath=10;young.getNavigation().moveTo(parent,speed);}
    }
    @Override public void stop() {
        // A replacement vehicle may already have picked up the child by the time the selector stops this goal.
        if(parent!=null&&young.getVehicle()==parent&&!(parent instanceof Carrier carrier&&carrier.willCarry(young))) young.stopRiding();
        if(!young.isPassenger()) young.getNavigation().stop();
        parent=null;
    }
}
