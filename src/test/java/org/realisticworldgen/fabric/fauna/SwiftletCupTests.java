package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.bird.BirdEggs.Species;
import org.realisticworldgen.fabric.bird.BirdNestBlock.Kind;
import org.realisticworldgen.fabric.bird.NestClaims;
import org.realisticworldgen.fabric.bird.NestLedger;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class SwiftletCupTests {
    private static final BlockPos ROOST=new BlockPos(-1,38,15),CUP=ROOST.east().south();
    private static final UUID SELF=new UUID(1,2),OTHER=new UUID(3,4);

    private static final class Edge implements SwiftletCups.Cups {
        final List<BlockPos> kept=new ArrayList<>(List.of(CUP));
        final org.realisticworldgen.fabric.mob.Spots.Claims claims=NestClaims.table();
        boolean loaded,season=true;

        SwiftletCups.Did work() {return SwiftletCups.step(this,kept,0,ROOST,RandomSource.create(847));}
        public boolean loaded(BlockPos p) {return loaded;}
        public boolean breeding() {return season;}
        public boolean allowed() {return false;}
        public boolean claim(BlockPos p) {
            assertTrue(loaded);
            return NestClaims.claim(claims,p,SELF,null,1);
        }
        public BlockState state(BlockPos p) {throw new AssertionError("read unavailable cup "+p);}
        public void release(BlockPos p) {fail("released unavailable cup");}
        public BlockPos site(BlockPos r,RandomSource random,Predicate<BlockPos> free) {throw new AssertionError();}
        public boolean put(BlockPos p) {throw new AssertionError();}
        public void build(BlockPos p) {fail();}
        public void lay(BlockPos p) {fail();}
    }

    @Test void deferUnloadedCupThenYieldToItsNewFlock() {
        var edge=new Edge();
        for(boolean breeding:new boolean[]{false,true}) {
            edge.season=breeding;
            assertEquals(SwiftletCups.Did.NOTHING,edge.work());
            assertEquals(List.of(CUP),edge.kept);
            assertFalse(NestClaims.claimed(edge.claims,CUP,0));
        }
        edge.loaded=true;
        assertTrue(NestClaims.claim(edge.claims,CUP,OTHER,null,0));
        assertEquals(SwiftletCups.Did.LET_GO,edge.work());
        assertTrue(edge.kept.isEmpty());
        assertFalse(NestClaims.free(edge.claims,CUP,SELF,null,1));
    }

    @Test void brokenCupFreesOnlyItsUncontestedPlan() {
        var claims=NestClaims.table();
        var ledger=new NestLedger();
        for(int i=0;i<NestLedger.SPECIES_CAP;i++) ledger.plan(CUP.east(2*i),Species.CAVE_SWIFTLET,Kind.WALL,0);
        assertFalse(ledger.allows(ROOST,Species.CAVE_SWIFTLET,1));
        assertTrue(NestClaims.claim(claims,CUP,OTHER,null,1));
        SwiftletCups.releaseCup(claims,ledger,CUP,SELF,1);
        assertFalse(ledger.allows(ROOST,Species.CAVE_SWIFTLET,1));
        SwiftletCups.releaseCup(claims,ledger,CUP,OTHER,2);
        assertTrue(ledger.allows(ROOST,Species.CAVE_SWIFTLET,2));
        assertFalse(NestClaims.claimed(claims,CUP,2));
        ledger.plan(CUP,Species.ROBIN,Kind.CUP,3);
        SwiftletCups.releaseCup(claims,ledger,CUP,SELF,3);
        assertEquals(Species.ROBIN,ledger.get(CUP,3).species());
        ledger.register(CUP,Species.CAVE_SWIFTLET,Kind.WALL,4);
        SwiftletCups.releaseCup(claims,ledger,CUP,SELF,4);
        assertFalse(ledger.get(CUP,4).planned());
    }
}
