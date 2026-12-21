package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import java.util.List;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BowerbirdFlowerTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void heldFlowersDoNotOverlapDietOrOtherBlueObjects() {
        assertTrue(Bowerbird.blueFlower(Items.CORNFLOWER));
        assertTrue(Bowerbird.blueFlower(Items.BLUE_ORCHID));
        for(var item:List.of(Items.AIR,Items.POPPY,Items.APPLE,Items.MELON_SLICE,
                Items.LAPIS_LAZULI,Items.DYE.pick(net.minecraft.world.item.DyeColor.BLUE)))
            assertFalse(Bowerbird.blueFlower(item));
    }

    @Test void bowsToTheVisitorThenTheAvenueWithTimeToRiseBetween() {
        var bow=new Bowerbird.Bow(7,1234);
        int visitor=0,avenue=0;
        for(int age=0;age<36;age++) {
            int tick=1234+age;
            assertFalse(bow.finished(tick));
            if(bow.dipping(tick)) {
                assertTrue(age<14||age>21);
                if(bow.facingViewer(tick))visitor++;
                else avenue++;
            }
        }
        assertEquals(9,visitor);
        assertEquals(9,avenue);
        assertTrue(bow.finished(1270));
        assertFalse(bow.dipping(1270));
    }
}
