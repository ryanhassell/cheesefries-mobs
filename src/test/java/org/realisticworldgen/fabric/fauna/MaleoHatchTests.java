package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.bird.EggClock;

import static org.junit.jupiter.api.Assertions.*;

class MaleoHatchTests {
    private final BlockPos pit=new BlockPos(-21,67,9);
    private final Vec3 exit=Vec3.atBottomCenterOf(pit.above());

    @Test void onlyAnActualHatchCanStartTheDig() {
        for(var result:EggClock.Result.values())
            assertEquals(result==EggClock.Result.HATCHED,
                    MaleoHatch.matches(result,1,EggClock.CHICK_AGE,0,exit,pit));
    }

    @Test void ambiguousCreationOrWrongChickCannotBorrowThePose() {
        var ok=EggClock.Result.HATCHED;
        int baby=EggClock.CHICK_AGE;
        assertFalse(MaleoHatch.matches(ok,0,baby,0,exit,pit));
        assertFalse(MaleoHatch.matches(ok,2,baby,0,exit,pit));
        assertFalse(MaleoHatch.matches(ok,1,0,0,exit,pit));
        assertFalse(MaleoHatch.matches(ok,1,baby,1,exit,pit));
        assertFalse(MaleoHatch.matches(ok,1,baby,0,exit.add(.1,0,0),pit));
        assertFalse(MaleoHatch.matches(ok,1,baby,0,exit,pit.below()));
    }
}
