package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.SmallFaunaBudget;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SpawnPressureTests {
    private static final BlockPos AT=new BlockPos(0,64,0);
    private static final Set<String> SAVANNA=Set.of("plains zebra","springbok","gerenuk","gemsbok",
            "secretarybird","spotted_hyena","aardvark","crested_porcupine","african_wild_dog","maned_wolf",
            "grass_mouse","white rhinoceros","wildebeest","giraffe","ostrich","lion");

    private static List<LandStock.Row> savanna() {
        return LandStock.rows().stream().filter(r->SAVANNA.contains(r.name())).toList();
    }

    @Test void twoPlayersShareTheSameAreaWithoutChargingAnAnimalTwice() {
        var rows=savanna();
        assertEquals(SAVANNA.size(),rows.size());
        var counts=new int[rows.size()];
        var eligible=new boolean[rows.size()];
        Arrays.fill(eligible,true);
        var owners=new int[2];
        var probe=new StockBudget.CountingLook();
        var random=RandomSource.create(243);
        for(int look=0;look<60;look++) {
            int player=look%2;
            probe.reset();
            var groups=LandStock.plan(rows,counts,eligible,false,LandStock.CEILING-owners[player],AT,probe,random,look);
            assertTrue(groups.size()<=1,"burst at look "+look);
            assertTrue(probe.candidateReads<=LandStock.TRIES);
            for(var group:groups) {
                int index=rows.indexOf(group.row());
                counts[index]+=group.cells().size();
                owners[player]+=group.cells().size();
                assertTrue(counts[index]<=group.row().most());
            }
            assertTrue(Arrays.stream(counts).sum()<=LandStock.AREA_LIMIT);
        }
        assertEquals(24,Arrays.stream(counts).sum());
        assertTrue(owners[0]>0&&owners[1]>0);
    }

    @Test void eligibleShoreAnimalsShareTurnsRegardlessOfGapsInTheTable() {
        var rows=LandStock.rows();
        var eligible=new boolean[rows.size()];
        int crab=-1,hermit=-1;
        for(int i=0;i<rows.size();i++) {
            if(rows.get(i).name().equals("crab"))crab=i;
            if(rows.get(i).name().equals("hermit crab"))hermit=i;
        }
        eligible[crab]=eligible[hermit]=true;
        int[] counts=new int[rows.size()];
        int first=0;
        for(int i=0;i<rows.size();i++) {
            if(LandStock.order(rows,counts,eligible,false,i).getFirst()==crab)first++;
        }
        assertTrue(Math.abs(first-(rows.size()-first))<=1);
        counts[hermit]=1;
        assertEquals(crab,LandStock.order(rows,counts,eligible,false,1).getFirst());
    }

    @Test void overlappingGroupFitsOnlyIfBothSpeciesAndAreaHaveRoom() {
        assertFalse(LandStock.fits(new int[]{24,0},1,4,1));
        assertFalse(LandStock.fits(new int[]{22,1},1,4,2));
        assertTrue(LandStock.fits(new int[]{22,1},1,4,1));
        assertFalse(LandStock.fits(new int[]{0,3},1,4,2));
        assertTrue(LandStock.fits(new int[]{0,3},1,4,1));
    }

    @Test void fullPeerCanRejectEveryPlacementWithoutExpandingTheSearchBudget() {
        var rows=savanna();
        var eligible=new boolean[rows.size()];
        Arrays.fill(eligible,true);
        var probe=new LandStock.Probe() {
            int groups;
            public boolean loaded(int x,int z) {return true;}
            public boolean domain(LandStock.Row row,int x,int z) {return true;}
            public int surface(LandStock.Row row,int x,int z) {return AT.getY();}
            public boolean block(LandStock.Row row,int x,int y,int z) {return true;}
            public boolean nearPlayer(int x,int z) {return false;}
            public boolean admits(int index,LandStock.Row row,List<BlockPos> cells) {
                groups++;
                return false;
            }
        };
        assertTrue(LandStock.plan(rows,new int[rows.size()],eligible,false,LandStock.CEILING,
                AT,probe,RandomSource.create(243)).isEmpty());
        assertTrue(probe.groups>1&&probe.groups<=LandStock.TRIES);
    }

    @Test void rareRowsCanStillGetTheirFirstGroupWhenCommonRowsArePresent() {
        var rows=LandStock.rows();
        var probe=new StockBudget.CountingLook();
        for(String name:List.of("marmot","vicuna","saiga","andean condor","duck","marine iguana","wildebeest")) {
            var target=rows.stream().filter(r->r.name().equals(name)).findFirst().orElseThrow();
            var result=LandStock.plan(List.of(rows.getFirst(),target),new int[]{2,0},new boolean[]{true,true},
                    false,LandStock.CEILING,AT,probe,RandomSource.create(847));
            assertEquals(target,result.getFirst().row());
            assertTrue(result.getFirst().cells().size()>=target.groupMin(),name);
        }
    }

    @Test void noRefillFromUndergroundOrAnEmptyHabitat() {
        var probe=new StockBudget.CountingLook();
        var rows=savanna();
        var counts=new int[rows.size()];
        var eligible=new boolean[rows.size()];
        var random=RandomSource.create(0);
        assertTrue(LandStock.plan(rows,counts,eligible,false,46,AT,probe,random).isEmpty());
        assertEquals(0,probe.candidateReads);
        Arrays.fill(eligible,true);
        assertTrue(LandStock.plan(rows,counts,eligible,false,46,AT.below(LandStock.COUNT_VERTICAL+1),probe,random).isEmpty());
        assertTrue(LandStock.plan(rows,counts,eligible,false,0,AT,probe,random).isEmpty());
    }

    @Test void dependentYoungNeedSpeciesAndAreaRoomAfterTheirParent() {
        for(String name:List.of("walrus","giant anteater","lynx")) {
            var row=LandStock.rows().stream().filter(r->r.name().equals(name)).findFirst().orElseThrow();
            assertTrue(LandStock.fitsYoung(row,new int[]{1,LandStock.AREA_LIMIT-2},0),name);
            assertFalse(LandStock.fitsYoung(row,new int[]{1,LandStock.AREA_LIMIT-1},0),name);
            assertFalse(LandStock.fitsYoung(row,new int[]{Math.max(2,row.most()),0},0),name);
            if(name.equals("giant anteater"))assertEquals(0,LandStock.wanted(row,1,10),"second adult");
        }
    }

    @Test void ledgerStillBoundsTravellingOwnersAndDoesNotCountEachSpeciesAsAPool() {
        SmallFaunaBudget.registerPools();
        var pools=StockBudget.pools();
        assertEquals(LandStock.CEILING,pools.stream().filter(p->p.name().startsWith("land stock"))
                .mapToInt(StockBudget.Pool::bodies).sum());
        assertEquals(StockBudget.BODIES_MAX,StockBudget.totalBodies(pools));
        assertEquals(StockBudget.COST_MAX,Math.ceil(StockBudget.totalUnits(pools)));
        assertTrue(StockBudget.violations(pools).isEmpty());
    }
}
