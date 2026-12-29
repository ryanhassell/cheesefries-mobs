package org.realisticworldgen.fabric.bird;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.fauna.PerchBird;
import org.realisticworldgen.fabric.fauna.SmallFauna;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.wood.TreeHollowBlock;

import java.util.EnumSet;
import java.util.UUID;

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
    public enum Phase {NONE,SITE,BUILD,LAY,SIT,BROOD,VISIT}

    private final PathfinderMob bird;
    private final BirdBehaviour.Nester nester;
    /** How often it may look for a site, and how often it checks anything at all while it is sitting. */
    public static final int LOOK_EVERY=200,SIT_BEAT=20;
    /** BN-9. How often the nest claim is renewed while the bird has a nest (the claim lives {@link NestClaims#TTL}). */
    public static final int HOLD_EVERY=100;
    private Phase phase=Phase.NONE;
    private static final int APPROACH_LIMIT=240,VISIT_TICKS=60;
    private int approach,visit;
    private BlockPos visiting,unreachable;
    private long retryAfter,clutchWaitUntil;
    private BlockState original;
    private BirdNestBlock.Kind selected;
    private boolean raised;
    private UUID missingMate;
    private long missingSince;
    private int look,beat,laid,wanted,incubated,brooded,chicks,seenHatch,hold;

    public NestingGoal(PathfinderMob bird,BirdBehaviour.Nester nester) {
        this.bird=bird;this.nester=nester;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    private boolean temporary() {
        return LandStock.stocked(bird)||bird instanceof SmallFauna small&&small.stocked();
    }
    private boolean adult() {
        return bird.isAlive()&&!bird.isPassenger()&&!(bird instanceof AgeableMob adult&&adult.isBaby());
    }
    private boolean homeBird() {
        var species=nester.kind().species();
        return species.cupNester()||species.inHollow();
    }
    @Override public boolean canUse() {
        if(!adult()||!(bird.level() instanceof ServerLevel level)) return false;
        if(phase!=Phase.NONE) return true;
        if(--look>0) return false;
        look=LOOK_EVERY+bird.getRandom().nextInt(LOOK_EVERY);
        if(temporary()&&!homeBird()) return false;
        boolean season=BirdSeason.nesting(level,bird.blockPosition());
        if(!season) raised=false;
        var own=nester.nest();
        if(own!=null&&level.hasChunkAt(own)) {
            var state=level.getBlockState(own);
            if(bird instanceof PerchBird perch&&perch.savedBrood()
                    &&(!Nests.anyNest(state)||BirdHomes.accepts(nester.kind().species(),Nests.kindOf(state))))
                return resumeBrood(level,own,state);
            // A returning Adelie can remember a dismantled scrape even outside the nesting season.
            if(nester.kind().species()==BirdEggs.Species.PENGUIN&&!penguinScrape(state)) {
                forget(level);
                own=null;
            } else if(Nests.anyNest(state)&&Nests.eggs(state)>0&&Nests.speciesOf(state)==nester.kind().species()) return true;
        } else if(own!=null&&deferIncubation(level,own)) return false;
        if(homeBird()) checkPair(level,level.getGameTime());
        // An unpaired bird must yield MOVE to courtship. A brief visit, even out of season,
        // does not reserve a breeding slot, change a block or persist a temporary animal.
        if(season&&!raised&&level.getGameRules().get(GameRules.MOB_GRIEFING)
                &&(!homeBird()||Courtship.mateReady(nester.needsMate(),mateDistance(level)))) return true;
        if(own!=null&&homeBird()) forget(level);
        if(!nester.kind().species().cupNester()) return false;
        visiting=BirdHomes.find(level,bird.blockPosition(),nester.kind().species(),bird.getUUID(),nester.mate(),
                at->retryable(level,at)&&!NestClaims.claimed(level,at),false);
        return visiting!=null;
    }
    // Own chicks make a bed unavailable for laying. A saved parent can still feed them,
    // without going through site selection, planning another clutch or writing to the block.
    private boolean resumeBrood(ServerLevel level,BlockPos at,BlockState state) {
        var species=nester.kind().species();
        if(level.getWorldBorder().isWithinBounds(at)&&BirdHomes.available(state,species)
                &&Nests.finished(state)&&Nests.speciesOf(state)==species&&BirdHomes.accessible(level,at,state,species)
                &&NestClaims.free(level,at,bird.getUUID(),nester.mate())&&hasNestling(level,at)
                &&NestClaims.claim(level,at,bird.getUUID(),nester.mate())) {
            selected=Nests.kindOf(state);
            nester.setNest(at);
            clutchWaitUntil=0;
            phase=Phase.BROOD;
            hold=HOLD_EVERY;
            return true;
        }
        if(!deferIncubation(level,at)) {raised=true;leave(level);}
        return false;
    }

    private boolean hasNestling(ServerLevel level,BlockPos at) {
        return !level.getEntitiesOfClass(PerchBird.class,new AABB(at),chick->chick.getType()==bird.getType()
                &&chick.isAlive()&&Brood.pinned(chick.getAge())&&at.equals(chick.blockPosition())
                &&!chick.isLeashed()&&!chick.isPassenger()).isEmpty();
    }

    // Repeated saves must neither restart the feeding period nor accelerate the next feed.
    public void saveBrood(ValueOutput output) {
        output.putInt("NestBroodTicks",brooded);
        output.putInt("NestBroodBeat",beat);
    }
    public void loadBrood(ValueInput input) {
        brooded=Math.clamp(input.getIntOr("NestBroodTicks",0),0,nester.kind().brood());
        beat=Math.clamp(input.getIntOr("NestBroodBeat",1),1,Math.max(SIT_BEAT,nester.kind().buildBeat()*2));
    }

    /** Once it has a clutch it does not stop for anything short of losing it: a season half done is a season wasted. */
    @Override public boolean canContinueToUse() {return phase!=Phase.NONE;}
    @Override public boolean isInterruptable() {return phase!=Phase.SIT&&phase!=Phase.BROOD;}
    @Override public boolean requiresUpdateEveryTick() {return false;}

    @Override public void start() {
        if(phase!=Phase.NONE) return;
        if(visiting!=null) {
            phase=Phase.VISIT;visit=VISIT_TICKS;approach=0;
            return;
        }
        phase=Phase.SITE;
        beat=0;hold=0;approach=0;
        var kind=nester.kind();
        wanted=kind.clutchLeast()+bird.getRandom().nextInt(kind.clutchMost()-kind.clutchLeast()+1);
    }
    @Override public void stop() {
        nester.setSitting(false);
        if(phase==Phase.VISIT) finishVisit();
    }

    private void finishVisit() {
        visiting=null;phase=Phase.NONE;approach=0;
        bird.getNavigation().stop();
    }

    private void visit(ServerLevel level,BirdBehaviour.Kind kind) {
        if(visiting==null||!level.hasChunkAt(visiting)||NestClaims.claimed(level,visiting)) {finishVisit();return;}
        if(++approach>APPROACH_LIMIT) {failedApproach(level,visiting);finishVisit();return;}
        var state=level.getBlockState(visiting);
        if(!BirdHomes.available(state,kind.species())||!BirdHomes.accessible(level,visiting,state,kind.species())
                ||approach%20==1&&!BirdHomes.vacant(level,visiting,bird.getUUID(),nester.mate())) {finishVisit();return;}
        if(!nester.reached(visiting)) {
            if(approach%10==1) nester.goTo(visiting);
            return;
        }
        bird.getNavigation().stop();
        bird.getLookControl().setLookAt(visiting.getX()+.5,visiting.getY()+.1,visiting.getZ()+.5);
        if(--visit<=0) finishVisit();
    }

    @Override public void tick() {
        if(!(bird.level() instanceof ServerLevel level)) return;
        var kind=nester.kind();
        if(!adult()) {if(phase==Phase.VISIT) finishVisit();else leave(level);return;}
        if(phase==Phase.VISIT) {visit(level,kind);return;}
        if(nester.nest()!=null&&(!level.hasChunkAt(nester.nest())||!level.getWorldBorder().isWithinBounds(nester.nest()))) {
            if(!deferIncubation(level,nester.nest())) leave(level);
            return;
        }
        // A hatched scrape can be empty. Recheck its identity before renewing or feeding there.
        if(phase==Phase.BROOD&&kind.species()==BirdEggs.Species.PENGUIN&&nester.nest()!=null
                &&(hold<=1||beat<=1)&&!penguinScrape(level.getBlockState(nester.nest()))) {
            leave(level);
            return;
        }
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

    private static boolean penguinScrape(BlockState state) {
        return Nests.isNest(state,BirdNestBlock.Kind.SCRAPE)&&Nests.speciesOf(state)==BirdEggs.Species.PENGUIN;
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
        clutchWaitUntil=0;
        var nest=nester.nest();
        if(nest==null) return;
        // A parent that failed to arrive must not release the other parent's active claim.
        if(liveMate(level) instanceof BirdBehaviour.Nester mate&&nest.equals(mate.nest())) {
            nester.setNest(null);
            return;
        }
        NestClaims.release(level,nest,bird.getUUID(),nester.mate());
        var ledger=NestLedger.of(level);
        var plan=ledger.get(nest,level.getGameTime());
        if(plan!=null&&plan.planned()&&plan.species()==nester.kind().species()
                &&!NestClaims.claimed(level,nest)) ledger.remove(nest);
        nester.setNest(null);
    }

    /** A saved parent may be ready before its nursery or its only entrance. Keep the address for at most
     * one claim lifetime per load without holding MOVE, refreshing the claim or treating missing blocks as air. */
    private boolean deferIncubation(ServerLevel level,BlockPos at) {
        if(at==null||!(bird instanceof PerchBird perch)||!homeBird()) return false;
        boolean brood=phase==Phase.NONE&&perch.savedBrood();
        if(phase==Phase.SIT&&!BirdHomes.accepts(nester.kind().species(),selected)
                ||phase!=Phase.SIT&&!brood&&perch.savedPhase()!=Phase.SIT.ordinal()
                ||!level.getWorldBorder().isWithinBounds(at)
                ||!NestClaims.free(level,at,bird.getUUID(),nester.mate())) return false;
        if(level.hasChunkAt(at)) {
            var state=level.getBlockState(at);
            if(!Nests.anyNest(state)||!BirdHomes.accepts(nester.kind().species(),Nests.kindOf(state))
                    ||Nests.speciesOf(state)!=nester.kind().species()||!Nests.finished(state)
                    ||(brood?Nests.eggs(state)!=0:Nests.eggs(state)==0)) return false;
            var face=state.getBlock() instanceof TreeHollowBlock?state.getValue(TreeHollowBlock.FACING):null;
            // Only defer a failed entrance if an unknown cell could actually open a route.
            if(BirdHomes.entrance(at,face,p->level.hasChunkAt(p)&&level.getBlockState(p).isAir())
                    ||!BirdHomes.entrance(at,face,p->!level.hasChunkAt(p)||level.getBlockState(p).isAir())) return false;
        }
        long now=level.getGameTime();
        if(clutchWaitUntil==0) clutchWaitUntil=now+NestClaims.TTL;
        if(now>=clutchWaitUntil) return false;
        if(phase==Phase.SIT) perch.rememberIncubation();
        if(phase!=Phase.NONE) {
            phase=Phase.NONE;
            nester.setSitting(false);
            bird.getNavigation().stop();
        }
        look=HOLD_EVERY;
        return true;
    }

    private void leave(ServerLevel level) {
        forget(level);
        selected=null;original=null;approach=0;beat=0;hold=0;
        phase=Phase.NONE;look=LOOK_EVERY*2; nester.setSitting(false);
        bird.getNavigation().stop();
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
        if(own!=null) {
            if(take(level,own,kind,true,false)||deferIncubation(level,own)) return;
            forget(level);
            // A failed attempt to resume a saved clutch is not permission to start a new clutch.
            if(homeBird()&&(!BirdSeason.nesting(level,bird.blockPosition())||raised
                    ||!Courtship.mateReady(nester.needsMate(),mateDistance(level)))) {leave(level);return;}
        }
        // Both adults follow the same plan, including the interval before the first block exists.
        if(liveMate(level) instanceof BirdBehaviour.Nester pair&&pair.nest()!=null) {
            if(!take(level,pair.nest(),kind,true,false)) {phase=Phase.NONE;look=LOOK_EVERY/2;}
            return;
        }
        if(!level.getGameRules().get(GameRules.MOB_GRIEFING)||!room(level,kind)) {leave(level);return;}
        var from=bird.blockPosition();
        var claims=NestClaims.heldNear(level,from,Nests.COLONY_LOOK);
        if(homeBird()) {
            var home=BirdHomes.find(level,from,kind.species(),self,mate,
                    at->retryable(level,at)&&NestClaims.free(level,at,self,mate)&&Nests.clear(at,kind.colony().apart(),claims),
                    !temporary());
            if(home!=null&&take(level,home,kind,false,true)) return;
            // Temporary residents can only maintain an existing cup or cavity. Canaries keep
            // their generated shrub scrapes and never dig a fresh scrape in somebody's floor.
            if(temporary()||kind.species()==BirdEggs.Species.CANARY
                    ||kind.finder()==NestSites.Finder.VACANT_HOLLOW) {leave(level);return;}
        }
        // Try more than the nearest nest: a clutch or a neighbour's claim does not fill the grove.
        if(nester.reusesNests()&&kind.nest()!=BirdNestBlock.Kind.HOLLOW) {
            for(var taken:Nests.near(level,from,Nests.COLONY_LOOK,kind.nest(),8))
                if(take(level,taken,kind,false,false)) return;
        }
        var candidate=Nests.site(level,from,kind,claims,at->retryable(level,at)&&NestClaims.free(level,at,self,mate),bird.getRandom());
        if(candidate==null||!take(level,candidate,kind,false,true)) leave(level);
    }

    private boolean room(ServerLevel level,BirdBehaviour.Kind kind) {
        var player=level.getNearestPlayer(bird,NestLedger.CAP_RADIUS*1.5);
        var centre=player!=null?player.blockPosition():bird.blockPosition();
        return NestLedger.allows(level,centre,kind.species());
    }

    private boolean take(ServerLevel level,BlockPos at,BirdBehaviour.Kind kind,boolean remembered,boolean create) {
        if(!retryable(level,at)||!level.hasChunkAt(at)||!level.getWorldBorder().isWithinBounds(at)
                ||!NestClaims.free(level,at,bird.getUUID(),nester.mate())) return false;
        var state=level.getBlockState(at);
        boolean existing=Nests.anyNest(state);
        var species=kind.species();
        var actual=existing?Nests.kindOf(state):species.cupNester()&&BirdHomes.fork(level,at)
                ?BirdNestBlock.Kind.CUP:kind.nest();
        boolean home=BirdHomes.accepts(species,actual);
        if(existing) {
            if(Nests.eggs(state)>0&&(!remembered||Nests.speciesOf(state)!=species)) return false;
            if(home) {
                if(!BirdHomes.accessible(level,at,state,species)) return false;
                if(Nests.eggs(state)==0&&!BirdHomes.available(state,species)
                        &&!(remembered&&kind.bores()&&state.getBlock() instanceof TreeHollowBlock
                        &&state.getValue(TreeHollowBlock.HELD)==TreeHollowBlock.Held.BORE)) return false;
            } else if(actual!=kind.nest()||Nests.speciesOf(state)!=species) return false;
        } else if(!create||temporary()||actual==BirdNestBlock.Kind.HOLLOW&&(!kind.bores()||!BirdHomes.wildTrunk(level,at))
                ||!Nests.holds(level,at,actual)) return false;
        if(temporary()&&!home) return false;
        if(Nests.eggs(state)==0) {
            if(!level.getGameRules().get(GameRules.MOB_GRIEFING)) return false;
            if(home&&!BirdHomes.vacant(level,at,bird.getUUID(),nester.mate())) return false;
            var entry=NestLedger.of(level).get(at,level.getGameTime());
            boolean shared=remembered&&entry!=null&&entry.planned()&&entry.species()==species
                    &&entry.kind()==actual&&NestClaims.claimed(level,at);
            if(!shared&&!room(level,kind)) return false;
        }
        if(!NestClaims.claim(level,at,bird.getUUID(),nester.mate())) return false;
        if(Nests.eggs(state)==0) NestLedger.of(level).plan(at,species,actual,level.getGameTime());
        else NestLedger.touch(level,at);
        clutchWaitUntil=0;
        selected=actual;original=existing?null:state;
        // Only resume incubation after validating and reclaiming this bird's own occupied home.
        // A partly collected clutch must not gain another egg on reload.
        boolean resume=remembered&&home&&at.equals(nester.nest())&&Nests.eggs(state)>0&&Nests.finished(state)
                &&bird instanceof PerchBird perch&&perch.savedPhase()==Phase.SIT.ordinal();
        nester.setNest(at.immutable());hold=HOLD_EVERY;
        incubated=laid=approach=0;
        seenHatch=resume?Nests.hatch(state):0;
        phase=resume?Phase.SIT:existing&&Nests.finished(state)?Phase.LAY:Phase.BUILD;
        return true;
    }

    /** Do not follow a replacement block into a different type of nest or another species' clutch. */
    private BlockState current(ServerLevel level,BirdBehaviour.Kind kind) {
        var at=nester.nest();
        var state=Nests.standing(level,at,selected!=null?selected:kind.nest());
        if(state==null) return null;
        if(Nests.eggs(state)>0&&Nests.speciesOf(state)!=kind.species()) return null;
        if(BirdHomes.accepts(kind.species(),selected)) {
            if(!BirdHomes.accessible(level,at,state,kind.species(),false)) return null;
            if(Nests.eggs(state)==0&&!BirdHomes.available(state,kind.species())
                    &&!(kind.bores()&&state.getBlock() instanceof TreeHollowBlock
                    &&state.getValue(TreeHollowBlock.HELD)==TreeHollowBlock.Held.BORE)) return null;
        } else if(Nests.speciesOf(state)!=kind.species()) return null;
        return state;
    }

    /** A room may have air around the bed yet be behind glass. Try a different address
     * after a failed approach, without marking the home unusable for birds already inside. */
    private void failedApproach(ServerLevel level,BlockPos at) {
        unreachable=at.immutable();
        retryAfter=level.getGameTime()+NestClaims.TTL;
    }

    private boolean retryable(ServerLevel level,BlockPos at) {
        return !at.equals(unreachable)||level.getGameTime()>=retryAfter;
    }

    /** No indefinite path retries into a window or a newly closed entrance. */
    private boolean arrive(ServerLevel level,BlockPos at) {
        if(nester.reached(at)) {approach=0;return true;}
        if(++approach>APPROACH_LIMIT) {failedApproach(level,at);leave(level);return false;}
        if(approach%8==1) nester.goTo(at);
        return false;
    }

    private boolean canWrite(ServerLevel level,BlockPos at,BirdBehaviour.Kind kind) {
        if(!level.getGameRules().get(GameRules.MOB_GRIEFING)||!NestClaims.claim(level,at,bird.getUUID(),nester.mate()))
            return false;
        if(!BirdHomes.accepts(kind.species(),selected)) return !temporary();
        if(kind.species()==BirdEggs.Species.DUCK&&!BirdHomes.accessible(level,at,level.getBlockState(at),kind.species())) return false;
        return BirdHomes.vacant(level,at,bird.getUUID(),nester.mate());
    }

    /** Putting it up, a visible stage at a time. */
    private void build(ServerLevel level,BirdBehaviour.Kind kind) {
        var nest=nester.nest();
        if(nest==null) {phase=Phase.SITE;return;}
        if(!arrive(level,nest)) return;
        if(--beat>0) return;
        beat=kind.buildBeat();
        if(!canWrite(level,nest,kind)) {leave(level);return;}
        // R362, R338. A NEST MADE OF SOMETHING HAS TO BE FETCHED. For a bird whose kind says so, every stage of the
        // building costs a piece carried to the site, and the goal hands the bird back to itself until it has one.
        // That is the whole hook a penguin's pebble and a tailorbird's silk need, and it is two lines.
        if(kind.fetches()&&!nester.carryingMaterial()) {nester.fetchMaterial();beat=1;return;}
        var state=level.getBlockState(nest);
        if(!Nests.isNest(state,selected)) {
            // A mined nest stays gone. Only a still-unchanged, explicitly selected cell may be built into.
            if(original==null||state!=original||temporary()
                    ||selected==BirdNestBlock.Kind.CUP&&!BirdHomes.fork(level,nest)
                    ||selected==BirdNestBlock.Kind.HOLLOW&&(!kind.bores()||!BirdHomes.wildTrunk(level,nest))) {leave(level);return;}
            var fresh=Nests.holds(level,nest,selected)?Nests.fresh(level,nest,selected,kind.species()):null;
            if(fresh==null||!level.setBlock(nest,fresh,3)) {leave(level);return;}
            original=null;
            var sound=selected==BirdNestBlock.Kind.HOLLOW?SoundEvents.WOOD.hitSound()
                    :selected==BirdNestBlock.Kind.BURROW?SoundEvents.GRAVEL.breakSound():SoundEvents.AZALEA_LEAVES.placeSound();
            sound.ifPresent(event->bird.playSound(event,.5F,1.2F));
            nester.usedMaterial();
            return;
        }
        if(current(level,kind)==null) {leave(level);return;}
        original=null;
        if(Nests.finished(state)) {phase=Phase.LAY;laid=0;return;}
        if(selected==BirdNestBlock.Kind.HOLLOW&&state.getValue(TreeHollowBlock.HELD)!=TreeHollowBlock.Held.BORE) {
            // Line the existing cavity in place. This never alters a neighbouring wall or scatters chips indoors.
            var bed=kind.bores()?TreeHollowBlock.Held.CHIPS:TreeHollowBlock.Held.NEST;
            var next=state.setValue(TreeHollowBlock.HELD,bed).setValue(TreeHollowBlock.SPECIES,kind.species());
            if(!level.setBlock(nest,next,3)) {leave(level);return;}
        } else Nests.build(level,nest,state);
        nester.usedMaterial();
    }

    /** Laying, one egg at a time, into the block where they can be seen. */
    private void lay(ServerLevel level,BirdBehaviour.Kind kind) {
        var nest=nester.nest();
        var state=current(level,kind);
        if(state==null||!Nests.finished(state)) {leave(level);return;}
        if(!arrive(level,nest)) return;
        if(--beat>0) return;
        beat=kind.buildBeat()*2;
        // A finished clutch can be incubated by one parent. Only laying more eggs needs a mate.
        if(Nests.eggs(state)>=wanted||Nests.eggs(state)>=BirdNestBlock.CLUTCH) {
            phase=Phase.SIT;incubated=0;seenHatch=0;return;
        }
        if(!Courtship.mateReady(nester.needsMate(),mateDistance(level))) {
            if(Nests.eggs(state)>0) {phase=Phase.SIT;return;}
            leave(level);return;
        }
        if(!canWrite(level,nest,kind)) {leave(level);return;}
        if(Nests.eggs(state)==0) {
            var plan=NestLedger.of(level).get(nest,level.getGameTime());
            if((plan==null||!plan.planned()||plan.species()!=kind.species())&&!room(level,kind)) {leave(level);return;}
            if(homeBird()&&level.getEntities((Entity)null,new AABB(nest).inflate(EggClock.COUNT_RADIUS),
                    e->e.getType()==bird.getType()&&e.isAlive()).size()>=kind.species().localCap()) {leave(level);return;}
        }
        Nests.lay(level,nest,state,kind.species());
        if(Nests.eggs(level.getBlockState(nest))<=Nests.eggs(state)) {leave(level);return;}
        laid++;
    }

    /** BN-7. Whether the PARENT counts this nest's incubation (only the emperor's carried egg); every other kind,
     *  the tree hollow included, is hatched by the nest's own random-tick {@link EggClock}. */
    static boolean parentCounts(BirdNestBlock.Kind nest) {return nest.clock()==EggClock.Clock.PARENT;}

    /** SITTING, and the clock that only runs while it is. Two parents relieve each other simply by both wanting to
     *  sit: whichever is there sits, and the other goes and feeds, which is what a player sees at a heronry. */
    private void sit(ServerLevel level,BirdBehaviour.Kind kind) {
        var nest=nester.nest();
        var state=current(level,kind);
        if(state==null) {
            if(!deferIncubation(level,nest)) leave(level);
            return;
        }
        int eggs=Nests.eggs(state);
        seenHatch=Math.max(seenHatch,Nests.hatch(state));
        if(eggs<=0) {
            nester.setSitting(false);
            // The clock hatched them while it sat: the clutch was very cracked when last seen and is gone with the bed
            // standing, so the chicks are out and the parent brings them food.
            if(seenHatch>=EggClock.VERY_CRACKED&&!parentCounts(kindAt(level,kind))) {phase=Phase.BROOD;brooded=0;seenHatch=0;return;}
            // Robbed, or eaten. It does not sit an empty nest; it will lay again if the season is still open.
            if(homeBird()) {raised=true;leave(level);}
            else phase=BirdSeason.nesting(level,nest)?Phase.LAY:Phase.NONE;
            return;
        }
        if(!arrive(level,nest)) {nester.setSitting(false);return;}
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
        if(homeBird()&&(brooded>kind.brood()||current(level,kind)==null)) {raised=true;leave(level);return;}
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

    /** A temporarily unloaded mate may return. A stale UUID must not prevent courtship forever.
     * Check only between clutches, never while raising young or during a brief interruption. */
    void checkPair(ServerLevel level,long now) {
        var mate=nester.mate();
        if(mate==null||liveMate(level)!=null) {missingMate=null;return;}
        if(level.getEntity(mate)==null) {
            if(!mate.equals(missingMate)) {missingMate=mate;missingSince=now;return;}
            if(now-missingSince<NestClaims.TTL) return;
        }
        forget(level);
        nester.setMate(null);
        missingMate=null;
    }

    private Entity liveMate(ServerLevel level) {
        var id=nester.mate();
        if(id==null)return null;
        var other=level.getEntity(id);
        if(other==bird||!(other instanceof BirdBehaviour.Nester pair)||!other.isAlive()
                ||pair.kind().species()!=nester.kind().species()) return null;
        if(homeBird()&&(!bird.getUUID().equals(pair.mate())||other instanceof AgeableMob adult&&adult.isBaby())) return null;
        return other;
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
