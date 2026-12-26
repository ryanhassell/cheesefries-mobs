package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Narwhal.Work;

import static org.junit.jupiter.api.Assertions.*;

class NarwhalSweepPoseTests {
    private final ModelPart root=NarwhalModel.createBodyLayer().bakeRoot();
    private final NarwhalModel model=new NarwhalModel(root);

    private Vector3f tip(Work work,float sweep,float strike) {
        var s=new NarwhalRenderState();
        s.tusked=true;
        s.individual=.375F;
        s.ageInTicks=1244;
        s.work=work;
        s.sweep=sweep;
        s.stunSweep=strike;
        model.setupAnim(s);
        var v=new Vector3f();
        root.visit(new PoseStack(),(pose,path,index,cube)->{
            if(path.endsWith("/tusk4")) pose.pose().transformPosition(0,0,cube.minZ/16,v);
        });
        return v.set(v.x,1.501F-v.y,-v.z);
    }

    @Test void strikeDoesNotTurnIntoASparOnTheFirstReleaseFrame() {
        var hit=tip(Work.STUN,1,1);
        var spar=tip(Work.SPAR,1,0);
        assertTrue(hit.distance(spar)>1,"retain both full poses");
        // Adjacent ticks sampled at partial 1 and 0 have the same age and eased weights.
        assertEquals(0,hit.distance(tip(Work.CRUISE,1,1)),.00001F);
        assertEquals(0,spar.distance(tip(Work.CRUISE,1,0)),.00001F);
        assertEquals(0,tip(Work.STUN,.64F,.64F).distance(tip(Work.BREATHE,.64F,.64F)),.00001F);
    }

    @Test void sparBendFollowsTheSweepEvenAtTheLastLink() {
        var link=root.getChild("body").getChild("head").getChild("melon");
        for(int i=0;i<NarwhalModel.TUSK_LINKS;i++) link=link.getChild("tusk"+i);
        tip(Work.CRUISE,0,0);
        float base=link.xRot;
        for(int frame=0;frame<=20;frame++) {
            float amount=frame/20F;
            tip(Work.SPAR,amount,0);
            assertEquals(base+.05F*amount,link.xRot,.00001F);
            tip(Work.CRUISE,1,1-amount);
            assertEquals(base+.05F*amount,link.xRot,.00001F);
        }
    }
}
