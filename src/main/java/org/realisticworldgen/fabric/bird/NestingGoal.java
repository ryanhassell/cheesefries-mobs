package org.realisticworldgen.fabric.bird;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** R336, R366. The whole of a bird's year at the nest, in one goal: pick a place, build, lay, sit, hatch, feed.
 *
 *  ONE GOAL AND NOT SIX, on purpose. Vanilla's goal selector runs one goal a flag at a time and drops the rest, so six
 *  goals that all want MOVE would spend the season handing the bird back and forth and the bird would abandon a clutch
 *  every time something else outranked the sitting. The nest cycle is one long piece of behaviour with an order to it;
 *  it is written as one, with phases, and only the DEFENCE is separate ({@link DefendNestGoal}) because that one must
 *  be able to interrupt.
 *
 *  <ol>
 *  <li>SITE. Once a season, look for somewhere: {@link Nests#site}, which asks for company first if the bird is
 *      colonial and so builds a heronry out of nothing but a preference.</li>
 *  <li>BUILD. Go there and put the nest up a visible stage at a time, so a player who walks past twice sees it grow.
 *      A nest that is already standing -- last year's -- is CLAIMED instead, and added to, which is R317's "added to
 *      every year until it is enormous" and R336's "or claims".</li>
 *  <li>LAY. One egg at a time into the block, where they can be seen and taken.</li>
 *  <li>SIT. Since BN-5 the clock is the NEST's random tick ({@link EggClock}): a bird on a {@code bird_nest} sits for
 *      show and defence, and a parent near the nest only makes the clutch hatch sooner. The count of sat ticks below
 *      survives for the clocks that are still the parent's: the emperor's carried egg ({@link BirdNestBlock.Kind#CARRY},
 *      which never reaches this goal) and, until BN-7 gives the tree hollow its own clock, a hollow clutch.</li>
 *  <li>BROOD. Eggs become chicks, which are fed whatever the parent brings back and grow on vanilla's own ageing, so a
 *      chick becomes a bird without this package inventing a second way of growing up.</li>
 *  </ol>
 *
 *  The season gates the whole thing ({@link BirdSeason}): outside the breeding window a bird does not look for a site,
 *  and one caught by the end of the season finishes what it has started rather than abandoning it, because a bird that
 *  dropped a half-grown chick at a date would be worse than no season at all. */
public class NestingGoal extends Goal {
    /** Where in its year the bird is. */
    public enum Phase {NONE,SITE,BUILD,LAY,SIT,BROOD}

    private final PathfinderMob bird;
    private final BirdBehaviour.Nester nester;
    /** How often it may look for a site, and how often it checks anything at all while it is sitting. */
    public static final int LOOK_EVERY=200,SIT_BEAT=20;
    /** BN-9. How often the nest claim is renewed while the bird has a nest (the claim lives {@link NestClaims#TTL}). */
    public static final int HOLD_EVERY=100;
    private Phase phase=Phase.NONE;
    private int look,beat,laid,wanted,incubated,brooded,chicks,seenHatch,hold;

    public NestingGoal(PathfinderMob bird,BirdBehaviour.Nester nester) {
        this.bird=bird;this.nester=nester;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    @Override public boolean canUse() {
        if(org.realisticworldgen.fabric.mob.LandStock.stocked(bird)) return false; // AB-2b: a stocked animal writes no block
        // The cheap gates first, in order of cost: is it already at it, is it the season, and only then look.
        if(phase!=Phase.NONE) return true;
        if(--look>0) return false;
        look=LOOK_EVERY;
        return BirdSeason.nesting(bird.level(),bird.blockPosition());
    }
    /** Once it has a clutch it does not stop for anything short of losing it: a season half done is a season wasted. */
    @Override public boolean canContinueToUse() {return phase!=Phase.NONE;}
    @Override public boolean isInterruptable() {return phase!=Phase.SIT&&phase!=Phase.BROOD;}
    @Override public boolean requiresUpdateEveryTick() {return false;}

    @Override public void start() {
        if(phase==Phase.NONE) phase=Phase.SITE;
        var kind=nester.kind();
        wanted=kind.clutchLeast()+bird.getRandom().nextInt(kind.clutchMost()-kind.clutchLeast()+1);
    }
    @Override public void stop() {
        nester.setSitting(false);
    }

    @Override public void tick() {
        if(!(bird.level() instanceof ServerLevel level)) return;
        var kind=nester.kind();
        // A bank burrow and a ground burrow use the same block. A replacement at the
        // same address belongs to the new pair, including any plan in the ledger.
        if(otherBurrow(level,nester.nest(),kind)) {
            NestClaims.release(level,nester.nest(),bird.getUUID(),nester.mate());
            nester.setNest(null);nester.setSitting(false);phase=Phase.SITE;beat=0;return;
        }
        // BN-9. A nest is held by the pair, whoever else is looking: the claim is renewed as the goal runs, and a bird
        // that finds another pair holding its nest gives it up and looks again.
        if(phase!=Phase.SITE&&nester.nest()!=null&&--hold<=0) {
            hold=HOLD_EVERY;
            if(!NestClaims.claim(level,nester.nest(),bird.getUUID(),nester.mate())) {
                nester.setNest(null);nester.setSitting(false);phase=Phase.SITE;beat=0;return;
            }
        }
        switch(phase) {
            case SITE->site(level,kind);
            case BUILD->build(level,kind);
            case LAY->lay(level,kind);
            case SIT->sit(level,kind);
            case BROOD->brood(level,kind);
            default->{}
        }
    }

    private static boolean otherBurrow(ServerLevel level,BlockPos nest,BirdBehaviour.Kind kind) {
        if(kind.nest()!=BirdNestBlock.Kind.BURROW||nest==null||!level.hasChunkAt(nest)) return false;
        var state=level.getBlockState(nest);
        return state.getBlock() instanceof BirdBurrowBlock&&Nests.speciesOf(state)!=kind.species();
    }

    /** The kind of nest that is really at the bird's nest cell: a duck that took a hollow follows the hollow. */
    private BirdNestBlock.Kind kindAt(ServerLevel level,BirdBehaviour.Kind kind) {
        return Nests.kindAt(level,nester.nest(),kind.nest());
    }
    /** Lets go of the nest: the claim, and the ledger's plan when nothing was ever laid in it. */
    private void forget(ServerLevel level) {
        var nest=nester.nest();
        if(nest==null) return;
        NestClaims.release(level,nest,bird.getUUID(),nester.mate());
        if(Nests.eggs(level.getBlockState(nest))==0) NestLedger.of(level).remove(nest);
        nester.setNest(null);
    }

    /** Somewhere to nest. A nest of its own kind already standing where it is looking is CLAIMED rather than rebuilt,
     *  which is how a heronry survives a winter and how an osprey comes back to the same platform.
     *
     *  BN-9. EVERY SPECIES ASKS THE SAME THREE THINGS, in order: is the nest it already has still its own (the pair's
     *  {@link NestClaims} claim, across species); may it start a clutch at all (the {@link NestLedger} cap: 16 active
     *  clutches within 96 of the nearest player, 4 of its own species); and where ({@link Nests#site}, whose finders are
     *  {@link NestSites}). The site it takes is claimed at once, so two birds deciding in one tick cannot choose it. */
    private void site(ServerLevel level,BirdBehaviour.Kind kind) {
        if(--beat>0) return;
        beat=LOOK_EVERY/4;
        var self=bird.getUUID();
        var mate=nester.mate();
        var own=nester.nest();
        // BN-11. A mate's nest is the pair's: a bird with a mate and no nest of its own joins the nest its mate holds.
        if(own==null&&liveMate(level) instanceof BirdBehaviour.Nester pair&&pair.nest()!=null
                &&!otherBurrow(level,pair.nest(),kind)&&NestClaims.claim(level,pair.nest(),self,mate)) {
            var there=Nests.standing(level,pair.nest(),Nests.kindAt(level,pair.nest(),kind.nest()));
            if(there!=null) {
                nester.setNest(pair.nest());hold=HOLD_EVERY;
                phase=Nests.eggs(there)>0?Phase.SIT:Nests.finished(there)?Phase.LAY:Phase.BUILD;
                incubated=0;seenHatch=0;
                return;
            }
        }
        var standing=Nests.standing(level,own,kindAt(level,kind));
        if(standing!=null) {
            if(NestClaims.claim(level,own,self,mate)) {phase=Nests.finished(standing)?Phase.LAY:Phase.BUILD;return;}
            nester.setNest(null); // another pair holds it
        }
        // An unclaimed nest of its own kind and species nearby: take it rather than build. Not for a bird that makes a new one
        // every year -- a woodpecker cuts a fresh hole and leaves last year's for the squirrels (R303, R307).
        var taken=nester.reusesNests()?Nests.colony(level,bird.blockPosition(),kind.nest()):null;
        if(taken!=null) {
            var there=level.getBlockState(taken);
            if(Nests.eggs(there)==0&&Nests.speciesOf(there)==kind.species()&&NestClaims.claim(level,taken,self,mate)) {
                nester.setNest(taken);phase=Phase.BUILD;return;
            }
        }
        // The cap on clutches near a player: over it, the bird does its routine and asks again later.
        var player=level.getNearestPlayer(bird,NestLedger.CAP_RADIUS*1.5);
        var centre=player!=null?player.blockPosition():bird.blockPosition();
        if(!NestLedger.allows(level,centre,kind.species())) {phase=Phase.NONE;look=LOOK_EVERY*3;return;}
        // What every pair within reach has already CHOSEN, whatever its species, which is what stops two birds settling on
        // one block in the same tick -- the fault a dozen herons found the first time round.
        var site=Nests.site(level,bird.blockPosition(),kind,NestClaims.heldNear(level,bird.blockPosition(),Nests.COLONY_LOOK),
                at->NestClaims.free(level,at,self,mate),bird.getRandom());
        // NOWHERE LEFT IS AN ANSWER. It goes back to whatever it does when it is not nesting -- for a heron, wading and
        // standing and hunting -- rather than standing about, and it waits a good while before asking again.
        if(site==null||!NestClaims.claim(level,site,self,mate)) {phase=Phase.NONE;look=LOOK_EVERY*3;return;}
        NestLedger.of(level).plan(site,kind.species(),Nests.kindAt(level,site,kind.nest()),level.getGameTime());
        nester.setNest(site);
        hold=HOLD_EVERY;
        phase=Phase.BUILD;
    }

    /** Putting it up, a visible stage at a time. */
    private void build(ServerLevel level,BirdBehaviour.Kind kind) {
        var nest=nester.nest();
        if(nest==null) {phase=Phase.SITE;return;}
        if(!nester.reached(nest)) {nester.goTo(nest);return;}
        if(--beat>0) return;
        beat=kind.buildBeat();
        // R362, R338. A NEST MADE OF SOMETHING HAS TO BE FETCHED. For a bird whose kind says so, every stage of the
        // building costs a piece carried to the site, and the goal hands the bird back to itself until it has one.
        // That is the whole hook a penguin's pebble and a tailorbird's silk need, and it is two lines.
        if(kind.fetches()&&!nester.carryingMaterial()) {nester.fetchMaterial();beat=1;return;}
        var state=level.getBlockState(nest);
        var at=kindAt(level,kind);
        if(!Nests.isNest(state,at)) {
            var fresh=Nests.holds(level,nest,at)?Nests.fresh(level,nest,at,kind.species()):null;
            if(fresh==null) {forget(level);phase=Phase.SITE;return;}
            level.setBlock(nest,fresh,3);
            var sound=at==BirdNestBlock.Kind.HOLLOW?SoundEvents.WOOD.hitSound()
                    :at==BirdNestBlock.Kind.BURROW?SoundEvents.GRAVEL.breakSound():SoundEvents.AZALEA_LEAVES.placeSound();
            sound.ifPresent(event->bird.playSound(event,.5F,1.2F));
            nester.usedMaterial();
            return;
        }
        if(Nests.finished(state)) {phase=Phase.LAY;laid=0;return;}
        Nests.build(level,nest,state);
        nester.usedMaterial();
    }

    /** Laying, one egg at a time, into the block where they can be seen. */
    private void lay(ServerLevel level,BirdBehaviour.Kind kind) {
        var nest=nester.nest();
        var state=Nests.standing(level,nest,kindAt(level,kind));
        if(state==null) {forget(level);phase=Phase.SITE;return;}
        if(!nester.reached(nest)) {nester.goTo(nest);return;}
        if(--beat>0) return;
        beat=kind.buildBeat()*2;
        // A finished clutch can be incubated by one parent. Only laying more eggs needs a mate.
        if(Nests.eggs(state)>=wanted||Nests.eggs(state)>=BirdNestBlock.CLUTCH) {
            phase=Phase.SIT;incubated=0;seenHatch=0;return;
        }
        if(!Courtship.mateReady(nester.needsMate(),mateDistance(level))) {beat=SIT_BEAT;return;}
        Nests.lay(level,nest,state,kind.species());
        laid++;
    }

    /** BN-7. Whether the PARENT counts this nest's incubation (only the emperor's carried egg); every other kind,
     *  the tree hollow included, is hatched by the nest's own random-tick {@link EggClock}. */
    static boolean parentCounts(BirdNestBlock.Kind nest) {return nest.clock()==EggClock.Clock.PARENT;}

    /** SITTING, and the clock that only runs while it is. Two parents relieve each other simply by both wanting to
     *  sit: whichever is there sits, and the other goes and feeds, which is what a player sees at a heronry. */
    private void sit(ServerLevel level,BirdBehaviour.Kind kind) {
        var nest=nester.nest();
        var state=Nests.standing(level,nest,kindAt(level,kind));
        if(state==null) {forget(level);nester.setSitting(false);phase=Phase.SITE;return;}
        int eggs=Nests.eggs(state);
        seenHatch=Math.max(seenHatch,Nests.hatch(state));
        if(eggs<=0) {
            nester.setSitting(false);
            // The clock hatched them while it sat: the clutch was very cracked when last seen and is gone with the bed
            // standing, so the chicks are out and the parent brings them food.
            if(seenHatch>=EggClock.VERY_CRACKED&&!parentCounts(kindAt(level,kind))) {phase=Phase.BROOD;brooded=0;seenHatch=0;return;}
            // Robbed, or eaten. It does not sit an empty nest; it will lay again if the season is still open.
            phase=BirdSeason.nesting(level,nest)?Phase.LAY:Phase.NONE;
            return;
        }
        if(!nester.reached(nest)) {nester.setSitting(false);nester.goTo(nest);return;}
        // BN-11. Both of the pair share the sitting: whoever is there first sits, and the other is relieved and forages.
        if(liveMate(level) instanceof BirdBehaviour.Nester other) {
            boolean mateThere=nest.equals(other.nest())&&other.reached(nest);
            if(!Courtship.sitsFirst(bird.getUUID(),nester.mate(),true,mateThere,other.sitting())) {
                nester.setSitting(false);nester.relieved();beat=SIT_BEAT*5;return;
            }
        }
        nester.setSitting(true);
        bird.getNavigation().stop();
        if(--beat>0) return;
        beat=SIT_BEAT;
        // BN-5: a nest block counts its own time. Only a clock that is still the parent's counts here.
        if(!parentCounts(kindAt(level,kind))) return;
        incubated+=SIT_BEAT;
        if(incubated<kind.incubation()) return;
        // HATCHING. One egg becomes one chick, and the block loses the egg a player could have taken.
        level.setBlock(nest,Nests.withEggs(state,eggs-1),3);
        var chick=nester.chick();
        if(chick!=null) {
            chick.setBaby(true);
            org.realisticworldgen.fabric.mob.LandStock.inherit(bird,null,chick);
            chick.snapTo(nest.getX()+.5,nest.getY()+.1,nest.getZ()+.5,bird.getYRot(),0F);
            level.addFreshEntity(chick);
            chicks++;
        }
        incubated=0;
        bird.playSound(SoundEvents.TURTLE_EGG_HATCH,.6F,1.4F);
        if(eggs-1<=0) {phase=Phase.BROOD;brooded=0;nester.setSitting(false);}
    }

    /** Raising them. The parent brings back whatever it feeds on -- for a heron that is the fish it has just caught --
     *  and a fed chick grows on vanilla's own ageing rather than on a second clock invented here. */
    private void brood(ServerLevel level,BirdBehaviour.Kind kind) {
        var nest=nester.nest();
        if(nest==null) {phase=Phase.NONE;return;}
        if(--beat>0) return;
        beat=SIT_BEAT;
        brooded+=SIT_BEAT;
        if(nester.carryingFood()) {
            if(!nester.reached(nest)) {nester.goTo(nest);return;}
            var young=level.getEntitiesOfClass(AgeableMob.class,
                    net.minecraft.world.phys.AABB.ofSize(net.minecraft.world.phys.Vec3.atCenterOf(nest),6,6,6),
                    m->m.getType()==bird.getType()&&m.canAgeUp());
            if(!young.isEmpty()) {
                var fed=young.get(bird.getRandom().nextInt(young.size()));
                // Vanilla's own ageing: a fed chick is closer to being a bird, and nothing here has to say how.
                fed.ageUp(Math.max(1,kind.brood()/(20*Math.max(1,kind.feeds()))));
                nester.gaveFood();
                bird.playSound(SoundEvents.GENERIC_EAT.value(),.4F,1.6F);
                level.playSound(null,nest,SoundEvents.PARROT_AMBIENT,bird.getSoundSource(),.4F,2F);
            }
        }
        if(brooded>kind.brood()) {
            phase=Phase.NONE;look=LOOK_EVERY*4;chicks=0;
            // The brood has flown. A bird that makes a new nest every year walks away from this one, and the hole it
            // leaves is what the next animal lives in.
            if(!nester.reusesNests()) forget(level);
        }
    }

    private Entity liveMate(ServerLevel level) {
        var id=nester.mate();
        if(id==null)return null;
        var other=level.getEntity(id);
        return other!=bird&&other instanceof BirdBehaviour.Nester pair&&other.isAlive()
                &&pair.kind().species()==nester.kind().species()?other:null;
    }
    /** BN-11. Distance to the mate, or -1 when it has none, is dead or is not loaded. */
    private double mateDistance(ServerLevel level) {
        var other=liveMate(level);
        return other!=null?other.distanceTo(bird):-1;
    }

    /** What the bird is doing at its nest, for its own model and for a report to read. */
    public Phase phase() {return phase;}
    /** How many chicks this nest has produced this season. */
    public int chicks() {return chicks;}
}
