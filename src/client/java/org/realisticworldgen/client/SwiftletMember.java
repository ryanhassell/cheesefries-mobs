package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

public final class SwiftletMember {
    private SwiftletMember() {}
    public static final int TEX_W=32,TEX_H=32;
    /** The height the studio draws a single bird at (its chest pivot, the ground at 24). A flock member is built at its own origin, 0. */
    public static final float STUDIO_Y=21.5F;
    /** The parts of one bird (every ModelPart under and including the body), the budget a test pins. */
    public static final int PARTS=11;

    /** Builds one bird under {@code parent} with the chest pivot at {@code restY}; returns the body. */
    public static PartDefinition build(PartDefinition parent,float restY) {
        var body=parent.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-1.5F,-1.5F,-1.5F,3,3,3),PartPose.offset(0,restY,0));
        var neck=body.addOrReplaceChild("neck0",CubeListBuilder.create(),PartPose.offset(0,0,-1.5F));
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create().texOffs(13,0).addBox(-1,-1,-2,2,2,2),PartPose.ZERO);
        head.addOrReplaceChild("bill_upper",CubeListBuilder.create().texOffs(22,0).addBox(-.5F,-.5F,-1,1,1,1),PartPose.offset(0,.25F,-2));
        var rump=body.addOrReplaceChild("rump",CubeListBuilder.create().texOffs(0,7).addBox(-1,-1,0,2,2,2),PartPose.offset(0,-.25F,1.5F));
        var peduncle=rump.addOrReplaceChild("peduncle",CubeListBuilder.create().texOffs(9,7).addBox(-.5F,-.5F,0,1,1,1),PartPose.offset(0,-.1F,2));
        // the tail: a 4 x 3 plane (its fork is cut in the alpha), hinged at the peduncle's end
        peduncle.addOrReplaceChild("tail0",CubeListBuilder.create().texOffs(14,7).addBox(-2,0,0,4,0,3),PartPose.offset(0,.1F,.9F));
        for(int s=0;s<2;s++) {
            String side=s==0?"right":"left";
            int u=s==0?0:14;
            var wing=body.addOrReplaceChild("wing_"+side,CubeListBuilder.create().texOffs(u,13).addBox(s==0?0:-2,0,-1,2,0,2),
                    PartPose.offset(s==0?1.5F:-1.5F,-.9F,-.5F));
            wing.addOrReplaceChild("hand_"+side,CubeListBuilder.create().texOffs(u,16).addBox(s==0?0:-4,0,-1,4,0,2),PartPose.offset(s==0?2F:-2F,0,0));
        }
        return body;
    }

    /** The parts of one bird in a baked model, and the one place a {@link P} is turned into rotations (the single bird and every member of a
     *  flock are posed alike). */
    public static final class Rig {
        final ModelPart body,neck,bill,rump,tail;
        final ModelPart[] wing=new ModelPart[2],hand=new ModelPart[2];
        public Rig(ModelPart body) {
            this.body=body;
            neck=body.getChild("neck0");bill=neck.getChild("head").getChild("bill_upper");
            rump=body.getChild("rump");tail=rump.getChild("peduncle").getChild("tail0");
            for(int s=0;s<2;s++) {
                wing[s]=body.getChild(s==0?"wing_right":"wing_left");
                hand[s]=wing[s].getChild(s==0?"hand_right":"hand_left");
            }
        }
        public void apply(P p,float restY) {
            body.y=restY+p.bodyY;body.xRot=p.bodyX;body.yRot=p.bodyYaw;body.zRot=p.bodyRoll;
            for(int s=0;s<2;s++) {
                float side=s==0?1:-1;
                if(p.fold) {
                    // put away flat over the back, the hands swept on past the rump and crossed over the tail, the right over the left
                    wing[s].setPos(side*.7F,s==0?-1.8F:-2F,-.9F);
                    wing[s].zScale=.7F;hand[s].zScale=.9F;
                    wing[s].xRot=0;wing[s].zRot=0;
                    wing[s].yRot=-side*(s==0?1.42F:1.48F);
                    hand[s].yRot=-side*(s==0?.5F:.55F);hand[s].zRot=0;
                } else {
                    wing[s].setPos(side*1.5F,-.9F,-.5F);
                    wing[s].zScale=hand[s].zScale=1F;
                    float rise=s==0?p.riseR:p.riseL,sweep=s==0?p.sweepR:p.sweepL,twist=s==0?p.twistR:p.twistL,whip=s==0?p.whipR:p.whipL;
                    wing[s].zRot=-side*rise*.8F;wing[s].yRot=-side*sweep*.5F;wing[s].xRot=twist;
                    hand[s].zRot=-side*(rise*.35F+whip);hand[s].yRot=-side*(sweep*.45F+.05F);
                }
            }
            tail.xRot=p.tailPitch;tail.xScale=p.tailSpread;rump.xRot=p.tailPitch*.6F;
            neck.yRot=p.headYaw;neck.xRot=p.headPitch;
            bill.xRot=p.billOpen;
        }
    }

    /** One bird's pose as plain numbers (radians, units). The right wing is the +x one. */
    public static final class P {
        public float bodyY,bodyX,bodyYaw,bodyRoll,riseR,riseL,sweepR,sweepL,twistR,twistL,whipR,whipL,tailPitch,tailSpread=1F,headYaw,headPitch,billOpen;
        public boolean fold;
    }

    // look B's own naming had the +x wing as its "l": the numbers below keep the look's (l, r) order and map l -> right, r -> left
    private static void wings(P p,float riseL,float riseR,float sweepL,float sweepR,float twistL,float twistR) {
        p.riseR=riseL;p.riseL=riseR;p.sweepR=sweepL;p.sweepL=sweepR;p.twistR=twistL;p.twistL=twistR;
    }

    /** The look's own poses: {@code glide}, {@code flap}, {@code wheel} (banks one way), {@code wheel-r} (the other), {@code stream},
     *  {@code fold} (clinging: the wings put away over the back; the bird's orientation belongs to whoever holds it). {@code phase} 0..1. */
    public static P pose(String state,float phase,float individual) {
        float tau=phase*Mth.TWO_PI,o=individual*Mth.TWO_PI;
        var p=new P();
        switch(state) {
            case "glide"->{
                // HELD WINGS, scythe swept, a slow rock and a tilt of the head; the two wings are never level.
                p.bodyY=Mth.sin(tau)*.3F;
                p.bodyRoll=Mth.sin(tau+o)*.07F;p.bodyX=-.06F+Mth.cos(tau)*.03F;p.bodyYaw=Mth.sin(tau*.5F)*.04F;
                wings(p,.2F+.07F*Mth.sin(tau+1F),.16F+.07F*Mth.sin(tau+2.4F),.95F,1.02F,-.05F,.02F);
                p.tailPitch=-.05F;p.tailSpread=1F+.12F*Mth.sin(tau+.5F);
                p.headYaw=.12F*Mth.sin(tau+o);p.headPitch=.05F;
            }
            case "flap"->{
                // A quick shallow beat: the downstroke a full stretch, the upstroke FLEXES the wing back, the body bobs against the stroke.
                float s=Mth.sin(tau),sr=Mth.sin(tau-.18F);
                float flexL=Math.max(0F,Mth.cos(tau)),flexR=Math.max(0F,Mth.cos(tau-.18F));
                p.bodyY=-1.5F-s*.45F;
                p.bodyX=-.1F+Mth.cos(tau)*.07F;p.bodyRoll=Mth.sin(tau*.5F+o)*.06F;
                p.whipL=.5F*Mth.sin(tau-.9F);p.whipR=.5F*Mth.sin(tau-1.1F);
                wings(p,.12F+.78F*s,.1F+.76F*sr,.8F+.3F*flexL,.85F+.3F*flexR,-.2F*s,-.2F*sr);
                p.tailPitch=.1F*s;p.tailSpread=1.1F+.1F*s;
                p.headYaw=.1F*Mth.sin(tau+o);p.headPitch=-.04F;
            }
            case "wheel","wheel-r"->{
                // THE TURN: banked hard (the lower wing is the inner one), the outer wing a little more swept, the tail fanned wide,
                // a burst of quick beats between held glides.
                float bank=state.equals("wheel")?1F:-1F;
                float burst=Math.clamp(Mth.sin(tau)*1.6F,0F,1F);
                float beat=Mth.sin(tau*3F+o)*burst;
                p.bodyY=-1.25F-Math.abs(beat)*.2F;
                p.bodyRoll=bank*(.62F+.08F*Mth.sin(tau+o));p.bodyX=-.14F;
                p.whipL=p.whipR=.25F*beat;
                float inner=.1F+.28F*beat,outer=.26F+.28F*beat;
                if(bank>0) wings(p,inner,outer,.8F,1.08F,0F,-.1F); else wings(p,outer,inner,1.08F,.8F,-.1F,0F);
                p.tailPitch=-.1F;p.tailSpread=1.5F;
                p.headYaw=-bank*.2F;
            }
            case "stream"->{
                // THE PLUNGE into the pit: nose down, wings swept hard back and low, a flicker of quick shallow beats, the tail a closed spike.
                float flick=Mth.sin(tau*2F);
                p.bodyX=.5F+.04F*flick;p.bodyRoll=Mth.sin(tau+o)*.1F;
                p.whipL=p.whipR=.1F*flick;
                wings(p,.04F+.38F*flick,.04F+.38F*Mth.sin(tau*2F-.18F),1.22F,1.27F,0F,0F);
                p.tailPitch=.1F;p.tailSpread=.7F;
                p.headPitch=-.2F;
            }
            case "fold"->{
                // CLINGING: the wings FOLDED flat back over the back with the hands crossed over the tail, a slow breath, and every so
                // often the quick tick of a click.
                float breath=Mth.sin(tau*2F)*.025F;
                float twitch=Math.clamp((Mth.sin(tau-2.0F)-.88F)*8F,0F,1F);
                p.bodyX=breath;p.bodyYaw=twitch*.18F;
                p.fold=true;
                p.tailPitch=0F;p.tailSpread=.8F;
                p.headYaw=twitch*.5F-.1F;p.headPitch=.1F*twitch;p.billOpen=twitch*.5F;
            }
            default->throw new IllegalArgumentException("no swiftlet state "+state);
        }
        return p;
    }
}
