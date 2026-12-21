package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.*;

class GrazeChunkTests {
    private static final BlockPos EDGE=new BlockPos(-1,65,8);
    private static final UUID WHO=new UUID(0,847);

    private static BlockPos choose(BlockPos from,boolean drift,RandomSource random,ToIntFunction<BlockPos> score) {
        return GrazeGoal.choose(from,drift,random,score,null,(byte)0,1,WHO,0);
    }

    @Test void firstSearchScoresOnlyTheLoadedHalf() {
        int[] checks={0},reads={0};
        var score=GrazeGoal.loadedPatches(EDGE,false,(x,z)->{
            checks[0]++;
            return x<0?EmptyBlockGetter.INSTANCE:null;
        },(blocks,p)->{
            assertTrue(p.getX()<0);
            reads[0]++;
            return 0;
        });
        assertNull(choose(EDGE,false,RandomSource.create(42),score));
        assertEquals(2,checks[0]);
        assertEquals(7*13*5,reads[0]);
    }

    @Test void driftSkipsOldPatchAndMissingChunksAtCorner() {
        var from=new BlockPos(0,64,0);
        int[] checks={0},reads={0};
        var score=GrazeGoal.loadedPatches(from,true,(x,z)->{
            checks[0]++;
            return x==0&&z==0?EmptyBlockGetter.INSTANCE:null;
        },(blocks,p)->{
            assertTrue(p.getX()>=0&&p.getZ()>=0&&p.getX()+p.getZ()>0);
            reads[0]++;
            return 0;
        });
        assertNull(choose(from,true,RandomSource.create(42),score));
        assertEquals(4,checks[0]);
        assertEquals((4*4-1)*5,reads[0]);
    }

    @Test void unavailableFoodCanBeChosenOnNextSearch() {
        var food=EDGE.east();
        for(boolean ready:new boolean[]{false,true}) {
            var score=GrazeGoal.loadedPatches(EDGE,false,(x,z)->x<0||ready?EmptyBlockGetter.INSTANCE:null,
                    (blocks,p)->p.equals(food)?3:0);
            assertEquals(ready?food:null,choose(EDGE,false,RandomSource.create(99),score));
        }
    }

    @Test void loadedChoiceAndNextRandomDrawArePreserved() {
        ToIntFunction<BlockPos> meadow=p->p.getY()==65?1+Math.floorMod(p.getX()-p.getZ(),3):0;
        for(boolean drift:new boolean[]{false,true}) {
            var expected=RandomSource.create(847);
            var actual=RandomSource.create(847);
            var loaded=GrazeGoal.loadedPatches(EDGE,drift,(x,z)->EmptyBlockGetter.INSTANCE,
                    (blocks,p)->meadow.applyAsInt(p));
            assertEquals(choose(EDGE,drift,expected,meadow),choose(EDGE,drift,actual,loaded));
            assertEquals(expected.nextInt(),actual.nextInt());
        }
    }
}
