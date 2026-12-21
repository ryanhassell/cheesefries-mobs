package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CapybaraRefugeTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos origin=new BlockPos(13,64,8);
    private final Vec3 feet=Vec3.atBottomCenterOf(origin),west=feet.add(-2,0,0);
    private final Map<BlockPos,BlockState> changes=new HashMap<>();
    private int missing=Integer.MIN_VALUE,reads;
    private final LevelReader bank=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4,"unloaded block read");
                    reads++;
                    yield changes.getOrDefault(p,(p.getY()<64?Blocks.DIRT:Blocks.AIR).defaultBlockState());
                }
                default->throw new AssertionError(m);
            });

    private void channel(Direction dir,int shore) {
        for(int i=shore;i<=shore+2;i++)
            changes.put(origin.relative(dir,i).below(),Blocks.WATER.defaultBlockState());
    }

    @Test void oneOpportunityPerHitAfterKnockback() {
        assertFalse(CapybaraRefuge.recent(103,100,40));
        assertTrue(CapybaraRefuge.recent(104,100,40));
        assertFalse(CapybaraRefuge.recent(105,100,100));
        assertTrue(CapybaraRefuge.recent(130,100,40));
        assertFalse(CapybaraRefuge.recent(131,100,40));
    }

    @Test void choosesWaterAwayFromAttackerAndAbandonsAnIntercept() {
        channel(Direction.NORTH,1);
        channel(Direction.EAST,3);
        var path=CapybaraRefuge.find(bank,feet,west);
        assertNotNull(path);
        assertEquals(Direction.EAST,path.dir());
        assertTrue(path.away(feet,west));
        assertFalse(path.away(feet,feet.add(3,0,0)));
        assertFalse(path.clear(bank,feet.add(0,0,1)));
        assertFalse(path.clear(bank,feet.add(0,-.8,0)));
        changes.clear();
        channel(Direction.WEST,2);
        assertNull(CapybaraRefuge.find(bank,feet,west));
    }

    @Test void refusesUnsafeOrShortApproachesAndNoWater() {
        assertNull(CapybaraRefuge.find(bank,feet,west));
        assertTrue(reads<90);
        channel(Direction.EAST,5);
        assertNull(CapybaraRefuge.find(bank,feet,west));
        changes.clear();
        channel(Direction.EAST,2);
        for(var block:new BlockPos[]{origin.east(),origin.east(2).above(),origin.east(4)}) {
            changes.put(block,Blocks.STONE.defaultBlockState());
            assertNull(CapybaraRefuge.find(bank,feet,west));
            changes.remove(block);
        }
        for(var block:new BlockState[]{Blocks.LAVA.defaultBlockState(),Blocks.AIR.defaultBlockState(),
                Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,2),Blocks.BUBBLE_COLUMN.defaultBlockState(),
                Blocks.MAGMA_BLOCK.defaultBlockState(),Blocks.OAK_FENCE.defaultBlockState()}) {
            changes.put(origin.east(3).below(),block);
            assertNull(CapybaraRefuge.find(bank,feet,west));
        }
        channel(Direction.EAST,2);
        changes.put(origin.east(2).below(2),Blocks.MAGMA_BLOCK.defaultBlockState());
        assertNull(CapybaraRefuge.find(bank,feet,west));
        changes.clear();
        channel(Direction.EAST,2);
        changes.put(origin.east().below(),Blocks.MAGMA_BLOCK.defaultBlockState());
        assertNull(CapybaraRefuge.find(bank,feet,west));
    }

    @Test void rechecksTheApproachAndFlankIncludingUnload() {
        channel(Direction.EAST,2);
        var path=CapybaraRefuge.find(bank,feet,west);
        assertNotNull(path);
        changes.put(origin.east().south(),Blocks.STONE.defaultBlockState());
        assertTrue(path.clear(bank,feet));
        assertFalse(path.clear(bank,feet.add(0,0,.3)));
        changes.put(origin.east(3).below(),Blocks.AIR.defaultBlockState());
        assertFalse(path.clear(bank,feet.add(1.2,0,0)));
        channel(Direction.EAST,2);
        missing=1;
        assertFalse(path.clear(bank,feet.add(1.2,0,0)));
        assertNull(CapybaraRefuge.find(bank,feet,west));
    }

    @Test void mudRimIsWalkableButAnUnsupportedDropAndAThreatAcrossTheTurnAreNot() {
        channel(Direction.EAST,2);
        changes.put(origin.below(),Blocks.MUD.defaultBlockState());
        changes.put(origin.east().below(),Blocks.MUD.defaultBlockState());
        var onMud=feet.add(0,-.125,0);
        var path=CapybaraRefuge.find(bank,onMud,west);
        assertNotNull(path);
        assertTrue(path.clear(bank,onMud.add(1,0,0)));
        assertNull(CapybaraRefuge.find(bank,onMud.add(0,-.2,0),west));
        assertNull(CapybaraRefuge.find(bank,onMud.add(0,0,.09),onMud.add(0,0,-1)));
    }

    @Test void allFourBanksAndAllFourDistancesReachABreathableFloat() {
        for(Direction dir:Direction.Plane.HORIZONTAL)for(int shore=1;shore<=4;shore++) {
            changes.clear();
            channel(dir,shore);
            var foe=feet.add(-dir.getStepX()*2,0,-dir.getStepZ()*2);
            var path=CapybaraRefuge.find(bank,feet,foe);
            assertNotNull(path);
            assertEquals(dir,path.dir());
            Vec3 pos=feet;
            double vy=0;
            int afloat=0;
            // Integrate the goal's own velocity with a .77-wide grounded body and gravity at the lip.
            for(int t=0;t<78;t++) {
                assertTrue(path.clear(bank,pos));
                boolean wet=pos.y<64-1./9;
                Vec3 step=path.motion(pos,vy,wet);
                assertTrue(step.horizontalDistance()<=(wet?.135:.195)+1e-6);
                pos=pos.add(step);
                double along=pos.subtract(feet).horizontalDistance();
                if(along<shore-.5+.385)pos=new Vec3(pos.x,64,pos.z);
                vy=(step.y-.08)*.98;
                if(pos.y==64)vy=-.0784;
                assertTrue(pos.y+.76>64,"eyes underwater");
                if(wet&&step.horizontalDistanceSqr()<.001)afloat++;
                if(afloat==28)break;
            }
            assertEquals(28,afloat);
            assertEquals(63.51,pos.y,.01);
            assertTrue(pos.subtract(Vec3.atBottomCenterOf(origin.relative(dir,shore+1))).horizontalDistance()<.01);
        }
    }
}
