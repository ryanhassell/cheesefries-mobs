package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.BirdFlock;
import org.realisticworldgen.fabric.fauna.MacawSites;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MacawBankPoseTests {
    private final MacawModel model=new MacawModel(MacawModel.createBodyLayer().bakeRoot());
    private final FlockRenderState state=new FlockRenderState();
    private final PoseStack stack=new PoseStack();
    private final Vector3f point=new Vector3f();

    @Test void clayGetsOneBiteAndLateriteTwoScrapesWithTheFeetAgainstTheBank() {
        state.mode=BirdFlock.Mode.ROOST;
        state.count=1;
        state.origin=new BlockPos(-5,100,4);
        var air=state.origin.offset(2,-1,3);
        for(var face:Direction.Plane.HORIZONTAL)for(boolean red:new boolean[]{false,true}) {
            state.face=face;
            state.perches=List.of(new MacawSites.Landing(air,face,red));
            int bites=0;
            boolean touching=false;
            for(int i=0;i<=64;i++) {
                state.ageInTicks=(float)((i*Math.TAU/64-FlockDraw.flapPhase(state.seed,0)+Math.TAU)/.18);
                model.setupAnim(state);
                float[] gap={1,1,1};
                model.root().getChild("m0").visit(stack,(pose,path,index,cube)->{
                    int part=path.endsWith("foot_l")?0:path.endsWith("foot_r")?1:path.endsWith("hook")?2:-1;
                    for(var poly:cube.polygons)for(var v:poly.vertices()) {
                        pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                        float x=point.x-2,z=-point.z-3,height=2.5F-point.y;
                        float distance=.5F-x*face.getStepX()-z*face.getStepZ();
                        assertTrue(distance>=0&&distance<1&&height>0&&height<1);
                        assertTrue(Math.abs(x*face.getStepZ()-z*face.getStepX())<.5F);
                        if(part>=0)gap[part]=Math.min(gap[part],distance);
                    }
                });
                assertTrue(gap[0]<.002F&&gap[1]<.002F);
                if(gap[2]<.009F&&!touching)bites++;
                touching=gap[2]<.009F;
            }
            assertEquals(red?2:1,bites);
        }
    }

    @Test void losingASeatReleasesTheFeetAndOpensTheWings() {
        state.count=2;
        state.mode=BirdFlock.Mode.ROOST;
        state.face=Direction.WEST;
        state.perches=List.of(new MacawSites.Landing(BlockPos.ZERO,state.face,true));
        model.setupAnim(state);
        var bird=model.root().getChild("m0").getChild("body");
        assertTrue(bird.getChild("foot_l").z<0);
        assertTrue(model.root().getChild("m1").getChild("body").getChild("wing_l").zRot>1);
        state.perches=List.of();
        model.setupAnim(state);
        assertTrue(bird.getChild("wing_l").zRot>1);
        assertTrue(bird.getChild("foot_l").z>0);
        state.face=Direction.UP;
        state.perches=List.of(new MacawSites.Landing(BlockPos.ZERO,Direction.UP));
        model.setupAnim(state);
        assertEquals(0,bird.getChild("wing_l").zRot);
        assertEquals(-4.2F,bird.y,.0001F);
    }
}
