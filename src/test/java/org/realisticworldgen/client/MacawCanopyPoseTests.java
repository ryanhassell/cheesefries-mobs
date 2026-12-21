package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.BirdFlock;
import org.realisticworldgen.fabric.fauna.MacawSites;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MacawCanopyPoseTests {
    private final MacawModel model=new MacawModel(MacawModel.createBodyLayer().bakeRoot());
    private final FlockRenderState s=new FlockRenderState();

    @Test void hookReachesTheRaisedWing() {
        s.mode=BirdFlock.Mode.ROOST;
        s.count=1;
        s.perches=List.of(new MacawSites.Landing(BlockPos.ZERO,Direction.UP));
        var stack=new PoseStack();
        var tip=new Matrix4f();
        var wing=new Matrix4f();
        var point=new Vector3f();
        for(int seed=0;seed<4;seed++) {
            s.seed=seed;
            float phase=FlockDraw.flapPhase(seed,0);
            int side=phase<Math.PI?1:-1;
            String target=side==1?"wing_l":"wing_r";
            float near=100,far=-100;
            for(int i=0;i<=176;i++) {
                s.ageInTicks=400-32*phase+i*.25F;
                model.setupAnim(s);
                model.root().getChild("m0").visit(stack,(pose,path,index,cube)->{
                    if(path.endsWith("hook"))tip.set(pose.pose());
                    if(path.endsWith(target))wing.set(pose.pose());
                });
                wing.invert().mul(tip);
                float gap=100;
                for(int x=-8;x<=8;x++)for(int y=0;y<=4;y++)for(int z=0;z<=4;z++) {
                    wing.transformPosition(x/128F,(y*.5F-.39F)/16,(z*.25F-.75F)/16,point).mul(16);
                    float dx=Math.abs(point.x+side*.5F)-.5F;
                    float dy=Math.abs(point.y-2.5F)-2.5F;
                    float dz=Math.abs(point.z-5)-5;
                    gap=Math.min(gap,Math.max(dx,Math.max(dy,dz)));
                }
                near=Math.min(near,gap);
                if(i>=48&&i<=128)far=Math.max(far,gap);
            }
            assertTrue(near>=0&&near<.08F,"closest hook gap "+near);
            assertTrue(far>.4F&&far<.65F,"release "+far);
        }
    }

    @Test void feetStayPlantedAndTheWholeBirdFitsItsOwnSeatDuringPreening() {
        s.mode=BirdFlock.Mode.ROOST;
        s.count=1;
        s.origin=new BlockPos(-17,99,23);
        s.perches=List.of(new MacawSites.Landing(s.origin.offset(2,1,-3),Direction.UP));
        var stack=new PoseStack();
        var point=new Vector3f();
        var first=model.root().getChild("m0");
        var head=first.getChild("body").getChild("head");
        boolean left=false,right=false;
        for(int seed=0;seed<12;seed++) {
            s.seed=seed;
            float phase=FlockDraw.flapPhase(seed,0);
            float last=0;
            for(int i=0;i<=100;i++) {
                s.ageInTicks=400-32*phase-3+i*.5F;
                model.setupAnim(s);
                float[] bottom={1,1};
                first.visit(stack,(pose,path,index,cube)->{
                    int part=path.endsWith("foot_l")?0:path.endsWith("foot_r")?1:-1;
                    for(var poly:cube.polygons)for(var v:poly.vertices()) {
                        pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                        float x=point.x-2,z=-point.z+3,y=.5F-point.y;
                        assertTrue(Math.abs(x)<=.5F&&Math.abs(z)<=.5F&&y>=-.0001F&&y<1,path);
                        if(part>=0)bottom[part]=Math.min(bottom[part],y);
                    }
                });
                assertEquals(0,bottom[0],.0001F);
                assertEquals(0,bottom[1],.0001F);
                if(i>0)assertTrue(Math.abs(head.yRot-last)<.18F);
                last=head.yRot;
                left|=head.yRot>1.7F;
                right|=head.yRot< -1.7F;
            }
        }
        assertTrue(left&&right);
    }

    @Test void unseatedMembersStillCircleAndTheWholeGroupCanFlush() {
        s.mode=BirdFlock.Mode.ROOST;
        s.count=20;
        s.perches=List.of(new MacawSites.Landing(BlockPos.ZERO,Direction.UP));
        model.setupAnim(s);
        var body=model.root().getChild("m0").getChild("body");
        assertEquals(-3.25F,body.z);
        for(int i=1;i<s.count;i++) {
            var group=model.root().getChild("m"+i);
            assertTrue(group.y<24-3*16);
            assertTrue(group.getChild("body").getChild("wing_l").zRot>1);
        }
        s.perches=List.of();
        model.setupAnim(s);
        assertTrue(body.getChild("wing_l").zRot>1);
        s.perches=List.of(new MacawSites.Landing(BlockPos.ZERO,Direction.UP));
        s.mode=BirdFlock.Mode.WHEEL;
        model.setupAnim(s);
        assertEquals(0,body.z);
        assertTrue(body.getChild("wing_l").zRot>1);
        assertTrue(body.getChild("foot_l").xRot>1);
    }
}
