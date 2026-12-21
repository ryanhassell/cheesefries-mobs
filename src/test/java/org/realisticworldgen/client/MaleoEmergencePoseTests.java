package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Maleo;

import static org.junit.jupiter.api.Assertions.*;

class MaleoEmergencePoseTests {
    private final MaleoRenderer.Model model=new MaleoRenderer.Model(MaleoRenderer.Model.layer().bakeRoot());
    private final MaleoRenderer.State s=new MaleoRenderer.State();

    @Test void chickScratchesInTurnsRisesThenShakesItsWings() {
        s.activity=Maleo.Task.FORAGE;
        s.isBaby=true;
        var body=model.root().getChild("rig").getChild("body");
        var wing=body.getChild("wing_l");
        var poses=new PoseStack();
        float first=0,crest=0,last=0;
        int strokes=0;
        for(int i=0;i<=Maleo.EMERGE_TICKS*8;i++) {
            float t=i/8F;
            s.emergence=s.ageInTicks=t;
            model.setupAnim(s);
            float[] bottom={-100,-100,-100};
            model.root().visit(poses,(pose,path,index,cube)->{
                int part=path.endsWith("/toes_l")?0:path.endsWith("/toes_r")?1:path.endsWith("/bill")?2:-1;
                for(var side:cube.polygons)for(var v:side.vertices()) {
                    var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                    assertTrue(p.y<=24.001F,path);
                    if(part>=0)bottom[part]=Math.max(bottom[part],p.y);
                }
            });
            assertEquals(24,Math.max(bottom[0],bottom[1]),.001);
            if(i==0)first=bottom[2];
            if(i>0)assertTrue(Math.abs(bottom[2]-last)<.15F);
            last=bottom[2];
            if(i<160&&i%40==20) {
                assertTrue(bottom[strokes%2]<23.65F);
                strokes++;
            }
            if(t>20)crest=Math.max(crest,wing.zRot);
        }
        assertEquals(4,strokes);
        assertTrue(first>last+1);
        assertTrue(crest>.5F);
        assertEquals(0,wing.zRot,.001);
    }

    @Test void adultsFlightAndOrdinaryWalkingIgnoreTheHatchClock() {
        s.walkAnimationSpeed=.45F;
        s.walkAnimationPos=1;
        for(int mode=0;mode<5;mode++) {
            s.isBaby=mode!=0;
            s.flight=mode==1;
            s.activity=mode==2?Maleo.Task.DIG:Maleo.Task.FORAGE;
            s.emergence=-1;
            model.setupAnim(s);
            var reference=model.root().getAllParts().stream().map(p->p.storePose()).toList();
            s.emergence=mode==3?Maleo.EMERGE_TICKS:mode==4?-.5F:2.5F;
            model.setupAnim(s);
            assertEquals(reference,model.root().getAllParts().stream().map(p->p.storePose()).toList());
        }
    }
}
