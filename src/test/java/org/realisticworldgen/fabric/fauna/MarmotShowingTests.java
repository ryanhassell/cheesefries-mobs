package org.realisticworldgen.fabric.fauna;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Sett;
import org.realisticworldgen.planet.Deposit;
import org.realisticworldgen.planet.Deposits;
import static org.junit.jupiter.api.Assertions.*;

class MarmotShowingTests {
    private static final Identifier AIR=Identifier.parse("minecraft:air");
    private static final Identifier STONE=Identifier.parse("minecraft:stone");
    private static final Identifier GOLD=Identifier.parse("realistic_worldgen:calcite_gold_ore");
    private static final Identifier FLOAT=Identifier.parse("realistic_worldgen:ore_float_gold");
    private static final Predicate<BlockPos> NO_QUERY=p->{throw new AssertionError("unexpected geological lookup "+p);};
    private final BlockPos feet=new BlockPos(-1,70,15);
    private final Sett.Site home=new Sett.Site(feet,List.of(new Sett.Mouth(feet.below(),Direction.UP)),true);

    @Test void seed847VeinAndColonyRequireTheActualExposedBlock() {
        // SWEEP1 medium-847, natural epithermal candidate in spacing cell (72,-2).
        // Production parameters with reference column top 100. Exposure is a test condition.
        var vein=new Deposit(Deposits.Type.EPITHERMAL_GOLD,-8532748199282259577L,
                18524.285283148016,-302.4723337555351,94.47628722600788,
                33.60037890328138,50.52463686643837,3.047578725861425,0.8386203610635787,
                2,15,-0.1608640823998832,0.14975196572676533,false,false,null);
        var ore=MarmotColonies.oreOf(List.of(vein));
        var colony=MarmotColonies.plan(847,289,-5,(x,z)->x==18541&&z==-286);
        assertNotNull(colony);
        var mouths=colony.mouths().stream().map(m->new Sett.Mouth(new BlockPos(m.x(),100,m.z()),Direction.UP)).toList();
        var site=new Sett.Site(new BlockPos(colony.x(),101,colony.z()),mouths,true);
        var block=new BlockPos(18529,96,-285);
        Predicate<BlockPos> exact=p->ore.gold(p.getX(),p.getY(),p.getZ());
        assertTrue(exact.test(block));
        var view=new HashMap<BlockPos,Identifier>();
        view.put(block.above(),AIR);
        assertNull(MarmotShowingGoal.find(site,block.above(),view::get,NO_QUERY));
        view.put(block,GOLD);
        var cue=MarmotShowingGoal.find(site,block.above(),view::get,exact);
        assertEquals(new MarmotShowingGoal.Showing(block,false),cue);
        assertNull(MarmotShowingGoal.find(site,block.above(),view::get,p->false));
        view.put(block.above(),STONE);
        assertNull(MarmotShowingGoal.find(site,block.above(),view::get,NO_QUERY));
    }

    @Test void aRealLooseFragmentNeedsNoGeologyAndRemovalIsImmediate() {
        var view=new HashMap<BlockPos,Identifier>();
        view.put(feet,AIR);
        view.put(feet.east(),FLOAT);
        assertEquals(new MarmotShowingGoal.Showing(feet.east(),true),
                MarmotShowingGoal.find(home,feet,view::get,NO_QUERY));
        view.put(feet,STONE);
        assertNull(MarmotShowingGoal.find(home,feet,view::get,NO_QUERY));
        view.put(feet,AIR);
        view.remove(feet.east());
        view.put(feet.east(2),FLOAT);
        view.put(feet.east().north(),FLOAT);
        view.put(feet.below(2),GOLD);
        assertNull(MarmotShowingGoal.find(home,feet,view::get,NO_QUERY));
        for(String name:List.of("minecraft:gold_ore","realistic_worldgen:calcite_silver_ore",
                "other:ore_float_gold","realistic_worldgen:gilded_gravel_lean","minecraft:water")) {
            view.put(feet.below(),Identifier.parse(name));
            assertNull(MarmotShowingGoal.find(home,feet,view::get,NO_QUERY));
        }
    }

    @Test void medium847OnlyTheMarmotAtTheLipCanSeeTheLowerPile() {
        // Captured meadow surface. The south stance is near the mouth. The pile itself is not.
        var mouth=new Sett.Mouth(new BlockPos(18544,517,-291),Direction.UP);
        var site=new Sett.Site(new BlockPos(18541,518,-286),List.of(mouth),true);
        var pile=new BlockPos(18540,516,-298);
        var stance=pile.south().above();
        var view=new HashMap<BlockPos,Identifier>();
        view.put(stance,AIR);
        view.put(stance.below(),Identifier.parse("minecraft:coarse_dirt"));
        view.put(pile.above(),AIR);
        view.put(pile,FLOAT);
        assertTrue(MarmotShowingGoal.local(site,stance));
        assertFalse(MarmotShowingGoal.local(site,pile));
        assertEquals(69,mouth.cell().distSqr(pile));
        var centred=Vec3.atBottomCenterOf(stance).add(0,.32,0);
        var edge=centred.relative(Direction.NORTH,.32);
        assertNull(MarmotShowingGoal.find(site,stance,centred.relative(Direction.NORTH,.30),view::get,NO_QUERY));
        assertEquals(new MarmotShowingGoal.Showing(pile,true),
                MarmotShowingGoal.find(site,stance,edge,view::get,NO_QUERY));
        view.put(pile,GOLD);
        assertNull(MarmotShowingGoal.find(site,stance,edge,view::get,NO_QUERY));
        view.put(pile,FLOAT);
        var tooFar=new Sett.Site(pile.south(14).above(),List.of(mouth),true);
        assertTrue(MarmotShowingGoal.local(tooFar,stance));
        assertNull(MarmotShowingGoal.find(tooFar,stance,edge,view::get,NO_QUERY));
    }

    @Test void fourLipsRequireAVisibleLooseFragmentAndKeepTheOriginalPriorityAndReadBudget() {
        for(var side:Direction.Plane.HORIZONTAL) {
            var cell=feet.relative(side);
            var pile=cell.below();
            var eye=Vec3.atBottomCenterOf(feet).add(0,.32,0).relative(side,.4);
            var view=new HashMap<BlockPos,Identifier>();
            view.put(feet,AIR);
            for(var d:Direction.Plane.HORIZONTAL)view.put(feet.relative(d),AIR);
            view.put(pile,FLOAT);
            var seen=new HashSet<BlockPos>();
            assertEquals(new MarmotShowingGoal.Showing(pile,true),MarmotShowingGoal.find(home,feet,eye,p->{
                assertTrue(seen.add(p));
                return view.getOrDefault(p,STONE);
            },NO_QUERY));
            assertEquals(10,seen.size());
            var flat=feet.relative(side.getOpposite());
            view.put(flat,FLOAT);
            assertEquals(new MarmotShowingGoal.Showing(flat,true),MarmotShowingGoal.find(home,feet,eye,view::get,NO_QUERY));
            view.put(flat,AIR);
            view.put(cell,STONE);
            assertNull(MarmotShowingGoal.find(home,feet,eye,p->{
                assertNotEquals(pile,p);
                return view.get(p);
            },NO_QUERY));
            view.remove(cell);
            assertNull(MarmotShowingGoal.find(home,feet,eye,view::get,NO_QUERY));
            view.put(cell,AIR);
            view.remove(pile);
            for(var other:List.of(cell.above(),cell.below(2),pile.relative(side),pile.relative(side.getClockWise()))) {
                view.put(other,FLOAT);
                assertNull(MarmotShowingGoal.find(home,feet,eye,view::get,NO_QUERY));
                view.remove(other);
            }
            view.put(pile,Identifier.parse("realistic_worldgen:ore_float_copper"));
            assertNull(MarmotShowingGoal.find(home,feet,eye,view::get,NO_QUERY));
        }
    }

    @Test void limitedToTheHomeAndFiveOpenColumns() {
        var seen=new HashSet<BlockPos>();
        assertNull(MarmotShowingGoal.find(home,feet,p->{
            assertTrue(seen.add(p));
            return p.getY()==feet.getY()?AIR:STONE;
        },NO_QUERY));
        assertEquals(10,seen.size());
        assertNull(MarmotShowingGoal.find(home,feet,p->null,NO_QUERY));
        assertNull(MarmotShowingGoal.find(null,feet,p->fail(),NO_QUERY));
        assertTrue(MarmotShowingGoal.local(home,feet.east(8)));
        assertFalse(MarmotShowingGoal.local(home,feet.east(8).above()));
        var edge=new Sett.Site(feet,List.of(new Sett.Mouth(feet.east(8).below(),Direction.UP)),true);
        assertTrue(MarmotShowingGoal.local(edge,feet.east(14)));
        assertFalse(MarmotShowingGoal.local(edge,feet.east(15)));
        assertNull(MarmotShowingGoal.find(edge,feet.east(14),p->p.equals(feet.east(15))?FLOAT:AIR,NO_QUERY));
    }
}
