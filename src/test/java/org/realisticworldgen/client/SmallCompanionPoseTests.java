package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SmallCompanionPoseTests {
    private static void supported(ModelPart root,String name,int frame) {
        var point=new Vector3f();
        float[] floor={-100,-100};
        root.visit(new PoseStack(),(pose,path,index,cube)->{
            for(var face:cube.polygons)for(var v:face.vertices()) {
                pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                floor[0]=Math.max(floor[0],point.y*16);
                if(path.contains("/foot")||path.contains("/hind")||path.contains("/fore"))
                    floor[1]=Math.max(floor[1],point.y*16);
            }
        });
        assertEquals(24,floor[0],.012F,name+" ground "+frame);
        assertEquals(24,floor[1],.012F,name+" feet "+frame);
    }

    @Test void everyBiteKeepsFeetOnTheFloorFromBothStances() {
        var pika=new PikaRenderer.Model(PikaRenderer.Model.layer().bakeRoot());
        var jerboa=new JerboaRenderer.Model(JerboaRenderer.Model.layer().bakeRoot());
        var p=new PikaRenderer.State();
        var j=new JerboaRenderer.State();
        p.grounded=j.grounded=true;
        for(boolean kit:new boolean[]{false,true}) {
            var hare=new SnowshoeHareModel((kit?SnowshoeHareModel.createLeveretLayer():SnowshoeHareModel.createBodyLayer()).bakeRoot(),kit);
            var h=new SnowshoeHareRenderState();
            h.leveret=kit;
            for(int sit=0;sit<=1;sit++)for(int i=0;i<=48;i++) {
                p.companion.rest=j.companion.rest=h.companion.rest=sit;
                p.companion.phase=j.companion.phase=h.companion.phase=i/48F;
                p.ageInTicks=j.ageInTicks=h.ageInTicks=i+(kit?83:0);
                pika.setupAnim(p);
                jerboa.setupAnim(j);
                hare.setupAnim(h);
                supported(pika.root(),"pika",i);
                supported(jerboa.root(),"jerboa",i);
                supported(hare.root(),kit?"leveret":"hare",i);
            }
        }
    }

    @Test void pikaCupsAndPerksJerboaWipesAndHareAlternatesEars() {
        var pika=new PikaRenderer.Model(PikaRenderer.Model.layer().bakeRoot());
        var jerboa=new JerboaRenderer.Model(JerboaRenderer.Model.layer().bakeRoot());
        var hare=new SnowshoeHareModel(SnowshoeHareModel.createBodyLayer().bakeRoot(),false);
        var p=new PikaRenderer.State();
        var j=new JerboaRenderer.State();
        var h=new SnowshoeHareRenderState();
        p.grounded=j.grounded=true;
        pika.setupAnim(p);
        var fore=pika.fore_l.storePose();
        p.companion.phase=.27F;
        pika.setupAnim(p);
        assertTrue(pika.fore_r.x-pika.fore_l.x<1.5F&&pika.body.xRot<-.5F);
        p.companion.phase=.79F;
        pika.setupAnim(p);
        assertTrue(pika.head.zRot>.16F);
        p.companion.phase=0;
        pika.setupAnim(p);
        assertEquals(fore,pika.fore_l.storePose());
        j.companion.phase=.68F;
        jerboa.setupAnim(j);
        assertTrue(jerboa.paw_r.xRot<jerboa.paw_l.xRot-.8F);
        h.companion.phase=.23F;
        hare.setupAnim(h);
        assertTrue(hare.part("ear_l").xRot<hare.part("ear_r").xRot-.7F);
        h.companion.phase=.42F;
        hare.setupAnim(h);
        assertTrue(hare.part("ear_r").xRot<hare.part("ear_l").xRot-.7F);
    }
}
