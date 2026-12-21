package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.Brood;

import static org.junit.jupiter.api.Assertions.*;

class WoodpeckerAlarmPoseTests {
    @Test void nestlingFitsTheOpeningAndWithdrawsWithoutMovingThePin() {
        var root=WoodpeckerModel.createBodyLayer().bakeRoot();
        var model=new WoodpeckerModel(root);
        var s=new WoodpeckerRenderState();
        var head=root.getChild("body").getChild("neck0").getChild("head");
        var upper=head.getChild("bill_upper");
        var lower=head.getChild("bill_lower");
        var stack=new PoseStack();
        var point=new Vector3f();
        s.hole=s.chick=1;
        // OPEN hollow is six wide, eight high and eleven deep.
        var pos=new BlockPos(-16,72,15);
        for(int rank=0;rank<4;rank++) {
            var mouth=Vec3.atCenterOf(pos).relative(Direction.NORTH,.5);
            var pin=Brood.pin(BirdNestBlock.Kind.HOLLOW,pos,Direction.NORTH,mouth,.25,rank);
            double lateral=16*(pin.point().x-mouth.x);
            double depth=16*(pin.point().z-mouth.z);
            s.individual=rank*.23F;
            for(int i=0;i<100;i++) {
                s.ageInTicks=i*.5F;
                s.beg=i<10||i>=80?1:0;
                s.retreat=Math.clamp(Math.min((i-10)/6F,(80-i)/20F),0,1);
                model.setupAnim(s);
                float[] front={20};
                root.visit(stack,(pose,path,index,cube)->{
                    boolean bill=path.endsWith("/bill_upper")||path.endsWith("/bill_lower");
                    if(!bill&&!path.endsWith("/head")&&!path.contains("/tail")&&!path.equals("/body"))return;
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                        double behind=depth+16*point.z;
                        double high=24-16*point.y;
                        assertTrue(high>=0&&high<=8,()->path+" height "+high);
                        assertTrue(behind<=11,()->path+" depth "+behind);
                        assertTrue(Math.abs(lateral+16*point.x)<=3,()->path+" side "+(lateral+16*point.x));
                        if(bill)front[0]=Math.min(front[0],(float)behind);
                    }
                });
                if(s.beg>0) {
                    assertTrue(front[0]<-1);
                    assertTrue(lower.xRot-upper.xRot>.3F);
                }
                if(s.retreat==1) {
                    assertTrue(front[0]>.3F);
                    assertEquals(0,upper.xRot,.0001);
                    assertEquals(0,lower.xRot,.0001);
                }
            }
        }
    }

    @Test void adultAndFledgedBirdKeepTheirOriginalPosesAfterAModelReuse() {
        var root=WoodpeckerModel.createBodyLayer().bakeRoot();
        var model=new WoodpeckerModel(root);
        var s=new WoodpeckerRenderState();
        s.retreat=s.hole=s.chick=1;
        model.setupAnim(s);
        var body=root.getChild("body");
        assertTrue(body.xScale<1);
        s.chick=0;
        model.setupAnim(s);
        assertEquals(1,body.xScale);
        assertEquals(1,body.getChild("tail0").zScale);
        assertEquals(WoodpeckerModel.HOLE_Z,body.z);
        s.chick=1;
        s.hole=0;
        s.fly=1;
        model.setupAnim(s);
        assertEquals(1,body.xScale);
        assertEquals(WoodpeckerModel.FLY_Y,body.y);
    }
}
