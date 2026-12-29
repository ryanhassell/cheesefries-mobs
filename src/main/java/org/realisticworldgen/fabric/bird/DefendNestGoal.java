package org.realisticworldgen.fabric.bird;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.function.Predicate;

/** R336, R366. Driving something off the nest, which is the one part of the cycle that has to be able to interrupt the
 *  rest and is therefore the one part that is its own goal.
 *
 *  R336 asks that a bird "defends what it has built", and that is not the same as a bird that fights. A nesting bird
 *  does not hunt anything down and it does not follow: it goes at whatever came close, makes a great deal of noise,
 *  and then GOES STRAIGHT BACK, because the thing it is defending is a fixed point and leaving it is the one way to
 *  lose. So the goal is bounded by the nest and not by the intruder, and it gives up the moment the intruder is
 *  further from the nest than the bird is willing to go.
 *
 *  It only runs when there is something in the nest to lose, which is also the cheapest gate there is: a bird with no
 *  eggs and no chicks never asks the world anything at all. */
public class DefendNestGoal extends Goal {
    private final PathfinderMob bird;
    private final BirdBehaviour.Nester nester;
    private final Predicate<Entity> feared;
    /** How far from the nest it will go, and how long it stays cross once it has started. */
    private final double leash;
    private BlockPos defended;
    private AgeableMob chick;
    private LivingEntity intruder;
    private int angry,search;

    public DefendNestGoal(PathfinderMob bird,BirdBehaviour.Nester nester,double leash,Predicate<Entity> feared) {
        this.bird=bird;this.nester=nester;this.leash=leash;this.feared=feared;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.TARGET));
    }
    public DefendNestGoal(PathfinderMob bird,BirdBehaviour.Nester nester,double leash) {
        this(bird,nester,leash,BirdBehaviour.intruder(bird));
    }

    @Override public boolean canUse() {
        var nest=nester.nest();
        if(nest==null||--search>0) return false;
        search=org.realisticworldgen.fabric.mob.MobBehaviour.SEARCH_EVERY;
        if(!worthDefending(nest))return false;
        intruder=nearest(nest);
        if(intruder==null) {chick=null;return false;}
        defended=nest.immutable();
        return true;
    }
    @Override public boolean canContinueToUse() {
        return angry>0&&bird.isAlive()&&intruder!=null&&bird.getTarget()==intruder
                &&intruder.isAlive()&&intruder.level()==bird.level()&&defended!=null&&defended.equals(nester.nest())
                &&intruder.distanceToSqr(Vec3.atCenterOf(defended))<leash*leash*4&&worthDefending(defended);
    }
    @Override public boolean isInterruptable() {return false;}

    @Override public void start() {
        angry=BirdBehaviour.ANGRY_FOR;
        nester.setSitting(false);
        bird.setTarget(intruder);
    }
    @Override public void stop() {
        if(intruder!=null&&bird.getTarget()==intruder) {
            bird.setTarget(null);
            bird.getNavigation().stop();
        }
        angry=0;intruder=null;defended=null;chick=null;
    }
    @Override public void tick() {
        if(!canContinueToUse()) {angry=0;return;}
        angry--;
        var nest=defended;
        bird.getLookControl().setLookAt(intruder,60,30);
        // It goes AT the intruder, but never further from the nest than its leash: the nest is the point.
        var toward=intruder.position();
        var middle=Vec3.atCenterOf(nest);
        if(middle.distanceToSqr(toward)>leash*leash) {
            // Too far out to chase: it holds over the nest and keeps shouting.
            nester.goTo(nest);
            return;
        }
        bird.getNavigation().moveTo(intruder,1.3);
        if(bird.distanceToSqr(intruder)<4&&bird.getRandom().nextInt(20)==0&&bird.hasLineOfSight(intruder)) bird.doHurtTarget(
                org.realisticworldgen.fabric.mob.MobBehaviour.serverLevel(bird),intruder);
    }

    /** Whether the nest has eggs or chicks in it. */
    private boolean worthDefending(BlockPos nest) {
        // A saved address can outlive its claim. Yield to a new holder even during a chase.
        if(!bird.level().hasChunkAt(nest)||!NestClaims.free(bird.level(),nest,bird.getUUID(),nester.mate()))return false;
        var state=bird.level().getBlockState(nest);
        if(!Nests.anyNest(state)||Nests.speciesOf(state)!=nester.kind().species())return false;
        if(Nests.eggs(state)>0) return true;
        // Check the same chick until it leaves, so an ongoing defence needs no repeated brood search.
        var area=AABB.ofSize(Vec3.atCenterOf(nest),8,8,8);
        if(chick!=null&&chick.isAlive()&&chick.isBaby()&&chick.level()==bird.level()
                &&area.intersects(chick.getBoundingBox()))return true;
        var brood=bird.level().getEntitiesOfClass(AgeableMob.class,area,
                m->m!=bird&&m.getType()==bird.getType()&&m.isBaby()&&m.isAlive());
        chick=brood.isEmpty()?null:brood.getFirst();
        return chick!=null;
    }
    /** The nearest thing near the NEST, not near the bird: a bird away feeding still comes back for its nest.
     *  BN-10: an egg raider (a squirrel, a fox) at the nest is an intruder FIRST, whatever its size and whatever the species'
     *  own list of what it fears says; only when no raider is near does the nearest of the feared kinds count. */
    private LivingEntity nearest(BlockPos nest) {
        var centre=Vec3.atCenterOf(nest);
        // A home on a porch must not turn passing players or their pets into attack targets.
        var kind=Nests.kindAt(bird.level(),nest,nester.kind().nest());
        boolean raidersOnly=BirdHomes.accepts(nester.kind().species(),kind);
        var near=bird.level().getEntitiesOfClass(LivingEntity.class,AABB.ofSize(centre,leash*2,leash*2,leash*2),
                e->e!=bird&&e.isAlive()&&(org.realisticworldgen.fabric.mob.EggRaidGoal.raiding(e)||!raidersOnly&&feared.test(e)));
        return intruder(near,e->e.distanceToSqr(centre),org.realisticworldgen.fabric.mob.EggRaidGoal::raiding,feared::test,leash*leash);
    }
    /** BN-10, pure. Who to drive off: the nearest RAIDER within {@code range2} (squared) first, else the nearest feared one. */
    public static <T> T intruder(java.util.Collection<T> near,java.util.function.ToDoubleFunction<T> dist2,
                                 Predicate<T> raiding,Predicate<T> feared,double range2) {
        T best=null,raider=null;double closest=range2,raiderClosest=range2;
        for(T entity:near) {
            double d=dist2.applyAsDouble(entity);
            if(raiding.test(entity)&&d<raiderClosest) {raiderClosest=d;raider=entity;}
            if(feared.test(entity)&&d<closest) {closest=d;best=entity;}
        }
        return raider!=null?raider:best;
    }
}
