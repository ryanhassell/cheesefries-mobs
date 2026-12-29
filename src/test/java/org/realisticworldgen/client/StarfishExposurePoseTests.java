package org.realisticworldgen.client;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Starfish;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs;

import javax.imageio.ImageIO;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class StarfishExposurePoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void sevenArmsUseTheSamePurpleSourceInTheWorldAndBook() {
        var rare=WildlifeMorphs.skinPalette("starfish","shiny");
        assertEquals("starfish",rare.design());
        var book=FaunaStudies.body("starfish","shiny").texture();
        assertEquals(FaunaStudies.body("starfish","ochre_purple").texture(),book);
        assertEquals(0f,FaunaStudyView.openingPitch("starfish","shiny"));
        assertTrue(new FaunaStudyView.Frame("starfish","shiny").flat);
        for(var variant:Starfish.Variant.values()) {
            var src=FlatSpriteRenderer.STARFISH[variant.ordinal()].texture();
            var key=variant.name().toLowerCase(java.util.Locale.ROOT);
            assertEquals(src,FaunaStudies.body("starfish",key).texture());
            if(variant==Starfish.Variant.OCHRE_PURPLE) assertEquals(book,src);
            else assertNull(MorphTextures.paintedId(src,rare));
        }
        assertNull(MorphTextures.paintedId(book.withPath("textures/entity/other/starfish_ochre_purple.png"),rare));
        assertNull(MorphTextures.paintedId(net.minecraft.resources.Identifier.withDefaultNamespace(book.getPath()),rare));
        assertEquals("realistic_worldgen:textures/coat/starfish/starfish_ochre_purple.png",
                MorphTextures.paintedId(book,rare).toString());
    }

    @Test void sevenArmedStripHasANewCutoutInEveryFrameAndCurlsOnEbb() throws IOException {
        var nativeId=FaunaStudies.body("starfish","ochre_purple").texture();
        var rareId=MorphTextures.paintedId(nativeId,WildlifeMorphs.skinPalette("starfish","shiny"));
        String root="/assets/realistic_worldgen/";
        try(var original=getClass().getResourceAsStream(root+nativeId.getPath());
            var drawing=getClass().getResourceAsStream(root+rareId.getPath())) {
            assertNotNull(original);
            assertNotNull(drawing);
            var five=ImageIO.read(new javax.imageio.stream.MemoryCacheImageInputStream(original));
            var seven=ImageIO.read(new javax.imageio.stream.MemoryCacheImageInputStream(drawing));
            assertEquals(16,seven.getWidth());
            assertEquals(64,seven.getHeight());
            int[] tips={16,16,16,16};
            for(int frame=0;frame<4;frame++) {
                int added=0;
                for(int y=0;y<16;y++) for(int x=0;x<16;x++) {
                    int row=16*frame+y,alpha=seven.getRGB(x,row)>>>24;
                    assertTrue(alpha==0||alpha==255);
                    if(alpha==0) continue;
                    tips[frame]=Math.min(tips[frame],y);
                    if((five.getRGB(x,row)>>>24)==0) added++;
                }
                assertTrue(added>0,"new arm silhouette in frame "+frame);
                assertEquals(5,arms(five,frame),"ordinary purple frame "+frame);
                assertEquals(7,arms(seven,frame),"seven-armed frame "+frame);
            }
            assertTrue(tips[2]>Math.max(tips[0],Math.max(tips[1],tips[3])));
        }
    }

    // Each arm crosses a square outside the disc but inside the curled tips.
    // Walking the four edges gives two cutout transitions per arm.
    private static int arms(java.awt.image.BufferedImage sheet,int frame) {
        int transitions=0,row=frame*16;
        for(int edge:new int[]{3,12}) for(int n=3;n<12;n++) {
            if((sheet.getRGB(n,row+edge)>>>24)!=(sheet.getRGB(n+1,row+edge)>>>24)) transitions++;
            if((sheet.getRGB(edge,row+n)>>>24)!=(sheet.getRGB(edge,row+n+1)>>>24)) transitions++;
        }
        return transitions/2;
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
