package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;

public final class MoleModel extends EntityModel<MoleRenderState> {
    static final int PITCH=0,LIFT=1,YAW=2,ROLL=3,SNOUT_P=4,SNOUT_Y=5,SL_Y=6,SL_X=7,SL_Z=8,SL_L=9,SR_Y=10,SR_X=11,SR_Z=12,SR_L=13,
            HL_X=14,HL_L=15,HR_X=16,HR_L=17,SINK=18,SIZE=19;

    private static float smooth(float x,float a,float b) {
        float t=Math.clamp((x-a)/(b-a),0F,1F);
        return t*t*(3-2*t);
    }

    /** Every animation of both looks, as one set of numbers. {@code reach} is how far the snout tip is in front of the
     *  body's pivot, which is the only place the two looks' geometry enters the maths: a nose-down tip must LIFT the body
     *  by what it tips it, or the nose goes through the ground. */
    static float[] solve(MoleRenderState s,float reach,float open) {
        float[] o=new float[SIZE];
        float t=s.ageInTicks,own=s.individual*Mth.TWO_PI;
        float cyc=s.phase*Mth.TWO_PI+own*.1F;
        float m=Math.clamp(s.move,0F,1F),sn=Math.clamp(s.sniff,0F,1F);
        float dig=Math.clamp(s.dig,0F,1F),pop=1-Math.clamp(s.surface,0F,1F);

        // IDLE: a breath, bursts of nose twitching with stillness between, one spade slowly resettling.
        float gate=Math.clamp(Mth.sin(t*.06F+own*1.7F)*2.2F,0F,1F);
        float twitch=Mth.sin(t*.9F+own)*gate;
        o[LIFT]-=Mth.sin(t*.11F+own)*.12F;
        o[SNOUT_P]=-.04F+twitch*.13F;
        o[SNOUT_Y]=twitch*.35F;
        o[SL_Y]=-open+Mth.sin(t*.031F+own)*.05F;
        o[SR_Y]=open*.85F+Mth.sin(t*.027F+own*1.3F)*.04F;
        o[SL_Z]=1.0F;o[SR_Z]=-.93F;                       // palms turned out, bottom edge flared
        o[HL_X]=Mth.sin(t*.02F+own)*.04F;o[HR_X]=-.03F;

        // SNIFF: head up, the nose sweeping and dabbing.
        o[PITCH]-=sn*.26F;
        o[SNOUT_P]+=sn*(-.2F+Mth.sin(t*.8F+own)*.24F);
        o[SNOUT_Y]+=sn*(Mth.sin(t*.33F+own)*.75F+Mth.sin(t*1.7F)*.12F);
        o[SL_Y]+=sn*Mth.sin(t*.2F+own)*.05F;

        // PADDLE: the spades swing out and back, never in step, the rump snaking behind them, the hind feet shuffling.
        float a=cyc,b=cyc+Mth.PI+.7F;
        o[SL_Y]+=-m*(.30F+.34F*Mth.sin(a));
        o[SR_Y]+=m*(.28F+.36F*Mth.sin(b));
        o[SL_X]+=m*.22F*Mth.cos(a);o[SR_X]+=m*.2F*Mth.cos(b);
        o[SL_L]+=m*.5F*Math.max(0F,Mth.cos(a));o[SL_Z]-=m*.28F*Math.max(0F,Mth.cos(a));
        o[SR_L]+=m*.5F*Math.max(0F,Mth.cos(b));o[SR_Z]+=m*.28F*Math.max(0F,Mth.cos(b));
        o[HL_X]+=m*.65F*Mth.sin(cyc+1.9F);o[HR_X]+=m*.6F*Mth.sin(cyc+1.9F+Mth.PI);
        o[HL_L]+=m*.7F*Math.max(0F,Mth.cos(cyc+1.9F));
        o[HR_L]+=m*.7F*Math.max(0F,Mth.cos(cyc+1.9F+Mth.PI));
        o[YAW]+=m*.13F*Mth.sin(cyc+.6F);
        o[ROLL]+=m*.06F*Mth.sin(cyc*2F);
        o[LIFT]-=m*.18F*Math.abs(Mth.sin(cyc));

        // DIG IN: tip the nose down, the spades scooping hard and alternately, the rump coming up, then the body slides
        // under. The last slide is the renderer's (the entity sinks into the soft top); the model gives one texel of it.
        float tip=smooth(dig,0F,.35F)*.78F;
        float scoop=smooth(dig,0F,.2F);
        float dc=dig*Mth.TWO_PI*3.3F;
        o[PITCH]+=tip;
        o[SNOUT_P]+=tip*.35F;
        o[SL_Y]+=-scoop*(.55F+.5F*Mth.sin(dc));
        o[SR_Y]+=scoop*(.5F+.5F*Mth.sin(dc+2.5F));
        o[SL_Z]-=scoop*.3F*(1+Mth.sin(dc+.5F));o[SR_Z]+=scoop*.3F*(1+Mth.sin(dc+3F));
        o[SL_X]+=scoop*.5F*Mth.sin(dc+1.2F);o[SR_X]+=scoop*.5F*Mth.sin(dc+3.9F);
        o[SL_L]+=scoop*.5F*Math.max(0F,Mth.cos(dc));o[SR_L]+=scoop*.5F*Math.max(0F,Mth.cos(dc+2.5F));
        o[HL_X]+=scoop*.5F*Mth.sin(dc*.5F);o[HR_X]-=scoop*.5F*Mth.sin(dc*.5F+1F);
        o[SINK]+=smooth(dig,.6F,1F)*.7F;

        // POP OUT: the reverse, nose first and tipped UP, the spades pushing the hill aside.
        float push=pop;
        float pc=(1-pop)*Mth.TWO_PI*2.2F;
        o[PITCH]-=pop*.55F;
        o[SL_Y]+=-push*(.45F+.45F*Mth.sin(pc));
        o[SR_Y]+=push*(.45F+.45F*Mth.sin(pc+2.2F));
        o[SL_X]+=push*.4F*Mth.sin(pc+.9F);o[SR_X]+=push*.4F*Mth.sin(pc+3.4F);
        o[SNOUT_P]+=-pop*.2F;
        o[SINK]+=pop*.7F;

        // The pitch's lift. y runs down, so a positive pitch dips the nose and spades; the body must rise by what the
        // lowest of them goes under the floor (rest: the snout bottom is 1.5 under the pivot, the spade bottoms 1.7, kept at 2 to be safe).
        float c=Mth.cos(o[PITCH]),sn2=Mth.sin(o[PITCH]);
        if(o[PITCH]>0) o[LIFT]+=Math.max(0F,Math.max(1.5F*c+reach*sn2,2F*c+3.5F*sn2)-2F);
        else o[LIFT]+=Math.max(0F,2F*c-2.8F*sn2-2F);
        return o;
    }

    // ------------------------------------------------------------------------------------------------------------------

    // ------------------------------------------------------------------------------------------------------------------

    private static void apply(ModelPart spade,float x,float y,float z,float lift,float baseY) {
        spade.xRot=x;spade.yRot=y;spade.zRot=z;spade.y=baseY-lift;
    }

    static final float REACH=5.5F;
    private final ModelPart body,head,snout,tail,spadeL,spadeR,hindL,hindR;

    public MoleModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        head=body.getChild("head");snout=head.getChild("snout");
        tail=body.getChild("tail");
        spadeL=body.getChild("spade_l");spadeR=body.getChild("spade_r");
        hindL=body.getChild("hind_l");hindR=body.getChild("hind_r");
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-1.5F,-1.5F,-1.5F,3,3,3),
                PartPose.offset(0,22,1.5F));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create().texOffs(12,0).addBox(-1.5F,-1,-2,3,2,2),
                PartPose.offset(0,0,-1.5F));
        head.addOrReplaceChild("snout",CubeListBuilder.create().texOffs(22,0).addBox(-.5F,-.5F,-2,1,1,2),
                PartPose.offset(0,.5F,-2));
        body.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(0,6).addBox(-.5F,-.5F,0,1,1,2),
                PartPose.offset(0,-.4F,1.5F));
        body.addOrReplaceChild("spade_l",CubeListBuilder.create().texOffs(6,6).addBox(0,-.5F,-1F,2,1,2),
                PartPose.offsetAndRotation(1.3F,-.25F,-.8F,0,-.10F,1.0F));
        body.addOrReplaceChild("spade_r",CubeListBuilder.create().texOffs(14,6).addBox(-2,-.5F,-1F,2,1,2),
                PartPose.offsetAndRotation(-1.3F,-.25F,-.8F,0,.09F,-.93F));
        body.addOrReplaceChild("hind_l",CubeListBuilder.create().texOffs(0,10).addBox(-.5F,0,-1,1,2,2),
                PartPose.offset(2.0F,0,1.4F));
        body.addOrReplaceChild("hind_r",CubeListBuilder.create().texOffs(0,14).addBox(-.5F,0,-1,1,2,2),
                PartPose.offset(-2.0F,0,1.4F));
        return LayerDefinition.create(mesh,32,32);
    }

    @Override public void setupAnim(MoleRenderState state) {
        super.setupAnim(state);
        var o=solve(state,REACH,.10F);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        body.y=22-o[LIFT]+o[SINK];body.xRot=o[PITCH];body.yRot=o[YAW];body.zRot=o[ROLL];
        // The head takes half the nose's motion on its own hinge and the snout the other half: a longer lever.
        head.xRot=o[SNOUT_P]*.5F;head.yRot=o[SNOUT_Y]*.5F;
        snout.xRot=o[SNOUT_P]*.5F;snout.yRot=o[SNOUT_Y]*.5F;
        // The tail trails the rump's snake, a beat late.
        tail.yRot=-o[YAW]*1.6F+Mth.sin(t*.07F+own)*.12F;tail.xRot=.12F+o[ROLL]*.5F;
        apply(spadeL,o[SL_X],o[SL_Y],o[SL_Z],o[SL_L],-.25F);
        apply(spadeR,o[SR_X],o[SR_Y],o[SR_Z],o[SR_L],-.25F);
        hindL.xRot=o[HL_X];hindL.y=-o[HL_L];
        hindR.xRot=o[HR_X];hindR.y=-o[HR_L];
    }
}
