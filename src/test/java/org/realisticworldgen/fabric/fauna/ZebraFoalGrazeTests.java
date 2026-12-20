package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.PlainsZebra.Lesson;

import static org.junit.jupiter.api.Assertions.*;

class ZebraFoalGrazeTests {
    @Test void foalWaitsForTheHeadToLowerAndCannotJoinASecondBout() {
        var cue=new Lesson(new UUID(1,2),100);
        assertFalse(cue.ready(100));
        assertFalse(cue.ready(100+Lesson.WAIT-1));
        assertTrue(cue.ready(100+Lesson.WAIT));
        assertTrue(cue.ready(100+Lesson.LATEST));
        assertFalse(cue.ready(101+Lesson.LATEST));
        assertFalse(cue.sameBout(110,120),"same animal, new meal");
        assertTrue(cue.sameBout(100,100+Lesson.LATEST+Lesson.DURATION-1));
        assertFalse(cue.sameBout(100,100+Lesson.LATEST+Lesson.DURATION));
        // With the .073/tick pose blend, leave 14 ticks to lift before even
        // the shortest adult graze ends. Do not replay the gesture every meal.
        assertTrue(Lesson.LATEST+Lesson.DURATION+14<=63);
        assertTrue(Lesson.COOLDOWN>98);
    }

    @Test void standingBesideAnAdultDoesNotOverlapOrHoldBackFollowing() {
        var adult=new Vec3(.5,63,.5);
        assertTrue(Lesson.near(adult,adult.add(2.5,0,0)));
        assertTrue(Lesson.near(adult,adult.add(0,0,-2.9)));
        assertFalse(Lesson.near(adult,adult.add(2,0,0)));
        assertFalse(Lesson.near(adult,adult.add(0,0,3)));
        assertFalse(Lesson.near(adult,adult.add(2.5,1,0)));
    }

    @Test void muzzleNeedsItsOwnTurfAndRoomToLowerAndLift() {
        var feet=new Vec3(-.5,64,.5);
        var ground=new BlockPos(-1,63,1);
        assertTrue(Lesson.clear(feet,0,ground::equals,p->true));
        assertFalse(Lesson.clear(feet,0,ground.north()::equals,p->true),"only turf under the feet");
        assertFalse(Lesson.clear(feet,0,ground::equals,p->!p.equals(ground.above())));
        assertFalse(Lesson.clear(feet,0,ground::equals,p->!p.equals(ground.above(2))));
        assertFalse(Lesson.clear(feet.add(0,.5,0),0,p->true,p->true));
        assertTrue(Lesson.clear(feet,90,new BlockPos(-2,63,0)::equals,p->true));
        assertTrue(Lesson.clear(feet,-90,new BlockPos(0,63,0)::equals,p->true));
        assertTrue(Lesson.clear(feet,180,new BlockPos(-1,63,-1)::equals,p->true));
        assertFalse(Lesson.clear(feet,45,p->true,p->!p.equals(new BlockPos(-2,64,1))));
        assertFalse(Lesson.clear(new Vec3(.28,64,.5),0,p->true,p->p.getX()>=0),
                "wall alongside a turning muzzle");
    }
}
