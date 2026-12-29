package org.realisticworldgen.fabric.mob;

import com.google.gson.internal.UnsafeAllocator;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.fish.Cod;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ForagingBirdTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    // Only the ownership reads need a stand-in. No world or modded registry setup.
    private static class Fish extends Cod {
        Fish() {super(EntityTypes.COD,null);}
        boolean named,bucket;
        @Override public boolean hasCustomName() {return named;}
        @Override public boolean fromBucket() {return bucket;}
    }

    @Test void protectIndividualsBeforeForaging() throws Exception {
        var fish=UnsafeAllocator.INSTANCE.newInstance(Fish.class);
        assertTrue(GroundForage.wild(fish));
        fish.named=true;
        assertFalse(GroundForage.wild(fish));
        fish.named=false;
        fish.bucket=true;
        assertFalse(GroundForage.wild(fish));
        fish.bucket=false;
        fish.setPersistenceRequired();
        assertFalse(GroundForage.wild(fish));
    }

    @Test void lastPeckStillRequiresWildPrey() throws Exception {
        for(boolean tag:new boolean[]{false,true}) {
            var fish=UnsafeAllocator.INSTANCE.newInstance(Fish.class);
            var trip=new GroundForage<Fish>(GroundForage.DUCK_PECKS);
            trip.begin(fish);
            int last=GroundForage.DUCK_PECKS*GroundForage.PECK_TICKS;
            for(int i=1;i<last;i++)
                assertEquals(GroundForage.Act.PECK,trip.tick(i,.25,false,()->GroundForage.wild(fish)));
            fish.named=tag;
            assertEquals(tag?GroundForage.Act.ABORT:GroundForage.Act.TAKE,
                    trip.tick(last,.25,false,()->GroundForage.wild(fish)));
            assertFalse(trip.busy());
            assertEquals(tag?0:1,trip.taken());
        }
    }
}
