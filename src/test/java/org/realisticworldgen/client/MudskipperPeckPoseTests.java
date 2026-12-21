package org.realisticworldgen.client;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Mudskipper;
import static org.junit.jupiter.api.Assertions.*;

class MudskipperPeckPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void twoDistinctDipsWithAStillPauseAndNoBuriedJaw() {
        var model=new MudskipperModel(MudskipperModel.createBodyLayer().bakeRoot());
        var s=new MudskipperRenderState();
        for(float own:new float[]{.1F,.4F,.65F,.95F}) {
            float first=0,second=0;
            for(int tick=1;tick<=32;tick++) {
                int frame=Mudskipper.peckFrame(tick);
                s.ageInTicks=tick;
                var q=MudskipperRenderer.progress(frame,0,MudskipperModel.PECK_TICKS);
                MudskipperRenderer.fill(s,0,0,true,-1,-1,q,-1,0,0,0,1,own);
                model.setupAnim(s);
                if(tick==7||tick==25)assertTrue(model.head.xRot>.70F);
                if(tick==5||tick==23)assertTrue(model.jaw.xRot>.35F);
                if(tick>=14&&tick<=18||tick==32)assertTrue(model.head.xRot<.15F);
                for(int x:new int[]{-3,3}) {
                    float y=MudskipperModel.worldY(x,1,-4,model.chest,model.head,model.jaw);
                    if(tick<=14)first=Math.max(first,y);
                    if(tick>18)second=Math.max(second,y);
                    assertTrue(y<=24.01F,"jaw under mud");
                }
            }
            assertEquals(24,first,.01F);
            assertEquals(24,second,.01F);
        }
        assertEquals(0,Mudskipper.peckFrame(0));
        assertEquals(0,Mudskipper.peckFrame(33),"a stale work flag must not loop");
    }
}
