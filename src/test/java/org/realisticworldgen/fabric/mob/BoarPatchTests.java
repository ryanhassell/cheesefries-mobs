package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.mob.DigForageGoal.Outcome.*;

class BoarPatchTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void aNewCropOrDifferentSoilInvalidatesThePatch() {
        var before=Blocks.GRASS_BLOCK.defaultBlockState();
        var air=Blocks.AIR.defaultBlockState();
        assertTrue(DigForageGoal.unchanged(before,air,before,air));
        assertFalse(DigForageGoal.unchanged(before,air,Blocks.DIRT.defaultBlockState(),air));
        assertFalse(DigForageGoal.unchanged(before,air,before,Blocks.WHEAT.defaultBlockState()));
    }

    @Test void aRuleChangeOrDeniedWriteConsumesNoQuotaOrRevert() {
        var ledger=new SiteLedger();
        var was=Blocks.GRASS_BLOCK.defaultBlockState();
        var made=Blocks.DIRT.defaultBlockState();
        assertFalse(DigForageGoal.turn(REFUSED,ledger,BlockPos.ZERO,10,was,made,()->was,b->fail("rule off")));
        assertFalse(DigForageGoal.turn(WRITE_AND_BOOK,ledger,BlockPos.ZERO,10,was,made,()->was,b->false));
        assertFalse(DigForageGoal.turn(WRITE_AND_BOOK,ledger,BlockPos.ZERO,10,was,made,()->was,b->true));
        assertEquals(0,ledger.size());
        assertEquals(0,ledger.usedOnDay("root",0));
    }

    @Test void twoBoarsCannotCollectFromOneTurnedPatch() {
        var ledger=new SiteLedger();
        var was=Blocks.GRASS_BLOCK.defaultBlockState();
        var made=Blocks.DIRT.defaultBlockState();
        var patch=new AtomicReference<>(was);
        assertTrue(DigForageGoal.turn(WRITE_AND_BOOK,ledger,BlockPos.ZERO,10,was,made,patch::get,s->{patch.set(s);return true;}));
        assertFalse(DigForageGoal.turn(WRITE_AND_BOOK,ledger,BlockPos.ZERO,10,was,made,patch::get,s->fail("already turned")));
        assertEquals(1,ledger.size());
        assertEquals(1,ledger.usedOnDay("root",0));
        assertSame(was,ledger.reverts().getFirst().original());
    }

    @Test void aLapsedClaimCannotDisplaceTheNewForager() {
        var claims=new Spots.Claims(30);
        var first=new java.util.UUID(1,2);
        var next=new java.util.UUID(1,3);
        var patch=BlockPos.ZERO;
        assertTrue(claims.claim(patch,LooseSpots.ROOT,first,1,0));
        assertTrue(claims.claim(patch,LooseSpots.ROOT,next,1,31));
        assertFalse(claims.refresh(patch,LooseSpots.ROOT,first,32));
        claims.release(patch,LooseSpots.ROOT,first);
        assertTrue(claims.refresh(patch,LooseSpots.ROOT,next,33));
    }
}
