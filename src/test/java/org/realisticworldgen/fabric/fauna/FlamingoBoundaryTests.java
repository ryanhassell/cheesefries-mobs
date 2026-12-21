package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Spots;

import static org.junit.jupiter.api.Assertions.*;

class FlamingoBoundaryTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private int chunk,reads;
    private boolean all;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->all||(int)args[0]==chunk&&(int)args[1]==chunk;
                case "getFluidState","getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertTrue(all||(p.getX()>>4)==chunk&&(p.getZ()>>4)==chunk,"unloaded "+p);
                    reads++;
                    var state=(p.getY()==63?Blocks.STONE:Blocks.AIR).defaultBlockState();
                    yield m.getName().equals("getFluidState")?state.getFluidState():state;
                }
                default->throw new AssertionError(m);
            });

    @Test void dryBankCannotProbeAdjacentMissingColumns() {
        var bank=Flamingo.shoreOf(level);
        for(int c:new int[]{0,-2}) {
            chunk=c;
            for(int x:new int[]{0,1,8,14,15}) for(int z:new int[]{0,8,15}) {
                var cell=new BlockPos(16*c+x,64,16*c+z);
                assertFalse(FlamingoRules.shoreCell(bank,cell));
            }
        }
        assertTrue(reads>0);
    }

    @Test void liveShoreTracksUnloadAndReturnWithoutTreatingMissingAirAsFree() {
        var bank=Flamingo.shoreOf(level);
        var next=new BlockPos(16,64,8);
        for(boolean available:new boolean[]{true,false,true}) {
            all=available;
            reads=0;
            assertEquals(available,bank.solid(next.below()));
            assertEquals(available,bank.free(next));
            assertFalse(FlamingoRules.wadeCell(bank,next));
            if(!available) assertEquals(0,reads);
        }
    }

    @Test void missingRunUpArrivesHereAndRechecksTheNextTime() {
        var feet=new Vec3(15.5,64,8.5);
        var point=FlamingoRules.runPoint(feet,feet.add(-1,0,0),10,0);
        var start=Flamingo.runTarget(level,feet,point,RandomSource.create(99));
        assertEquals(feet,start);
        var mover=new Spots.Mover() {
            public Vec3 position() {return feet;}
            public boolean navigationDone() {return true;}
            public void pathTo(BlockPos to,double speed) {fail("unexpected path into missing chunk");}
            public void stopPath() {}
            public void steerTo(Vec3 to,double speed) {fail("unexpected steering");}
        };
        assertEquals(Spots.State.ARRIVED,Spots.approach(mover,start,1).tick());
        assertEquals(0,reads);
        all=true;
        var target=Flamingo.runTarget(level,feet,point,RandomSource.create(99));
        assertEquals(BlockPos.containing(point),BlockPos.containing(target));
        assertTrue(reads>0);
    }

    @Test void loadedDryRunKeepsTheSameJitterAndRandomSequence() {
        var feet=new Vec3(-1.5,64,8.5);
        var point=new Vec3(14.5,64,8.5);
        var aim=BlockPos.containing(point);
        var env=new Spots.LevelEnv(level);
        var random=RandomSource.create(847);
        Spots.scan(env,aim,3,3,random,p->false,4);
        var expected=Spots.jitter(env,aim,random,.4);
        var actual=RandomSource.create(847);
        assertEquals(expected,Flamingo.runTarget(level,feet,point,actual));
        assertEquals(random.nextInt(),actual.nextInt());
    }
}
