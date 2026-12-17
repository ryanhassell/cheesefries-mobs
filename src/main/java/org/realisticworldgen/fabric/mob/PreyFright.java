package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** MORE FAUNA G0 (MF-G0g, design/more-fauna/G0.md 0; the reef shark's, RUN3 and RUN4 G5). FISH THAT SHY FROM A HUNTER WITHOUT
 *  A MIND OF THEIR OWN.
 *
 *  A vanilla cod or a mod fish with no predator {@code Mind} does nothing when a shark glides past; the shoal's fish flinch
 *  ({@link Shoal#FLEE}), nobody else does. This piece gives them a shove straight away from the hunter, never harder than
 *  that same {@link Shoal#FLEE} and never to more than {@link #MAX_FISH} at once, so prey reacts with no mixin and no edit to
 *  any fish. Water drag eases the shove.
 *
 *  <p>Two forms over one core: the SCAN form fetches the fish itself, in one box round the hunter ({@code scan}); the LIST form
 *  takes a list the caller already fetched (the pike's strike has its own scan list) ({@code list}). Both skip a fish of a live
 *  shoal (it already flinches, and has no AI of its own to be shoved), the hunter itself and the dead, take the nearest
 *  {@link #MAX_FISH} of the rest, and apply the same pure {@link #shove}. */
public final class PreyFright {
    private PreyFright() {}

    /** The hardest shove: the shoal's own flinch. */
    public static final double MAX=Shoal.FLEE;
    /** How many fish one call moves. */
    public static final int MAX_FISH=8;

    /** Pure: the velocity added to a fish at {@code prey} by a hunter at {@code hunter}: along the line from the hunter, of
     *  length {@code min(strength, MAX)} (never negative). A fish exactly on the hunter is pushed along +x. */
    public static Vec3 shove(Vec3 hunter,Vec3 prey,double strength) {
        double size=Math.min(Math.max(0,strength),MAX);
        var away=prey.subtract(hunter);
        double len=away.length();
        if(len<1e-6) return new Vec3(size,0,0);
        return away.scale(size/len);
    }

    /** One fish and the velocity it is given. */
    public record Push<T>(T fish,Vec3 push) {}

    /** The core of both forms, generic over the fish so a test needs no entity. */
    public static <T> List<Push<T>> pushes(Vec3 hunter,List<? extends T> fish,Function<T,Vec3> position,Predicate<T> skipped,double strength) {
        var kept=new ArrayList<T>();
        for(T f:fish) if(f!=null&&!skipped.test(f)) kept.add(f);
        kept.sort(Comparator.comparingDouble(f->position.apply(f).distanceToSqr(hunter)));
        var out=new ArrayList<Push<T>>();
        for(int i=0;i<kept.size()&&i<MAX_FISH;i++) out.add(new Push<>(kept.get(i),shove(hunter,position.apply(kept.get(i)),strength)));
        return out;
    }

    /** The SCAN form's core: one query, then {@link #pushes}. */
    public static <T> List<Push<T>> scan(Vec3 hunter,Supplier<? extends List<? extends T>> query,Function<T,Vec3> position,
                                         Predicate<T> skipped,double strength) {
        return pushes(hunter,query.get(),position,skipped,strength);
    }

    /** Whether a fish belongs to a live shoal, which flinches for itself. */
    public static boolean shoaled(Entity fish) {
        return fish instanceof ShoalMember member&&member.realisticWorldgen$shoal()!=null;
    }

    private static boolean skipped(LivingEntity hunter,LivingEntity fish) {return fish==hunter||!fish.isAlive()||shoaled(fish);}

    private static int apply(List<Push<LivingEntity>> pushes) {
        for(var p:pushes) p.fish().setDeltaMovement(p.fish().getDeltaMovement().add(p.push()));
        return pushes.size();
    }

    /** The SCAN form on live entities: the fish of {@code prey} in the hunter's box grown by {@code grow} are shoved. Returns how
     *  many were. Server side only (a client level does nothing). */
    public static int scan(LivingEntity hunter,double grow,Predicate<LivingEntity> prey,double strength) {
        var level=hunter.level();
        if(level.isClientSide()) return 0;
        return apply(scan(hunter.position(),()->level.getEntitiesOfClass(LivingEntity.class,hunter.getBoundingBox().inflate(grow),prey),
                Entity::position,f->skipped(hunter,f),strength));
    }

    /** The LIST form on live entities: the same shove over a list the caller already fetched. Returns how many were. */
    public static int list(LivingEntity hunter,List<? extends LivingEntity> fish,double strength) {
        if(hunter.level().isClientSide()) return 0;
        return apply(pushes(hunter.position(),fish,Entity::position,f->skipped(hunter,f),strength));
    }
}
