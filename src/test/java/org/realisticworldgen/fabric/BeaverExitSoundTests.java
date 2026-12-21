package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BeaverExitSoundTests {
    @Test void aFullLodgeSharesEachCueButKeepsBothSplashAndSlap() {
        var splashes=new BeaverLodgeBlockEntity.ExitSounds();
        var slaps=new BeaverLodgeBlockEntity.ExitSounds();
        for(int i=0;i<5;i++) {
            var door=new BlockPos(15,63,-3);
            assertEquals(i==0,splashes.first(door));
            assertEquals(i==0,slaps.first(door));
        }
    }

    @Test void differentMouthsAndLaterFlushesAreIndependent() {
        var mouths=new BeaverLodgeBlockEntity.ExitSounds();
        var cursor=new BlockPos.MutableBlockPos();
        assertTrue(mouths.first(cursor.set(15,63,-3)));
        assertTrue(mouths.first(cursor.set(16,63,-3)));
        assertFalse(mouths.first(cursor.set(15,63,-3)));
        assertTrue(new BeaverLodgeBlockEntity.ExitSounds().first(cursor));
    }

    @Test void surfaceSoundGoesToTheFirstFinisherEvenIfTheLeaderIsLost() {
        var surfaces=new BeaverLodgeBlockEntity.ExitSounds();
        var site=new BlockPos(-2,63,5);
        int calls=0;
        for(boolean surfaced:new boolean[]{false,true,true})
            if(surfaced&&surfaces.first(site))calls++;
        assertEquals(1,calls);
        assertTrue(surfaces.first(site.east()));
    }
}
