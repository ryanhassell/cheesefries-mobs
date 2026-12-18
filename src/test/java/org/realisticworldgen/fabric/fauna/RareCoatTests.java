package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class RareCoatTests {
    @Test void oneInEveryThousandAndStableAcrossReloads() {
        long variant=0x8000_0000_0000_0000L;
        for(int group=0;group<32;group++) {
            int hits=0;
            for(int index=0;index<1000;index++) {
                UUID id=new UUID(0x1212_4321_4000_0000L,variant|(group*1000L+index));
                boolean rare=RareCoat.present(id);
                if(rare)hits++;
                assertEquals(rare,RareCoat.present(UUID.fromString(id.toString())));
            }
            assertEquals(1,hits);
        }
    }
}
