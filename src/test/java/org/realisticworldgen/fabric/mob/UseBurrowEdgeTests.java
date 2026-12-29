package org.realisticworldgen.fabric.mob;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class UseBurrowEdgeTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final class Bank implements Spots.Env {
        final BlockPos chamber;
        boolean complete,filled;

        Bank(int x) {chamber=new BlockPos(x,64,8);}
        @Override public boolean loaded(BlockPos p) {return complete||p.getX()<16;}
        @Override public double topY(BlockPos p) {throw new AssertionError();}
        @Override public boolean openAt(double x,double y,double z) {throw new AssertionError();}

        BlockState at(BlockPos p) {
            assertTrue(loaded(p),()->"unloaded burrow read at "+p);
            boolean open=p.getY()==64&&p.getZ()==8&&p.getX()>=chamber.getX()
                    &&(!filled||!p.equals(chamber.east()));
            return (open?Blocks.AIR:Blocks.STONE).defaultBlockState();
        }
    }

    @Test void aRememberedBurrowWaitsForItsMissingColumnAndCanBeRechecked() {
        for(int x=13;x<=16;x++) {
            // Missing first the opening, then mouth, tunnel and finally chamber.
            var bank=new Bank(x);
            var check=new TortoiseBurrow.Readiness(bank);
            assertNull(TortoiseBurrow.layout(bank::at,bank.chamber,check));
            assertTrue(check.pending());
            bank.complete=true;
            var retry=new TortoiseBurrow.Readiness(bank);
            assertEquals(Direction.EAST,TortoiseBurrow.layout(bank::at,bank.chamber,retry).out());
            assertFalse(retry.pending());
            bank.filled=true;
            var filled=new TortoiseBurrow.Readiness(bank);
            assertNull(TortoiseBurrow.layout(bank::at,bank.chamber,filled));
            assertFalse(filled.pending());
        }
    }

    @Test void aLoadedChamberAloneCannotGrantAnAdoptionClaim() {
        var bank=new Bank(13);
        var claims=new Spots.Claims();
        var who=new UUID(0,2);
        assertNull(TortoiseBurrow.adopt(bank,bank::at,claims,who,bank.chamber,3,RandomSource.create(11),500));
        assertEquals(0,claims.holders(bank.chamber,LooseSpots.BURROW,null,500));
        bank.complete=true;
        assertEquals(bank.chamber,TortoiseBurrow.adopt(bank,bank::at,claims,who,bank.chamber,3,RandomSource.create(11),501));
        assertEquals(1,claims.holders(bank.chamber,LooseSpots.BURROW,null,501));
    }
}
