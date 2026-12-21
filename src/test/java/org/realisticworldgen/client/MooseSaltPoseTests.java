package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.MooseRack;

import static org.junit.jupiter.api.Assertions.*;

class MooseSaltPoseTests {
    @Test void lipSkimsEachSurfaceAndHoovesStayBehindIt() {
        var root=MooseModel.createBodyLayer().bakeRoot();
        var model=new MooseModel(root);
        var s=new MooseRenderState();
        s.male=true;
        s.rack=MooseRack.HARD;
        for(int layers=0;layers<=3;layers++) {
            s.saltLayers=layers;
            float low=1,high=-1,left=1,right=-1;
            for(int i=0;i<=160;i++) {
                s.lick=Math.clamp(Math.min(i/32F,(160-i)/24F),0,1);
                s.ageInTicks=i*.5F;
                model.setupAnim(s);
                var frame=new Contact();
                root.visit(new PoseStack(),frame);
                for(float sole:frame.hooves) assertEquals(24,sole,.01F);
                assertTrue(frame.bottom<=24.01F,"ground "+frame.bottom);
                float space=24-layers*2-frame.overSalt;
                assertTrue(space>=0,"pile "+layers+" frame "+i+" clearance "+space);
                if(s.lick==1) {
                    float gap=24-layers*2-frame.mouth;
                    low=Math.min(low,gap);
                    high=Math.max(high,gap);
                    assertTrue(gap>=0&&gap<.5F,"lip "+gap);
                    assertTrue(frame.reach>1.1&&frame.reach<1.4,"reach "+frame.reach);
                    left=Math.min(left,frame.left);
                    right=Math.max(right,frame.left);
                }
            }
            assertTrue(right-left>.11F,"sideways motion");
            System.out.println("moose: layers="+layers+" gap (model px)="+low+".."+high+" sweep (blocks)="+(right-left));
        }
    }

    @Test void staleSaltSignalCannotOverrideOtherPosesOrCalves() {
        for(boolean calf:new boolean[]{false,true}) {
            var root=(calf?MooseModel.createCalfLayer():MooseModel.createBodyLayer()).bakeRoot();
            var model=new MooseModel(root);
            var s=new MooseRenderState();
            s.isBaby=calf;
            for(var pose:MooseRenderState.Pose.values()) {
                if(!calf&&pose==MooseRenderState.Pose.IDLE)continue;
                s.pose=pose;
                s.lick=0;
                model.setupAnim(s);
                var before=new Contact();
                root.visit(new PoseStack(),before);
                s.lick=1;
                model.setupAnim(s);
                var after=new Contact();
                root.visit(new PoseStack(),after);
                assertEquals(before.mouth,after.mouth);
                assertArrayEquals(before.hooves,after.hooves);
            }
        }
    }

    private static final class Contact implements ModelPart.Visitor {
        final float[] hooves=new float[4];
        final Vector3f v=new Vector3f();
        float bottom,mouth,reach,overSalt,left=1;
        @Override public void visit(PoseStack.Pose pose,String path,int index,ModelPart.Cube cube) {
            for(var face:cube.polygons) for(var corner:face.vertices()) {
                pose.pose().transformPosition(corner.worldX(),corner.worldY(),corner.worldZ(),v).mul(16);
                if(path.startsWith("/body/leg")) {
                    int leg=path.charAt(9)-'0';
                    hooves[leg]=Math.max(hooves[leg],v.y);
                }
                bottom=Math.max(bottom,v.y);
                // Include the allowed stance tolerance around the 1.43-block reach.
                if(-v.z/16>.87F&&Math.abs(v.x/16)<.56F)overSalt=Math.max(overSalt,v.y);
                if(path.endsWith("/muzzle")) {
                    left=Math.min(left,v.x/16);
                    if(v.y>mouth) {mouth=v.y;reach=-v.z/16;}
                }
            }
        }
    }
}
