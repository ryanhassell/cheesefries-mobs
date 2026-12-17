package org.realisticworldgen.client;

import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CoatTests {
    private static BufferedImage read(String name) throws Exception {
        var url=CoatTests.class.getResource("/assets/realistic_worldgen/textures/entity/red_deer/red_deer_"+name+".png");
        assertNotNull(url);
        return ImageIO.read(url);
    }

    // All six faces of the two boxes. Check that a rack change never repaints the animal.
    private static List<Integer> coat(String name) throws Exception {
        var skin=read(name);
        var result=new ArrayList<Integer>();
        for(int y=0;y<29;y++)for(int x=0;x<74;x++) {
            boolean body=x<54&&(y>=20||x>=20&&x<34);
            boolean neck=x>=54&&y<15&&(y>=5||x>=59&&x<69);
            if(body||neck) {
                int argb=skin.getRGB(x,y);
                assertEquals(255,argb>>>24);
                result.add(argb);
            }
        }
        assertEquals(1016,result.size());
        assertEquals(12,new HashSet<>(result).size());
        return result;
    }

    @Test void winterAndSummerCoatsStayDistinctThroughTheAntlerCycle() throws Exception {
        Set<List<Integer>> coats=new HashSet<>();
        for(var season:List.of("summer","winter")) {
            var stag=coat("stag_"+season+"_hard");
            assertEquals(stag,coat("stag_"+season+"_velvet"));
            assertEquals(stag,coat("stag_"+season+"_bud"));
            coats.add(stag);
            coats.add(coat("hind_"+season));
        }
        assertEquals(4,coats.size());
    }
}
