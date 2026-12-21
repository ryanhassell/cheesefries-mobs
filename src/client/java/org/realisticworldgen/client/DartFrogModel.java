package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;

/** SMALL FAUNA 2.30 (SF2-36 look B r2, installed by SF2-60). The POISON DART FROG: a tiny round frog, the vanilla frog's posture
 *  and hop a size smaller. TEN shapes and three decals, about 5 long, 4.2 wide and 3.5 tall (model units, so a 1/16 block each):
 *  <pre>
 *   body        4 x 2 x 3, level
 *    head       3 x 2 x 2 hinged at the neck, hung low and tilted down to the snout; the eyes are PAINTED flush on its top and sides
 *     tongue    1 x 1 x 2 pink, hidden until the flick
 *     pouch     2 x 1 x 2 under the chin: the throat, swelling with the call
 *    fore x2    1 x 2 x 1 props, solved to the ground
 *     pad x2    2 x 0 x 2 planes under each fore foot (the big toe discs, wider than the prop)
 *    hind x2    1 x 2 x 3 slabs hinged at the hip, the foot lying forward, splayed out at the knee; they unfold backwards in the hop
 *    tad x3     1 x 0 x 2 decals (black head texel, olive body), staggered so each can be counted
 *  </pre>
 *  One UV layout (32 x 16, the model fills the top 10 rows: an entity sheet is at least 16 high) for the five morphs: they are five skins of that layout ({@link DartFrogRenderer#texture}). */
public final class DartFrogModel extends EntityModel<DartFrogRenderState> {
    public static final int TEX_W=32,TEX_H=16;
    static final float BODY_Y=22F,REST_PITCH=-.12F,BODY_REST=-.02F,LEG=2F;
    /** The hind hips ride this much lower in the body frame, so the slabs still stand on the floor with the body level. */
    static final float HIND_DROP=.17F;
    /** The head hangs this far below the body's centre line (its top .55 under the body top, its chin level with the floor). */
    static final float HEAD_Y=.6F;
    static final float[] FX={1.5F,-1.45F},FZ={-.9F,-1.0F};
    static final float FY=.5F;
    static final float[] HX={1.15F,-1.1F},HZ={1.7F,1.55F};
    static final float HY=.9F;
    /** The model's own jitter so the two sides are never a mirrored pair. */
    static final float[] FORE_REST={.05F,-.07F},FORE_SPLAY={.12F,-.07F},HIND_REST={.06F,.16F};

    private final ModelPart body,head,tongue,pouch;
    private final ModelPart[] fore=new ModelPart[2],hind=new ModelPart[2],tads=new ModelPart[3],pads=new ModelPart[2];

    public DartFrogModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        head=body.getChild("head");
        tongue=head.getChild("tongue");
        pouch=head.getChild("pouch");
        for(int i=0;i<2;i++) {
            fore[i]=body.getChild("fore"+i);
            hind[i]=body.getChild("hind"+i);
            pads[i]=fore[i].getChild("pad");
        }
        for(int i=0;i<3;i++) tads[i]=body.getChild("tad"+i);
    }

    /** The UV blocks: body (0,0), head (14,0), fore leg (24,0), tongue (22,5), tadpole decal (26,3), hind leg (0,5), pouch (8,5),
     *  toe pad (16,5). */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        PartDefinition body=mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-2F,-1,-1.5F,4,2,3),
                PartPose.offset(0,BODY_Y,.5F));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create().texOffs(14,0).addBox(-1.5F,-1,-2,3,2,2),
                PartPose.offset(0,HEAD_Y,-1.5F));
        head.addOrReplaceChild("tongue",CubeListBuilder.create().texOffs(22,5).addBox(-.5F,-.5F,-2,1,1,2),
                PartPose.offset(0,.45F,-2F));
        head.addOrReplaceChild("pouch",CubeListBuilder.create().texOffs(8,5).addBox(-1,0,-1,2,1,2),
                PartPose.offset(0,.3F,-1F));
        for(int i=0;i<2;i++) {
            var fore=body.addOrReplaceChild("fore"+i,CubeListBuilder.create().texOffs(24,0).addBox(-.5F,0,-.5F,1,2,1),
                    PartPose.offset(FX[i],FY,FZ[i]));
            fore.addOrReplaceChild("pad",CubeListBuilder.create().texOffs(16,5).addBox(i==0?-1.2F:-.8F,-.03F,-1.4F,2,0,2),
                    PartPose.offset(0,2F,0));
            body.addOrReplaceChild("hind"+i,CubeListBuilder.create().texOffs(0,5).addBox(-.5F,-.9F,-3,1,2,3),
                    PartPose.offset(HX[i],HY,HZ[i]));
        }
        float[] tx={-1F,.05F,1.1F},tz={-.45F,.5F,-.35F},ty={.12F,-.1F,.08F};
        for(int i=0;i<3;i++)
            body.addOrReplaceChild("tad"+i,CubeListBuilder.create().texOffs(26,3).addBox(-.5F,0,-1,1,0,2),
                    PartPose.offsetAndRotation(tx[i],-1.06F,tz[i],0,ty[i],0));
        return LayerDefinition.create(mesh,TEX_W,TEX_H);
    }

    /** How high the hop's arc carries the frog, model units, at hop phase {@code h}. The ENTITY's own jump supplies this height in
     *  the game; the studio applies it to the root so the pose can be judged in the air, and the legs use it to stay off the floor. */
    public static float hopLift(float h) {
        return 2.6F*Mth.sin(Mth.PI*Math.clamp((h-.22F)/.52F,0,1));
    }

    /** The lowest a hind slab (1 x 2 x 3, hinged at its rear, running forward) reaches below its hip at angle {@code th}. */
    static float low(float th) {
        float c=Mth.cos(th),s=Mth.sin(th);
        return Math.max(Math.max(1.1F*c+3*s,1.1F*c),Math.max(-.9F*c+3*s,-.9F*c));
    }

    @Override public void setupAnim(DartFrogRenderState st) {
        super.setupAnim(st);
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        float breath=Mth.sin(t*.15F+own);
        float h=Math.clamp(st.hop,0,1);
        float crouch=0,lift=hopLift(h),dip=0,f=0;
        if(h>0.001F) {
            crouch=MobAnimations.ease(h/.2F)*(1-MobAnimations.ease((h-.2F)/.08F));
            f=Math.clamp((h-.22F)/.52F,0,1);
            dip=.7F*Mth.sin(Mth.PI*Math.clamp((h-.74F)/.2F,0,1));
        }
        float air=Math.clamp(lift/1.0F,0,1),contact=1-air;
        float call=st.call,hold=st.callHold;
        float tg=h>0||call>0||hold>0?0:st.tongue;

        // ---- THE BODY: breathes, drops into the crouch, rises in an arc, nose up leaving and down arriving ----
        body.y=BODY_Y+.5F*crouch+dip+(.05F*breath+.035F*call)*(h>0?0:1)-.2F*hold;
        float pitch=BODY_REST-.14F*crouch-.22F*hold+.02F*breath+.06F*call;
        if(f>0&&f<1) pitch+=-.34F*Mth.cos(Mth.PI*f);
        pitch+=.12F*dip/.7F;
        // Steady the body so the snout lines up with the server's target at full reach.
        pitch=Mth.lerp(tg,pitch,BODY_REST);
        body.y=Mth.lerp(tg,body.y,BODY_Y);
        body.xRot=pitch;
        body.zRot=.03F*Mth.sin(t*.037F+own)*(1-Math.clamp(h*20,0,1));
        body.yRot=.05F*Mth.sin(t*.021F+own*2)*(1-Math.clamp(h*20,0,1))+.025F*Mth.sin(t*.9F)*call;

        // ---- THE HEAD: glances, tilts up to call, dips to the litter for the tongue; the throat pouch swells with the call ----
        float glance=Mth.sin(t*.045F+own)*.28F+Mth.sin(t*.113F+own*3)*.10F;
        head.xRot=.12F+.035F*breath-.34F*hold+(air>.5F?-.12F:0)+.05F*Mth.sin(t*.07F+own*2);
        head.y=HEAD_Y-.5F*Math.max(crouch,dip/.7F);
        head.yRot=glance*(h>0?.15F:1F)*(1-hold*.7F);
        head.zRot=.05F*Mth.sin(t*.031F+own*3);
        pouch.yScale=.3F+1.25F*call;pouch.xScale=1+.2F*call;pouch.zScale=1+.1F*call;
        head.yScale=head.xScale=head.zScale=1;
        // Lift on extension, then dip to the vanilla litter plane (0.25 model units above ground).
        if(tg>0) {
            body.yRot*=1-tg;body.zRot*=1-tg;
            head.yRot*=1-tg;head.zRot*=1-tg;
            head.xRot=Mth.lerp(tg,head.xRot,.06F)-.08F*tg*(1-tg);
        }
        tongue.visible=tg>.03F;
        tongue.zScale=Math.max(.01F,tg);
        tongue.xRot=.035F*tg;

        // ---- THE FORE PROPS: elbows back in the crouch, reaching forward in flight, solved to the ground at rest ----
        for(int i=0;i<2;i++) {
            var leg=fore[i];
            float stand=Gait.toGround(body.y,FX[i],FY,FZ[i],body.xRot,body.zRot,0);
            float contactRot=FORE_REST[i]+.40F*crouch-.28F*(dip/.7F)+.05F*Mth.sin(t*.09F+own+i*2.1F);
            float flightRot=-.95F+.40F*f;
            leg.xRot=Mth.lerp(air,contactRot,flightRot);
            float hipAbs=body.y+FY-lift;
            float bound=(24.3F-hipAbs)/(LEG*Math.max(.2F,Mth.cos(leg.xRot)));
            leg.yScale=Math.min(Mth.lerp(air,Math.clamp(stand/LEG,.3F,1.5F),.78F),bound);
            leg.zRot=FORE_SPLAY[i]-(i==0?.05F:-.05F)*air;
            leg.y=FY;
            pads[i].xRot=.10F*Mth.sin(t*.12F+own+i)+.45F*air*(1-f)-.2F*crouch;
        }

        // ---- THE HIND SLABS: folded along the flank at rest, unfolding backwards as the frog rises, trailing in flight ----
        float s=MobAnimations.ease(Math.clamp(lift/1.4F,0,1));
        for(int i=0;i<2;i++) {
            var leg=hind[i];
            float theta=HIND_REST[i]+.30F*crouch+(2.42F-HIND_REST[i])*s;
            leg.y=HY+HIND_DROP-(body.y-BODY_Y)*contact;
            float hipAbs=body.y+leg.y-lift;
            while(theta>0&&hipAbs+low(theta)>24.3F) theta-=.04F;
            leg.xRot=theta-(pitch-REST_PITCH)*contact;
            leg.zRot=(i==0?.07F:-.10F)*(1-.5F*s)+.02F*Mth.sin(t*.08F+own+i*1.7F);
            leg.yRot=(i==0?-.21F:.17F)*(1-.7F*s)+(i==0?-.05F:.05F)*s;
        }

        // ---- THE TADPOLES: shown by the count, their tails flick ----
        for(int i=0;i<3;i++) {
            tads[i].visible=i<st.tadpoles;
            tads[i].zRot=.12F*Mth.sin(t*.35F+own+i*2.3F);
        }
    }
}
