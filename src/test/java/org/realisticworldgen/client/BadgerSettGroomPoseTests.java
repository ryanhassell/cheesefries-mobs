package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Badger;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.BadgerRenderState.State.*;

class BadgerSettGroomPoseTests {
    private static final class Rig {
        final BadgerRenderState state=new BadgerRenderState();
        final ModelPart root,body,head;
        final BadgerModel model;
        final Vector3f point=new Vector3f();
        final PoseStack poses=new PoseStack();
        float min,plant,raised,nose;

        Rig(boolean cub) {
            root=(cub?BadgerModel.createCubLayer():BadgerModel.createBodyLayer()).bakeRoot();
            model=new BadgerModel(root,cub);
            body=root.getChild("body");
            head=body.getChild("skull");
            state.cub=state.isBaby=cub;
            state.mouthFace=Direction.EAST;
            state.state=GROOM;
        }

        void frame(float tick) {
            state.phase=tick/Badger.SETT_GROOM_TICKS;
            state.ageInTicks=200+tick;
            model.setupAnim(state);
            min=raised=nose=10;
            plant=0;
            root.visit(poses,(pose,path,index,cube)->{
                float bottom=10;
                for(var face:cube.polygons)for(var vertex:face.vertices()) {
                    pose.pose().transformPosition(vertex.worldX(),vertex.worldY(),vertex.worldZ(),point);
                    bottom=Math.min(bottom,1.5F-point.y);
                }
                min=Math.min(min,bottom);
                if(path.endsWith("leg_hr"))raised=bottom;
                if(path.endsWith("leg_hl")||path.contains("foot_"))plant=Math.max(plant,Math.abs(bottom));
                if(path.endsWith("snout"))nose=bottom;
            });
        }
    }

    @Test void threeScratchesOnPlantedFeetForEachSize() {
        for(boolean cub:new boolean[]{false,true})for(int phase=0;phase<4;phase++) {
            var rig=new Rig(cub);
            rig.state.individual=phase*.25F;
            rig.state.yRot=phase<2?-45:45;
            float previous=0;
            int strokes=0;
            boolean up=false;
            for(int i=0;i<=Badger.SETT_GROOM_TICKS*2;i++) {
                rig.frame(i*.5F);
                assertTrue(rig.min>-.001,"floor "+rig.min+" at "+i);
                assertTrue(rig.plant<.001,"sliding support paw "+rig.plant);
                assertTrue(rig.nose>.004,"nose through ground "+rig.nose);
                if(i>0)assertTrue(Math.abs(previous-rig.nose)<.036,"nose jumped at "+i);
                previous=rig.nose;
                boolean lifted=rig.raised>(cub?.025F:.045F);
                if(!up&&lifted)strokes++;
                up=lifted;
            }
            assertEquals(3,strokes);
        }
    }

    @Test void sniffAndShakeSettleIntoTheActualIdlePose() {
        for(boolean cub:new boolean[]{false,true}) {
            var rig=new Rig(cub);
            rig.frame(12);
            assertTrue(rig.head.xRot<-.12F);
            rig.frame(38);
            assertTrue(rig.head.yRot<-.4F);
            rig.frame(62);
            assertTrue(Math.abs(rig.body.getChild("core").yRot)>.02F);
            for(int end:new int[]{0,Badger.SETT_GROOM_TICKS}) {
                rig.state.state=GROOM;
                rig.frame(end);
                float nose=rig.nose,angle=rig.head.yRot;
                rig.state.state=IDLE;
                rig.frame(end);
                assertEquals(nose,rig.nose,.0001F);
                assertEquals(angle,rig.head.yRot,.0001F);
            }
        }
    }

    @Test void aLowGazeDoesNotPitchTheSnoutThroughTheBankOnArrivalOrDeparture() {
        for(boolean cub:new boolean[]{false,true}) {
            var rig=new Rig(cub);
            rig.state.xRot=35;
            for(int step=0;step<=Badger.SETT_GROOM_TICKS*2;step++) {
                rig.frame(step*.5F);
                assertTrue(rig.nose>.003,"snout clearance "+rig.nose+" at "+step);
            }
            float settled=rig.nose;
            rig.state.state=IDLE;
            rig.frame(Badger.SETT_GROOM_TICKS);
            assertEquals(settled,rig.nose,.0001F);
        }
    }

    @Test void aSettFaceDoesNotOverrideRetreatDefenseOrOrdinaryGrooming() {
        assertEquals(EMERGE,BadgerRenderState.stateOf(Doing.GROOM,false,false,.4F,-1,0));
        assertEquals(ENTER,BadgerRenderState.stateOf(Doing.GROOM,false,false,.4F,1,0));
        assertEquals(HIDDEN,BadgerRenderState.stateOf(Doing.GROOM,false,false,1,0,0));
        assertEquals(DISPLAY,BadgerRenderState.stateOf(Doing.GROOM,true,false,0,0,0));
        assertEquals(BITE,BadgerRenderState.stateOf(Doing.GROOM,true,true,0,0,0));
        var rig=new Rig(false);
        rig.state.mouthFace=null;
        rig.frame(0);
        assertEquals(-.20F,rig.body.xRot,.0001F,"ordinary groom");
    }
}
