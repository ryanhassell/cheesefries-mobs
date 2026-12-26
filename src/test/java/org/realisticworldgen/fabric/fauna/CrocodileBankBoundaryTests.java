package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CrocodileBankBoundaryTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos bank=new BlockPos(15,65,-16);
    private BlockPos water=bank.east().below();
    private boolean eastLoaded,shaded;
    private int checks;

    private boolean loaded(int cx,int cz) {return cz==-1&&(cx==0||cx==1&&eastLoaded);}

    private final LevelReader shore=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                if(method.getName().equals("hasChunk")) {
                    checks++;
                    return loaded((int)args[0],(int)args[1]);
                }
                var pos=(BlockPos)args[0];
                boolean present=loaded(pos.getX()>>4,pos.getZ()>>4);
                if(method.getName().equals("hasChunkAt"))return present;
                if(!present)throw new AssertionError("unloaded bank search at "+pos);
                var state=(pos.equals(water)?Blocks.WATER:pos.equals(bank.below())?Blocks.GRAVEL:Blocks.AIR).defaultBlockState();
                if(method.getName().equals("canSeeSky"))return !shaded;
                return switch(method.getName()) {
                    case "getBlockState"->state;
                    case "getFluidState"->state.getFluidState();
                    default->throw new AssertionError(method);
                };
            });

    private BlockPos search() {
        checks=0;
        // Plain bootstrap has no datapack tags. Use the fixture's water source directly.
        return CrocodileBankGoal.findBank(shore,p->shore.getFluidState(p).is(Fluids.WATER),null,new UUID(0,1),
                bank.west().south().below(),RandomSource.create(847),0);
    }

    @Test void onlyWaterAcrossTheEdgeTracksLoadAndUnloadBetweenSearches() {
        assertNull(search());
        assertEquals(4,checks,"one availability check per chunk in the corner stencil");
        eastLoaded=true;
        assertEquals(bank,search());
        eastLoaded=false;
        assertNull(search());
    }

    @Test void aRoofBlocksBaskingUntilTheSkyIsOpenAgain() {
        eastLoaded=true;
        shaded=true;
        assertNull(search());
        shaded=false;
        assertEquals(bank,search());
    }

    @Test void missingNorthColumnsDoNotHideLocalWaterOrWidenTheReach() {
        water=bank.offset(-2,0,2);
        assertEquals(bank,search());
        water=bank.offset(-3,0,2);
        assertNull(search());
        water=bank.offset(-2,-2,2);
        assertNull(search());
    }
}
