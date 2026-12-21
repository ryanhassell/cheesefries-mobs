package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MangrovePropaguleBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ArcherfishBoundaryTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final BlockPos FISH=new BlockPos(15,63,-16);
    private final Map<BlockPos,BlockState> blocks=new HashMap<>();
    private boolean expanded;
    private int checks,reads,playerQueries;

    private boolean loaded(int x,int z) {return expanded||x==0&&z==-1;}
    private final LevelReader river=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->{
                if(m.getName().equals("hasChunk")) {
                    checks++;
                    return loaded((int)args[0],(int)args[1]);
                }
                var p=(BlockPos)args[0];
                boolean present=loaded(p.getX()>>4,p.getZ()>>4);
                if(m.getName().equals("hasChunkAt"))return present;
                if(!present)throw new AssertionError("read beyond loaded chunk at "+p);
                reads++;
                var state=blocks.getOrDefault(p,Blocks.AIR.defaultBlockState());
                return switch(m.getName()) {
                    case "getFluidState"->state.getFluidState();
                    case "getBlockState"->state;
                    default->throw new AssertionError(m);
                };
            });

    private ArcherfishTargets.Choice search(boolean plants) {
        checks=reads=playerQueries=0;
        var choice=ArcherfishTargets.searchLoaded(river,15.5,-15.5,63.89,plants,
                box->{playerQueries++;return List.of();},new ArcherfishTargets.Ledger(),100);
        assertEquals(4,checks,"each intersected chunk checked once per search");
        return choice;
    }

    @Test void localLeavesRemainReachableAndNewlyLoadedPlantsGetPriority() {
        var local=FISH.west(2).above(2);
        var plant=FISH.east().above(2);
        blocks.put(local,Blocks.OAK_LEAVES.defaultBlockState());
        blocks.put(plant,Blocks.MANGROVE_PROPAGULE.defaultBlockState().setValue(MangrovePropaguleBlock.HANGING,true));
        assertEquals(local,search(true).block());
        assertEquals(39,reads,"13 loaded columns, three cells each, no duplicate underside");
        assertEquals(1,playerQueries);
        blocks.put(local.below(),Blocks.STONE.defaultBlockState());
        assertNull(search(true),"a leaf touching stone has no open underside");
        assertEquals(39,reads);
        blocks.remove(local.below());
        expanded=true;
        var target=search(true);
        assertEquals(plant,target.block());
        assertEquals(0,playerQueries);
        assertEquals(local,search(false).block());
        assertEquals(111,reads);
        expanded=false;
        assertFalse(target.available(river));
        assertEquals(local,search(true).block());
    }

    @Test void firstLeafNeedsClearSpaceAndItsChunkMayUnloadDuringAim() {
        var leaf=FISH.east().above();
        blocks.put(leaf,Blocks.OAK_LEAVES.defaultBlockState());
        blocks.put(leaf.below(),Blocks.STONE.defaultBlockState());
        expanded=true;
        assertNull(search(false));
        blocks.remove(leaf.below());
        var shot=search(false);
        assertEquals(leaf,shot.block());
        assertTrue(shot.available(river));
        expanded=false;
        assertFalse(shot.available(river));
        assertNull(search(false));
    }

    @Test void shadeSkipsUnavailableColumnsAndRechecksAfterTravel() {
        var shade=new Archerfish.Shade(null);
        assertFalse(shade.select(river,FISH,63.89));
        assertEquals(6,reads);
        assertEquals(4,checks);
        expanded=true;
        reads=checks=0;
        assertFalse(shade.select(river,FISH,63.89));
        assertEquals(16,reads);
        assertEquals(4,checks);
    }
}
