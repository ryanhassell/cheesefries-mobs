package org.realisticworldgen.client;

import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Badger;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;

import static org.junit.jupiter.api.Assertions.*;

class BadgerDuskPoseTests {
    @Test void aSingleNoseLiftAndScratchBoutGiveWayToTheForepaws() {
        var body=BadgerModel.createBodyLayer().bakeRoot();
        var model=new BadgerModel(body,false);
        var torso=body.getChild("body");
        var head=torso.getChild("skull");
        var paw=torso.getChild("leg_hr");
        var state=new BadgerRenderState();
        for(var face:new Direction[]{Direction.UP,Direction.EAST}) {
            float resting=0;
            for(int t=0;t<Badger.SETT_GROOM_TICKS;t++) {
                BadgerRenderer.fill(state,Doing.GROOM,false,false,0,0,0,t/(float)Badger.SETT_GROOM_TICKS,face,.25F,false);
                state.ageInTicks=t;
                model.setupAnim(state);
                if(t==0)resting=head.xRot;
                if(t==12)assertTrue(head.xRot<resting-.20F,"nose lifts first");
                if(t==38)assertTrue(paw.xRot<-.8F,"hind paw reaches after the sniff");
                if(t==79)assertEquals(0,paw.xRot,.01F,"hind paw returns");
            }
            BadgerRenderer.fill(state,Doing.DIG,false,false,0,0,0,.5F,face,.25F,false);
            state.ageInTicks=80;
            model.setupAnim(state);
            assertEquals(BadgerRenderState.State.DIG,state.state);
            assertTrue(Math.abs(torso.getChild("leg_fl").xRot-torso.getChild("leg_fr").xRot)>.5F);
            assertEquals(0,torso.xRot+paw.xRot,.01F,"hind leg planted while the body leans into the dig");
        }
    }
}
