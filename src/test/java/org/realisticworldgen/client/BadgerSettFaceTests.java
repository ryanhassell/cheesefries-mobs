package org.realisticworldgen.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.BurrowMouth;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BadgerSettFaceTests {
    private static final int TINT=0xff80a947;
    private record Layer(Identifier image,float offset,int color) {}

    private static List<Layer> layers(Direction face,int tint) {
        var result=new ArrayList<Layer>();
        FlatSpriteRenderer.settLayers(face,tint,(image,y,color)->result.add(new Layer(image,y,color)));
        float previous=-FlatSpriteRenderer.LIFT;
        for(var layer:result) {
            assertTrue(layer.offset>previous && layer.offset<=0);
            previous=layer.offset;
        }
        assertEquals(new Layer(FlatSpriteRenderer.BADGER_SETT,0,-1),result.getLast());
        return result;
    }

    @Test void realGrassOnlyNeedsTheUntintedOpening() {
        assertEquals(1,layers(Direction.UP,0).size());
        for(var face:Direction.Plane.HORIZONTAL) assertEquals(1,layers(face,0).size());
    }

    @Test void bareSoilGetsTurfWithAnUprightFringeOnAllFourBanks() {
        var top=layers(Direction.UP,TINT);
        assertEquals(2,top.size());
        assertEquals("minecraft:textures/block/grass_block_top.png",top.getFirst().image.toString());
        assertEquals(TINT,top.getFirst().color);
        for(var face:Direction.Plane.HORIZONTAL) {
            var side=layers(face,TINT);
            assertEquals(3,side.size());
            assertEquals("minecraft:textures/block/grass_block_side.png",side.getFirst().image.toString());
            assertEquals(-1,side.getFirst().color);
            assertEquals("minecraft:textures/block/grass_block_side_overlay.png",side.get(1).image.toString());
            assertEquals(TINT,side.get(1).color);
            var up=new Vector3f(0,0,-1).rotate(FlatSpriteRenderer.faceRotation(face));
            assertTrue(up.equals(new Vector3f(0,1,0),1e-5F));
        }
    }

    @Test void theHostIsBehindTheMouthEvenAcrossNegativeChunkEdges() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        for(var host:List.of(new BlockPos(-16,63,-1),new BlockPos(15,84,16))) {
            for(var face:Direction.values()) {
                if(face==Direction.DOWN) continue;
                var location=BurrowMouth.surfacePoint(host,face);
                assertEquals(host,BlockPos.containing(location).relative(face.getOpposite()));
            }
        }
    }

    @Test void theNewCutoutLeavesGrassVisibleAndKeepsTheOtherMouths() throws IOException {
        var old=FlatSpriteRenderer.BURROW_MOUTH;
        assertTrue(old.texture().getPath().endsWith("/bank_hole.png"));
        assertTrue(old.altTexture().getPath().endsWith("/ground_hole.png"));
        var texture=FlatSpriteRenderer.BADGER_SETT;
        try(var stream=getClass().getResourceAsStream("/assets/"+texture.getNamespace()+"/"+texture.getPath())) {
            assertNotNull(stream);
            var image=ImageIO.read(stream);
            assertEquals(16,image.getWidth());
            assertEquals(16,image.getHeight());
            for(int y=0;y<16;y++) for(int x=0;x<16;x++) {
                int alpha=image.getRGB(x,y)>>>24;
                assertTrue(alpha==0||alpha==255);
                if(y<3||y==15||x==0||x==15) assertEquals(0,alpha);
            }
            assertEquals(255,image.getRGB(8,8)>>>24);
            assertTrue((image.getRGB(8,8)&255)<(image.getRGB(5,13)&255));
        }
    }
}
