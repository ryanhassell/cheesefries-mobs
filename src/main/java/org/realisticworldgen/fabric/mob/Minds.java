package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.HermitCrab;

import java.util.function.Predicate;

/** R433. Every species' mind in one place, and the one call that gives an animal its mind's goals.
 *
 *  A profile is what the species IS as a mind -- how far it sees and over how wide a field, how keen its ears and nose
 *  are, how near it lets a player come, what it does about a threat, what else it fears, how often it eats, drinks and
 *  rests and in which hours, and how close it keeps its own kind -- stated as numbers a reader can check against the
 *  animal, and tuned here and nowhere else. Field-guide figures where there are any: a reindeer herd bolts from a person
 *  at a hundred metres downwind and at a fraction of that upwind; a bear's eyes are poor and its nose is the best of any
 *  land animal; a beaver hears and smells well and sees little; a hermit crab lives by touch. The flight distances are
 *  shortened to what a Minecraft player can watch from -- a reindeer that went at a hundred blocks would never be seen --
 *  and keep the ORDER of the real ones: a reindeer before an ibex, an ibex before an otter, an otter before a crab. */
public final class Minds {
    private Minds() {}

    // ---------------------------------------------------------------- what they fear

    static boolean is(Entity e,String path) {
        return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().equals(path);
    }
    /** Wolves, and this mod's bear and snow leopard (BF-B3): what hunts the grazers. */
    public static final Predicate<Entity> LAND_HUNTERS=e->is(e,"wolf")||(is(e,"brown_bear")||is(e,"black_bear"))||is(e,"polar_bear")||is(e,"snow_leopard");
    /** Orcas: what hunts the sea's mammals. */
    public static final Predicate<Entity> ORCAS=e->is(e,"orca");
    /** The entity type paths that take a small animal on the ground. MORE FAUNA (G0 1.4, D-G0-3) adds the raccoon, the lynx and
     *  the sturgeon, so the crayfish, squirrel, sable, painted turtle, newt and every other small fear set shy from them. */
    public static final java.util.Set<String> SMALL_HUNTER_PATHS=java.util.Set.of("fox","fennec","wolf","cat","ocelot","brown_bear","black_bear",
            "raccoon","lynx","sturgeon");
    /** Foxes and wolves and bears (and the raccoon, lynx and sturgeon): what takes a small animal on the ground. */
    public static final Predicate<Entity> SMALL_HUNTERS=e->SMALL_HUNTER_PATHS.contains(
            net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath());

    // ---------------------------------------------------------------- the profiles

    public static final Mind.Profile REINDEER=new Mind.Profile(Senses.Perception.grazer(28,44))
            .wary(34,16).style(Mind.Style.BUNCH).fears(LAND_HUNTERS).needs(3,2,1).hours(Mind.Hours.ANY).herd(10);
    public static final Mind.Profile MUSK_OX=new Mind.Profile(Senses.Perception.grazer(22,32))
            .wary(26,9).style(Mind.Style.STAND).fears(LAND_HUNTERS).needs(3,2,1).hours(Mind.Hours.ANY).herd(8);
    public static final Mind.Profile IBEX=new Mind.Profile(Senses.Perception.grazer(32,30))
            .wary(30,13).style(Mind.Style.FLEE).fears(LAND_HUNTERS).needs(3,2,1).hours(Mind.Hours.DAY).herd(10).falls(24);
    public static final Mind.Profile BROWN_BEAR=new Mind.Profile(Senses.Perception.hunter(18,48))
            .wary(18,5).style(Mind.Style.STAND).needs(2,2,1).hours(Mind.Hours.ANY);
    public static final Mind.Profile BEAVER=new Mind.Profile(new Senses.Perception(12,300,18,26,true))
            .wary(18,8).style(Mind.Style.FLEE).fears(LAND_HUNTERS).needs(3,3,1).hours(Mind.Hours.NIGHT);
    public static final Mind.Profile RIVER_OTTER=new Mind.Profile(new Senses.Perception(18,280,18,24,true))
            .wary(16,7).style(Mind.Style.FLEE).fears(LAND_HUNTERS).needs(4,3,0).hours(Mind.Hours.TWILIGHT).herd(8);
    public static final Mind.Profile WALRUS=new Mind.Profile(new Senses.Perception(14,300,20,36,false))
            .wary(22,9).style(Mind.Style.BUNCH).fears(ORCAS.or(e->is(e,"polar_bear"))).needs(2,0,1).hours(Mind.Hours.ANY).herd(10);
    public static final Mind.Profile PANGOLIN=new Mind.Profile(new Senses.Perception(8,260,12,22,true))
            .wary(10,4.5).style(Mind.Style.HIDE).fears(SMALL_HUNTERS).needs(2,1,1).hours(Mind.Hours.NIGHT);
    /** TM-B1. A giant anteater: poor eyes, good ears and the best nose of the savanna, on the pangolin's wary pattern with no hide. It
     *  pauses and reads the air at ten blocks, and STANDS at three (its own goal rears, and swipes only after a blow). Abroad by day;
     *  the noon rest and the night are the animal's own goal, because the profile's hours are only day or night. */
    public static final Mind.Profile ANTEATER=new Mind.Profile(new Senses.Perception(9,260,14,30,false))
            .wary(12,3).style(Mind.Style.STAND).fears(LAND_HUNTERS).needs(2,1,0).hours(Mind.Hours.DAY);
    public static final Mind.Profile DUNG_BEETLE=new Mind.Profile(Senses.Perception.small(5,6))
            .wary(7,4).style(Mind.Style.FREEZE).needs(0,0,0).hours(Mind.Hours.ANY);
    public static final Mind.Profile CRAB=new Mind.Profile(Senses.Perception.small(10,10))
            .wary(10,5).style(Mind.Style.FREEZE).fears(SMALL_HUNTERS).needs(3,0,0).hours(Mind.Hours.ANY);
    public static final Mind.Profile HERMIT_CRAB=new Mind.Profile(Senses.Perception.small(6,8))
            .wary(7,4.5).style(Mind.Style.HIDE).fears(SMALL_HUNTERS.or(HermitCrab::huntingOctopus))
            .needs(2,0,0).hours(Mind.Hours.ANY).falls(24);
    /** CRAYFISH 2.1. A night animal of the stream bed that goes under a stone by day: it feels the water move more than it
     *  sees, flinches at a few blocks (the tail flip answers it) and hides rather than runs. */
    public static final Mind.Profile CRAYFISH=new Mind.Profile(Senses.Perception.small(6,8))
            .wary(6,3).style(Mind.Style.HIDE).fears(SMALL_HUNTERS).needs(2,0,0).hours(Mind.Hours.NIGHT);
    /** A squirrel: sharp eyes nearly all round, quick ears, and a tree to be on the far side of. Takes no fall damage. */
    public static final Mind.Profile SQUIRREL=new Mind.Profile(new Senses.Perception(22,300,16,10,false))
            .wary(18,9).style(Mind.Style.FREEZE).fears(SMALL_HUNTERS).needs(4,0,0).hours(Mind.Hours.DAY).falls(24).alarms(true);

    // ---------------------------------------------------------------- the water

    /** An olm: blind, and it FEELS -- a thing moving in the water near it, a footfall on the bank. It eats a few times
     *  a year, which is why it is still for so long. */
    public static final Mind.Profile CAVE_OLM=new Mind.Profile(Senses.Perception.blind(7))
            .wary(7,3.5).style(Mind.Style.FLEE).needs(.2,0,1).hours(Mind.Hours.ANY);
    /** A blind cave fish: its lateral line, which is a sense of anything moving in the water a few blocks off. */
    public static final Mind.Profile BLIND_CAVE_FISH=new Mind.Profile(Senses.Perception.blind(6))
            .wary(6,3.5).style(Mind.Style.FLEE).fears(e->is(e,"cave_olm")).needs(2,0,1).hours(Mind.Hours.ANY).herd(5);
    /** A giant isopod: in the dark of a whale fall, by touch and by the smell of what died. */
    public static final Mind.Profile GIANT_ISOPOD=new Mind.Profile(new Senses.Perception(4,300,9,16,true))
            .wary(9,7).style(Mind.Style.HIDE).needs(.5,0,1).hours(Mind.Hours.ANY);
    /** A flying fish: good eyes at the surface, and it runs from anything big in the water. */
    public static final Mind.Profile FLYING_FISH=new Mind.Profile(new Senses.Perception(16,300,10,0,false))
            .wary(14,7).style(Mind.Style.FLEE).fears(ORCAS).needs(2,0,1).hours(Mind.Hours.ANY).herd(6);
    // SLOT manta_ray (MF-B12)
    /** MORE FAUNA MF-B12. A reef manta ray: it sees and hears an orca a long way off in clear water and goes away through the water at the
     *  first sign of one, and nothing else worries it (a person does not: it circles a swimmer). A pup also shies from a reef shark, which
     *  the animal checks itself ({@code MantaRay.fears}). Senses every 20 ticks like every MORE FAUNA profile. */
    public static final Mind.Profile MANTA_RAY=new Mind.Profile(new Senses.Perception(26,300,30,0,false))
            .wary(24,18).style(Mind.Style.FLEE).fears(ORCAS).needs(2,0,1).hours(Mind.Hours.ANY).senseEvery(20);

    /** A narwhal: it hears a long way under the ice, and an orca is the one thing it runs from, close in under the
     *  floe edge with its pod. */
    public static final Mind.Profile NARWHAL=new Mind.Profile(new Senses.Perception(18,300,32,0,false))
            .wary(22,9).style(Mind.Style.BUNCH).fears(ORCAS).needs(2,0,1).hours(Mind.Hours.ANY).herd(10);
    /** A great whale: it hears across a sea and a player barely worries it; a pod of orcas does. */
    public static final Mind.Profile WHALE=new Mind.Profile(new Senses.Perception(24,300,48,0,false))
            .wary(14,6).style(Mind.Style.FLEE).fears(ORCAS).needs(2,0,1).hours(Mind.Hours.ANY);
    /** An orca: the sea's hunter, afraid of nothing, and hungry a couple of times a day. Nothing makes it run; a mind
     *  gives it the hunger that says when to hunt. */
    public static final Mind.Profile ORCA=new Mind.Profile(new Senses.Perception(28,180,40,0,false))
            .wary(0,0).style(Mind.Style.IGNORE).needs(2,0,1).hours(Mind.Hours.ANY).herd(12);

    // ---------------------------------------------------------------- the birds

    /** A duck on open water: all-round eyes, lets a person nearer than a heron, and goes all at once with the flock. */
    public static final Mind.Profile DUCK=new Mind.Profile(new Senses.Perception(28,330,18,0,false))
            .wary(20,9).style(Mind.Style.FLEE).fears(SMALL_HUNTERS).needs(4,0,1).hours(Mind.Hours.ANY).herd(6).falls(24);
    /** A grey heron: the shyest bird on the water, watching long before it goes. */
    public static final Mind.Profile HERON=new Mind.Profile(new Senses.Perception(34,300,18,0,false))
            .wary(26,12).style(Mind.Style.FLEE).fears(SMALL_HUNTERS).needs(3,0,1).hours(Mind.Hours.ANY).falls(24);
    /** A woodpecker: goes round the trunk before it goes, the way a squirrel does. */
    public static final Mind.Profile WOODPECKER=new Mind.Profile(new Senses.Perception(24,300,16,0,false))
            .wary(16,7).style(Mind.Style.FREEZE).fears(SMALL_HUNTERS).needs(4,0,1).hours(Mind.Hours.DAY).falls(24).alarms(true);

    // ---------------------------------------------------------------- what they eat

    /** Grass and the low plants of open ground: what a grazer crops. */
    public static final Predicate<BlockState> GRAZE=s->s.is(Blocks.SHORT_GRASS)||s.is(Blocks.TALL_GRASS)||s.is(Blocks.FERN)
            ||s.is(Blocks.LARGE_FERN)||s.is(Blocks.MOSS_CARPET)||s.is(Blocks.MOSS_BLOCK)||s.is(Blocks.GRASS_BLOCK)
            ||s.is(Blocks.SHORT_DRY_GRASS)||s.is(Blocks.TALL_DRY_GRASS)||s.is(Blocks.BUSH);
    /** Shrubs, berries and the leaves of low trees: what a browser takes. */
    public static final Predicate<BlockState> BROWSE=s->s.is(BlockTags.LEAVES)||s.is(Blocks.SWEET_BERRY_BUSH)
            ||s.is(Blocks.AZALEA)||s.is(Blocks.FLOWERING_AZALEA)||s.is(Blocks.BUSH);

    // ---------------------------------------------------------------- where they run

    /** To water it can reach AWAY from the threat, for an animal safe in it: an otter, a crab, a walrus. Water in the
     *  half of the ground turned away from the thing, the nearest of it along seven headings out to fourteen blocks, and
     *  the water at its feet if it is standing at the edge -- never water on the far side of the thing, which is running
     *  at it. */
    public static final WaryGoal.Escape TO_WATER=Minds::toWater;
    private static Vec3 toWater(PathfinderMob mob,Vec3 threat) {
        var level=mob.level();
        // BIRDS-NESTS 2.7 (BN-6): loose. Candidates along seven JITTERED bearings, one picked by softmax and claimed, a point
        // inside its cell. The old search took the first water on the central heading: a family of otters all dived into one block.
        return LooseSpots.escapeToWater(mob.position(),threat,c->level.getFluidState(c).is(FluidTags.WATER)&&!level.getFluidState(c.above()).is(FluidTags.WATER),
                Spots.Claims.of(level),mob.getUUID(),mob.getRandom(),level.getGameTime());
    }

    /** OTTER-SWIM 2.3. A frightened swimmer DIVES: the same search as {@link #TO_WATER}, then, where the column holds at
     *  least {@link #DEEP_AT} blocks of water, the point {@link #DEEP_BELOW} under its surface; else {@link #TO_WATER}'s own
     *  top block. A river otter running from a person goes under, not along the top. */
    public static final WaryGoal.Escape TO_WATER_DEEP=(mob,threat)->{
        var top=toWater(mob,threat);
        if(top==null) return null;
        var level=mob.level();
        var at=BlockPos.containing(top.x,top.y+.01,top.z);
        double y=deepY(new SwimControl.Column() {
            @Override public boolean water(int by) {return level.getFluidState(new BlockPos(at.getX(),by,at.getZ())).is(FluidTags.WATER);}
            @Override public double height(int by) {
                var pos=new BlockPos(at.getX(),by,at.getZ());
                return level.getFluidState(pos).getHeight(level,pos);
            }
        },at.getY());
        return Double.isNaN(y)?top:new Vec3(top.x,y,top.z);
    };
    /** How much water the column must hold for {@link #TO_WATER_DEEP} to dive, and how far under the surface it aims. */
    public static final double DEEP_AT=2.5,DEEP_BELOW=1.5;
    /** Pure: given the top block of a column of water (block y {@code topY}), the y to dive to (the surface minus
     *  {@link #DEEP_BELOW}), or {@link Double#NaN} when the column is shallower than {@link #DEEP_AT} or holds no water at
     *  {@code topY}. The depth is the top block's own fluid height plus one for each water block under it. */
    public static double deepY(SwimControl.Column column,int topY) {
        if(!column.water(topY)) return Double.NaN;
        double surface=topY+column.height(topY),depth=column.height(topY);
        for(int y=topY-1;y>=topY-8&&column.water(y);y--) depth+=1;
        return depth>=DEEP_AT?surface-DEEP_BELOW:Double.NaN;
    }
    /** Up, for a climber: the highest ground it can find within a dozen blocks on the side away from the threat. */
    public static final WaryGoal.Escape UPHILL=(mob,threat)->{
        var level=mob.level();
        return LooseSpots.uphill(mob.position(),threat,
                (x,z)->org.realisticworldgen.fabric.Heights.free(level,net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z),
                c->level.getFluidState(c).is(FluidTags.WATER),Spots.Claims.of(level),mob.getUUID(),mob.getRandom(),level.getGameTime());
    };

    /** Away through the water, for a swimmer: a point a dozen blocks off on the far side from the threat, at about its
     *  own depth, that is water all the way -- the first of seven headings either side of straight away that is. */
    public static final WaryGoal.Escape AWAY_IN_WATER=(mob,threat)->{
        var level=mob.level();
        var away=mob.position().subtract(threat);away=new Vec3(away.x,0,away.z);
        if(away.lengthSqr()<1e-4) away=new Vec3(1,0,0);
        away=away.normalize();
        double base=Math.atan2(away.z,away.x);
        for(int k=0;k<7;k++) {
            double a=base+(k%2==0?1:-1)*((k+1)/2)*.4;
            for(double r=14;r>=6;r-=4) {
                boolean wet=true;
                for(double t=2;t<=r&&wet;t+=2)
                    wet=level.getFluidState(BlockPos.containing(mob.getX()+Math.cos(a)*t,mob.getY()+.3,mob.getZ()+Math.sin(a)*t)).is(FluidTags.WATER);
                if(wet) return new Vec3(mob.getX()+Math.cos(a)*r,mob.getY(),mob.getZ()+Math.sin(a)*r);
            }
        }
        return null;
    };

    // ---------------------------------------------------------------- wiring

    /** Gives an animal its mind's goals, one call for each, at the priorities its own goal list puts them:
     *  <pre>
     *  Minds.wire(this,mind(),goalSelector).wary(1,1.5,Minds.TO_WATER).drink(4,1.0).cohesion(4,1.05).rest(5);
     *  </pre>
     *  {@link #wire} itself puts in the two that every animal with a mind has: the mind ticked, in a goal that holds no
     *  flags, and -- for an animal that breathes air -- the safety of getting its head out of the water, above
     *  everything. The rest are the species' to choose, because an otter's rest is its holt and a squirrel's company is
     *  nobody's. */
    public static Wiring wire(PathfinderMob mob,Mind mind,GoalSelector goals) {
        goals.addGoal(0,new Mind.Thinking(mob,mind));
        if(!mob.canBreatheUnderwater()) {
            goals.addGoal(0,new Safety.Surface(mob,mind,1.2));
            goals.addGoal(0,new Safety.Choke(mob,mind,1.3));
        }
        Safety.pathing(mob);
        return new Wiring(mob,mind,goals);
    }
    public record Wiring(PathfinderMob mob,Mind mind,GoalSelector goals) {
        /** Watch, freeze, bunch and run, as the profile's style says, to its own escape terrain or simply away. */
        public Wiring wary(int at,double run,WaryGoal.Escape escape) {
            if(mind.profile.style()!=Mind.Style.IGNORE) goals.addGoal(at,new WaryGoal(mob,mind,run,escape));
            return this;
        }
        public Wiring drink(int at,double walk) {
            if(mind.profile.drinks()) goals.addGoal(at,new NeedGoals.Drink(mob,mind,walk));
            return this;
        }
        /** Forage for what the predicate names, and when there is none in reach, go and look for some. */
        public Wiring forage(int at,double walk,Predicate<BlockState> food) {
            goals.addGoal(at,new NeedGoals.Forage(mob,mind,walk,food,10,100).roams());
            return this;
        }
        public Wiring cohesion(int at,double walk) {
            if(mind.profile.company()>0) goals.addGoal(at,new NeedGoals.Cohesion(mob,mind,walk));
            return this;
        }
        public Wiring rest(int at) {goals.addGoal(at,new NeedGoals.Rest(mob,mind));return this;}
    }

    // ---------------------------------------------------------------- SMALL FAUNA (SF-1 slots; each card fills its own block)

    // SLOT flounder (SF-4)
    /** A flounder: eyes on the upper side, a lateral line for what moves over the bed, and a trust in the sand that is the whole
     *  point of lying in it. It lets a person or a heron within about three blocks before it glides off; it keeps no company. */
    public static final Mind.Profile FLOUNDER=new Mind.Profile(Senses.Perception.small(8,6))
            .wary(3,2).style(Mind.Style.FLEE)
            .fears(e->is(e,"heron")||is(e,"river_otter")||(is(e,"brown_bear")||is(e,"black_bear")))
            .needs(2,0,0).hours(Mind.Hours.ANY);

    // SLOT minnow (SF-5)
    /** SMALL FAUNA 2.5. A minnow: it sees little and feels the water move, and a person or a fish-eater inside four blocks (six
     *  and a bit for a predator) is a fright that sends the whole school off at once. Its kin hear one another's alarm, so a
     *  school goes together. The goal that bursts is the animal's own ({@code Minnow}); this only says what it fears. */
    public static final Mind.Profile MINNOW=new Mind.Profile(Senses.Perception.small(8,9))
            .wary(6,4).style(Mind.Style.FLEE).fears(e->!(e instanceof net.minecraft.world.entity.player.Player)
                    &&org.realisticworldgen.fabric.fauna.FoodWeb.eats(org.realisticworldgen.fabric.fauna.FoodWeb.id(e),
                            org.realisticworldgen.fabric.fauna.FoodWeb.MINNOW))
            .needs(1,0,0).hours(Mind.Hours.ANY).alarms(true);

    // SLOT brook_trout (SF-6): its Mind.Profile goes here
    /** SMALL FAUNA 2.6. A brook trout: a lateral line and sharp eyes, a short sudden flight from what eats it (the otter, the
     *  heron, the brown bear) and from a hand, and otherwise it holds its lee. */
    public static final Mind.Profile BROOK_TROUT=new Mind.Profile(Senses.Perception.small(9,10))
            .wary(9,4.5).style(Mind.Style.FLEE).fears(e->is(e,"river_otter")||is(e,"heron")||(is(e,"brown_bear")||is(e,"black_bear")))
            .needs(2,0,0).hours(Mind.Hours.ANY);

    // SLOT yellow_perch (SF-7): its Mind.Profile goes here

    // SLOT bluegill (SF-8): its Mind.Profile goes here

    // SLOT catfish (SF-9): its Mind.Profile goes here
    /** SMALL FAUNA 2.9. A catfish feels the water with its barbels more than it sees: a short sight, good hearing and a good nose,
     *  and it works in the dark. A short flight from what eats it (the otter, the heron, the brown bear) and from a hand; it keeps
     *  the night and rests by day in its hole. */
    public static final Mind.Profile CATFISH=new Mind.Profile(new Senses.Perception(6,280,10,8,true))
            .wary(7,3.5).style(Mind.Style.FLEE).fears(e->is(e,"river_otter")||is(e,"heron")||(is(e,"brown_bear")||is(e,"black_bear")))
            .needs(2,0,0).hours(Mind.Hours.NIGHT);

    // SLOT herring (SF-10)
    /** SMALL FAUNA 2.10. A herring: it feels the sea move and flinches from what eats it (penguin, orca, flounder)
     *  and from a hand, and its kin hear one another's alarm. In a bait ball it runs no mind at all (the shoal moves it); this is the
     *  free school's. */
    public static final Mind.Profile HERRING=new Mind.Profile(Senses.Perception.small(8,9))
            .wary(8,4).style(Mind.Style.FLEE).fears(e->!(e instanceof net.minecraft.world.entity.player.Player)
                    &&org.realisticworldgen.fabric.fauna.FoodWeb.eats(org.realisticworldgen.fabric.fauna.FoodWeb.id(e),
                            org.realisticworldgen.fabric.fauna.FoodWeb.HERRING))
            .needs(1,0,0).hours(Mind.Hours.ANY).alarms(true);

    // SLOT mudskipper (SF-11)
    /** SMALL FAUNA 2.11. A mud-flat goby that watches from high-set eyes, flinches at five blocks and skips for the water; it
     *  eats a few times a day and drinks by living in it. A heron or a small hunter sends it the same way. */
    public static final Mind.Profile MUDSKIPPER=new Mind.Profile(Senses.Perception.small(8,8))
            .wary(5,3).style(Mind.Style.FLEE).fears(SMALL_HUNTERS.or(e->is(e,"heron"))).needs(2,0,0).hours(Mind.Hours.DAY);

    // SLOT eel (SF-12): its Mind.Profile goes here
    /** SMALL FAUNA 2.12. An eel finds its way by its lateral line and its nose more than by sight: a short sight, good hearing and a
     *  great nose, and it works in the dark. It keeps the night (by day it lies buried) and makes a short flight from what eats it
     *  (the otter, the heron, the brown bear) and from a hand. */
    public static final Mind.Profile EEL=new Mind.Profile(new Senses.Perception(5,200,10,10,true))
            .wary(6,3.5).style(Mind.Style.FLEE).fears(e->is(e,"river_otter")||is(e,"heron")||(is(e,"brown_bear")||is(e,"black_bear")))
            .needs(2,0,0).hours(Mind.Hours.NIGHT);

    // SLOT sculpin (SF-13): its Mind.Profile goes here
    /** SMALL FAUNA 2.13. A sculpin feels the stream through its lateral line: a short sight, good hearing, a short sharp flight from
     *  what eats it (the otter, the heron, the brook trout, the eel, the brown bear) and from a hand, and otherwise it sits. */
    public static final Mind.Profile SCULPIN=new Mind.Profile(Senses.Perception.small(7,8))
            .wary(6,3).style(Mind.Style.FLEE).fears(e->is(e,"river_otter")||is(e,"heron")||is(e,"brook_trout")||is(e,"eel")||(is(e,"brown_bear")||is(e,"black_bear")))
            .needs(2,0,0).hours(Mind.Hours.ANY);

    // SLOT archerfish (SF-14): its Mind.Profile goes here
    /** SMALL FAUNA 2.14. An archerfish: sharp eyes for the surface and the sky above it. It does NOT fear a person (it spits at
     *  one leaning over the water), but a heron or an otter sends it down in a short flight. */
    public static final Mind.Profile ARCHERFISH=new Mind.Profile(Senses.Perception.small(9,11))
            .wary(8,4).style(Mind.Style.FLEE).fears(e->is(e,"heron")||is(e,"river_otter"))
            .needs(2,0,0).hours(Mind.Hours.ANY);

    // SLOT shrimp (SF-15): no Mind.Profile. A swarm has no senses of its own to tune: its one fear is a 3 block box looked at every
    // 20 ticks, in ShrimpSwarm (a player, or whatever FoodWeb lets eat shrimp).

    // SLOT newt (SF-16)
    /** SMALL FAUNA 2.16. A toxic salamander: the red eft walks slowly and openly and does not run from a bird, the olive adult
     *  keeps to the pond bed. It never flees (style IGNORE), eats a few times a day, and keeps no hours of its own (the eft's
     *  night and rain, the adult's rests, are the animal's own goals). */
    public static final Mind.Profile NEWT=new Mind.Profile(Senses.Perception.small(6,6))
            .wary(3,2).style(Mind.Style.IGNORE).needs(2,0,0).hours(Mind.Hours.ANY);

    // SLOT earthworm (SF-17): none. The earthworm is a flat sprite (an Entity, not a Mob): it has no mind to profile.

    // SLOT lizard (SF-18)
    /** SMALL FAUNA 2.18. A lizard: keen eyes close to the ground, quick to feel a footfall, and it does not run far -- a person,
     *  or a fox within five blocks (three for a sneaking person) sends it to the nearest cover, where it freezes.
     *  The goal that does so is the animal's own ({@code Lizard}); this says what it senses and fears. */
    public static final Mind.Profile LIZARD=new Mind.Profile(Senses.Perception.small(10,7))
            .wary(5,3).style(Mind.Style.HIDE).fears(SMALL_HUNTERS.or(e->is(e,"sidewinder"))).needs(1,0,0).hours(Mind.Hours.DAY);   // + SF2-35: prey reacts

    // SLOT painted_turtle (SF-19)
    /** SMALL FAUNA 2.19. A painted turtle: it sees well in the daylight it basks in, flinches at a few blocks and slides off the
     *  log rather than running (the slide cascade is the animal's own); it is a day animal. */
    public static final Mind.Profile PAINTED_TURTLE=new Mind.Profile(Senses.Perception.small(10,10))
            .wary(8,4).style(Mind.Style.FLEE).fears(SMALL_HUNTERS).needs(2,0,0).hours(Mind.Hours.DAY).alarms(true);

    // SLOT sable (SF-20)
    /** SMALL FAUNA 2.20. A sable: good eyes and ears and a sharp nose, sees in the half dark of dawn and dusk; wary of a body at a
     *  dozen blocks and goes up a tree rather than away (the animal's own goal); eats little and often; out at twilight. */
    public static final Mind.Profile SABLE=new Mind.Profile(new Senses.Perception(18,260,18,22,true))
            .wary(12,5).style(Mind.Style.FLEE).fears(SMALL_HUNTERS).needs(2,1,1).hours(Mind.Hours.TWILIGHT).alarms(false);

    // ---------------------------------------------------------------- SMALL FAUNA 2 (SF2-1a slots; each card fills its own block)

    // SLOT robin (SF2-10)
    /** SMALL FAUNA 2.4. A robin: sharp eyes and ears for a bird on a lawn, wary of a body at a few blocks and of the small hunters; its
     *  answer is to go up to a perch (the animal's own flush), not to hide. Out by day. */
    public static final Mind.Profile ROBIN=new Mind.Profile(new Senses.Perception(20,300,14,0,false))
            .wary(7,4).style(Mind.Style.FLEE).fears(SMALL_HUNTERS).needs(2,0,0).hours(Mind.Hours.DAY).falls(24).alarms(true);

    // SLOT canary (PF-CAN-B)
    /** PROSPECTING FAUNA 16. A canary: a small finch that flits up to a perch when a person comes near, out by day. */
    public static final Mind.Profile CANARY=new Mind.Profile(new Senses.Perception(20,300,14,0,false))
            .wary(5,3).style(Mind.Style.FLEE).fears(SMALL_HUNTERS).needs(2,0,0).hours(Mind.Hours.DAY).falls(24).alarms(true);

    // SLOT hedgehog (SF2-11)
    /** SMALL FAUNA 2.5. A hedgehog: it smells and hears more than it sees, and its answer to a person or a hunter is to roll into a ball
     *  (its own {@code Hedgehog.RollGoal}, not the wary goal). A night animal. */
    public static final Mind.Profile HEDGEHOG=new Mind.Profile(Senses.Perception.small(6,10))
            .wary(2,1.5).style(Mind.Style.HIDE).fears(SMALL_HUNTERS).needs(1,0,0).hours(Mind.Hours.NIGHT);

    // SLOT mole (SF2-12)
    /** SMALL FAUNA 2.6. A mole above ground: near blind, a keen nose and ear for footsteps, watches nothing and does not run -- the
     *  fright is the animal's own (a person within three blocks, or a hurt, and it digs in). Out in the dark and the wet. */
    public static final Mind.Profile MOLE=new Mind.Profile(Senses.Perception.small(3,8))
            .wary(3,2).style(Mind.Style.IGNORE).needs(1,0,0).hours(Mind.Hours.ANY);

    // SLOT garden_snail (SF2-13): none: a Crawler is an Entity, not a Mob, so it has no mind to profile

    // SLOT pond_snail (SF2-13): none: a Crawler is an Entity, not a Mob, so it has no mind to profile

    // SLOT garter_snake (SF2-14)
    /** SMALL FAUNA 2.8. A garter snake: it feels a footfall through the ground and sees a shape move at a few blocks, and a person
     *  inside four (two and a half sneaking) or a small hunter sends it to the water or under a leaf block. The goal that does so
     *  is the animal's own ({@code GarterSnake.FleeGoal}); this says what it senses and fears. A day animal. */
    public static final Mind.Profile GARTER_SNAKE=new Mind.Profile(Senses.Perception.small(8,8))
            .wary(4,2.5).style(Mind.Style.HIDE).fears(SMALL_HUNTERS.or(e->is(e,"heron"))).needs(1,0,0).hours(Mind.Hours.DAY);

    // SLOT kingfisher (SF2-15)
    /** SMALL FAUNA 2.9. A kingfisher: a sharp eye for movement over the water, wary of a person at a few blocks and of the small
     *  hunters of the bank; it flies off along the water (the perch bird's own flush does the going). Day only. */
    public static final Mind.Profile KINGFISHER=new Mind.Profile(new Senses.Perception(20,300,14,0,false))
            .wary(10,4).style(Mind.Style.FLEE).fears(SMALL_HUNTERS).needs(3,0,1).hours(Mind.Hours.DAY).falls(24).alarms(true);

    // SLOT hummingbird (SF2-16)
    /** SMALL FAUNA 2.10. A hummingbird: sharp eyes, quick ears, bold at a flower and gone at a few blocks (it is a tiny thing that
     *  is eaten by anything); a day animal (it is torpid in the dark). */
    public static final Mind.Profile HUMMINGBIRD=new Mind.Profile(Senses.Perception.small(10,10))
            .wary(4,2.5).style(Mind.Style.FLEE).fears(SMALL_HUNTERS).needs(1,0,0).hours(Mind.Hours.DAY);

    // SLOT canyon_wren (SF2-17)
    /** SMALL FAUNA 2.12. A canyon wren: sharp eyes and ears for a small bird on a wall, wary of a body at six blocks (the animal's flush
     *  takes it to another face) and of the small hunters; a day animal. */
    public static final Mind.Profile CANYON_WREN=new Mind.Profile(Senses.Perception.small(14,12))
            .wary(6,3).style(Mind.Style.FLEE).fears(SMALL_HUNTERS).needs(2,0,0).hours(Mind.Hours.DAY).falls(24).alarms(true);

    // SLOT dipper (PF-W1B)
    /** PROSPECTING FAUNA, the dipper: sharp eyes for a small bird on a stone in a stream, wary of a body at seven blocks (the animal's flush
     *  takes it to another stone) and of the small hunters; a day animal. */
    public static final Mind.Profile DIPPER=new Mind.Profile(Senses.Perception.small(14,12))
            .wary(7,3).style(Mind.Style.FLEE).fears(SMALL_HUNTERS).needs(2,0,0).hours(Mind.Hours.DAY).falls(24).alarms(true);

    // SLOT burrowing_owl (SF2-18)
    /** SMALL FAUNA 2.11. A burrowing owl: sharp eyes over open ground, bold on its mound (it bobs and chatters at a person long before it
     *  ducks in at five blocks, which the animal's own guard does), gone at a few blocks when it is loose; wary of the small hunters of the
     *  prairie. A day and dusk animal. */
    public static final Mind.Profile BURROWING_OWL=new Mind.Profile(Senses.Perception.small(18,16))
            .wary(6,3).style(Mind.Style.FLEE).fears(SMALL_HUNTERS).needs(2,0,1).hours(Mind.Hours.DAY).falls(24).alarms(true);

    // SLOT ptarmigan (SF2-19)
    /** SMALL FAUNA 2.13. A ptarmigan: it trusts its coat, so it freezes and lets a person come to three blocks before it bursts up (the animal's
     *  own freeze and flush goals; this says what it senses and fears: a fox, a wolf, a bear). Active day and night. */
    public static final Mind.Profile PTARMIGAN=new Mind.Profile(Senses.Perception.small(16,14))
            .wary(8,3).style(Mind.Style.FREEZE).fears(SMALL_HUNTERS).needs(3,0,1).hours(Mind.Hours.ANY).falls(16).alarms(true);

    // SLOT swiftlet_flock (SF2-20): none: a flock is one entity with no senses of its own to tune

    // SLOT bunting_flock (SF2-21): none: a flock is one entity with no senses of its own to tune

    // SLOT krill_swarm (SF2-22): none: a swarm has no senses of its own to tune

    // SLOT brine_shrimp_swarm (SF2-23): none: a swarm has no senses of its own to tune

    // SLOT ice_worm (SF2-24): none: a flat sprite is an Entity, not a Mob, so it has no mind to profile

    // SLOT mole_crab (SF2-25): none: a flat sprite is an Entity, not a Mob, so it has no mind to profile

    // SLOT starfish (SF2-26): none: a flat sprite is an Entity, not a Mob, so it has no mind to profile

    // SLOT seahorse (SF2-27)
    /** SMALL FAUNA 2.21. A seahorse: little to see with and a lateral line, shy of a person close by (it goes still on its blade first,
     *  then drifts off slowly), indifferent to everything else; nothing in the mod hunts it. Its holds, swims and dawn dance are the
     *  animal's own goals; this only says what it fears. */
    public static final Mind.Profile SEAHORSE=new Mind.Profile(Senses.Perception.small(6,6))
            .wary(2.5,1.5).style(Mind.Style.FREEZE).fears(e->e instanceof net.minecraft.world.entity.player.Player)
            .needs(1,0,0).hours(Mind.Hours.ANY);

    // SLOT sea_slug (SF2-28): none: a Crawler is an Entity, not a Mob, so it has no mind to profile

    // SLOT octopus (SF2-29)
    /** An octopus: good eyes, little trust. A sea otter inside six blocks is a fright (the goal that jets is the animal's own); a
     *  person is handled by the animal itself (it reads their speed), so the mind only names what it fears. */
    public static final Mind.Profile OCTOPUS=new Mind.Profile(Senses.Perception.small(10,8))
            .wary(6,3).style(Mind.Style.FLEE).fears(e->is(e,"sea_otter"))
            .needs(2,0,0).hours(Mind.Hours.ANY);

    // SLOT yeti_crab_cluster (SF2-30): none: a swarm has no senses of its own to tune

    // SLOT comb_jelly (SF2-31): none: a comb jelly has no senses to tune (it drifts, flashes at what comes near, and fears nothing)

    // SLOT flamingo (SF2-32)
    /** SMALL FAUNA 2.26. A flamingo: sharp eyes over a flat lake, wary of a person at a dozen blocks (the animal's own flush: a run-up across the
     *  water, then flight) and of the hunters of the plain; a flock tells its neighbours, so the whole raft goes when the first does. Active
     *  day and night (it rests on one leg through the dark). */
    public static final Mind.Profile FLAMINGO=new Mind.Profile(Senses.Perception.small(20,14))
            .wary(10,5).style(Mind.Style.FLEE).fears(SMALL_HUNTERS).needs(3,0,0).hours(Mind.Hours.ANY).falls(24).alarms(true);

    // SLOT pupfish (SF2-33)
    /** SMALL FAUNA 2.27. A desert pupfish: a lateral line and sharp eyes for a shadow over the shallows, a short quick scatter from the
     *  one animal that eats it (the heron; nothing else in the mod hunts it) and from a hand, and otherwise it goes about its pool.
     *  Its fright is passed to the others of its group, so a heron's shadow scatters the lot. */
    public static final Mind.Profile PUPFISH=new Mind.Profile(Senses.Perception.small(8,8))
            .wary(8,4).style(Mind.Style.FLEE).fears(e->is(e,"heron")).alarms(true)
            .needs(1,0,0).hours(Mind.Hours.ANY);

    // SLOT fennec (SF2-34): its Mind.Profile goes here

    // SLOT sidewinder (SF2-35)
    /** SMALL FAUNA 2.29. A sidewinder: it feels a footfall through the sand and sees a shape move a few blocks off. A person inside
     *  three blocks makes it RATTLE (and, if the person stays, strike once): that is the animal's own ({@code Sidewinder.RattleGoal}),
     *  so the style is IGNORE and no fright goal is wired. It is active at dusk and night and lies buried by day. */
    public static final Mind.Profile SIDEWINDER=new Mind.Profile(Senses.Perception.small(6,6))
            .wary(3,3).style(Mind.Style.IGNORE).needs(1,0,0).hours(Mind.Hours.NIGHT);

    // SLOT dart_frog (SF2-36)
    /** SMALL FAUNA 2.30. A poison dart frog: it sees a person a few blocks off and, being toxic, fears nothing that eats (nothing
     *  does) and runs from no bird. Its one reaction, a hop away from a player within two blocks (one and a bit sneaking), is the
     *  animal's own ({@code DartFrog.HopAwayGoal}), so the style is IGNORE and no fright goal is wired. A day animal. */
    public static final Mind.Profile DART_FROG=new Mind.Profile(Senses.Perception.small(6,6))
            .wary(2,1.5).style(Mind.Style.IGNORE).needs(1,0,0).hours(Mind.Hours.DAY);

    // SLOT pebble_toad (SF2-37)
    /** SMALL FAUNA 2.32. A pebble toad: it notices a person or a mob a few blocks off, and its one reaction, to curl into a ball
     *  (and tumble if there is a drop near), is the animal's own ({@code PebbleToad.CurlGoal}), so the style is IGNORE and no fright
     *  goal is wired. A day animal. */
    public static final Mind.Profile PEBBLE_TOAD=new Mind.Profile(Senses.Perception.small(6,6))
            .wary(3,3).style(Mind.Style.IGNORE).needs(1,0,0).hours(Mind.Hours.DAY);

    // SLOT dwarf_chameleon (SF2-38)
    /** SMALL FAUNA 2.31. A Cape dwarf chameleon: it notices a person a few blocks off, and its one reaction, to darken, hiss and keep its
     *  plant between itself and the person, is the animal's own ({@code DwarfChameleon.stressFrom} and its perch), so the style is IGNORE and
     *  no fright goal is wired. A day animal (it sleeps on a plant top at night by its own goal). */
    public static final Mind.Profile DWARF_CHAMELEON=new Mind.Profile(Senses.Perception.small(6,6))
            .wary(2,2).style(Mind.Style.IGNORE).needs(1,0,0).hours(Mind.Hours.DAY);

    // SLOT snow_monkey (SF2-39)
    /** SMALL FAUNA 2.33. A troop monkey: it sees a person a dozen blocks off and fears nothing that hunts it (nothing does). Its one
     *  reaction, the bark and the troop moving off from a SPRINTING player within 6, is the animal's own ({@code SnowMonkey.AlarmGoal}),
     *  so the style is IGNORE and no fright goal is wired. A day animal (it huddles at night). */
    public static final Mind.Profile SNOW_MONKEY=new Mind.Profile(new Senses.Perception(14,280,12,6,false))
            .wary(6,3).style(Mind.Style.IGNORE).needs(2,0,1).hours(Mind.Hours.DAY);

    // SLOT bison (BF-B1)
    /** BIG FAUNA 1.2. A plains bison: poor eyes and a good nose, a herd that BUNCHES and runs from a person at a fair distance. It names
     *  no predator here: a wolf is the ring's ({@code HerdRingGoal} in {@code Bison}), so the mind never runs the herd from the thing it holds against. */
    public static final Mind.Profile BISON=new Mind.Profile(Senses.Perception.grazer(24,36))
            .wary(24,10).style(Mind.Style.BUNCH).needs(3,2,1).hours(Mind.Hours.ANY).herd(10);

    // SLOT ostrich (LF2-B5)
    /** LARGE FAUNA 2. An ostrich: the best eyes on the savanna and a fair nose, a flock of about eight; the first of the grazers to go, at SIXTEEN blocks (every
     *  other prey of this mod waits for a person at 14 or less). It fears the big cats and bears by type (a wolf is the scatter's, {@code ScatterGoal} in
     *  {@code Ostrich}), keeps the day, and hears another kind's alarm (the giraffe's) through {@link Mind#overheard}. Its style is FLEE: hit, it runs. */
    public static final Mind.Profile OSTRICH=new Mind.Profile(Senses.Perception.grazer(40,30))
            .wary(34,16).style(Mind.Style.FLEE).fears(e->is(e,"lion")||is(e,"tiger")||(is(e,"brown_bear")||is(e,"black_bear"))||is(e,"snow_leopard"))
            .needs(3,2,1).hours(Mind.Hours.DAY).herd(8);

    // SLOT BF-B2
    /** BIG FAUNA 1.3. A moose: poor eyes, big ears and a good nose; a tall dark animal that stands and faces what comes (wolves meet a
     *  stand), lets a person within about a dozen blocks, eats and drinks a few times a day, keeps the twilight and the dark, and
     *  keeps no herd. */
    public static final Mind.Profile MOOSE=new Mind.Profile(new Senses.Perception(18,260,28,30,false))
            .wary(14,6).style(Mind.Style.STAND).fears(LAND_HUNTERS).needs(3,2,1).hours(Mind.Hours.TWILIGHT);

    // SLOT BF-B3
    /** BIG FAUNA 1.4. A snow leopard: keen eyes and ears and a fair nose, out at dawn and dusk; shy of a person (it keeps well away and slips off
     *  rather than facing one), wary of wolves and bears; it eats a kill at a sitting and then goes days without (its hunt keeps the two-day
     *  clock itself), drinks seldom and lies up in the day. */
    public static final Mind.Profile SNOW_LEOPARD=new Mind.Profile(Senses.Perception.hunter(24,30))
            .wary(26,10).style(Mind.Style.FLEE).fears(e->is(e,"wolf")||(is(e,"brown_bear")||is(e,"black_bear"))||is(e,"polar_bear")).needs(1,1,1)
            .hours(Mind.Hours.TWILIGHT);

    // SLOT BF-B4
    /** BIG FAUNA 1.5. A grey seal: good eyes and ears for a swimmer, poor on land; it slips into the water when a person comes within
     *  about a dozen blocks. It names NO predator here: the orca is {@code RefugeGoal}'s (the shallows, not the nearest water), so the
     *  mind never runs it somewhere the orca follows. It keeps no company in the mind (its colony is the haul-out finder's). */
    public static final Mind.Profile GREY_SEAL=new Mind.Profile(new Senses.Perception(20,300,24,16,false))
            .wary(12,6).style(Mind.Style.FLEE).needs(2,0,1).hours(Mind.Hours.ANY);

    // SLOT BF-B5
    /** BIG FAUNA 1.6. A saiga: a steppe grazer with good sight and a good nose, a herd that BUNCHES and bolts as one from a person at a fair
     *  distance. It fears bears and the big cats (a wolf is the SCATTER's, {@code ScatterGoal} in {@code Saiga}, so the mind never runs the
     *  herd twice from the thing the scatter answers); it keeps the day and a herd of about ten. */
    public static final Mind.Profile SAIGA=new Mind.Profile(Senses.Perception.grazer(30,34))
            .wary(30,14).style(Mind.Style.BUNCH).fears(e->(is(e,"brown_bear")||is(e,"black_bear"))||is(e,"polar_bear")||is(e,"snow_leopard")||is(e,"lynx"))
            .needs(3,2,1).hours(Mind.Hours.DAY).herd(10);

    // SLOT LF2-B3
    /** LARGE FAUNA 2, wildebeest (LF2-B3). A savanna grazer with good sight and a good nose, a big herd that BUNCHES and bolts as one from a
     *  person at a fair distance. It names NO predator here: a lion or a wolf is the SCATTER's ({@code ScatterGoal} in {@code Wildebeest}), so the
     *  mind never runs the herd twice from the thing the scatter answers. It keeps the day and a herd of about fourteen. */
    public static final Mind.Profile WILDEBEEST=new Mind.Profile(Senses.Perception.grazer(28,34))
            .wary(26,14).style(Mind.Style.BUNCH).needs(3,2,1).hours(Mind.Hours.DAY).herd(14);

    // SLOT BF-B8
    /** BIG FAUNA 1.9. A crocodile: good eyes and ears for a swimmer, a poor nose on land; it keeps no company and names no fear (nothing in this mod
     *  hunts it), and its style is IGNORE so no fright goal is wired: its one answer to a person is to slide into the water ({@code
     *  CrocodileBankGoal}) and its other is the ambush ({@code AmbushGoal}). It eats a kill at a sitting and then goes a day (the animal keeps that
     *  clock itself), drinks seldom and keeps no hours. */
    public static final Mind.Profile CROCODILE=new Mind.Profile(new Senses.Perception(20,260,16,12,false))
            .wary(6,3).style(Mind.Style.IGNORE).needs(1,1,1).hours(Mind.Hours.ANY);
    // SLOT BF-B7
    /** BIG FAUNA 1.8. A hippo: poor eyes, good ears and a fair nose; it keeps the night (out of the water to graze) and fears nothing in the
     *  mod, so it runs from nobody: its answer to a person is the yawn and, only if hit, the charge (both the animal's own goals), so the
     *  style is IGNORE and no fright goal is wired. It eats a few times a night, never drinks (it lives in the water) and rests on land. */
    public static final Mind.Profile HIPPO=new Mind.Profile(new Senses.Perception(14,280,22,20,false))
            .wary(0,0).style(Mind.Style.IGNORE).needs(2,0,1).hours(Mind.Hours.NIGHT);
    // SLOT BF-B6
    /** BIG FAUNA 1.7. An elephant: poor eyes, big ears and a great nose; the biggest animal in the herd STANDS and faces what comes (a person
     *  within about ten blocks sees it close up and hold; wolves are the ring's, {@code HerdRingGoal} in {@code Elephant}). It fears nothing by
     *  type, drinks often, keeps all hours (it sleeps standing) and a herd of about six. */
    public static final Mind.Profile ELEPHANT=new Mind.Profile(new Senses.Perception(16,260,26,36,false))
            .wary(10,5).style(Mind.Style.STAND).needs(3,3,1).hours(Mind.Hours.ANY).herd(6);
    // SLOT LF2-B2
    /** LARGE FAUNA 2, the white rhinoceros: poor eyes (it cannot see a still person), good ears and a good nose. It runs from nothing and fears nothing by
     *  type, so the style is IGNORE and no fright goal is wired: its one reaction, the blind charge, is the animal's own ({@code BlindChargeGoal}). It
     *  drinks and grazes a few times a day, keeps all hours, and keeps no company in the mind (cows and calves stay near by the mother goal). */
    public static final Mind.Profile WHITE_RHINOCEROS=new Mind.Profile(new Senses.Perception(14,240,26,34,false))
            .wary(8,4).style(Mind.Style.IGNORE).needs(3,2,1).hours(Mind.Hours.ANY);
    // SLOT BF-B9
    /** BIG FAUNA 1.10. An Andean condor: the sharpest eyes in the mod and no nose; it watches long before it goes (the perch bird's own flush
     *  takes it up from a person inside twelve blocks), keeps the day, never drinks at a place a goal sends it to, and is alone or a pair. */
    public static final Mind.Profile CONDOR=new Mind.Profile(new Senses.Perception(80,300,10,0,false))
            .wary(30,12).style(Mind.Style.FLEE).needs(1,0,1).hours(Mind.Hours.DAY).falls(24);
    // SLOT BF-B10
    /** BIG FAUNA 1.11. A marine iguana: small eyes, a fair ear, a poor nose; it keeps the day (it basks in the sun and sleeps at night), and a
     *  person within about a dozen blocks is watched with a FREEZE, then close up it slips into the sea (the escape is {@link #TO_WATER}).
     *  It names no predator here (nothing in this mod hunts it) and keeps no company in the mind: its heap is {@code IguanaBaskGoal}'s claim.
     *  It never drinks (it lives by the sea), grazes a few times a day. */
    public static final Mind.Profile MARINE_IGUANA=new Mind.Profile(Senses.Perception.small(18,16))
            .wary(14,7).style(Mind.Style.FREEZE).needs(3,0,1).hours(Mind.Hours.DAY);

    // SLOT giraffe (LF2-B1)
    /** LARGE FAUNA 2 giraffe.md 5. A giraffe: the longest view in the mod (a head four blocks up sees 32 across the grass), a fair ear and nose; it
     *  watches a person from far off and, close up, walks off bunched with its kin (a tall loose herd: Herd SCATTER for wolves and lions, no ring). It
     *  names no predator here (a lion or a crocodile is the pack's and the bank's). Eats a few times a day (from leaves, {@code BrowseHighGoal}), drinks
     *  now and then, keeps all hours (it sleeps and dozes standing) and a herd of about five. */
    public static final Mind.Profile GIRAFFE=new Mind.Profile(new Senses.Perception(32,300,24,12,false))
            .wary(28,12).style(Mind.Style.BUNCH).needs(3,2,1).hours(Mind.Hours.ANY).herd(5);

    // ---------------------------------------------------------------- MORE FAUNA (MF-B cards append their own profile below, one block each)

    // SLOT red_deer (MF-B1)
    /** MORE FAUNA red_deer.md 5. A red deer: a grazer's eyes and nose, watches a wolf or a bear from 32 blocks and runs at 15
     *  (the reindeer's shape), it BUNCHES with its herd and then runs, eats and drinks a few times a day, keeps no hours (real deer
     *  are crepuscular but the stock's {@code When} has no twilight) and keeps a herd of ten. Every MF profile asks its senses every 20
     *  ticks. */
    public static final Mind.Profile RED_DEER=new Mind.Profile(Senses.Perception.grazer(28,44))
            .wary(32,15).style(Mind.Style.BUNCH).fears(LAND_HUNTERS).needs(3,2,1).hours(Mind.Hours.ANY).herd(10).senseEvery(20);

    // SLOT wild_boar (MF-B2)
    /** MORE FAUNA MF-B2. A wild boar: poor eyes, a good ear and the best nose of the wood (rooting is smelling), a sounder that bunches up and
     *  runs as one from wolves and the bear. It feeds six times a day, which with four digs of a fifth of a meal each is a rooting bout about
     *  every twelve hundred ticks; it drinks once and lies up once. Any hour (real boar are crepuscular where hunted; the purpose must show by day). */
    public static final Mind.Profile WILD_BOAR=new Mind.Profile(new Senses.Perception(14,300,24,34,false))
            .wary(12,6).style(Mind.Style.BUNCH).fears(LAND_HUNTERS).needs(6,1,1).hours(Mind.Hours.ANY).herd(8).senseEvery(20);

    // MF-B3 badger
    /** An untamed wolf, the brown bear and the lynx (a string id: it matches once the lynx exists): what a badger runs from. Not the fox or
     *  the cat, which {@link #SMALL_HUNTERS} lists: a badger does not run from a fox. */
    public static final Predicate<Entity> BADGER_FEARS=e->is(e,"wolf")&&!(e instanceof net.minecraft.world.entity.TamableAnimal t&&t.isTame())
            ||(is(e,"brown_bear")||is(e,"black_bear"))||is(e,"lynx");
    /** MORE FAUNA 3. A European badger: poor eyes, a keen nose and ear, a shy night animal that goes into its sett rather than far. A person
     *  inside ten blocks is a fright; it runs 5. Nocturnal; eats twice a night; never drinks (worms are wet enough). */
    public static final Mind.Profile BADGER=new Mind.Profile(new Senses.Perception(10,280,16,26,true))
            .wary(10,5).style(Mind.Style.HIDE).fears(BADGER_FEARS).needs(2,0,1).hours(Mind.Hours.NIGHT).senseEvery(20);

    // SLOT raccoon (MF-B4)
    /** MORE FAUNA MF-B4. A raccoon: good eyes in the half dark, sharp ears and hands that feel more than the eyes see; it lets a body come
     *  within a few blocks, then stands up (the ALERT pose) and runs simply away. It fears the hunters of the woods and the lynx (by
     *  string id, so this card waits on none). A night animal; it sleeps at its den spot by day. Asked every 20 ticks (an MF profile). */
    public static final Mind.Profile RACCOON=new Mind.Profile(new Senses.Perception(16,280,18,22,true))
            .wary(8,3).style(Mind.Style.FLEE).fears(LAND_HUNTERS.or(e->is(e,"lynx"))).needs(3,0,1).hours(Mind.Hours.NIGHT)
            .senseEvery(20);

    /** MORE FAUNA MF-B5. A lynx: keen eyes and ears and a good nose, hunting by lying still, so a threat is watched for from a long way
     *  and answered by freezing in cover and then going (a wolf or the bear, and a person at a dozen blocks). It eats a rabbit or so a
     *  day, drinks, and rests a third of it; no hours of its own. */
    public static final Mind.Profile LYNX=new Mind.Profile(Senses.Perception.hunter(24,50))
            .wary(14,6).style(Mind.Style.FREEZE).fears(LAND_HUNTERS).needs(2,2,1).hours(Mind.Hours.ANY).senseEvery(20);
    // ---------------------------------------------------------------- MORE FAUNA (each B card appends its own block)

    // SLOT desert_tortoise (MF-B7)
    /** MORE FAUNA MF-B7. A desert tortoise: a small blunt head near the ground, poor eyes, a few blocks of notice. Its answer is the
     *  shell (the animal's own {@code WithdrawGoal}), so the style is FREEZE; it fears what takes a small animal on the ground
     *  (the wolf, fox, fennec, cat and ocelot are in {@link #SMALL_HUNTERS}). A day animal; senses every 20 ticks (G0 1.4). */
    public static final Mind.Profile DESERT_TORTOISE=new Mind.Profile(Senses.Perception.small(6,8))
            .wary(5,2).style(Mind.Style.FREEZE).fears(SMALL_HUNTERS).needs(1,0,0).hours(Mind.Hours.DAY).senseEvery(20);
    // ---------------------------------------------------------------- MORE FAUNA (each B card fills ONLY its own block)

    // SLOT meerkat (MF-B8)
    /** MORE FAUNA MF-B8. What takes a meerkat: the small hunters (fox, fennec, wolf, cat, ocelot, brown bear, and the raccoon, lynx and
     *  sturgeon tokens) and the sidewinder. */
    public static final Predicate<Entity> MEERKAT_HUNTERS=SMALL_HUNTERS.or(e->is(e,"sidewinder"));
    /** MORE FAUNA MF-B8. A meerkat: a forager sees a dozen blocks and hears sixteen, so it is late; the colony's early warning is the
     *  sentinel's own longer look ({@code SentinelGoal}). It HIDES (goes into its hole: {@code SettGoal} answers a close threat and
     *  {@code WaryGoal} only watches), fears {@link #MEERKAT_HUNTERS}, eats four times a day, drinks nothing, keeps the day, and tells its
     *  kin. MORE FAUNA profiles ask their senses once in 20 ticks. */
    public static final Mind.Profile MEERKAT=new Mind.Profile(Senses.Perception.small(12,10))
            .wary(18,8).style(Mind.Style.HIDE).fears(MEERKAT_HUNTERS).needs(4,0,1).hours(Mind.Hours.DAY).herd(8).alarms(true).senseEvery(20);
    // ---------------------------------------------------------------- MORE FAUNA (each B card appends its own block)

    // SLOT rock_hyrax (MF-B9)
    /** MORE FAUNA MF-B9 (rock_hyrax.md 5). A rock hyrax: sharp eyes and ears for a small colony animal, wary of a body at sixteen blocks
     *  and gone at eight, to a crack in the rock. It fears the small hunters (fox, fennec, wolf, cat, ocelot, bear and the rest of
     *  {@link #SMALL_HUNTERS}), the sidewinder and the garter snake, a phantom overhead and the condor (by type id; the condor is a
     *  later animal). It rarely drinks (water comes from its food), keeps the day, falls six blocks unhurt and tells its kin. */
    public static final Mind.Profile ROCK_HYRAX=new Mind.Profile(Senses.Perception.small(16,14))
            .wary(16,8).style(Mind.Style.FLEE)
            .fears(SMALL_HUNTERS.or(e->is(e,"sidewinder")||is(e,"garter_snake")||is(e,"phantom")||is(e,"andean_condor")))
            .needs(4,0,1).hours(Mind.Hours.DAY).herd(8).falls(6).alarms(true).senseEvery(20);
    // PF-D1c (design/prospecting-fauna/marmot.md)
    /** PF-D1c. A marmot: sharp eyes for a small colony animal, wary of a body at sixteen blocks and gone at eight, to the nearest burrow mouth (the
     *  meerkat's HIDE style on {@code SettGoal}). It fears the small hunters, the sidewinder, a phantom overhead and the condor, rarely drinks, keeps the day
     *  and tells its kin. */
    public static final Mind.Profile MARMOT=new Mind.Profile(Senses.Perception.small(16,14))
            .wary(16,8).style(Mind.Style.HIDE)
            .fears(SMALL_HUNTERS.or(e->is(e,"sidewinder")||is(e,"phantom")||is(e,"andean_condor")))
            .needs(4,0,1).hours(Mind.Hours.DAY).herd(8).falls(6).alarms(true).senseEvery(20);
    // MORE FAUNA (design/more-fauna/vicuna.md 5)
    /** MORE FAUNA MF-B10. A vicuna: a grazer of open high ground, sharp eyes and a wide field, wary of a body at 36 blocks and on
     *  its way at 16 (a quarter of that for a friend), bunching with its family and running uphill; wolves, bears, the lynx and the snow
     *  leopard send it off. Three meals, two drinks and a sleep a day, by day, and its senses are read every 20 ticks (G0 1.4). */
    public static final Mind.Profile VICUNA=new Mind.Profile(Senses.Perception.grazer(32,30))
            .wary(36,16).style(Mind.Style.BUNCH).fears(LAND_HUNTERS.or(e->is(e,"lynx")||is(e,"snow_leopard")))
            .needs(3,2,1).hours(Mind.Hours.DAY).herd(10).senseEvery(20);

    // ---------------------------------------------------------------- MORE FAUNA (MF-B<n> profiles; every one senses every 20 ticks)

    // SLOT hagfish (MF-B14)
    /** MORE FAUNA 5. A hagfish: blind, and it feels the water move a few blocks off and smells what died. A diver who only swims near is
     *  ignored (real hagfish crowd a diver's bait), so the style is IGNORE and no fright goal is wired; its one reaction, the slime and the
     *  knot after a strike, is the animal's own. Buried by day and out at night (food wakes it at any hour: the carcass goal does not ask). */
    public static final Mind.Profile HAGFISH=new Mind.Profile(Senses.Perception.blind(6))
            .wary(2,1).style(Mind.Style.IGNORE).needs(1,0,1).hours(Mind.Hours.NIGHT).senseEvery(20);
    // SLOT beluga (MF-B11)
    /** MORE FAUNA MF-B11. A beluga: it hears a long way (the narwhal's ears), and an orca is the one thing it runs from, to water an orca
     *  cannot enter. The fear response is RefugeGoal, so no wary goal is wired; the style is BUNCH like the narwhal's and the pod keeps
     *  company. Senses once in 20 ticks. */
    public static final Mind.Profile BELUGA=new Mind.Profile(new Senses.Perception(18,300,32,0,false))
            .wary(22,9).style(Mind.Style.BUNCH).fears(ORCAS).needs(2,0,1).hours(Mind.Hours.ANY).herd(10).senseEvery(20);
    // MORE FAUNA reef shark (MF-B13)
    /** A blacktip reef shark: it sees a swimmer from a long way off in clear reef water and fears nothing (nothing eats it; a hit
     *  makes it bolt through its patrol, not through this profile). It hunts at all hours, harder from dusk, which its strike
     *  goal's satiety carries. Senses every 20 ticks (MORE FAUNA). */
    public static final Mind.Profile REEF_SHARK=new Mind.Profile(new Senses.Perception(20,300,24,0,false))
            .wary(0,0).style(Mind.Style.IGNORE).needs(2,0,1).hours(Mind.Hours.ANY).senseEvery(20);

    // SLOT cuttlefish (MF-B16)
    /** MORE FAUNA MF-B16. A common cuttlefish: good eyes, little trust. A dolphin, a reef shark or a grey seal near is a fright (the flash, the
     *  ink and the jet are the animal's own goal), and a person is read by speed in that same goal; the mind only names what it fears. The
     *  fears are by id path, so no class is imported. Senses every 20 ticks (every MF profile). */
    public static final Mind.Profile CUTTLEFISH=new Mind.Profile(Senses.Perception.small(10,8))
            .wary(6,3).style(Mind.Style.FLEE).fears(e->is(e,"dolphin")||is(e,"reef_shark")||is(e,"grey_seal"))
            .needs(3,0,0).hours(Mind.Hours.ANY).senseEvery(20);

    // SLOT pike (MF-B18)
    /** MORE FAUNA 18. A northern pike: small-fish eyes and a lateral line, a short sudden flight from what eats it (the river otter and
     *  the heron) and from a hand within three blocks. By day it lurks and strikes (the animal's own {@code Pike.PikeStrike}), by night
     *  it rests; the hours are ANY because the animal keeps them itself. Senses are asked every 20 ticks (every MF profile). */
    public static final Mind.Profile PIKE=new Mind.Profile(Senses.Perception.small(9,10))
            .wary(6,3).style(Mind.Style.FLEE).fears(e->is(e,"river_otter")||is(e,"heron"))
            .needs(2,0,0).hours(Mind.Hours.ANY).senseEvery(20);

    // SLOT manatee (MF-B20)
    /** MORE FAUNA 5, the manatee. A gentle grazer that hears a long way under water and shies from a swimmer who comes within a few
     *  blocks, away through the water; it fears nothing on main (nothing hunts it), and a ridden boat is the animal's own duck. */
    public static final Mind.Profile MANATEE=new Mind.Profile(new Senses.Perception(14,300,20,0,false))
            .wary(6,3).style(Mind.Style.FLEE).needs(2,0,1).hours(Mind.Hours.ANY);
    // SLOT sturgeon (MF-B17)
    /** MORE FAUNA MF-B17. A sturgeon: small eyes and a good nose and barbels, so a short sight and a good smell; it works in the
     *  dark, holds a deep hole by day, and flees in a short burst only from what can hurt it (the brown bear) and from a hand. Nothing
     *  else in the mod eats an adult. Senses asked once in 20 ticks (every MORE FAUNA profile). */
    public static final Mind.Profile STURGEON=new Mind.Profile(new Senses.Perception(6,280,10,8,true))
            .wary(6,3.5).style(Mind.Style.FLEE).fears(e->(is(e,"brown_bear")||is(e,"black_bear")))
            .needs(2,0,0).hours(Mind.Hours.NIGHT).senseEvery(20);

    // SLOT snowshoe_hare (MF-B6)
    /** MORE FAUNA MF-B6. A snowshoe hare: it trusts its coat, so it sees a danger at 18 blocks, WATCHES it (with one thump), goes flat and
     *  FREEZES, and bolts in zigzags only when it is on top of it (the animal's {@code WaryGoal} and its own jink; this says what it senses and
     *  fears: the small hunters, and the lynx by name). Twilight and night. Its kin hear its alarm. Senses are asked every 20 ticks
     *  (MORE FAUNA's rule). */
    public static final Mind.Profile SNOWSHOE_HARE=new Mind.Profile(Senses.Perception.small(18,20))
            .wary(12,4).style(Mind.Style.FREEZE).fears(SMALL_HUNTERS.or(e->is(e,"lynx"))).needs(3,0,1).hours(Mind.Hours.TWILIGHT)
            .falls(4).alarms(true).senseEvery(20);
}
