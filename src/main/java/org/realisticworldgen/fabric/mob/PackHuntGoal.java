package org.realisticworldgen.fabric.mob;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Predicate;

/** R312, R335, R366. A pack that hunts a herd instead of milling about.
 *
 *  This goal is added to VANILLA'S OWN WOLF by {@code PlanetWolfMixin} and to nothing else. R335's rules are the shape
 *  of it, and they are worth stating as the three things this goal does NOT do:
 *
 *  <ul>
 *  <li>IT NEVER KILLS ANYTHING. When the pack has closed on a quarry it calls {@link Mob#setTarget}, and vanilla's own
 *      {@code MeleeAttackGoal} and {@code LeapAtTargetGoal} -- which are still exactly where vanilla put them -- do the
 *      running down and the killing, at vanilla's damage, with vanilla's loot. This goal stands down the moment a
 *      target exists ({@link #canUse} returns false), so the two never fight over the navigation.</li>
 *  <li>IT NEVER RUNS WHERE THERE IS NO HERD OF THIS MOD. The first question it asks is whether anything within
 *      {@link PackHunt#FIND} blocks implements {@link Herd}, and in a vanilla world, another mod's world, the Nether or
 *      a superflat test level the answer is no and the goal costs one box query every {@link PackHunt#FIND_EVERY}
 *      ticks. Nothing about a wolf's taming, breeding, drops, anger, sitting or its owner is read or written.</li>
 *  <li>IT NEVER TAKES A PLAYER. A wolf that has been angered has a target and so this goal is not running at all, which
 *      is R312's "a player near a hunt should be able to watch it happen without being part of it" -- the pack is busy,
 *      and a player who does not swing at it is furniture.</li>
 *  </ul>
 *
 *  The phases are {@link PackHunt.Phase} and every decision in them is a function of {@link PackHunt}, so the offline
 *  census measures this behaviour rather than a description of it. */
public class PackHuntGoal extends Goal {
    private final PathfinderMob mob;
    /** Whether this animal is in a state to hunt at all: not tame, not sitting, not angry, not a cub. The vanilla wolf
     *  answers all four and none of them is this package's business, so the caller passes the answer in. */
    private final Predicate<Mob> free;
    private final double testSpeed,runSpeed;

    private PackHunt.Phase phase=PackHunt.Phase.NONE;
    private final List<LivingEntity> herd=new ArrayList<>();
    private LivingEntity quarry;
    private double middleX,middleZ;
    private int adults,calves,pack;
    private int timer,pressed,ran,cooldown,find,tell;
    private boolean committed,howled;
    /** MF-G0h. The quarry this wolf handed to vanilla's melee goals: the hand-over ends this goal while the animal is
     *  still alive, so the kill comes later, on vanilla's clock. It is watched through the cooldown (see
     *  {@link #canUse}); a death while the cooldown runs makes it {@link PackHunt#FED}. */
    private LivingEntity handed;
    /** The station this wolf holds on the circle round a herd, so a pack spreads round it rather than stacking on one
     *  side. Taken from the wolf's own id, which is stable and needs no shared state. */
    private double station;

    public PackHuntGoal(PathfinderMob mob,double testSpeed,double runSpeed,Predicate<Mob> free) {
        this.mob=mob;this.testSpeed=testSpeed;this.runSpeed=runSpeed;this.free=free;
        station=(mob.getUUID().getLeastSignificantBits()>>>40)/(double)(1L<<24)*Math.PI*2;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    /** What phase the pack is in, for anything that wants to watch a hunt -- a scavenger waiting it out at a distance
     *  (R308), a test, a report. */
    public PackHunt.Phase phase() {return phase;}
    public LivingEntity quarry() {return quarry;}

    // ---------------------------------------------------------------- the cheap gate

    @Override public boolean canUse() {
        if(cooldown>0) {
            if(handed!=null) {
                if(handed.isDeadOrDying()) {cooldown=PackHunt.restWhile(cooldown,true);handed=null;}
                else if(mob.getTarget()!=handed) handed=null;
                else if(!free.test(mob)||!pursuable(handed)) {
                    mob.setTarget(null);
                    handed=null;
                }
            }
            cooldown--;
            return false;
        }
        handed=null;
        // Vanilla has the animal: it is angry, it has been set on something, or its owner has. Stand aside entirely.
        if(mob.getTarget()!=null||!free.test(mob)) return false;
        // The one expensive question, asked once every three seconds and never in a tick loop.
        if(find>0) {find--;return false;}
        find=PackHunt.FIND_EVERY;
        if(!readHerd()) return false;
        pack=countPack();
        if(pack<PackHunt.MIN_PACK) {
            // Not a pack. Waiting a while before asking again is the whole saving: a lone wolf in tundra would
            // otherwise run the herd query for ever.
            cooldown=PackHunt.FIND_EVERY*4;
            return false;
        }
        return true;
    }
    @Override public boolean canContinueToUse() {
        if(mob.getTarget()!=null||!free.test(mob)) return false;
        return phase!=PackHunt.Phase.NONE&&phase!=PackHunt.Phase.LEAVE&&!herd.isEmpty()
                &&(phase!=PackHunt.Phase.RUN||pursuable(quarry));
    }
    @Override public boolean requiresUpdateEveryTick() {return false;}

    @Override public void start() {
        phase=PackHunt.Phase.GATHER;
        timer=0;pressed=0;ran=0;committed=false;howled=false;quarry=null;
    }
    @Override public void stop() {
        // The pack leaves this herd alone for a while, whatever ended it. Without the cooldown a pack that has just
        // been turned away by a ring tests it again on the next tick, which is the milling about R312 is against.
        // MF-G0h: a pack that pulled the quarry down is sated for a day (PackHunt.FED), any other end rests COOLDOWN.
        boolean killed=quarry!=null&&quarry.isDeadOrDying();
        cooldown=PackHunt.restAfter(killed);
        // The quarry was handed to vanilla's melee goals and is still alive: its death, if it comes, is this wolf's kill.
        if(killed||mob.getTarget()!=handed) handed=null;
        phase=PackHunt.Phase.NONE;
        herd.clear();quarry=null;
        mob.getNavigation().stop();
    }

    // ---------------------------------------------------------------- the hunt

    @Override public void tick() {
        if(herd.isEmpty()) {phase=PackHunt.Phase.LEAVE;return;}
        // The herd is re-read on the same clock everything else in this package searches on, not every tick.
        if(--tell<=0) {tell=MobBehaviour.SEARCH_EVERY;if(!readHerd()) {phase=PackHunt.Phase.LEAVE;return;}}
        timer++;
        switch(phase) {
            case GATHER->gathering();
            case TEST->testing();
            case SINGLE->singling();
            case RUN->running();
            case PRESS->pressing();
            default->{}
        }
    }

    /** THE HOWL. R312 asks for it by name -- "wolves howl to gather" -- and it is the thing that tells a player at a
     *  distance that something is about to happen, which is the whole reason it is in the requirement.
     *
     *  The sound is vanilla's own wolf voice pitched right down. There is no adult howl in the game's sound events
     *  (the grown wolf's voice moved into its sound variant and is not reachable from here), so this borrows the cub's
     *  sample an octave and a half below, which is what a wolf pitched down to an adult's register sounds like. The
     *  heron does the same thing with a ravager for its croak, and the precedent is deliberate: a borrowed vanilla
     *  sound named in the code beats a silent behaviour. */
    private void gathering() {
        if(!howled) {
            howled=true;
            SoundEvents.BABY_WOLF_SOUND_SET.ambientSound().ifPresent(sound->
                    mob.playSound(sound,1.4F,.42F+mob.getRandom().nextFloat()*.06F));
        }
        walkTo(middleX,middleZ,testSpeed);
        lookAtHerd();
        if(timer>=PackHunt.GATHER_TICKS) {phase=PackHunt.Phase.TEST;timer=0;}
    }

    /** THE TEST. The pack stands off the herd and works along it, and the herd is TOLD it is being tested, which is
     *  what makes the musk oxen close and the reindeer bunch. Nothing is attacked here and nothing is touched: a player
     *  who comes over the rise at this moment sees a ring form, which is the best thing in R312. */
    private void testing() {
        // A station on a circle round the herd, each wolf on its own bearing and the whole circle turning slowly, so
        // the pack works round the herd rather than standing in a line on one side of it.
        double bearing=station+timer*.006;
        walkTo(middleX+Math.cos(bearing)*PackHunt.TEST_RANGE,middleZ+Math.sin(bearing)*PackHunt.TEST_RANGE,testSpeed);
        lookAtHerd();
        tellHerd();
        if(timer>=PackHunt.TEST_TICKS) {phase=PackHunt.Phase.SINGLE;timer=0;}
    }

    /** SINGLING OUT. Every animal in the herd is scored by {@link PackHunt#weakness} and the best is taken -- if the
     *  pack will commit to it. A ring that has closed scores its calves below nothing, so against a herd that has
     *  answered properly there is nothing to choose and the pack goes to pressing instead. */
    private void singling() {
        LivingEntity best=pick(herd,middleX,middleZ,pack);
        if(best==null) {
            // Nothing takeable. If the herd is standing and holding, that is a ring and it is worth pressing; if it is
            // simply out of reach, the pack goes.
            phase=holdingHerd()?PackHunt.Phase.PRESS:PackHunt.Phase.LEAVE;
            timer=0;pressed=0;
            return;
        }
        quarry=best;committed=true;
        phase=Herd.of(best).answer()==Herd.Answer.RING?PackHunt.Phase.PRESS:PackHunt.Phase.RUN;
        timer=0;ran=0;pressed=0;
    }

    private boolean pursuable(LivingEntity animal) {
        // Another member of the herd can still be in the search box when the chosen animal has left it.
        return animal!=null&&animal.isAlive()&&animal.level()==mob.level()&&WildPrey.ok(animal)
                &&mob.getBoundingBox().inflate(PackHunt.FIND).intersects(animal.getBoundingBox());
    }
    private void running() {
        if(mob.getTarget()!=null||!free.test(mob)||!pursuable(quarry)) {phase=PackHunt.Phase.LEAVE;return;}
        var kind=Herd.of(quarry);
        if(kind==null) {phase=PackHunt.Phase.LEAVE;return;}
        ran++;
        kind.tested(mob);
        mob.getLookControl().setLookAt(quarry,30,30);
        // Lost back into the herd: the quarry is among its own again and the pack has to start over, which it does
        // not -- it leaves, and comes back to this herd when the cooldown is up.
        if(ran%PackHunt.PRESS_EVERY==0&&PackHunt.loses(adults,ran,mob.getRandom().nextDouble())) {
            phase=PackHunt.Phase.LEAVE;quarry=null;return;
        }
        boolean closing=PackHunt.caught(kind.gallop(),packSpeed(),ran);
        if(closing) {
            // Handed over. Vanilla's own attack goals take the navigation from here, and this goal's canUse sees the
            // target and stands down on the next tick.
            mob.setTarget(quarry);
            handed=quarry;
            return;
        }
        if(PackHunt.outran(ran)) {phase=PackHunt.Phase.LEAVE;return;}
        // Still behind, and staying behind: the pack runs at a hair under what the quarry is making.
        walkTo(quarry.getX(),quarry.getZ(),runSpeed*.92);
    }

    /** THE PRESS, for a herd that rings. The pack works round the outside looking for a way in, and
     *  {@link PackHunt#gap} says whether it finds one: against four grown animals or more it never does, and after
     *  {@link PackHunt#PRESS_TICKS} the pack gives up and leaves -- which is R312's own last clause and, on a proper
     *  musk ox herd, is how nearly every hunt ends. */
    private void pressing() {
        pressed++;
        tellHerd();
        double bearing=station+pressed*.018;
        // Closer than the test: the pack is right on the horns now, which is what a press looks like.
        walkTo(middleX+Math.cos(bearing)*(PackHunt.TEST_RANGE*.45),
                middleZ+Math.sin(bearing)*(PackHunt.TEST_RANGE*.45),testSpeed*1.1);
        lookAtHerd();
        if(pressed%PackHunt.PRESS_EVERY==0
                &&PackHunt.gap(adults,calves,pack,mob.getRandom().nextDouble())) {
            // A gap. The pack takes the calf it can reach, and from here it is an ordinary chase.
            for(var animal:herd) if(animal.isBaby()&&Herd.of(animal)!=null&&WildPrey.ok(animal)) {
                quarry=animal;committed=true;phase=PackHunt.Phase.RUN;ran=0;return;
            }
        }
        if(PackHunt.givesUpOnRing(pressed)) phase=PackHunt.Phase.LEAVE;
    }

    /** The animal the pack singles out, or null: every herd animal scored by {@link PackHunt#weakness}, the best that the
     *  pack will commit to ({@link PackHunt#choose}). MF-G0h: only WILD prey ({@link WildPrey#ok}); a name-tagged or leashed
     *  animal is never the quarry, though it is still part of the herd the ring is read from ({@link #read}). */
    static LivingEntity pick(List<LivingEntity> herd,double middleX,double middleZ,int pack) {
        var options=new ArrayList<PackHunt.Option>(herd.size());
        var animals=new ArrayList<LivingEntity>(herd.size());
        for(var animal:herd) {
            var kind=Herd.of(animal);
            if(kind==null) continue;
            options.add(new PackHunt.Option(kind.stand(),PackHunt.weakness(kind,animal,middleX,middleZ),WildPrey.traits(animal)));
            animals.add(animal);
        }
        int at=PackHunt.choose(options,pack);
        return at<0?null:animals.get(at);
    }

    /** What one herd read found: the animals, how many are grown and how many calves, and their middle. */
    record Ring(List<LivingEntity> herd,int adults,int calves,double middleX,double middleZ) {}
    /** The ring read off the entities a box query found. UNCHANGED by MF-G0h in what it counts: a named or tamed herd
     *  animal still stands in the ring (it is a musk ox that faces the wolves whether or not somebody owns it), so only the
     *  quarry pick, never this count, asks {@link WildPrey#ok}. Null when no live herd animal is there. */
    static Ring read(Iterable<? extends Entity> found) {
        var herd=new ArrayList<LivingEntity>();int adults=0,calves=0;
        double sx=0,sz=0;
        for(var entity:found) {
            if(!(entity instanceof LivingEntity animal)||!animal.isAlive()) continue;
            herd.add(animal);sx+=animal.getX();sz+=animal.getZ();
            if(animal.isBaby()) calves++;else adults++;
        }
        if(herd.isEmpty()) return null;
        return new Ring(herd,adults,calves,sx/herd.size(),sz/herd.size());
    }

    // ---------------------------------------------------------------- reading the world

    /** One box query: everything of this mod's herd animals within {@link PackHunt#FIND}, their middle, and how many of
     *  them are grown. Nothing else in this goal touches the world. */
    private boolean readHerd() {
        herd.clear();adults=0;calves=0;
        var ring=read(mob.level().getEntities(mob,mob.getBoundingBox().inflate(PackHunt.FIND),Herd::is));
        if(ring==null) return false;
        herd.addAll(ring.herd());adults=ring.adults();calves=ring.calves();
        middleX=ring.middleX();middleZ=ring.middleZ();
        return true;
    }
    /** How many wolves of this pack are within a howl and free to hunt. Counted from the entities the level already
     *  has, filtered by type, so a tamed wolf sitting at a player's camp is not part of anybody's pack. */
    private int countPack() {
        int count=1;
        for(var entity:mob.level().getEntities(mob,mob.getBoundingBox().inflate(PackHunt.GATHER_LOOK),
                e->e.getType()==mob.getType()))
            if(entity instanceof Mob other&&free.test(other)) count++;
        return count;
    }
    /** Whether the herd has actually closed. Asked of the animals rather than assumed from their kind, because a herd
     *  of one musk ox has no ring to close and a pack should not sit outside a single animal for twenty seconds. */
    private boolean holdingHerd() {
        int held=0;
        for(var animal:herd) {var kind=Herd.of(animal);if(kind!=null&&kind.holding()) held++;}
        return held>=2;
    }
    /** Tells every animal in the herd that the pack is on it. Called on the search clock, not every tick. */
    private void tellHerd() {
        if(tell!=MobBehaviour.SEARCH_EVERY) return;
        for(var animal:herd) {var kind=Herd.of(animal);if(kind!=null) kind.tested(mob);}
    }
    private void lookAtHerd() {
        LivingEntity at=quarry!=null&&quarry.isAlive()?quarry:herd.isEmpty()?null:herd.get(0);
        if(at!=null) mob.getLookControl().setLookAt(at,30,30);
    }
    /** R433. A countdown, not {@code tickCount % N}: a goal that does not ask for every tick is ticked on alternate
     *  ticks, chosen by the mob's id, so on half of all animals a test of an even N never came true. */
    private int repath;
    private void walkTo(double x,double z,double speed) {
        if(--repath>0&&!mob.getNavigation().isDone()) return;
        repath=3;
        mob.getNavigation().moveTo(x,mob.getY(),z,speed);
    }
    /** What the pack makes over the ground, in blocks a tick, from the wolf's own movement speed attribute and the
     *  speed modifier the run is driven at -- so a mod that changes a wolf's speed changes the hunt honestly. */
    private double packSpeed() {
        return mob.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)*runSpeed;
    }

    /** Whether a hunt should never start because of who is watching. Not used to avoid players -- R312 wants a player
     *  able to watch -- but to keep a pack from choosing a quarry a player is riding or leading. */
    public static boolean spectator(Entity entity) {return entity instanceof Player player&&player.isSpectator();}
}
