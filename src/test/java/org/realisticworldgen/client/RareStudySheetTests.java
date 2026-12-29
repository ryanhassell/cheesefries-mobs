package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.util.BitSet;

import static org.junit.jupiter.api.Assertions.*;

class RareStudySheetTests {
    @Test void unspottedCowBullAndCalfCoverTheirEntireNativeRig() throws IOException {
        var cow=GiraffeRenderer.skin(false,false);
        var bull=GiraffeRenderer.skin(false,true);
        var calf=GiraffeRenderer.skin(true,false);
        assertEquals(calf,GiraffeRenderer.skin(true,true));
        assertEquals(cow,FaunaStudies.body("giraffe","shiny").texture());
        assertEquals("textures/entity/giraffe/giraffe.png",cow.getPath());
        assertEquals("textures/entity/giraffe/giraffe_bull.png",bull.getPath());
        assertEquals("textures/entity/giraffe/giraffe_young.png",calf.getPath());
        for(var source:new Identifier[]{cow,bull,calf}) {
            var root=GiraffeModel.createBodyLayer().bakeRoot();
            var state=new GiraffeRenderState();
            state.isBaby=source.equals(calf);
            state.male=source.equals(bull);
            new GiraffeModel(root,state.isBaby).setupAnim(state);
            check(root,source.getPath().substring("textures/entity/".length()),128,88,6584);
        }
    }

    @Test void bothWalrusSheetsCoverTheWholeBodyAndBothPairsOfTeeth() throws IOException {
        assertEquals(WalrusRenderer.TEXTURE,FaunaStudies.body("walrus","shiny").texture());
        var root=FaunaStudies.build("walrus","shiny");
        check(root,"walrus/walrus.png",64,128,3434);
        check(root,"walrus/walrus_bull.png",64,128,3434);
    }

    // The atlas has transparent padding. Only pixels inside a face of the baked model must be opaque.
    private static void check(ModelPart root,String name,int width,int height,int mapped) throws IOException {
        try(var stream=RareStudySheetTests.class.getResourceAsStream("/assets/realistic_worldgen/textures/coat/"+name)) {
            assertNotNull(stream,name);
            var sheet=ImageIO.read(stream);
            assertNotNull(sheet,name);
            assertEquals(width,sheet.getWidth(),name);
            assertEquals(height,sheet.getHeight(),name);
            var used=new BitSet(width*height);
            root.visit(new PoseStack(),(pose,path,index,box)->{
                for(var face:box.polygons) {
                    int left=width,top=height,right=0,bottom=0;
                    for(var vertex:face.vertices()) {
                        int x=Math.round(vertex.u()*width),y=Math.round(vertex.v()*height);
                        left=Math.min(left,x);
                        top=Math.min(top,y);
                        right=Math.max(right,x);
                        bottom=Math.max(bottom,y);
                    }
                    assertTrue(left>=0 && top>=0 && left<right && top<bottom && right<=width && bottom<=height,
                            ()->name+" invalid UV on "+path);
                    for(int y=top;y<bottom;y++) used.set(y*width+left,y*width+right);
                }
            });
            assertEquals(mapped,used.cardinality(),name);
            for(int i=used.nextSetBit(0);i>=0;i=used.nextSetBit(i+1)) {
                int x=i%width,y=i/width;
                assertEquals(255,sheet.getRGB(x,y)>>>24,()->name+" missing pixel at "+x+","+y);
            }
        }
    }
}
