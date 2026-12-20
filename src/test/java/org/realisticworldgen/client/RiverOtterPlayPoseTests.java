package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.RiverOtter;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;

import static org.junit.jupiter.api.Assertions.*;

class RiverOtterPlayPoseTests {
    @BeforeAll static void setup() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final ModelPart big=RiverOtterModel.createBodyLayer().bakeRoot();
    private final ModelPart small=RiverOtterPupModel.createBodyLayer().bakeRoot();
    private final RiverOtterRig adult=new RiverOtterModel(big),pup=new RiverOtterPupModel(small);

    private static RiverOtterRenderState sample(boolean young,int tick) {
        var s=new RiverOtterRenderState();
        s.doing=Doing.PLAY;
        s.isBaby=young;
        s.swim=1;
        s.phase=(int)(tick*100F/RiverOtter.PLAY_TICKS)*.01F;
        s.bank=RiverOtter.playBank(young,s.phase);
        s.ageInTicks=125+tick;
        return s;
    }

    @Test void pupWatchesThenAnswersEachShoulderRollFromTheOtherSide() {
        for(int lead:new int[]{12,30}) {
            adult.setupAnim(sample(false,lead));
            pup.setupAnim(sample(true,lead));
            assertTrue(adult.body.zRot>.45F&&adult.neck.yRot<-.1F);
            assertTrue(Math.abs(pup.body.zRot)<.2F);
            adult.setupAnim(sample(false,lead+7));
            pup.setupAnim(sample(true,lead+7));
            assertTrue(pup.body.zRot<-.6F&&pup.neck.yRot>.25F);
            assertTrue(Math.abs(adult.body.zRot)<.15F);
        }
        assertEquals(.5F,pup.body.xScale);
        for(int t:new int[]{0,RiverOtter.PLAY_TICKS}) {
            assertEquals(0,sample(false,t).bank);
            assertEquals(0,sample(true,t).bank);
        }
    }

    @Test void rollsAreContinuousAndBodiesPawsAndMuzzlesStayApart() {
        float gap=100;
        for(int i=0;i<8;i++) {
            float lastA=0,lastP=0,bankA=0,bankP=0;
            for(int tick=0;tick<=RiverOtter.PLAY_TICKS;tick++) {
                var a=sample(false,tick);
                var p=sample(true,tick);
                a.surfaced=p.surfaced=i%2;
                a.individual=i/8F;
                p.individual=1-i/8F;
                a.bank=bankA=RiverOtter.easeBank(bankA,a.bank);
                p.bank=bankP=RiverOtter.easeBank(bankP,p.bank);
                adult.setupAnim(a);
                pup.setupAnim(p);
                assertTrue(Math.abs(adult.body.zRot-lastA)<.11F);
                assertTrue(Math.abs(pup.body.zRot-lastP)<.17F);
                lastA=adult.body.zRot;
                lastP=pup.body.zRot;
                float reach=insideEdge(big,.16F*a.bank,1)+insideEdge(small,-.16F*p.bank,-1);
                gap=Math.min(gap,1.15F*16-reach);
            }
        }
        assertTrue(gap>0,"overlap at minimum gap "+gap);
    }

    private static float insideEdge(ModelPart root,float bend,int side) {
        float[] edge={0};
        var point=new Vector3f();
        root.visit(new PoseStack(),(pose,path,index,cube)->{
            for(var face:cube.polygons) for(var v:face.vertices()) {
                pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                float x=(point.x-bend*point.z)*16/(float)Math.sqrt(1+bend*bend);
                edge[0]=Math.max(edge[0],side*x);
            }
        });
        return edge[0];
    }

    @Test void noResidualTwistInTheCatchSlideOrGroomingPoses() {
        for(boolean young:new boolean[]{true,false}) {
            var model=young?pup:adult;
            var s=sample(young,young?19:12);
            model.setupAnim(s);
            for(var next:new Doing[]{Doing.CHASE,Doing.BROWSE,Doing.GROOM,Doing.SLIDE}) {
                s.doing=next;
                s.bank=1;
                model.setupAnim(s);
                float roll=model.body.zRot,turn=model.neck.yRot;
                s.bank=0;
                model.setupAnim(s);
                assertEquals(roll,model.body.zRot,1e-6);
                assertEquals(turn,model.neck.yRot,1e-6);
            }
            s.doing=Doing.PLAY;
            s.bank=1;
            s.swim=0;
            assertEquals(0,s.playBank());
            s.swim=s.slide=1;
            assertEquals(0,s.playBank());
        }
    }
}
