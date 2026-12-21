package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NautilusLedgeTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos foot=new BlockPos(8,10,8);
    private final Vec3 crest=Vec3.atBottomCenterOf(foot.above());
    private final Map<BlockPos,Block> blocks=new HashMap<>();
    private int lights;
    private final Map<BlockPos,Integer> brightness=new HashMap<>();
    private int missing=Integer.MAX_VALUE;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunk"->(int)args[0]!=missing;
                case "getSkyDarken"->10;
                case "getRawBrightness"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4,"lit an unloaded chunk");
                    assertEquals(10,args[1],"respect the night's sky darkening");
                    lights++;
                    yield brightness.getOrDefault(p,0);
                }
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4,"read unloaded chunk");
                    yield blocks.getOrDefault(p,Blocks.WATER).defaultBlockState();
                }
                default->{
                    if(m.isDefault()) yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });

    private static AABB shell(Vec3 feet) {return EntityTypes.NAUTILUS.getDimensions().makeBoundingBox(feet);}
    private void ledge(Direction side,Block material) {
        blocks.clear();
        var wall=foot.relative(side,2);
        for(int y=0;y<3;y++) for(int i=-2;i<=2;i++)
            blocks.put(wall.below(y).relative(side.getClockWise(),i),material);
    }
    private NautilusLedge find() {return NautilusLedge.find(sea,foot,false,0);}
    private Vec3 step(NautilusLedge n,Vec3 p,int tick) {
        return n.step(sea,p,shell(p),Vec3.ZERO,tick,90F);
    }

    @Test void nightAscentLevelsOffForOneShellFirstGlideOnEitherHand() {
        for(var side:Direction.Plane.HORIZONTAL) for(boolean right:new boolean[]{true,false}) {
            ledge(side,Blocks.BRAIN_CORAL_BLOCK);
            var p=Vec3.atBottomCenterOf(foot.below());
            var n=NautilusLedge.find(sea,foot.below(),false,0);
            assertNotNull(n);
            var preferred=right?side.getClockWise():side.getCounterClockWise();
            float yaw=preferred.getOpposite().toYRot();
            Vec3 v=Vec3.ZERO;
            int ascent=0,glides=0;
            for(int tick=0;tick<100;tick++) {
                var move=n.step(sea,p,shell(p),v,tick,yaw);
                if(move==null) break;
                if(n.gliding()) {
                    glides++;
                    assertTrue(move.horizontalDistance()<=.08);
                    assertTrue(Math.abs(move.y)<=.06);
                    var dir=right?side.getClockWise():side.getCounterClockWise();
                    assertTrue(move.x*dir.getStepX()+move.z*dir.getStepZ()>0);
                } else {
                    assertEquals(.079,move.y);
                    ascent++;
                }
                p=p.add(move);
                v=move.scale(.9);
            }
            assertEquals(26,ascent);
            assertEquals(NautilusLedge.GLIDE,glides);
            assertEquals(crest.y+.32,p.y,.01);
            assertEquals(1.37,p.subtract(crest).horizontalDistance(),.02);
        }
    }

    @Test void anOrdinaryWallNeedsAPlanetReefButLivingCoralWorksIndependently() {
        ledge(Direction.NORTH,Blocks.STONE);
        assertNull(find());
        var n=NautilusLedge.find(sea,foot,true,0);
        assertNotNull(n);
        assertNotNull(step(n,crest,1));
        ledge(Direction.SOUTH,Blocks.TUBE_CORAL_BLOCK);
        assertNotNull(step(find(),crest,1));
        blocks.put(foot.south(),Blocks.STONE);
        assertNull(find());
        blocks.put(foot.south(),Blocks.AIR);
        assertNull(find());
        blocks.clear();
        blocks.put(foot.north(5),Blocks.FIRE_CORAL_BLOCK);
        assertNull(find());
    }

    @Test void aSingleHeadOfCoralOrAnOverhangCannotSupportTheTurn() {
        blocks.put(foot.north(2),Blocks.BUBBLE_CORAL_BLOCK);
        assertNull(step(find(),crest,1));
        ledge(Direction.NORTH,Blocks.BUBBLE_CORAL_BLOCK);
        blocks.put(foot.north().above(),Blocks.STONE);
        assertNull(step(find(),crest,1));
        blocks.remove(foot.north().above());
        blocks.remove(foot.north(2).west());
        blocks.remove(foot.north(2).east());
        assertNull(step(find(),crest,1));
    }

    @Test void chooseTheOpenSideOrReleaseControlWhenBothAreObstructed() {
        ledge(Direction.NORTH,Blocks.FIRE_CORAL_BLOCK);
        blocks.put(foot.above().east(2),Blocks.STONE);
        var west=step(find(),crest,1);
        assertNotNull(west);
        assertTrue(west.x<0);
        blocks.put(foot.above().west(2),Blocks.STONE);
        assertNull(step(find(),crest,1));
    }

    @Test void removingTheLipOrDisplacingTheSwimmerEndsTheAction() {
        ledge(Direction.EAST,Blocks.TUBE_CORAL_BLOCK);
        var n=find();
        assertNotNull(step(n,crest,1));
        blocks.remove(foot.east(2));
        assertNull(step(n,crest,2));
        ledge(Direction.EAST,Blocks.TUBE_CORAL_BLOCK);
        n=find();
        assertNotNull(step(n,crest,1));
        assertNull(step(n,crest.add(0,1,0),2));
        assertNull(step(find(),crest.add(0,1,0),1));
    }

    @Test void airStoneAndBubbleColumnsInterruptTheSweptShell() {
        ledge(Direction.NORTH,Blocks.FIRE_CORAL_BLOCK);
        for(var material:new Block[]{Blocks.AIR,Blocks.STONE,Blocks.BUBBLE_COLUMN}) {
            var n=find();
            assertNotNull(step(n,crest,1));
            blocks.put(foot.above().east(),material);
            assertNull(step(n,crest.add(.44,0,0),2));
            blocks.remove(foot.above().east());
        }
    }

    @Test void anUnloadedNeighborNeverGetsReadEvenWhenOnlyTheShellCrosses() {
        for(int sign:new int[]{1,-1}) {
            missing=sign>0?1:-2;
            var here=new Vec3(15.8*sign,11,.5);
            assertNull(NautilusLedge.find(sea,BlockPos.containing(here),true,0));
            assertFalse(NautilusLedge.clear(sea,shell(here),new Vec3(0,.079,0)));
        }
    }

    @Test void noVerticalOverrideAfterTheClimbDeadlineOrOnReefLoss() {
        ledge(Direction.WEST,Blocks.HORN_CORAL_BLOCK);
        Vec3 p=Vec3.atBottomCenterOf(foot);
        var n=find();
        assertNotNull(step(n,p,NautilusLedge.ASCENT-1));
        assertNull(step(n,p,NautilusLedge.ASCENT));
        n=find();
        blocks.clear();
        assertNull(step(n,p,2));
    }

    private NautilusReef.Drift turning() {
        ledge(Direction.NORTH,Blocks.BRAIN_CORAL_BLOCK);
        var d=new NautilusReef.Drift();
        assertTrue(d.available(0,13000,true));
        assertTrue(d.begin(sea,foot,false,0));
        assertNotNull(d.move(sea,crest,shell(crest),Vec3.ZERO,1,90F,null));
        return d;
    }

    @Test void theDiverOverridesTheGlideAndTheEscapeHasItsOwnCooldown() {
        var d=turning();
        var p=crest;
        for(int t=2;t<=12;t++) {
            var step=d.move(sea,p,shell(p),Vec3.ZERO,t,90F,t==2?p.add(0,0,-3):null);
            assertNotNull(step);
            assertEquals(0,step.x,.001);
            assertEquals(.43,step.z,.001);
            assertEquals(-.105,step.y,.001);
            p=p.add(step);
        }
        assertFalse(d.active());
        assertFalse(d.due(191));
        assertTrue(d.due(192));
    }

    @Test void aBlockedEscapeNeverFallsThroughIntoTheLedgeMotion() {
        var d=turning();
        blocks.put(foot.above().south(),Blocks.STONE);
        assertNull(d.move(sea,crest,shell(crest),Vec3.ZERO,2,90F,crest.add(0,0,-2)));
        assertFalse(d.active());
        assertFalse(d.due(3));
    }

    @Test void aStrongPushOrSidewaysDisplacementEndsControl() {
        var d=turning();
        assertNull(d.move(sea,crest,shell(crest),new Vec3(.6,0,0),2,90F,null));
        assertFalse(d.active());
        var n=find();
        assertNotNull(step(n,crest,1));
        assertNull(step(n,crest.add(-1,0,0),2));
    }

    @Test void daybreakOrLossOfWildEligibilityStopsTheGlide() {
        for(long time:new long[]{12999,23001,18000}) {
            var d=turning();
            assertFalse(d.available(2,time,time!=18000));
            assertFalse(d.active());
            assertNull(d.move(sea,crest,shell(crest),Vec3.ZERO,3,90F,null));
            assertFalse(d.due(17));
            assertTrue(d.available(18,23000,true));
        }
    }

    @Test void aCompletedGlideDoesNotImmediatelyRestart() {
        var d=turning();
        var p=crest;
        for(int t=2;t<=NautilusLedge.GLIDE;t++) {
            var move=d.move(sea,p,shell(p),Vec3.ZERO,t,90F,null);
            assertNotNull(move);
            p=p.add(move);
        }
        assertNull(d.move(sea,p,shell(p),Vec3.ZERO,27,90F,null));
        assertFalse(d.active());
        assertFalse(d.due(91));
        assertTrue(d.due(92));
    }

    private Vec3 launch(NautilusReef.Drift d,Vec3 diver) {
        return d.move(sea,crest,shell(crest),Vec3.ZERO,2,90F,diver);
    }

    @Test void aLitRouteTurnsTheWholeRetreatIntoTheDarkerOfTwoSafeLanes() {
        for(int side:new int[]{-1,1}) {
            var d=turning();
            brightness.clear();
            lights=0;
            brightness.put(foot.south(5),12);
            brightness.put(foot.offset(-3*side,0,3),9);
            var diver=crest.add(0,0,-3);
            var p=crest;
            Vec3 first=null;
            for(int tick=2;tick<=12;tick++) {
                var step=d.move(sea,p,shell(p),Vec3.ZERO,tick,90F,tick==2?diver:null);
                assertNotNull(step);
                assertTrue(step.x*side>.29&&step.z>.29);
                assertEquals(.43,step.horizontalDistance(),1e-6);
                assertEquals(-.105,step.y,1e-6);
                assertTrue(NautilusLedge.clear(sea,shell(p),step));
                assertTrue(p.add(step).distanceToSqr(diver)>p.distanceToSqr(diver));
                if(tick==2)first=step;
                else assertEquals(first,step);
                p=p.add(step);
            }
            assertTrue(lights>0&&lights<=6);
            assertEquals(3.34,Math.abs(p.x-crest.x),.02);
            assertEquals(1.155,crest.y-p.y,.001);
            assertFalse(d.active());
            assertTrue(d.due(192));
        }
    }

    @Test void aWallFartherThanOneStrokeStillRedirectsTheFirstStroke() {
        var d=turning();
        blocks.put(foot.south(4),Blocks.BRAIN_CORAL_BLOCK);
        blocks.put(foot.offset(3,0,3),Blocks.BUBBLE_COLUMN);
        var step=launch(d,crest.add(0,0,-2));
        assertNotNull(step);
        assertTrue(step.x<-.29&&step.z>.29);
        blocks.put(foot.above().south(),Blocks.STONE);
        var p=crest.add(step);
        assertNull(d.move(sea,p,shell(p),step,3,90F,null));
        assertFalse(d.active());
        assertFalse(d.due(182));
        assertTrue(d.due(183));
    }

    @Test void aDiverDirectlyOverheadCausesAShellFirstRetreatButNeverDiveOntoOneBelow() {
        var d=turning();
        var step=launch(d,crest.add(0,2,0));
        assertNotNull(step);
        assertEquals(.43,step.x,1e-5);
        assertEquals(0,step.z,1e-5);
        assertTrue(step.y<0);
        assertNull(launch(turning(),crest.add(0,-2,0)));
    }

    @Test void aStrongPushOrDaylightInterruptsAnActiveJet() {
        var d=turning();
        var step=launch(d,crest.add(0,0,-2));
        var p=crest.add(step);
        assertNull(d.move(sea,p,shell(p),new Vec3(.6,0,0),3,90F,null));
        assertFalse(d.active());
        d=turning();
        assertNotNull(launch(d,crest.add(0,0,-2)));
        assertFalse(d.available(3,23001,true));
        assertFalse(d.active());
        assertEquals(4,lights,"two dark direct paths need no fan search");
    }

    @Test void noSamplingBeyondTheLoadedEdgeEvenWhenOnlyTheEndOfTheJetCrosses() {
        for(int sign:new int[]{1,-1}) {
            missing=sign==1?1:-2;
            var p=new Vec3(13.5*sign,11,.5);
            var step=NautilusJet.choose(sea,shell(p),new Vec3(sign,0,0),0);
            assertNull(step);
            assertEquals(0,lights);
        }
        // Only the east-hand route crosses into chunk 1. The western one remains available.
        missing=1;
        var p=new Vec3(13.5,11,.5);
        brightness.put(new BlockPos(13,10,5),10);
        var step=NautilusJet.choose(sea,shell(p),new Vec3(0,0,1),0);
        assertNotNull(step);
        assertTrue(step.x<0);
    }

    @Test void equalLightKeepsTheDirectCourseAndANewAirPocketStopsIt() {
        var d=turning();
        brightness.put(foot.south(5),5);
        for(int side:new int[]{1,-1})brightness.put(foot.offset(3*side,0,3),5);
        var step=launch(d,crest.add(0,0,-3));
        assertEquals(0,step.x,.001);
        assertEquals(.43,step.z,.001);
        assertEquals(6,lights);
        var p=crest.add(step);
        blocks.put(foot.south(),Blocks.AIR);
        assertNull(d.move(sea,p,shell(p),step,3,90F,null));
        assertFalse(d.active());
        assertEquals(6,lights);
    }
}
