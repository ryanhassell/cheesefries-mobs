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

/** VU-F1, the BLIND SQUAT LOBSTER (Munidopsis polymorpha, the jameito of Jameos del Agua). TWELVE parts, built on the
 *  {@link CrayfishModel} lineage and smaller than it: a 3 x 2 x 4 carapace and a body of five texels, because the tail is
 *  FOLDED UNDER it, which is what a squat lobster is.
 *
 *  <pre>
 *   body       the carapace, one 3 x 2 x 4 box; the eyes are two pale nubs PAINTED on its front, flush (it is blind)
 *   tail       one 2 x 1 x 3 slab hinged at the carapace's rear underside and folded forward beneath it; its rear end peeks
 *              out one texel. The scatter unfolds it, snaps it open and under, and lets it fold again
 *   arm x2     a 1 x 1 x 3 box from the front corner, carried forward
 *   hand x2    a 2 x 1 x 4 slab hinged at the arm's end (the ELBOW), two fingers cut in the skin. Arm and hand together
 *              are seven long against a body of five: the claws are longer than the animal
 *   antenna x2 planes, cut to a line by alpha
 *   leg x4     two planes a side
 *  </pre>
 *
 *  THE LEGS are single planes planted exactly (the crayfish's solver): the foot target is solved for one straight link by
 *  scaling the plane to the distance and aiming it, so a planted foot is dead still. The crawl is a slow metachronal wave.
 *
 *  FOUR STATES: rest (the breath, the antennae, the claws working a little), crawl (the claws swept forward and up, the
 *  antennae laid back), freeze (the claws folded across the face, crossed one over the other, the body low and still),
 *  scatter (a tail flick: the body hops, the claws are thrown forward). */
public final class SquatLobsterModel extends EntityModel<SquatLobsterRenderState> {
    /** The skin stems, in variant order: ivory, pearl, banded (one 32 x 16 sheet each under textures/entity/squat_lobster). */
    public static final String[] SKINS=java.util.Arrays.stream(org.realisticworldgen.fabric.fauna.SquatLobsterVariant.values()).map(v->v.key).toArray(String[]::new);
    /** Ground covered a cycle, model units: a small crawl in small steps. */
    public static final Gait.Cycle CRAWL=new Gait.Cycle(Gait.Pattern.WALK,.68F,3.2F);
    static final float BODY_Y=21.5F,HALF=1.3F,HIP_Y=.6F,CLEAR=.8F,LEG=3F;
    static final float RISE=3F,FLICK=2.4F;
    static final float[] HIP_Z={-.7F,.9F},REST_ALONG={-.5F,.5F};
    static final float SPAN=2.0F;

    private final ModelPart body,tail;
    private final ModelPart[] arms=new ModelPart[2],hands=new ModelPart[2],antennae=new ModelPart[2];
    private final ModelPart[][] legs=new ModelPart[2][2];
    private final Gait.Foot foot=new Gait.Foot();

    public SquatLobsterModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        tail=body.getChild("tail");
        for(int s=0;s<2;s++) {
            String side=s==0?"right":"left";
            arms[s]=body.getChild("arm_"+side);
            hands[s]=arms[s].getChild("hand");
            antennae[s]=body.getChild("antenna_"+side);
            for(int i=0;i<2;i++) legs[s][i]=body.getChild("leg_"+side+i);
        }
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-1.5F,-1,-2,3,2,4),
                PartPose.offset(0,BODY_Y,0));
        // The folded tail: hinged at the carapace's rear underside, lying FORWARD beneath it, its end one texel out behind.
        body.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(18,0).addBox(-1,0,-2,2,1,3),
                PartPose.offset(0,1,2));
        // The claws: an arm from the front corner, and at its end (the elbow) a two-fingered slab.
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            var arm=body.addOrReplaceChild(s==0?"arm_right":"arm_left",CubeListBuilder.create().texOffs(s*8,6).addBox(-.5F,-.5F,-3,1,1,3),
                    PartPose.offset(side*1.8F,-.1F,-1.6F));
            arm.addOrReplaceChild("hand",CubeListBuilder.create().texOffs(s==0?18:0,s==0?4:10).addBox(-1,-.5F,-4,2,1,4),
                    PartPose.offset(0,0,-3));
        }
        // Antennae as planes, one wide, six long, banked so they show from the side.
        body.addOrReplaceChild("antenna_right",ModelShapes.plane(8,0,ModelShapes.Axis.Y,-.5F,0,-6,1,6),PartPose.offset(.8F,-.9F,-1.9F));
        body.addOrReplaceChild("antenna_left",ModelShapes.plane(10,0,ModelShapes.Axis.Y,-.5F,0,-6,1,6),PartPose.offset(-.8F,-.9F,-1.9F));
        // Two walking legs a side, each one plane three long and one wide.
        int[][] at={{12,10},{18,10},{24,10},{12,11}};
        for(int s=0;s<2;s++) for(int i=0;i<2;i++) {
            float side=s==0?1:-1;
            int[] uv=at[s*2+i];
            body.addOrReplaceChild((s==0?"leg_right":"leg_left")+i,
                    ModelShapes.plane(uv[0]-1,uv[1],ModelShapes.Axis.Y,s==0?0:-3,0,-.5F,3,1),
                    PartPose.offset(side*HALF,HIP_Y,HIP_Z[i]));
        }
        return LayerDefinition.create(mesh,32,16);
    }

    /** One pose of a claw: the arm's yaw (positive is IN toward the face) and pitch (negative lifts), the elbow's yaw and pitch. */
    private record Claw(float armYaw,float armPitch,float handYaw,float handPitch) {
        static Claw lerp(float k,Claw a,Claw b) {
            return new Claw(Mth.lerp(k,a.armYaw,b.armYaw),Mth.lerp(k,a.armPitch,b.armPitch),
                    Mth.lerp(k,a.handYaw,b.handYaw),Mth.lerp(k,a.handPitch,b.handPitch));
        }
    }
    private static final Claw[] REST={new Claw(-.42F,-.22F,.62F,-.06F),new Claw(-.40F,-.10F,.55F,-.03F)};
    private static final Claw[] CRAWLING={new Claw(-.20F,-.36F,.34F,-.16F),new Claw(-.18F,-.30F,.30F,-.12F)};
    /** The freeze: the arm drawn in and down, the hand folded across the face, the right over the left. */
    private static final Claw[] FROZEN={new Claw(.42F,.05F,1.22F,-.50F),new Claw(.38F,.10F,1.18F,-.08F)};
    private static final Claw[] SCATTERED={new Claw(-.08F,-.42F,.08F,-.16F),new Claw(-.10F,-.40F,.12F,-.14F)};

    @Override public void setupAnim(SquatLobsterRenderState st) {
        super.setupAnim(st);
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        float freeze=st.freeze,sc=st.scatter;
        float speed=Math.min(1,st.walkAnimationSpeed),pos=st.walkAnimationPos;
        // The flick: the tail snaps open and under in the first fifth, holds, and folds again; the hop leads it and outlasts it.
        float swing=sc<=0||sc>=1?0:MobAnimations.easeOut(Math.min(1,sc/.22F))*(1-MobAnimations.ease((sc-.5F)/.5F));
        float rise=sc<=0||sc>=1?0:MobAnimations.easeOut(Math.min(1,sc/.14F))*(1-MobAnimations.ease((sc-.62F)/.38F));
        float calm=(1-freeze)*(1-swing);
        float crawl=Gait.settle(speed)*(1-freeze);
        float drive=crawl*(1-swing);
        float gait=pos/CRAWL.stride();
        float breath=MobAnimations.breathe(t,.11F,own)*(1-.9F*freeze);
        float bob=Mth.sin(gait*Mth.TWO_PI*2)*drive;

        // ---- THE BODY ----
        body.y=BODY_Y+.08F*breath*(1-speed)+.35F*freeze-RISE*rise+.06F*bob;
        body.xRot=-.16F*swing+.03F*Mth.sin(t*.06F+own)*calm+.05F*freeze;
        body.zRot=.04F*drive*Mth.sin(gait*Mth.TWO_PI);
        body.yRot=.05F*Mth.sin(t*.045F+own*2)*(1-speed)*calm;

        // ---- THE TAIL ----
        tail.xRot=FLICK*swing+.05F*Mth.sin(t*.13F+own)*calm;

        // ---- THE CLAWS ----
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            float beat=t*(.08F+.02F*s)+own+s*2.1F;
            float paddle=Mth.sin(gait*Mth.TWO_PI+s*Mth.PI);
            Claw c=Claw.lerp(crawl,REST[s],CRAWLING[s]);
            c=Claw.lerp(freeze,c,FROZEN[s]);
            c=Claw.lerp(swing,c,SCATTERED[s]);
            arms[s].yRot=side*(c.armYaw+.05F*Mth.sin(beat)*calm);
            arms[s].xRot=c.armPitch+.07F*paddle*drive+.04F*Mth.sin(beat*1.3F+1)*calm;
            hands[s].yRot=side*(c.handYaw+.07F*Mth.sin(beat*1.3F+1)*calm);
            hands[s].xRot=c.handPitch+.05F*Mth.sin(beat*.8F+2)*calm;
        }

        // ---- THE ANTENNAE: long, out of phase, STILL in the freeze, swept back in the flick ----
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            float sweep=Mth.sin(t*(.15F+.04F*s)+own+s*2.4F);
            float outward=(s==0?.30F:.38F)+.32F*sweep*calm+.35F*crawl+.55F*swing-.12F*freeze;
            antennae[s].yRot=-side*outward;
            antennae[s].xRot=-.30F+.10F*Mth.sin(t*(.21F+.05F*s)+own+s)*calm+.25F*crawl-.15F*swing+.35F*freeze;
            antennae[s].zRot=side*.7F;
        }

        // ---- THE LEGS: one straight link a leg, planted exactly ----
        for(int s=0;s<2;s++) for(int i=0;i<2;i++) {
            float side=s==0?1:-1;
            var leg=legs[s][i];
            float stand=Gait.toGround(body.y,side*HALF,HIP_Y,HIP_Z[i],body.xRot,body.zRot,0);
            float phase=gait-i*.22F+s*.5F;
            Gait.path(foot,phase,CRAWL.duty(),CRAWL.reach()*drive,stand,CLEAR*drive);
            float fx=SPAN+ModelShapes.jitter(i,s)*.25F;
            float fy=foot.down;
            float fz=REST_ALONG[i]+foot.back+ModelShapes.jitter(i,s+4)*.2F;
            if(swing>0) {fy=Mth.lerp(swing,fy,.4F);fx*=1-.45F*swing;fz+=1F*swing;}
            if(freeze>0) fx*=1-.18F*freeze;
            float length=Mth.sqrt(fx*fx+fy*fy+fz*fz);
            leg.xScale=length/LEG;
            leg.zRot=side*(float)Math.atan2(fy,fx);
            leg.yRot=side*-(float)Math.asin(Math.clamp(fz/length,-1F,1F));
            leg.xRot=side*ModelShapes.vary(.5F,.3F,i,s+4);
        }
    }
}
