package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MusselFootingTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final BlockPos FIRST=new BlockPos(-6276,68,-4167),NEXT=FIRST.offset(-1,0,-1);

    // Group placements share the first column's Y, even when the bed steps down.
    private static LevelReader reach(int drop,BlockState cover) {
        return (LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,method,args)->{
            if(!method.getName().equals("getBlockState"))throw new AssertionError(method);
            var p=(BlockPos)args[0];
            if(p.equals(NEXT))return cover;
            int floor=FIRST.getY()-1-(p.getX()==NEXT.getX()?drop:0);
            return (p.getY()<=floor?Blocks.GRAVEL:Blocks.WATER).defaultBlockState();
        });
    }

    private static boolean supported(LevelReader level,BlockPos at) {
        return SmallFaunaStock.Rules.onBed(level,at,s->s.is(Blocks.GRAVEL));
    }

    @Test void neighboursStandOnTheirOwnBed() {
        for(int drop=0;drop<=2;drop++) {
            var level=reach(drop,Blocks.WATER.defaultBlockState());
            var group=SmallFaunaStock.Rules.group(FIRST,4,p->(p.equals(FIRST)||p.equals(NEXT))&&supported(level,p));
            assertTrue(group.contains(FIRST));
            assertEquals(drop==0,group.contains(NEXT));
            assertTrue(supported(level,NEXT.below(drop)));
        }
    }

    @Test void emptyPlantFitsButWaterloggedCollisionDoesNot() {
        assertTrue(supported(reach(0,Blocks.SEAGRASS.defaultBlockState()),NEXT));
        var slab=Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED,true);
        assertFalse(supported(reach(0,slab),NEXT));
    }
}
