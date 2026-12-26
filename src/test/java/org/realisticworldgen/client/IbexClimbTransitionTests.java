package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.WalkAnimationState;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Ibex;

import static org.junit.jupiter.api.Assertions.*;

class IbexClimbTransitionTests {
    private final ModelPart root=IbexModel.createBodyLayer().bakeRoot();
    private final IbexModel model=new IbexModel(root);
    private final IbexRenderState state=new IbexRenderState();

    private Vector3f[] points() {
        model.setupAnim(state);
        var out=new Vector3f[4];
        root.visit(new PoseStack(),(pose,path,index,cube)->{
            int i=switch(path.substring(path.lastIndexOf('/')+1)) {
                case "muzzle" -> 0;
                case "horn_left3" -> 1;
                case "hoof0" -> 2;
                case "hoof3" -> 3;
                default -> -1;
            };
            if(i>=0)out[i]=pose.pose().transformPosition((cube.minX+cube.maxX)/32,cube.maxY/16,cube.minZ/16,new Vector3f());
        });
        return out;
    }

    @Test void changingWorkCannotSnapTheHeadHornsOrFeetDuringAStride() {
        for(boolean kid:new boolean[]{false,true}) {
            state.male=true;
            state.kid=state.isBaby=kid;
            var walk=new WalkAnimationState();
            float amount=0;
            Vector3f[] last=null;
            for(int tick=0;tick<25;tick++) {
                boolean up=tick>=5&&tick<7||tick>=11&&tick<19;
                state.work=up?Ibex.Work.CLIMB:Ibex.Work.WALK;
                float end=Math.clamp(amount+(up?.25F:-.25F),0,1);
                walk.update(up?.68F:.42F,.4F,kid?3:1);
                for(int frame=0;frame<=3;frame++) {
                    float p=frame/3F;
                    state.climb=Mth.lerp(p,amount,end);
                    state.ageInTicks=120+tick+p;
                    state.walkAnimationPos=walk.position(p);
                    state.walkAnimationSpeed=walk.speed(p);
                    var now=points();
                    if(last!=null)for(int i=0;i<now.length;i++) {
                        if(kid&&i==1)continue;
                        if(frame==0)assertEquals(0,last[i].distance(now[i]),.0001F);
                        else if(i<2)assertTrue(last[i].distance(now[i])<.10F);
                    }
                    last=now;
                }
                amount=end;
            }
        }
    }

    @Test void fullClimbAndWalkRetainTheAuthoredPoses() {
        state.male=true;
        state.walkAnimationSpeed=.8F;
        for(boolean up:new boolean[]{false,true})for(int i=0;i<48;i++) {
            state.walkAnimationPos=i*.15F;
            state.work=up?Ibex.Work.CLIMB:Ibex.Work.WALK;
            state.climb=-1;
            var authored=points();
            state.climb=up?1:0;
            assertArrayEquals(authored,points());
        }
    }
}
