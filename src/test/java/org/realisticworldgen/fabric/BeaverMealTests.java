package org.realisticworldgen.fabric;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;

import static org.junit.jupiter.api.Assertions.*;

class BeaverMealTests {
    private static final Vec3 ADULT=new Vec3(.5,64,.5);
    private static final Vec3 KIT=new Vec3(.5,64,2);
    private static final BeaverMeal OFFER=new BeaverMeal(new UUID(1,2),134,ADULT,KIT);

    @Test void theAdultOnlyOffersTheExistingBankPlantsWithinBiteRange() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        for(var plant:new net.minecraft.world.level.block.Block[]{Blocks.SUGAR_CANE,Blocks.LILY_PAD,Blocks.SEAGRASS})
            assertTrue(Beaver.bankFood(plant.defaultBlockState()));
        assertFalse(Beaver.bankFood(Blocks.OAK_LOG.defaultBlockState()));
        assertFalse(Beaver.bankFood(Blocks.WATER.defaultBlockState()));
        var feet=BlockPos.containing(ADULT);
        assertTrue(Beaver.withinBite(feet,feet.east()));
        assertFalse(Beaver.withinBite(feet,feet.above()));
        assertFalse(Beaver.withinBite(feet,feet.east(2)));
        assertFalse(Beaver.withinBite(feet,null));
    }

    @Test void onlyAFreshBiteFitsBeforeTheAdultStopsBrowsing() {
        assertFalse(OFFER.fresh(133));
        assertTrue(OFFER.fresh(134));
        assertTrue(OFFER.fresh(134+BeaverMeal.WINDOW));
        assertFalse(OFFER.fresh(135+BeaverMeal.WINDOW));
        assertTrue(BeaverMeal.FIRST+BeaverMeal.WINDOW+BeaverMeal.DURATION<40);
        assertTrue(BeaverMeal.FIRST+BeaverMeal.WINDOW+BeaverMeal.PASS<30);
        assertTrue(BeaverMeal.COOLDOWN>=1200);
        assertEquals(-1,BeaverMeal.time(-1,2,0));
        assertEquals(-1,BeaverMeal.time(135,134,0));
        assertEquals(10.5F,BeaverMeal.time(135,145,.5F));
        assertEquals(-1,BeaverMeal.time(135,135+BeaverMeal.DURATION,0));
    }

    @Test void aKitCanInheritADamWithoutALodgeButCannotCrossColonies() {
        var dam=new BlockPos(1,64,1);
        var lodge=new BlockPos(3,64,3);
        assertTrue(BeaverMeal.sameFamily(dam,dam,lodge,null));
        assertFalse(BeaverMeal.sameFamily(dam,dam.east(),lodge,lodge));
        assertFalse(BeaverMeal.sameFamily(dam,null,lodge,null));
        assertTrue(BeaverMeal.sameFamily(null,null,lodge,lodge));
        assertFalse(BeaverMeal.sameFamily(null,null,lodge,lodge.north()));
        assertFalse(BeaverMeal.sameFamily(null,null,lodge,null));
        assertTrue(BeaverMeal.sameFamily(null,null,null,null));
    }

    @Test void tooCloseTooFarDisplacedOrOnADifferentBankCannotShare() {
        assertTrue(OFFER.stillHere(ADULT,KIT));
        assertFalse(BeaverMeal.inReach(ADULT,ADULT.add(0,0,1.3)));
        assertFalse(BeaverMeal.inReach(ADULT,ADULT.add(0,0,1.7)));
        assertFalse(BeaverMeal.inReach(ADULT,KIT.add(0,.5,0)));
        assertFalse(OFFER.stillHere(ADULT.add(.04,0,0),KIT));
        assertFalse(OFFER.stillHere(ADULT,KIT.add(.04,0,0)));
        assertEquals(0,OFFER.bearing(false),.001);
        assertEquals(180,Math.abs(OFFER.bearing(true)),.001);
        var across=new BeaverMeal(OFFER.adult(),134,ADULT,ADULT.add(1.5,0,0));
        assertEquals(-90,across.bearing(false),.001);
        assertEquals(90,across.bearing(true),.001);
    }

    @Test void aChangedBankOrOverhangBreaksTheHandoff() {
        assertTrue(OFFER.clear(p->p.getY()>=64&&p.getY()<=65));
        assertFalse(OFFER.clear(p->!p.equals(new BlockPos(0,64,1))));
        assertFalse(OFFER.clear(p->!p.equals(new BlockPos(0,65,0))));
        assertTrue(OFFER.clear(p->!p.equals(new BlockPos(0,63,1))));
    }

    @Test void normalJobsAndAlarmCannotAcquireTheSharedPose() {
        for(var doing:Doing.values()) {
            assertEquals(doing==Doing.IDLE,BeaverMeal.pose(true,doing));
            assertEquals(doing==Doing.GNAW,BeaverMeal.pose(false,doing));
        }
        for(float t:new float[]{-1,0,BeaverMeal.DURATION}) {
            assertEquals(0,BeaverMeal.reach(t),.0001);
            assertEquals(0,BeaverMeal.sit(t),.0001);
        }
        assertEquals(1,BeaverMeal.reach(BeaverMeal.PASS));
        assertEquals(1,BeaverMeal.sit(BeaverMeal.PASS));
    }
}
