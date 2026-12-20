package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WalrusShelterPoseTests {
    private record Piece(String path,AABB box) {}

    private static final class Pose {
        final ModelPart root=WalrusModel.createBodyLayer().bakeRoot();
        final WalrusModel model=new WalrusModel(root);
        final WalrusRenderState state=new WalrusRenderState();
        final List<Piece> shape=new ArrayList<>();

        void pose(boolean baby,int side,float amount,float doze,float time) {
            state.isBaby=baby;
            state.ageScale=baby?.5F:1;
            state.ageInTicks=time;
            state.doze=doze;
            state.hauled=1;
            state.individual=baby?.8F:.25F;
            state.shelter=amount*side*(baby?-1:1);
            model.setupAnim(state);
            shape.clear();
            root.visit(new PoseStack(),(part,path,index,cube)->{
                var min=new Vector3f(Float.POSITIVE_INFINITY);
                var max=new Vector3f(Float.NEGATIVE_INFINITY);
                var p=new Vector3f();
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    part.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p);
                    if(baby) p.add(side*1.19F,0,1.14F);
                    min.min(p);
                    max.max(p);
                }
                shape.add(new Piece(path,new AABB(min.x,min.y,min.z,max.x,max.y,max.z)));
            });
            assertEquals(1.5,shape.stream().mapToDouble(p->p.box.maxY).max().orElseThrow(),.00001,"ground contact");
        }
        AABB part(String name) {
            return shape.stream().filter(p->p.path.endsWith("/"+name)).findFirst().orElseThrow().box;
        }
    }

    @Test void bothSidesClearTheTusksAsTheCalfSettlesAndWakes() {
        var cow=new Pose();
        var calf=new Pose();
        for(int side:new int[]{1,-1}) for(int i=0;i<160;i++) {
            float amount=Math.min(1,Math.min(i/25F,(159-i)/9F));
            cow.pose(false,side,amount,i%2,i);
            calf.pose(true,side,amount,(i+1)%2,i);
            for(var a:cow.shape) for(var b:calf.shape) {
                if(a.path.contains("tooth")||b.path.contains("tooth")||b.path.contains("/arm"))
                    assertFalse(a.box.intersects(b.box),()->"contact "+a+" and "+b+" at "+amount);
            }
            if(amount==1) {
                double near=side>0?calf.part("pad").minX:-calf.part("pad").maxX;
                assertTrue(near>.52&&near<.73,"muzzle beside flank "+near);
            }
        }
    }

    @Test void calfHasHalfScaleAndAdultRegainsFullTusksOnTheSameRig() {
        var p=new Pose();
        p.pose(false,1,0,0,0);
        AABB adult=p.part("toothL");
        double width=p.part("body").getXsize();
        p.pose(true,1,0,0,0);
        assertEquals(.5*width,p.part("body").getXsize(),.00001);
        assertTrue(p.part("toothL").getYsize()<.15*adult.getYsize());
        p.pose(true,-1,1,1,4);
        p.pose(false,1,0,0,0);
        assertEquals(adult,p.part("toothL"));
    }

    @Test void smallFlippersStayPlantedThroughTheApproach() {
        var calf=new Pose();
        var adult=new Pose();
        for(int i=0;i<60;i++) {
            adult.state.walkAnimationPos=i*.1F;
            calf.state.walkAnimationPos=BabyWalk.vanilla(i*.05F,true);
            adult.state.walkAnimationSpeed=calf.state.walkAnimationSpeed=.6F;
            calf.pose(true,1,0,0,i);
            adult.pose(false,1,0,0,i);
            assertEquals(.5*adult.part("armL").getZsize(),calf.part("armL").getZsize(),.00001);
        }
    }
}
