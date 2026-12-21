package org.realisticworldgen.client;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Starfish;

import javax.imageio.ImageIO;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class StarfishExposurePoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void exposureHoldsOnePoseEvenForLateTrackingClients() {
        for(var strip:FlatSpriteRenderer.STARFISH) {
            assertNull(strip.altTexture());
            for(int age=0;age<173;age++)
                assertEquals(2,FlatSpriteRenderer.frame(strip,age,Starfish.armPhase(true,age,765),false,0,0));
        }
    }

    @Test void refillingResumesTheNormalOffsetOnEveryColour() {
        for(var strip:FlatSpriteRenderer.STARFISH)
            for(int age=120;age<152;age++) {
                int phase=Starfish.armPhase(false,age,33);
                assertEquals(33,phase);
                assertEquals((age+33)/8%4,FlatSpriteRenderer.frame(strip,age,phase,false,0,0));
            }
    }

    @Test void thirdFrameDrawsInTheUpperRayOnEveryStrip() throws IOException {
        assertEquals(4,FlatSpriteRenderer.STARFISH.length);
        for(var strip:FlatSpriteRenderer.STARFISH) {
            var id=strip.texture();
            try(var in=getClass().getResourceAsStream("/assets/"+id.getNamespace()+"/"+id.getPath())) {
                assertNotNull(in,id.toString());
                var image=ImageIO.read(new javax.imageio.stream.MemoryCacheImageInputStream(in));
                assertEquals(16,image.getWidth());
                assertEquals(64,image.getHeight());
                int[] tips=new int[4];
                for(int frame=0;frame<4;frame++) {
                    int top=16;
                    for(int y=0;y<16;y++) for(int x=0;x<16;x++)
                        if((image.getRGB(x,16*frame+y)>>>24)>0) top=Math.min(top,y);
                    assertTrue(top<16,id.toString());
                    tips[frame]=top;
                }
                assertTrue(tips[2]>Math.max(tips[0],Math.max(tips[1],tips[3])),id.toString());
            }
        }
    }
}
