package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Bison.Work;
import org.realisticworldgen.fabric.mob.WallowGoal;

import static org.junit.jupiter.api.Assertions.*;

class BisonContactTests {
    @Test void sleepingCalfRestsOnFoldedLegsAtBakedScale() { check(true,Work.SLEEP); }
    @Test void sleepingAdultKeepsForelegFurAndBeardOutOfTheFloor() { check(false,Work.SLEEP); }
    @Test void wallowingAdultsAndCalvesKeepContactThroughTheRollAndKick() {
        check(false,Work.WALLOW);
        check(true,Work.WALLOW);
    }
    @Test void loweredHeadsCanCropTurfWhilePawingHoovesStayAboveTheFloor() {
        for(boolean calf:new boolean[]{false,true}) {
            check(calf,Work.GRAZE);
            check(calf,Work.RING);
        }
    }

    @Test void shouldersStayInPlaceAsTheFirstRollBegins() {
        var model=new BisonModel(BisonModel.createBodyLayer().bakeRoot(),false);
        var s=new BisonRenderState();
        s.work=Work.WALLOW;
        s.wallow=(float)WallowGoal.LIE_END/WallowGoal.TOTAL;
        model.setupAnim(s);
        float y=model.rig().y;
        s.wallow+=.0005F;
        model.setupAnim(s);
        assertEquals(y,model.rig().y,.01F);
    }

    private static void check(boolean calf,Work work) {
        var root=(calf?BisonModel.createCalfLayer():BisonModel.createBodyLayer()).bakeRoot();
        var model=new BisonModel(root,calf);
        var s=new BisonRenderState();
        s.isBaby=calf;
        s.work=work;
        var stack=new PoseStack();
        var v=new Vector3f();
        float[] bottom=new float[2];
        boolean rolled=false;
        int steps=work==Work.WALLOW?320:120;
        for(int i=0;i<=steps;i++) {
            s.ageInTicks=i;
            s.ring=s.wallow=(float)i/steps;
            model.setupAnim(s);
            rolled|=model.rig().zRot>3.1F;
            bottom[0]=0;
            root.visit(stack,(t,path,index,cube)->{
                for(var face:cube.polygons) for(var corner:face.vertices()) {
                    t.pose().transformPosition(corner.worldX(),corner.worldY(),corner.worldZ(),v).mul(16);
                    bottom[0]=Math.max(bottom[0],v.y);
                    if(path.endsWith("/muzzle")) bottom[1]=Math.max(bottom[1],v.y);
                }
            });
            // MeshTransformer.scaling includes .009 model pixels of overlap at the calf's feet.
            assertEquals(24F,bottom[0],.015F,(calf?"calf ":"adult ")+work+" frame "+i);
        }
        if(work==Work.WALLOW) assertTrue(rolled,"must still roll all the way over");
        if(work==Work.GRAZE) assertTrue(bottom[1]>=23.4F,"lowest bite at "+bottom[1]);
    }
}
