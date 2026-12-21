package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.DiveForageGoal;
import org.realisticworldgen.fabric.mob.DiveForageGoal.Stage;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.SwimControl;
import static org.junit.jupiter.api.Assertions.*;

class IguanaForageTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos rock=new BlockPos(15,58,-1);
    private final Vec3 base=Vec3.atBottomCenterOf(rock.above());
    private Block floor=Blocks.BASALT,plant=Blocks.SEAGRASS;
    private boolean loaded=true;
    private int reads;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->{
                    assertEquals(0,args[0]);
                    assertEquals(-1,args[1]);
                    yield loaded;
                }
                case "getBlockState"->{
                    assertTrue(loaded);
                    reads++;
                    var pos=(BlockPos)args[0];
                    assertTrue(pos.equals(rock)||pos.equals(rock.above()));
                    yield (pos.equals(rock)?floor:plant).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    @Test void shallowMeadowAndKelpForestUseTheSameTwoCells() {
        for(var weed:List.of(Blocks.SEAGRASS,Blocks.TALL_SEAGRASS,Blocks.KELP,Blocks.KELP_PLANT)) {
            plant=weed;
            assertTrue(IguanaForage.rooted(sea,rock));
        }
        assertEquals(8,reads);
    }

    @Test void cuttingThePlantOrReplacingTheGroundEndsTheMeal() {
        assertTrue(IguanaForage.rooted(sea,rock));
        for(var gone:List.of(Blocks.WATER,Blocks.AIR,Blocks.SEA_PICKLE,Blocks.BRAIN_CORAL)) {
            plant=gone;
            assertFalse(IguanaForage.rooted(sea,rock));
        }
        plant=Blocks.KELP;
        for(var lost:List.of(Blocks.WATER,Blocks.KELP_PLANT,Blocks.AIR,Blocks.STONE_SLAB)) {
            floor=lost;
            assertFalse(IguanaForage.rooted(sea,rock));
        }
    }

    @Test void unloadingBeforeTheNextCheckReadsNothing() {
        loaded=false;
        assertFalse(IguanaForage.rooted(sea,rock));
        assertEquals(0,reads);
    }

    @Test void aDiveArrivalAboveTheWeedIsStillSwimming() {
        var hover=base.add(0,.15,0);
        assertFalse(IguanaForage.planted(rock,hover,Vec3.ZERO));
        assertNotNull(IguanaForage.grip(rock,hover,Vec3.ZERO));
        assertFalse(IguanaForage.planted(rock,base.add(.29,0,0),Vec3.ZERO));
        assertFalse(IguanaForage.planted(rock,base.add(0,-.01,0),Vec3.ZERO));
        assertFalse(IguanaForage.planted(null,base,Vec3.ZERO));
    }

    @Test void settlesWithoutGoingThroughTheFloorFromBothSides() {
        for(double x:new double[]{-.4,.4}) for(double y:new double[]{.15,.5}) {
            var pos=base.add(x,y,-.1);
            var v=new Vec3(-x*.12,-.18,0);
            for(int tick=0;tick<60;tick++) {
                var step=IguanaForage.grip(rock,pos,v);
                assertNotNull(step);
                pos=pos.add(step);
                assertTrue(pos.y>=base.y);
                v=step.scale(SwimControl.DRAG);
                if(tick>=16) assertTrue(IguanaForage.planted(rock,pos,v));
            }
        }
    }

    @Test void enoughSpaceForTwoAdultGrazers() {
        var left=base.add(-.23,0,0);
        var right=base.add(.23,0,0);
        for(var pos:List.of(left,right)) {
            assertTrue(IguanaForage.planted(rock,pos,Vec3.ZERO));
            assertEquals(0,IguanaForage.grip(rock,pos,Vec3.ZERO).length(),1e-12);
        }
        assertTrue(right.x-left.x>MarineIguana.WIDE);
    }

    @Test void pushOrDisplacementHandsBackToSwimming() {
        assertFalse(IguanaForage.planted(rock,base,new Vec3(.2,.2,0)));
        assertNull(IguanaForage.grip(null,base,Vec3.ZERO));
        assertNull(IguanaForage.grip(rock,base,new Vec3(.2,.2,0)));
        for(var pos:List.of(base.add(0,-.01,0),base.add(0,.6,0),base.add(.51,0,0),base.add(0,0,-.51)))
            assertNull(IguanaForage.grip(rock,pos,Vec3.ZERO));
    }

    @Test void losingTheClaimOrTheWeedCannotRefreshTheSpot() {
        var claims=new Spots.Claims(24);
        var a=new UUID(0,1);
        var b=new UUID(0,2);
        byte kind=MarineIguana.FLOOR_CLAIM;
        assertTrue(claims.claim(rock,kind,a,MarineIguana.FLOOR_CAPACITY,0));
        assertTrue(claims.claim(rock,kind,b,MarineIguana.FLOOR_CAPACITY,0));
        for(int tick=20;tick<=700;tick+=20)
            assertTrue(IguanaForage.keep(sea,rock,claims,a,tick));
        assertFalse(IguanaForage.keep(sea,rock,claims,b,700));
        plant=Blocks.WATER;
        assertFalse(IguanaForage.keep(sea,rock,claims,a,720));
        assertEquals(0,claims.holders(rock,kind,null,725));
    }

    @Test void emptyReturnHasOneAscentAndNoBite() {
        var states=new ArrayList<Stage>();
        var diver=new DiveForageGoal.Forager<BlockPos>() {
            public boolean hungry() {return true;}
            public BlockPos prey(ServerLevel level,BlockPos at) {return at.above();}
            public void take(ServerLevel level,BlockPos at,BlockPos weed) {fail();}
            public void stage(Stage state) {states.add(state);}
            public double surface() {return 63;}
        };
        var dive=new DiveForageGoal<BlockPos>(null,diver,.9,6,4,7,340) {
            void leave() {surfaceEmpty();}
        };
        dive.start();
        dive.leave();
        dive.leave();
        dive.stop();
        dive.leave();
        assertEquals(List.of(Stage.DOWN,Stage.UP,Stage.NONE),states);
    }
}
