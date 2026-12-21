package org.realisticworldgen.fabric.mob;

import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TakeToWaterGoalTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final BlockPos BANK=new BlockPos(-16,72,15);
    private static final int FAR=TakeToWaterGoal.FAR,SIDE=2*FAR+1;

    @Test void aStationaryAnimalEventuallyChecksEveryColumnAndNeverMissesTheBank() {
        int[][] visited=new int[SIDE][SIDE];
        for(int phase=0;phase<8;phase++) {
            int bit=1<<phase;
            int[] attempts={0};
            var shore=(LevelReader)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{LevelReader.class},
                    (proxy,method,args)->{
                        if(!method.getName().equals("hasChunkAt")) throw new AssertionError("unloaded read "+method);
                        BlockPos point=(BlockPos)args[0];
                        int x=point.getX()-BANK.getX()+FAR,z=point.getZ()-BANK.getZ()+FAR;
                        assertEquals(0,visited[x][z]&bit,"duplicate probe");
                        visited[x][z]|=bit;
                        attempts[0]++;
                        return false;
                    });
            assertNull(TakeToWaterGoal.find(shore,BANK,phase));
            assertTrue(attempts[0]<=2560,"original worst-case column budget");
        }
        for(int x=-FAR;x<=FAR;x++) for(int z=-FAR;z<=FAR;z++) {
            int r=Math.max(Math.abs(x),Math.abs(z)),mask=visited[x+FAR][z+FAR];
            if(r==0) assertEquals(0,mask);
            else if(r<=4) assertEquals(255,mask,"adjacent entrance skipped");
            else if(r<=TakeToWaterGoal.RANGE) assertTrue(mask==0x55||mask==0xaa,"near entrance missed in two looks");
            else assertEquals(1,Integer.bitCount(mask),"far entrance must be sampled once in eight looks");
        }
    }

    @Test void aLoadedDryBankStaysWithinTheOriginalVerticalSearchBudget() {
        int[] reads={0};
        var dry=(LevelReader)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{LevelReader.class},
                (proxy,method,args)->switch(method.getName()) {
                    case "hasChunkAt" -> true;
                    case "getFluidState" -> {
                        int dy=((BlockPos)args[0]).getY()-BANK.getY();
                        assertTrue(dy>=-9&&dy<=1);
                        reads[0]++;
                        yield Fluids.EMPTY.defaultFluidState();
                    }
                    default -> throw new AssertionError(method);
                });
        for(int phase=0;phase<8;phase++) {
            reads[0]=0;
            assertNull(TakeToWaterGoal.find(dry,BANK,phase));
            assertTrue(reads[0]>0&&reads[0]<=2560*11);
        }
    }
}
