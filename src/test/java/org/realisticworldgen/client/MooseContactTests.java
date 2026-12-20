package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.MooseRack;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.MooseRenderState.Pose.*;

class MooseContactTests {
    @Test void adultsAndCalvesCanCropBareTurf() { check(GRAZE); }
    @Test void sleepingBellyAndBellClearTheFloorThroughEachBreath() { check(SLEEP); }
    @Test void standingHoovesStayPlantedWhenTheBodyRolls() { check(IDLE); check(BROWSE); check(STAND); }

    private static void check(MooseRenderState.Pose pose) {
        for(boolean calf:new boolean[]{false,true}) {
            var root=(calf?MooseModel.createCalfLayer():MooseModel.createBodyLayer()).bakeRoot();
            var model=new MooseModel(root);
            var s=new MooseRenderState();
            s.pose=pose;
            s.isBaby=calf;
            s.male=!calf;
            s.rack=calf?MooseRack.NONE:MooseRack.HARD;
            for(int i=0;i<160;i++) {
                s.ageInTicks=i*3.125F;
                s.tell=(i%21)/20F;
                s.individual=(i%7)/7F;
                model.setupAnim(s);
                var floor=new Contact();
                root.visit(new PoseStack(),floor);
                String frame=(calf?"calf ":"adult ")+pose+" at "+s.ageInTicks;
                if(pose==GRAZE) {
                    assertTrue(floor.muzzle>=23F,frame+" muzzle y="+floor.muzzle);
                    assertTrue(floor.biteZ<floor.hoofZ-1F,frame+" muzzle must reach ahead of the forelegs");
                }
                if(pose!=SLEEP) for(float sole:floor.soles) assertEquals(24F,sole,.01F,frame);
                else assertTrue(floor.deepest>23.95F,frame+" sleeping above the floor");
                assertTrue(floor.deepest<=24.01F,frame+" "+floor.part+" y="+floor.deepest);
            }
        }
    }

    // The hind sole is on a second link on adults. Count the lowest corner of each box,
    // including the hanging bell, rather than testing a leg pivot or an unrotated length.
    private static final class Contact implements ModelPart.Visitor {
        final Vector3f p=new Vector3f();
        final float[] soles=new float[4];
        float deepest,muzzle,biteZ,hoofZ=Float.POSITIVE_INFINITY;
        String part;
        @Override public void visit(PoseStack.Pose transform,String path,int index,ModelPart.Cube cube) {
            String prefix="/body/leg";
            int leg=path.startsWith(prefix)?path.charAt(prefix.length())-'0':-1;
            for(var face:cube.polygons) for(var corner:face.vertices()) {
                transform.pose().transformPosition(corner.worldX(),corner.worldY(),corner.worldZ(),p).mul(16);
                if(p.y>deepest) { deepest=p.y; part=path; }
                if(leg>=0) {
                    soles[leg]=Math.max(soles[leg],p.y);
                    if(leg<2) hoofZ=Math.min(hoofZ,p.z);
                }
                if(path.endsWith("/muzzle")&&p.y>muzzle) { muzzle=p.y; biteZ=p.z; }
            }
        }
    }
}
