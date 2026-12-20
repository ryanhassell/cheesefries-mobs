package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.BaskGoal;

import static org.junit.jupiter.api.Assertions.*;

class KomodoBaskTests {
    private static final BlockPos SITE=new BlockPos(-16,64,15);
    private static final Vec3 CENTER=Vec3.atBottomCenterOf(SITE);

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final class Bank implements BaskGoal.Env {
        Block floor=Blocks.SAND;
        BlockPos hole,blocked,missing;
        boolean exposed=true;
        @Override public BlockState state(BlockPos p) {
            assertNotEquals(missing,p,"unloaded cell read");
            if(p.equals(hole))return Blocks.AIR.defaultBlockState();
            if(p.equals(blocked))return Blocks.STONE.defaultBlockState();
            return (p.getY()<64?floor:Blocks.AIR).defaultBlockState();
        }
        @Override public boolean sky(BlockPos p) {return exposed;}
        @Override public boolean water(BlockPos p) {return false;}
        @Override public boolean passable(BlockPos p) {return !p.equals(missing)&&state(p).isAir();}
        @Override public double topY(BlockPos p) {return p.getY()+1;}
    }

    @Test void eastInClearMorningOnly() {
        var rules=Komodo.MORNING;
        for(long day:new long[]{-24000,0,48000}) {
            for(int time:new int[]{500,2500,5999}) {
                assertTrue(BaskGoal.sunUp(day+time,false,rules.sunFrom(),rules.sunTo()));
                assertEquals(-90,BaskGoal.sunYaw(day+time));
                assertFalse(BaskGoal.sunUp(day+time,true,rules.sunFrom(),rules.sunTo()));
            }
            for(int time:new int[]{0,499,6000,12000,21000})
                assertFalse(BaskGoal.sunUp(day+time,false,rules.sunFrom(),rules.sunTo()));
        }
    }

    @Test void exposedNaturalBankOnly() {
        var bank=new Bank();
        for(var floor:new Block[]{Blocks.GRAVEL,Blocks.SAND,Blocks.RED_SAND,Blocks.STONE,Blocks.ANDESITE,Blocks.SANDSTONE}) {
            bank.floor=floor;
            assertTrue(Komodo.baskRoom(bank,CENTER,true));
        }
        bank.exposed=false;
        assertFalse(Komodo.baskRoom(bank,CENTER,true));
        bank.exposed=true;
        assertFalse(Komodo.baskRoom(bank,CENTER.add(0,.5,0),true));
        for(var floor:new Block[]{Blocks.WATER,Blocks.MAGMA_BLOCK,Blocks.MUD,Blocks.SNOW_BLOCK,Blocks.OAK_PLANKS}) {
            bank.floor=floor;
            assertFalse(Komodo.baskRoom(bank,CENTER,true));
        }
    }

    @Test void tailNeedsAnOpenArcAndClawsNeedSupportThroughTheTurn() {
        var bank=new Bank();
        bank.missing=SITE.east(2);
        assertFalse(Komodo.baskRoom(bank,CENTER,true));
        bank.missing=null;
        bank.blocked=SITE.north(2);
        assertFalse(Komodo.baskRoom(bank,CENTER,true));
        assertTrue(Komodo.baskRoom(bank,CENTER,false));
        bank.blocked=SITE.west(2);
        assertFalse(Komodo.baskRoom(bank,CENTER,false));
        bank.blocked=null;
        var offset=CENTER.add(0,0,-.34);
        bank.hole=SITE.south().below();
        assertTrue(Komodo.baskRoom(bank,offset,false));
        assertFalse(Komodo.baskRoom(bank,offset,true),"a claw swings beyond the aligned footprint");
    }
}
