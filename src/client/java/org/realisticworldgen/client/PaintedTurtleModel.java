package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;

/** SMALL FAUNA 2.19 (SF-28). The installed painted turtle (look B of the SF-19 study): TEN parts, a flat shell slab with a second,
 *  smaller slab stepped on top for the dome, the plastron, a separate neck, a separate head (the eyes PAINTED on it), a tail box and
 *  four legs. The shell is 10 long and 8 wide, the animal 5 high and about 14 long with the neck out. Model space: y runs down, the
 *  ground is y = 24, the animal faces -z.
 *
 *  THE POSES are four weights over one skeleton: stand (idle and the walk), bask (legs splayed out flat, neck long, belly down), swim
 *  (all four legs rowing out to the sides in diagonal pairs) and the slide, which runs bask to swim through a gather, a push over
 *  the edge and a splash. */
public final class PaintedTurtleModel extends EntityModel<PaintedTurtleRenderState> {
    /** Walk position per cycle of the legs. */
    public static final float STRIDE=2F;
    static final float BREATH=Mth.TWO_PI/40,LOOK=Mth.TWO_PI/80,STROKE=Mth.TWO_PI/20;

    static float smooth(float a,float b,float x) {float t=Math.clamp((x-a)/(b-a),0,1);return t*t*(3-2*t);}

    final ModelPart all,body,neck,head,tail;
    /** Front +x, front -x, hind +x, hind -x. */
    final ModelPart[] legs=new ModelPart[4];

    public PaintedTurtleModel(ModelPart root) {
        super(root);
        all=root.getChild("all");
        body=all.getChild("body");
        neck=body.getChild("neck");
        head=neck.getChild("head");
        tail=body.getChild("tail");
        for(int i=0;i<4;i++) legs[i]=body.getChild("leg"+i);
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var all=root.addOrReplaceChild("all",CubeListBuilder.create(),PartPose.ZERO);
        var body=all.addOrReplaceChild("body",CubeListBuilder.create(),PartPose.offset(0,21,0));
        body.addOrReplaceChild("shell",CubeListBuilder.create().texOffs(0,0).addBox(-4,0,-5,8,2,10),PartPose.offset(0,-1,0));
        body.addOrReplaceChild("dome",CubeListBuilder.create().texOffs(0,12).addBox(-3,0,-4,6,1,8),PartPose.offset(0,-2,0));
        body.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(58,9).addBox(-.5F,-.5F,0,1,1,2),PartPose.offset(0,.5F,5));
        body.addOrReplaceChild("plastron",CubeListBuilder.create().texOffs(36,0).addBox(-2.5F,0,-4,5,1,8),PartPose.offset(0,1,0));
        var neck=body.addOrReplaceChild("neck",CubeListBuilder.create().texOffs(36,9).addBox(-1,-1,-3,2,2,3),PartPose.offset(0,.5F,-4));
        neck.addOrReplaceChild("head",CubeListBuilder.create().texOffs(46,9).addBox(-1.5F,-1.5F,-3,3,3,3),PartPose.offset(0,0,-3));
        for(int i=0;i<4;i++) {
            float side=i%2==0?1:-1;
            body.addOrReplaceChild("leg"+i,CubeListBuilder.create().texOffs(i*10,21).addBox(-1,0,-1.5F,2,3,3),
                    PartPose.offset(side*3.5F,0,i<2?-3:3));
        }
        return LayerDefinition.create(mesh,64,32);
    }

    @Override public void setupAnim(PaintedTurtleRenderState s) {
        super.setupAnim(s);
        float t=s.ageInTicks,own=s.individual*Mth.TWO_PI;
        float speed=Math.min(1,s.walkAnimationSpeed),gait=s.walkAnimationPos/STRIDE;
        float drive=Math.clamp(speed/.35F,0,1);
        // The slide: gather (legs pulled in, neck drawn back), the push over the edge, the splash into the swim.
        float sl=s.slide;
        float gather=smooth(0,.22F,sl),travel=smooth(.2F,.78F,sl),drop=smooth(.40F,.90F,sl),enter=smooth(.6F,1,sl);
        float wb=sl>0?1-gather:s.bask;
        float ws=sl>0?enter:s.swim;
        float wd=Math.max(0,1-wb-ws);
        float sum=wd+wb+ws;wd/=sum;wb/=sum;ws/=sum;
        float push=sl>0?travel*(1-enter):0;
        float tuck=sl>0?gather*(1-smooth(.5F,.8F,sl)):0;

        // ---- THE LEGS: four weights over one limb ----
        float stroke=t*STROKE+own*0;
        for(int i=0;i<4;i++) {
            boolean front=i<2;
            float side=i%2==0?1:-1;
            float diag=(i==0||i==3)?0:.5F;                         // diagonal pairs
            float walkSwing=.62F*drive*Mth.sin((gait+diag)*Mth.TWO_PI);
            float walkOut=.20F+.10F*drive*Math.max(0,Mth.sin((gait+diag)*Mth.TWO_PI+.9F));
            // The basking limbs: front pair forward and out, hind pair back and out, one hind foot kicked further.
            float baskX=front?-.55F:.90F+(i==3?.16F*Mth.sin(own):0);
            float baskOut=front?.95F:1.12F+(i==2?.10F*Mth.cos(own):0);
            // The swim: the power stroke is fast and the recovery slow, diagonal pairs.
            float a=stroke+(diag*Mth.TWO_PI);
            float rowing=Mth.sin(a)+.28F*Mth.sin(2*a+.6F);
            float swimX=front?-.30F+.78F*rowing:.52F+.42F*rowing;
            float swimOut=front?1.18F-.10F*Mth.cos(a):1.28F-.12F*Mth.cos(a);
            float x=wd*walkSwing+wb*baskX+ws*swimX;
            float out=wd*walkOut+wb*baskOut+ws*swimOut;
            // Over the edge the legs scrabble, then tuck for the drop.
            x+=push*(front?.5F:-.3F)*Mth.sin(t*.9F+i*1.7F);
            x=Mth.lerp(tuck*.8F,x,front?-.2F:.35F);
            out=Mth.lerp(tuck,out,.15F);
            legs[i].xRot=x;
            legs[i].zRot=-side*out;
            legs[i].yRot=-side*(wb*.18F+ws*(front?.30F*Mth.cos(a):.15F*Mth.cos(a)));
            legs[i].y=-.5F*wb;
            legs[i].x=side*(3.5F+.5F*wb);
        }

        // ---- THE BODY ----
        float breath=Mth.sin(t*BREATH+own);
        float bob=drive*.30F*Math.abs(Mth.sin(gait*Mth.TWO_PI*2));
        all.y=-.20F*breath*wd+1F*wb-bob*wd+8F*drop+.5F*ws;
        all.z=-14F*travel;
        body.xRot=.62F*Mth.sin(Mth.PI*smooth(.28F,.95F,sl))*(sl>0?1:0)-.05F*ws+.02F*Mth.sin(t*LOOK+own);
        body.zRot=.06F*drive*Mth.sin(gait*Mth.TWO_PI)*wd+.03F*Mth.sin(t*BREATH*.5F+own)*ws;
        body.yRot=.07F*drive*Mth.sin(gait*Mth.TWO_PI+1.2F)*wd+.04F*Mth.sin(t*LOOK+own)*wd;

        // ---- THE NECK AND HEAD ----
        float len=1+.15F*breath*wd+.9F*wb+.14F*Mth.sin(t*LOOK*2+own)*wb+.2F*ws+.34F*drive*Mth.sin(gait*Mth.TWO_PI*2+.5F)*wd
                -.42F*tuck+.5F*s.neck*(1-wb);
        // The head hangs off the neck, so it inherits the neck's stretch: counter-scale it, and let the parent's scale
        // carry its offset out to the end of the long neck.
        neck.zScale=len;
        head.z=-3;
        head.zScale=1/len;
        neck.xRot=-.38F*wb-.05F*ws+.04F*Mth.sin(t*LOOK+own)*wd+.18F*tuck;
        neck.yRot=.45F*Mth.sin(t*LOOK+own)*wd*(1-drive)+.12F*Mth.sin(t*LOOK*2+own)*wb+.06F*drive*Mth.sin(gait*Mth.TWO_PI+2);
        head.xRot=.20F*wb+.06F*ws+.05F*Mth.sin(t*BREATH+own)*wd;
        head.yRot=.30F*Mth.sin(t*LOOK*2+own*2)*wd*(1-drive)+.35F*Mth.sin(t*LOOK*2+own+1)*wb;

        // Lift the beak in two alternating pulls. Keep the shell and the
        // paddle stroke free, including when a dive interrupts a bite.
        if(s.tug!=0&&sl==0&&wb==0) {
            float pull=s.tug*ws;
            neck.xRot-=.29F*Math.abs(pull);
            neck.yRot+=.20F*pull;
            head.xRot+=.11F*Math.abs(pull);
            head.yRot+=.12F*pull;
        }

        // ---- THE TAIL (look B) ----
        if(tail!=null) {
            tail.yRot=.30F*Mth.sin(t*LOOK*2+own)*(wd*(1-drive)+wb)+.35F*drive*Mth.sin(gait*Mth.TWO_PI+Mth.PI)*wd
                    +.28F*Mth.sin(stroke*.5F)*ws;
            tail.xRot=.06F*Mth.sin(t*BREATH+own)+.12F*wb;
        }
    }
}
