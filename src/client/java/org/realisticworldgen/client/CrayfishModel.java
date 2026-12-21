package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.ModelShapes;

public final class CrayfishModel extends EntityModel<CrayfishRenderState> {
    public static final String[] VARIANTS={"olive","rusty","red","blue","orange","ghost","white_river","calico"};
    public static final int LEGS=3;
    /** Ground covered a cycle, model units. A crayfish walks slowly and in small steps. */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,.66F,3F),
            BACK=new Gait.Cycle(Gait.Pattern.WALK,.70F,2.4F);
    /** The flip throws the animal OFF the bed (in the water it is mid-leap, 2.1's FLIP_LIFT), and the abdomen curls under it:
     *  the rise is what keeps the fan from going through the ground, which the studio checks (CF-8 fix). */
    static final float FLIP_RISE=3.4F,FLIP_CURL=1.5F;
    static final float BODY_Y=21.5F,HALF=1.3F,HIP_Y=.7F,CLEAR=.9F,LEG=3F;
    /** Where each leg's hip is along the body, and where its foot stands at rest relative to it. */
    static final float[] HIP_Z={-1F,.2F,1.4F},REST_ALONG={-.6F,0F,.6F},SPAN={1.3F,1.5F,1.3F};

    private final ModelPart body,rostrum,abdomen,fan;
    private final ModelPart[] hands=new ModelPart[2],fingers=new ModelPart[2],antennae=new ModelPart[2];
    private final ModelPart[][] legs=new ModelPart[2][LEGS];
    private final Gait.Foot foot=new Gait.Foot();

    public CrayfishModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        rostrum=body.getChild("rostrum");
        abdomen=body.getChild("abdomen");
        fan=abdomen.getChild("fan");
        for(int s=0;s<2;s++) {
            String side=s==0?"right":"left";
            hands[s]=body.getChild("hand_"+side);
            fingers[s]=hands[s].getChild("finger");
            antennae[s]=body.getChild("antenna_"+side);
            for(int i=0;i<LEGS;i++) legs[s][i]=body.getChild("leg_"+side+i);
        }
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-1.5F,-1,-2,3,2,4),
                PartPose.offset(0,BODY_Y,0));
        body.addOrReplaceChild("rostrum",CubeListBuilder.create().texOffs(14,0).addBox(-.5F,-.5F,-3,1,1,2),
                PartPose.offsetAndRotation(0,-.45F,0,-.12F,0,0));
        var abdomen=body.addOrReplaceChild("abdomen",CubeListBuilder.create().texOffs(20,0).addBox(-1.5F,-1,0,3,2,3),
                PartPose.offset(0,.6F,1F));
        abdomen.addOrReplaceChild("fan",ModelShapes.plane(32,0,ModelShapes.Axis.Y,-1.5F,0,-1,3,3),PartPose.offset(0,.5F,3));
        // The claws: a slab of a palm hung from the front corner, carried forward and out, and a finger on its inner edge.
        var handRight=body.addOrReplaceChild("hand_right",CubeListBuilder.create().texOffs(0,6).addBox(-1,-.5F,-3,2,1,3),
                PartPose.offset(1.9F,.3F,-.4F));
        handRight.addOrReplaceChild("finger",CubeListBuilder.create().texOffs(20,6).addBox(-.5F,-.5F,-3,1,1,3),
                PartPose.offset(-.5F,0,-1.8F));
        var handLeft=body.addOrReplaceChild("hand_left",CubeListBuilder.create().texOffs(10,6).addBox(-1,-.5F,-3,2,1,3),
                PartPose.offset(-1.9F,.55F,-.4F));
        handLeft.addOrReplaceChild("finger",CubeListBuilder.create().texOffs(20,10).addBox(-.5F,-.5F,-3,1,1,3),
                PartPose.offset(.5F,0,-1.8F));
        // Antennae as planes: a line cut by alpha, banked so they show from the side.
        body.addOrReplaceChild("antenna_right",ModelShapes.plane(32,6,ModelShapes.Axis.Y,0,0,-6,2,6),
                PartPose.offset(.9F,-.7F,-1.8F));
        body.addOrReplaceChild("antenna_left",ModelShapes.plane(48,6,ModelShapes.Axis.Y,-2,0,-6,2,6),
                PartPose.offset(-.9F,-.6F,-1.8F));
        // Three walking legs a side, each one plane three long and one wide.
        for(int s=0;s<2;s++) for(int i=0;i<LEGS;i++) {
            float side=s==0?1:-1;
            body.addOrReplaceChild((s==0?"leg_right":"leg_left")+i,
                    ModelShapes.plane(0,12+s*LEGS+i,ModelShapes.Axis.Y,s==0?0:-3,0,-.5F,3,1),
                    PartPose.offset(side*HALF,HIP_Y,HIP_Z[i]));
        }
        return LayerDefinition.create(mesh,64,32);
    }

    /** One pinch: opens, holds, SNAPS shut in under a tenth of it, and is slack again. */
    static float snapShut(float p) {
        if(p<=.12F||p>=.66F) return 0;
        if(p<.58F) return MobAnimations.easeOut((p-.12F)/.46F);
        return 1-(p-.58F)/.08F;
    }

    @Override public void setupAnim(CrayfishRenderState st) {
        super.setupAnim(st);
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        float flip=st.flip,display=st.display,hide=st.hide,burrow=st.burrow,forage=st.forage,pinch=st.pinch;
        float speed=Math.min(1,st.walkAnimationSpeed),pos=st.walkAnimationPos;
        var cycle=st.backing?BACK:WALK;
        // The flip: the abdomen snaps under in the first quarter, holds, and lets go.
        float snap=flip<=0||flip>=1?0:MobAnimations.easeOut(Math.min(1,flip/.28F))*(1-MobAnimations.ease((flip-.6F)/.4F));
        // The leap leads the curl going in and outlasts it coming out, so the fan is never below the bed.
        float rise=flip<=0||flip>=1?0:MobAnimations.easeOut(Math.min(1,flip/.14F))*(1-MobAnimations.ease((flip-.7F)/.3F));
        float free=(1-hide)*(1-burrow)*(1-snap);
        float drive=Gait.settle(speed)*free;
        float gait=(st.backing?-1:1)*pos/cycle.stride();
        float breath=MobAnimations.breathe(t,.12F,own);
        float bob=Mth.sin(gait*Mth.TWO_PI*3)*drive;
        float lunge=snapShut(pinch)>0||(pinch>.5F&&pinch<.72F)?Math.clamp(1-Math.abs(pinch-.62F)/.12F,0,1):0;

        // ---- THE BODY ----
        body.y=BODY_Y+.10F*breath*(1-speed)+.5F*hide+1.6F*burrow-FLIP_RISE*rise-.35F*display+.10F*bob;
        body.xRot=-.34F*display-.20F*snap+.10F*hide+.18F*burrow+.08F*forage+.025F*Mth.sin(t*.07F+own)-.07F*lunge;
        body.zRot=.03F*breath*(1-speed)+.05F*drive*Mth.sin(gait*Mth.TWO_PI);
        body.yRot=.04F*Mth.sin(t*.05F+own*2)*(1-speed);
        rostrum.xRot=-.12F+.05F*breath;

        // ---- THE TAIL: two hinges ----
        float curl=.08F+FLIP_CURL*snap+.30F*hide+.1F*burrow-.30F*display;
        abdomen.xRot=-curl+.05F*Mth.sin(t*.15F+own)*(1-snap);
        abdomen.yRot=.10F*Mth.sin(gait*Mth.TWO_PI)*drive+.04F*Mth.sin(t*.09F+own);
        abdomen.zScale=1-.35F*hide;
        abdomen.xScale=.82F;abdomen.yScale=.86F;
        fan.xRot=-(1.0F*snap+.15F*hide)+.12F*display+.06F*Mth.sin(t*.2F+own+1);
        fan.xScale=1+.55F*snap+.06F*Mth.sin(t*.17F+own);

        // Two deliberate picks, out to the bed, close, then carry inward. No extra phase packets.
        float rake=st.rakeTicks>0&&st.inWater?forage*free*(1-display)*(1-pinch):0;
        // Keep the body steady so the reaches land at the same height for all individuals.
        body.y=Mth.lerp(rake,body.y,BODY_Y);
        body.xRot=Mth.lerp(rake,body.xRot,.08F);
        body.zRot*=1-rake;
        // ---- THE CLAWS ----
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            float u=.5F+.5F*Mth.sin(t*.16F+own+s*Mth.PI);   // forage: 1 at the bed, 0 at the mouth
            float beat=t*(.09F+.025F*s)+own+s*1.9F;
            float pn=s==0?lunge:0;
            float inward=-(s==0?.17F:.27F)+.40F*snap+.95F*hide*(s==0?1F:.8F)-.28F*display-.55F*burrow
                    +.50F*forage*(1-u)+.06F*Mth.sin(beat)*(1-hide)+.35F*pn;
            float lift=-(s==0?.22F:.05F)-.50F*display+.25F*hide-.35F*burrow-.30F*snap
                    +forage*(-.45F+.75F*u)+.05F*Mth.sin(beat*1.3F+1)-.10F*pn;
            hands[s].yRot=side*inward;
            hands[s].xRot=lift;
            float size=s==0?1.2F+.04F*Mth.sin(own):1.05F;
            hands[s].xScale=hands[s].yScale=hands[s].zScale=size;
            float snip=(s==0?.10F:.05F)+(s==0?.16F:.08F)*(.5F+.5F*Mth.sin(t*(.22F+.07F*s)+own+s*2.7F));
            float open=snip*(1-display)*(1-hide)*(1-snap)+.78F*display*(1-hide)+.35F*burrow+.55F*forage*u
                    +(s==0?.8F*snapShut(pinch):0);
            if(rake>0) {
                float time=st.rakeTicks-20*s;
                float reach=MobAnimations.ease((time-2)/7)*(1-MobAnimations.ease((time-10)/5));
                float carry=MobAnimations.ease((time-10)/5)*(1-MobAnimations.ease((time-16)/4));
                float spread=MobAnimations.ease((time-2)/5)*(1-MobAnimations.ease((time-9)/3));
                float aim=-.16F+.42F*carry;
                float pitch=-.13F+(s==0?.32F:.31F)*reach-.14F*carry;
                hands[s].xRot=Mth.lerp(rake,lift,pitch);
                hands[s].zScale*=1-.33F*rake*carry; // retract towards the rostrum without moving the shoulder
                hands[s].yRot=side*Mth.lerp(rake,inward,aim);
                open=Mth.lerp(rake,open,.06F+.34F*spread);
            }
            fingers[s].yRot=side*open;
        }

        // ---- THE ANTENNAE: long, out of phase ----
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            float sweep=Mth.sin(t*(.17F+.04F*s)+own+s*2.4F);
            float outward=(s==0?.30F:.38F)+.35F*sweep*(1-display)-.22F*display+.55F*hide+.45F*burrow;
            antennae[s].yRot=-side*outward;
            antennae[s].xRot=-.28F-.5F*burrow+.12F*Mth.sin(t*(.23F+.05F*s)+own+s)+.12F*display;
            antennae[s].zRot=side*.7F;
        }

        // ---- THE LEGS: one straight link a leg, planted exactly ----
        for(int s=0;s<2;s++) for(int i=0;i<LEGS;i++) {
            float side=s==0?1:-1;
            var leg=legs[s][i];
            float stand=Gait.toGround(body.y,side*HALF,HIP_Y,HIP_Z[i],body.xRot,body.zRot,0);
            // A slow metachronal wave from the front legs to the back, the two sides half a cycle apart.
            float phase=gait-i*.18F+s*.5F;
            Gait.path(foot,phase,cycle.duty(),cycle.reach()*drive,stand,CLEAR*drive);
            float fx=SPAN[i]+ModelShapes.jitter(i,s)*.25F;
            float fy=foot.down;
            float fz=REST_ALONG[i]+foot.back+ModelShapes.jitter(i,s+4)*.2F;
            if(snap>0) {fy=Mth.lerp(snap,fy,.5F);fx*=1-.4F*snap;fz+=1F*snap;}
            if(burrow>0) {fy=Math.max(fy,.4F);fx*=1-.3F*burrow;}
            float length=Mth.sqrt(fx*fx+fy*fy+fz*fz);
            leg.xScale=length/LEG*(1-.35F*hide);
            leg.zRot=side*(float)Math.atan2(fy,fx);
            leg.yRot=side*-(float)Math.asin(Math.clamp(fz/length,-1F,1F));
            leg.xRot=side*ModelShapes.vary(.5F,.3F,i,s+4);
        }
    }
}
