package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.BirdFlock;
import static org.junit.jupiter.api.Assertions.*;

class ButterflyFlushPoseTests {
    private final ButterflyModel model=new ButterflyModel(ButterflyModel.createBodyLayer().bakeRoot());
    private final FlockRenderState s=new FlockRenderState();
    private final PoseStack transforms=new PoseStack();
    private ModelPart sprite(int i) {return model.root().getChild("m"+i);}
    private float clearance(ModelPart group) {
        var spread=group.getChild("spread");
        var folded=group.getChild("folded");
        assertNotEquals(spread.visible,folded.visible);
        transforms.pushPose();
        group.translateAndRotate(transforms);
        float[] bottom={-100};
        (spread.visible?spread:folded).visit(transforms,(pose,path,i,cube)->{
            for(var face:cube.polygons)for(var v:face.vertices()) {
                var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                bottom[0]=Math.max(bottom[0],p.y);
            }
        });
        transforms.popPose();
        return 24-bottom[0];
    }

    @Test void waveStartsOnTheNearSideAndInitiallyMovesAwayFromTheVisitor() {
        s.count=30;
        s.seed=91;
        s.ageInTicks=67;
        for(int side=0;side<4;side++) {
            s.fx=side==0?1:side==1?-1:0;
            s.fz=side==2?1:side==3?-1:0;
            s.butterflyFlight=0;
            s.mode=BirdFlock.Mode.FEED;
            model.setupAnim(s);
            float[] along=new float[30],floor=new float[30];
            for(int i=0;i<30;i++) {
                along[i]=(sprite(i).x*s.fx-sprite(i).z*s.fz)/16;
                floor[i]=sprite(i).y;
            }
            s.mode=BirdFlock.Mode.WHEEL;
            s.butterflyFlight=.31F;
            model.setupAnim(s);
            float near=0,far=0,drift=0;
            int a=0,b=0;
            for(int i=0;i<30;i++) {
                float up=floor[i]-sprite(i).y;
                if(along[i]<-.35F) {near+=up;a++;}
                if(along[i]>.35F) {far+=up;b++;}
                drift+=(sprite(i).x*s.fx-sprite(i).z*s.fz)/16-along[i];
            }
            assertTrue(a>0&&b>0&&near/a>far/b+1);
            assertTrue(drift>1);
        }
    }

    @Test void actualPanelsStayClearOfTheGroundAndReturnToTheirOwnSeat() {
        s.count=30;
        s.seed=91;
        s.ageInTicks=67;
        model.setupAnim(s);
        float[] x=new float[30],z=new float[30],lastY=new float[30];
        for(int i=0;i<30;i++) {
            x[i]=sprite(i).x;
            z[i]=sprite(i).z;
            lastY[i]=sprite(i).y;
        }
        for(int tick=0;tick<=38;tick++) {
            s.mode=tick<=14?BirdFlock.Mode.WHEEL:BirdFlock.Mode.FEED;
            s.butterflyFlight=tick<=14?tick/14F:(38-tick)/24F;
            s.ageInTicks=67+tick;
            model.setupAnim(s);
            for(int i=0;i<30;i++) {
                var member=sprite(i);
                float gap=clearance(member);
                assertTrue(gap>=0);
                if(tick==0||tick==38) {
                    assertTrue(gap<.5F);
                    assertEquals(x[i],member.x,.0001);
                    assertEquals(z[i],member.z,.0001);
                }
                if(tick==14)assertTrue(gap>14);
                assertTrue(Math.abs(member.y-lastY[i])<6);
                lastY[i]=member.y;
            }
        }
    }

    @Test void landingFollowsTheShelfWithoutDroppingMembersOrChangingFullFlight() {
        s.mode=BirdFlock.Mode.FEED;
        s.ageInTicks=72;
        for(int count:new int[]{12,30})for(int mask=0;mask<512;mask++) {
            if((mask&16)!=0)continue;
            s.count=count;
            s.seed=mask+91;
            s.butterflyEdges=mask;
            model.setupAnim(s);
            for(int i=0;i<30;i++) {
                var g=sprite(i);
                assertEquals(i<count,g.visible);
                if(!g.visible)continue;
                // Conservative square enclosing the rotated .25-block sprite.
                for(int corner=0;corner<4;corner++) {
                    int dx=Math.floorDiv((int)Math.floor(g.x+8+((corner&1)==0?-2.84:2.84)),16);
                    int dz=Math.floorDiv((int)Math.floor(-g.z+8+((corner&2)==0?-2.84:2.84)),16);
                    assertEquals(0,mask&(1<<(4+dx+3*dz)));
                }
            }
        }
        s.mode=BirdFlock.Mode.WHEEL;
        s.butterflyFlight=1;
        s.butterflyEdges=0;
        model.setupAnim(s);
        var open=sprite(0).storePose();
        s.butterflyEdges=0b111101111;
        model.setupAnim(s);
        assertEquals(open,sprite(0).storePose());
    }

    @Test void meadowSixStayAirborneAndDoNotInheritAnotherCloudsMotion() {
        s.mode=BirdFlock.Mode.ROOST;
        s.count=6;
        s.ageInTicks=180;
        model.setupAnim(s);
        var first=sprite(0).storePose();
        var second=new FlockRenderState();
        second.mode=BirdFlock.Mode.WHEEL;
        second.butterflyFlight=.6F;
        second.count=30;
        model.setupAnim(second);
        model.setupAnim(s);
        assertEquals(first,sprite(0).storePose());
        for(int i=0;i<30;i++) {
            assertEquals(i<6,sprite(i).visible);
            if(i<6)assertTrue(clearance(sprite(i))>6);
        }
        s.mode=BirdFlock.Mode.WHEEL;
        model.setupAnim(s);
        assertEquals(first,sprite(0).storePose());
        s.butterflyFlight=1;
        model.setupAnim(s);
        assertEquals(.48F,(first.y()-sprite(0).y)/16,.001);
        assertEquals(.72F,(first.z()-sprite(0).z)/16,.001);
        s.mode=BirdFlock.Mode.ROOST;
        s.butterflyFlight=0;
        model.setupAnim(s);
        assertEquals(first,sprite(0).storePose());
    }
}
