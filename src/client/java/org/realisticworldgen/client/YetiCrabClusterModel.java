package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.YetiCrabCluster;

public final class YetiCrabClusterModel extends EntityModel<YetiCrabClusterRenderState> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"yeti_crab_cluster"),"main");
    public static final int MEMBERS=YetiCrabCluster.DRAW_CAP;
    static final int TW=128,TH=44;
    /** Where the body pivot stands over the floor the crab was built on (24 - 19.9 = 4.1 texels), and the K of the breathing. */
    static final float STAND=19.9F,K=Mth.TWO_PI/40F;
    /** The quarter turn that lays a crab built belly down (+y) on a wall: belly toward the wall (the model's -z), front up (-y). */
    static final float WALL_TURN=-Mth.HALF_PI;
    /** The wall's plane in model units: the entity stands in the water cell next to the wall, a half block (8) in front of it. A crab's leg tips
     *  stand 24 units under its pivot, so the pivot is 24 behind the plane (in the +z direction), and a third of a unit more keeps the feet
     *  off the rock. */
    static final float WALL_Z=-8F,OFF_WALL=.3F;
    /** The middle of the cluster's hitbox, in model units from the model's origin (the feet are at y = 24; the middle is a block up). */
    static final float CENTRE_Y=24F-YetiCrabCluster.HEIGHT/2F*16F;
    /** How far a dropped crab falls in model units over its drop. */
    static final float FALL=40F;

    private static final class Member {
        final ModelPart group,yaw;
        final Rig rig;
        Member(ModelPart root,int i) {
            group=root.getChild("crab"+i);
            yaw=group.getChild("yaw");
            rig=new Rig(yaw.getChild("body"));
        }
    }
    private final Member[] members=new Member[MEMBERS];
    private final float[] at=new float[5];

    public YetiCrabClusterModel(ModelPart root) {
        super(root);
        for(int i=0;i<MEMBERS;i++) members[i]=new Member(root,i);
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        for(int i=0;i<MEMBERS;i++) {
            var group=root.addOrReplaceChild("crab"+i,CubeListBuilder.create(),PartPose.offsetAndRotation(0,CENTRE_Y,WALL_Z+24F+OFF_WALL,WALL_TURN,0,0));
            var yaw=group.addOrReplaceChild("yaw",CubeListBuilder.create(),PartPose.ZERO);
            define(yaw,PartPose.offset(0,STAND,0));
        }
        return LayerDefinition.create(mesh,TW,TH);
    }

    /** Adds one whole crab under the parent as a child called "body", at the given pose (look C, unchanged). */
    static PartDefinition define(PartDefinition parent,PartPose pose) {
        // THE CARAPACE: front 6x3x3, domed centre 8x4x4, rear 6x3x3, laid end to end down z = -5..5.
        var bodyBox=CubeListBuilder.create()
                .texOffs(0,0).addBox(-3,-2,-5,6,3,3)
                .texOffs(18,0).addBox(-4,-3,-2,8,4,4)
                .texOffs(42,0).addBox(-3,-2,2,6,3,3);
        var body=parent.addOrReplaceChild("body",bodyBox,pose);

        // RIGHT ARM (raised and swung well out at rest): merus, then the hairy forearm bent back in, hand, fixed finger,
        // the fringe planes hanging one texel past the forearm at both ends, and the hinged dactyl.
        var meR=body.addOrReplaceChild("arm_right",CubeListBuilder.create().texOffs(0,9).addBox(-1,-1,-4,2,2,4),
                PartPose.offsetAndRotation(3.2F,-.4F,-2.2F,-.30F,-.85F,0));
        var foR=meR.addOrReplaceChild("fore_right",CubeListBuilder.create()
                .texOffs(12,9).addBox(-1.5F,-1.5F,-6,3,3,6)
                .texOffs(30,9).addBox(-2,-1.5F,-8,4,3,2)
                .texOffs(42,9).addBox(0,-1,-11,2,2,3)
                .texOffs(62,9).addBox(-4.5F,0,-7,3,0,8)
                .texOffs(84,9).addBox(1.5F,0,-7,3,0,8),
                PartPose.offsetAndRotation(0,0,-4,-.12F,1.05F,0));
        foR.addOrReplaceChild("finger_right",CubeListBuilder.create().texOffs(52,9).addBox(-2,-1,-3,2,2,3),
                PartPose.offset(0,0,-8));

        // LEFT ARM: lower, a unit longer in the forearm, the claw's fixed finger on the other side.
        var meL=body.addOrReplaceChild("arm_left",CubeListBuilder.create().texOffs(0,19).addBox(-1,-1,-4,2,2,4),
                PartPose.offsetAndRotation(-3.2F,-.3F,-2.1F,.10F,.50F,0));
        var foL=meL.addOrReplaceChild("fore_left",CubeListBuilder.create()
                .texOffs(12,19).addBox(-1.5F,-1.5F,-7,3,3,7)
                .texOffs(32,19).addBox(-2,-1.5F,-9,4,3,2)
                .texOffs(44,19).addBox(-2,-1,-12,2,2,3)
                .texOffs(64,19).addBox(-4.5F,0,-8,3,0,9)
                .texOffs(88,19).addBox(1.5F,0,-8,3,0,9),
                PartPose.offsetAndRotation(0,0,-4,-.10F,-.85F,0));
        foL.addOrReplaceChild("finger_left",CubeListBuilder.create().texOffs(54,19).addBox(0,-1,-3,2,2,3),
                PartPose.offset(0,0,-9));

        // THE LEGS: three a side drawn as bent strokes on ONE 1-texel plate each; a 1-texel standing blade near the plate's outer end
        // carries the lower leg and foot down to the floor. The plates are staggered.
        body.addOrReplaceChild("legs_right",CubeListBuilder.create().texOffs(0,30).addBox(0,-1,-5.5F,7,1,11)
                .texOffs(36,30).addBox(5.5F,0,-5.5F,1,1,11),
                PartPose.offsetAndRotation(3.5F,1,1.2F,0,.10F,.28F));
        body.addOrReplaceChild("legs_left",CubeListBuilder.create().texOffs(60,30).addBox(-7,-1,-5.5F,7,1,11)
                .texOffs(96,30).addBox(-6.5F,0,-5.5F,1,1,11),
                PartPose.offsetAndRotation(-3.5F,1,0,0,-.05F,-.28F));
        return body;
    }

    @Override public void setupAnim(YetiCrabClusterRenderState state) {
        super.setupAnim(state);
        int shown=SwarmDraw.members(state.count,state.distanceToCameraSq,MEMBERS);
        float period=SwarmDraw.wavePeriod(state.seed);
        for(int i=0;i<MEMBERS;i++) {
            var m=members[i];
            boolean dropping=i==state.dropIndex&&state.drop>=0F&&state.drop<1F&&i>=shown&&shown>0;
            m.group.visible=i<shown||dropping;
            if(m.group.visible) pose(m,i,state,period,dropping?state.drop:-1F);
        }
    }

    /** Puts crab {@code i} where {@link SwarmDraw#wall} says on the face and animates its arms, legs and body ({@code drop} 0 to 1 while it
     *  is dropping off, -1 clinging). */
    private void pose(Member m,int i,YetiCrabClusterRenderState s,float period,float drop) {
        SwarmDraw.wall(YetiCrabCluster.SHAPE,s.seed,i,s.ageInTicks,at);
        float fall=drop<0F?0F:FALL*MobAnimations.easeIn(drop);
        m.group.x=at[0]*16F;
        m.group.y=CENTRE_Y-at[1]*16F+fall;
        m.yaw.yRot=at[2];
        float own=SwarmDraw.wavePhase(s.seed,i);
        m.rig.animate(s.ageInTicks,period,own,1F,at[3],at[4],drop,(i&1)==0?1F:-1F);
        // Ease out over the existing drop crouch. The tumble takes over at 15 percent.
        float grip=drop<0?1F:1F-MobAnimations.ease(drop/.15F);
        if(grip>0) {
            m.rig.inCurrent(grip*s.flow(at[0]),s.ageInTicks,period,own);
            m.rig.separateClaws(grip);
        }
    }

    /** The animation of one crab, applied on top of the pose the layer gave it (look C's rig). */
    static final class Rig {
        final ModelPart body;
        final ModelPart[] arms=new ModelPart[2],fores=new ModelPart[2],fingers=new ModelPart[2],legs=new ModelPart[2];
        Rig(ModelPart body) {
            this.body=body;
            arms[0]=body.getChild("arm_right");arms[1]=body.getChild("arm_left");
            fores[0]=arms[0].getChild("fore_right");fores[1]=arms[1].getChild("fore_left");
            fingers[0]=fores[0].getChild("finger_right");fingers[1]=fores[1].getChild("finger_left");
            legs[0]=body.getChild("legs_right");legs[1]=body.getChild("legs_left");
        }

        /** At the inward end of the wave, the wide fringes can sweep
         * through the opposite claw. Limit the bend relative to its arm. */
        private void separateClaws(float grip) {
            for(int i=0;i<2;i++) {
                float side=i==0?1:-1;
                float spread=Math.max(.56F,-side*arms[i].yRot);
                arms[i].yRot=Mth.lerp(grip,arms[i].yRot,-side*spread);
                fores[i].yRot=Mth.lerp(grip,fores[i].yRot,side*Math.min(side*fores[i].yRot,spread-.12F));
            }
        }

        /** Keep the feet and the original wave clock. Raise the feathery
         * forearms into an upwelling or fold them in under downward drag. */
        void inCurrent(float flow,float time,float period,float own) {
            if(flow==0)return;
            float phase=time*(Mth.TWO_PI/period)+own*.35F;
            float weight=Math.abs(flow);
            for(int i=0;i<2;i++) {
                float side=i==0?1:-1;
                float beat=phase-i*.55F;
                float reach=.5F+.5F*Mth.sin(beat);
                float follow=.5F+.5F*Mth.sin(beat-.8F);
                boolean rising=flow>0;
                float shoulder=rising?-.44F-.30F*reach:-.32F-.10F*reach;
                float elbow=rising?-.30F-.28F*follow:-.85F-.14F*follow;
                arms[i].xRot=Mth.lerp(weight,arms[i].xRot,shoulder);
                fores[i].xRot=Mth.lerp(weight,fores[i].xRot,elbow);
                arms[i].yRot=Mth.lerp(weight,arms[i].yRot,-side*(rising?.68F+.24F*reach:.86F));
                fores[i].yRot=Mth.lerp(weight,fores[i].yRot,side*(rising?.50F+.12F*follow:.51F));
                fingers[i].yRot=Mth.lerp(weight,fingers[i].yRot,side*(rising?.12F+.33F*follow:.06F));
            }
        }

        /** t ticks, period of the arm wave, own phase (radians), wave and shuffle strength, the shuffle clock, the drop
         *  phase (-1 clinging) and which way the tumble goes. */
        void animate(float t,float period,float own,float w,float sh,float clock,float d,float flip) {
            float breath=Mth.sin(t*K+own);
            float wp=t*(Mth.TWO_PI/period)+own*.35F;
            float swing=Mth.sin(wp),swing2=Mth.sin(wp-.5F);
            float lift=.5F+.5F*Mth.sin(wp-1.15F),lift2=.5F+.5F*Mth.sin(wp-1.6F);
            float flick=Mth.sin(wp-.9F),flick2=Mth.sin(wp-1.5F),snap=.5F+.5F*Mth.sin(wp-1.9F);
            float r=0,hop=0,crouch=0,pre=0;
            if(d>=0) {
                crouch=d<.2F?Mth.sin(d/.2F*Mth.PI):0;
                r=MobAnimations.ease((d-.15F)/.2F)*(1-MobAnimations.ease((d-.78F)/.22F));
                hop=Mth.sin(Math.clamp((d-.15F)/.65F,0,1)*Mth.PI);
                pre=Mth.sin(Math.clamp((d-.45F)/.4F,0,1)*Mth.PI);
            }
            body.y+=.18F*breath*(1-w*.5F)+.3F*crouch-5F*hop;
            body.zRot+=.03F*Mth.sin(t*K+own*1.7F)+.35F*hop*flip+.04F*sh*Mth.sin(clock);
            body.xRot+=.025F*Mth.cos(t*K*2+own)-.9F*hop+.5F*pre;
            body.yRot+=.8F*hop*-flip;
            body.x+=1.6F*sh*Mth.sin(clock*.5F);
            // Right arm: the merus sweeps, the forearm hinged on it follows a beat late and flicks, the claw snaps.
            arms[0].yRot+=-w*.50F*swing+.05F*Mth.sin(t*K+own)-.4F*r;
            arms[0].xRot+=-w*.30F*lift-1.0F*r+.04F*Mth.sin(t*K*2+own);
            fores[0].yRot+=-w*.55F*flick+.07F*Mth.sin(t*K*2+own+.6F)-.3F*r;
            fores[0].xRot+=-w*.28F*snap-.4F*r;
            fingers[0].yRot+=w*.34F*snap+.06F*(.5F+.5F*Mth.sin(t*K*2+own*1.2F));
            // Left arm: a beat behind and shorter, so the pair is never alike.
            arms[1].yRot+=w*.44F*swing2+.05F*Mth.sin(t*K+own*1.3F+1)+.45F*r;
            arms[1].xRot+=-w*.26F*lift2-.9F*r+.04F*Mth.sin(t*K*2+own+1);
            fores[1].yRot+=w*.48F*flick2+.06F*Mth.sin(t*K*2+own*1.4F+2)+.35F*r;
            fores[1].xRot+=-w*.25F*(.5F+.5F*Mth.sin(wp-2.2F))-.4F*r;
            fingers[1].yRot+=-w*.30F*(.5F+.5F*Mth.sin(wp-2.4F))-.05F*(.5F+.5F*Mth.sin(t*K*2+own*.8F));
            for(int i=0;i<2;i++) {
                float side=i==0?1:-1;
                float c=clock+i*Mth.PI*.9F;
                legs[i].yRot+=side*(.30F*sh*Mth.sin(c)+.35F*r)+.02F*Mth.sin(t*K+i*2+own);
                legs[i].zRot+=-side*(.14F*sh*Math.max(0,Mth.cos(c))+.7F*r)+.02F*Mth.sin(t*K*2+i+own);
            }
        }
    }
}
