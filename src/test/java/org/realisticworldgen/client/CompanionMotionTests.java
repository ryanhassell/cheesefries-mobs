package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.MobBehaviour;

import static org.junit.jupiter.api.Assertions.*;

class CompanionMotionTests {
    @Test void aPendingShoulderCannotFollowAnOwnerBeyondReleaseRange() {
        var feet=new net.minecraft.world.phys.Vec3(-15.5,70,4.5);
        for(double side:new double[]{-.407,.407}) {
            var pet=feet.add(side,1.39,0);
            assertTrue(CompanionMotion.withinReach(pet,feet));
            assertTrue(CompanionMotion.withinReach(pet,pet.add(8,0,0)));
            assertFalse(CompanionMotion.withinReach(pet,feet.add(24,0,0)));
            assertFalse(CompanionMotion.withinReach(pet,pet.add(0,-8.01,0)));
            assertFalse(CompanionMotion.withinReach(pet,pet.add(6,0,6)));
        }
    }

    private static void grounded(ModelPart root,String species) {
        var point=new Vector3f();
        float[] floor={Float.NEGATIVE_INFINITY,Float.NEGATIVE_INFINITY};
        root.visit(new PoseStack(),(pose,name,index,cube)->{
            boolean support=!name.contains("tail")&&!name.contains("head");
            for(var face:cube.polygons)for(var v:face.vertices()) {
                pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                floor[0]=Math.max(floor[0],point.y*16);
                if(support)floor[1]=Math.max(floor[1],point.y*16);
            }
        });
        assertEquals(24,floor[0],.02F,species);
        assertEquals(24,floor[1],.02F,species+" balancing on face or tail");
    }

    @Test void aTreatWhileStayingBlendsBackToRestWithoutFloatingOrSinking() {
        var sable=SableModel.createBodyLayer().bakeRoot();
        var squirrel=SquirrelModel.createBodyLayer().bakeRoot();
        var stoat=StoatRenderer.Model.layer().bakeRoot();
        var panda=RedPandaRenderer.Model.layer().bakeRoot();
        var a=new SableModel(sable);
        var b=new SquirrelModel(squirrel);
        var c=new StoatRenderer.Model(stoat);
        var d=new RedPandaRenderer.Model(panda);
        var sa=new SableRenderState();
        var sb=new SquirrelRenderState();
        var sc=new StoatRenderer.State();
        var sd=new RedPandaRenderer.State();
        for(int age=0;age<2;age++)for(int sit=0;sit<2;sit++)for(int tick=1-sit;tick<=47+sit;tick++) {
            sa.kit=sb.isBaby=age==1;
            sa.ageInTicks=sb.ageInTicks=sc.ageInTicks=sd.ageInTicks=70+tick;
            sa.companion.rest=sb.companion.rest=sc.companion.rest=sd.companion.rest=sit;
            sa.companion.phase=sb.companion.phase=sc.companion.phase=sd.companion.phase=tick/48F;
            a.setupAnim(sa);
            b.setupAnim(sb);
            c.setupAnim(sc);
            d.setupAnim(sd);
            grounded(sable,"sable");
            grounded(squirrel,"squirrel");
            grounded(stoat,"stoat");
            grounded(panda,"red panda");
        }
    }

    @Test void sableWipesOneCheekThenCocksItsHeadAndSettles() {
        var root=SableModel.createBodyLayer().bakeRoot();
        var model=new SableModel(root);
        var s=new SableRenderState();
        var body=root.getChild("body");
        var head=body.getChild("head");
        s.companion.rest=1;
        model.setupAnim(s);
        var before=head.storePose();
        s.companion.phase=.61F;
        model.setupAnim(s);
        assertTrue(body.getChild("leg0").xRot<body.getChild("leg1").xRot-.45F);
        s.companion.phase=.81F;
        model.setupAnim(s);
        assertTrue(head.zRot>.2F);
        s.companion.phase=0;
        model.setupAnim(s);
        assertEquals(before,head.storePose());
    }

    @Test void pandaSwapsPawsAndStoatPeeks() {
        var panda=new RedPandaRenderer.Model(RedPandaRenderer.Model.layer().bakeRoot());
        var state=new RedPandaRenderer.State();
        state.companion.phase=.30F;
        panda.setupAnim(state);
        assertTrue(panda.frontR.y<panda.frontL.y);
        state.companion.phase=.57F;
        panda.setupAnim(state);
        assertTrue(panda.frontL.y<panda.frontR.y);
        var stoat=new StoatRenderer.Model(StoatRenderer.Model.layer().bakeRoot());
        var s=new StoatRenderer.State();
        s.companion.phase=.78F;
        stoat.setupAnim(s);
        assertTrue(stoat.head.zRot>.26F&&stoat.head.yRot>.32F);
        s.companion.phase=0;
        stoat.setupAnim(s);
        assertEquals(0,stoat.head.zRot);
    }

    @Test void squirrelRollsFoodFromPawToPawAndGliderBlinksAtTheEnd() {
        var root=SquirrelModel.createBodyLayer().bakeRoot();
        var model=new SquirrelModel(root);
        var state=new SquirrelRenderState();
        var body=root.getChild("body");
        state.companion.phase=.27F;
        model.setupAnim(state);
        assertTrue(body.getChild("arm_l").xRot>body.getChild("arm_r").xRot);
        state.companion.phase=.47F;
        model.setupAnim(state);
        assertTrue(body.getChild("arm_l").xRot<body.getChild("arm_r").xRot);
        var s=new SugarGliderRenderState();
        s.doing=MobBehaviour.Doing.GNAW;
        s.phase=.84F;
        assertTrue(SugarGliderModel.eyesShut(s));
        s.alarm=1;
        assertFalse(SugarGliderModel.eyesShut(s));
        s.alarm=0;
        s.phase=1;
        assertFalse(SugarGliderModel.eyesShut(s));
    }
}
