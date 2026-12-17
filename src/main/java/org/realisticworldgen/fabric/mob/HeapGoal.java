package org.realisticworldgen.fabric.mob;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** R363, R366. LYING IN A HEAP: animals ashore that pack themselves against each other rather than spacing out, and
 *  grumble and shove about who lies where.
 *
 *  Every other group behaviour in this package pushes animals APART. {@link HerdRingGoal} keeps a personal distance,
 *  {@link FollowLeaderGoal} strings a family out in a line, and a colony of nests is spaced by its own colony record.
 *  A haul-out is the opposite and that is the whole reason this exists: R363's walrus lie ON each other, and a beach
 *  of walrus that each kept two blocks of personal space would be a herd of cattle on sand. So the target distance
 *  here is SHORTER than the animal is wide, the animals genuinely overlap, and the friction that results is not a
 *  bug to be damped out -- it is the behaviour. A tight heap is a heap, and a heap argues.
 *
 *  <h2>The three things it does</h2>
 *  <ul>
 *  <li>PACKS. An animal out of the water looks for the nearest of its own kind that is also out, and closes on it
 *      until it is inside {@link #pack} blocks. The one that is already lying down is never the one that moves, so a
 *      heap grows by accretion round whoever got there first instead of drifting across the beach.</li>
 *  <li>SHOVES. Two animals inside touching distance push each other, as a shoving match over an object does, and the
 *      heavier of the two gives less ground -- so a bull ends up in the middle and a yearling ends up on the edge,
 *      which is what a real haul-out looks like from above. Nothing is hurt: this is an argument, not a fight.</li>
 *  <li>GRUMBLES. On a slow clock, and only when there is somebody to grumble at, because the sound is the animal's
 *      opinion of its neighbour rather than an ambient noise.</li>
 *  </ul>
 *
 *  <h2>Cheap</h2>
 *  One small box query every {@link MobBehaviour#SEARCH_EVERY} ticks, and while the heap is settled the goal is a
 *  pair of distance checks on an entity it already holds. It never searches while the animal is in the water, which
 *  is where a haul-out animal spends most of its time.
 *
 *  <h2>What the caller supplies</h2>
 *  Whether this animal is ashore at all, because only the animal knows -- a walrus is ashore when its haul-out goal
 *  has settled it, and a seal will answer differently -- and how heavy it is, on any scale, for the shoving. */
public class HeapGoal extends Goal {
    private final PathfinderMob mob;
    private final double speed,look,pack;
    private final java.util.function.BooleanSupplier ashore;
    private final java.util.function.ToDoubleFunction<LivingEntity> weight;
    private final SoundEvent grumble;
    /** Whether the animal is in the mood to argue: packed and quarrelling, or packed and asleep. Always, unless the
     *  animal says -- measured on a server, a heap that argued whenever two animals touched argued for the whole of
     *  every watch (a calf SHOVING 98% of it), which is a heap of machines and not of walruses. */
    private final java.util.function.BooleanSupplier argues;

    /** How hard two animals in a heap push each other, and how far inside the pack distance they have to be before
     *  they are touching at all. A heap is packed to {@link #pack}; it argues at {@link #TOUCH} of that. */
    public static final double SHOVE=.028,TOUCH=.72;
    /** How long between one grumble and the next, and how much of that is scattered per animal so a beach of them is
     *  a rolling noise rather than a metronome. */
    public static final int GRUMBLE_EVERY=110,GRUMBLE_SPREAD=90;

    private LivingEntity neighbour;
    private int search,grumbleIn,shoving;

    /** @param look  how far an animal will walk to join a heap.
     *  @param pack  how close two animals in a heap lie, which should be LESS than the animal is wide. */
    public HeapGoal(PathfinderMob mob,double speed,double look,double pack,
            java.util.function.BooleanSupplier ashore,java.util.function.ToDoubleFunction<LivingEntity> weight,
            SoundEvent grumble) {
        this(mob,speed,look,pack,ashore,weight,grumble,()->true);
    }
    /** @param argues whether it shoves its neighbour now; when not, it lies packed against it and still. */
    public HeapGoal(PathfinderMob mob,double speed,double look,double pack,
            java.util.function.BooleanSupplier ashore,java.util.function.ToDoubleFunction<LivingEntity> weight,
            SoundEvent grumble,java.util.function.BooleanSupplier argues) {
        this.mob=mob;this.speed=speed;this.look=look;this.pack=pack;
        this.ashore=ashore;this.weight=weight;this.grumble=grumble;this.argues=argues;
        this.grumbleIn=GRUMBLE_EVERY;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||mob.isInWater()||!ashore.getAsBoolean()) return false;
        if(mob.getTarget()!=null) return false;
        if(--search>0) return false;
        search=MobBehaviour.SEARCH_EVERY;
        var found=MobBehaviour.nearest(mob,look,e->e instanceof LivingEntity other
                &&MobBehaviour.sameKind(mob,other)&&!other.isInWater());
        if(!(found instanceof LivingEntity living)) return false;
        neighbour=living;
        return true;
    }
    @Override public boolean canContinueToUse() {
        return neighbour!=null&&neighbour.isAlive()&&!neighbour.isInWater()&&!mob.isInWater()
                &&ashore.getAsBoolean()&&mob.distanceToSqr(neighbour)<look*look*4;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void stop() {neighbour=null;shoving=0;mob.getNavigation().stop();}

    @Override public void tick() {
        if(neighbour==null) return;
        double apart=mob.distanceTo(neighbour);
        // Out of the heap: walk in. The navigation is only ever asked for a new path when the last one finished, so
        // a settled heap costs nothing.
        if(apart>pack) {
            shoving=0;
            if(mob.getNavigation().isDone()) mob.getNavigation().moveTo(neighbour,speed);
            return;
        }
        mob.getNavigation().stop();
        MobBehaviour.face(mob,neighbour);
        if(apart>pack*TOUCH||!argues.getAsBoolean()) {shoving=0;return;}
        // THE SHOVE. Both animals are pushed along the line between them, and the share each takes is decided by
        // their weights, so the big one barely moves and the small one is displaced -- which is how a heap sorts
        // itself without anybody deciding to sort it.
        shoving++;
        double mine=Math.max(.1,weight.applyAsDouble(mob)),theirs=Math.max(.1,weight.applyAsDouble(neighbour));
        double dx=mob.getX()-neighbour.getX(),dz=mob.getZ()-neighbour.getZ();
        double len=Math.max(.001,Math.hypot(dx,dz));
        double mineShare=theirs/(mine+theirs),theirShare=mine/(mine+theirs);
        mob.setDeltaMovement(mob.getDeltaMovement().add(dx/len*SHOVE*mineShare,0,dz/len*SHOVE*mineShare));
        neighbour.setDeltaMovement(neighbour.getDeltaMovement().add(-dx/len*SHOVE*theirShare,0,-dz/len*SHOVE*theirShare));
        if(grumble!=null&&--grumbleIn<=0) {
            grumbleIn=GRUMBLE_EVERY+mob.getRandom().nextInt(GRUMBLE_SPREAD);
            mob.level().playSound(null,mob.getX(),mob.getY(),mob.getZ(),grumble,SoundSource.NEUTRAL,
                    .9F,.85F+mob.getRandom().nextFloat()*.2F);
        }
    }
    /** Whether this animal is packed against another right now, which a model reads to draw it lying over its
     *  neighbour rather than beside it, and whether it is arguing about it this instant. */
    public boolean heaped() {return neighbour!=null&&mob.distanceToSqr(neighbour)<pack*pack;}
    public boolean shoving() {return shoving>0&&shoving%40<18;}
}
