package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.UvPack;
import org.realisticworldgen.fabric.Walrus;
import org.joml.Vector3f;

/** R363, R334, R400. THE WALRUS, rebuilt.
 *
 *  Reported from play: "horrible models and textures". The first walrus was a plank of three boxes with a box of a head
 *  on it and two sticks for tusks. What makes a walrus a walrus at a hundred metres, and what this is built from:
 *  <ol>
 *  <li>A MASSIVE WEDGE, THICKEST AT THE SHOULDER: four sections falling away from it -- eighteen texels deep and
 *      twenty-two across at the chest, then fifteen, twelve and eight -- the hind end on its own hinge so it can flex:
 *      a walrus is a sack of blubber poured forward onto its own shoulders.</li>
 *  <li>FOLDS OF SKIN: a roll of fat over the nape and the throat fold hanging under the neck, which swells when it
 *      bellows, and the hide itself laid in creases, bosses and scars.</li>
 *  <li>A SMALL HEAD ON A THICK NECK, with the WHISKER PAD hung below it as its own mass, as wide as the skull: rows of
 *      stiff pale bristles painted on it and cut ragged in alpha below and beside it, and small eyes set high on brow
 *      bumps.</li>
 *  <li>THE TUSKS, each two sections of ivory -- a thick root coming out of the lip and a narrower tip curving back, worn
 *      blunt and yellowed at the end. They REST on the shingle: however the head is carried, a tusk that would reach
 *      the ground is swung forward to lie on it rather than through it ({@link #rest}).</li>
 *  <li>FORE FLIPPERS IT HAULS WITH: an arm down from the shoulder and a broad flat hand turned forward and out on the
 *      ground, five digits cut at its end; and HIND FLIPPERS, broad and lobed, trailing behind or turned forward under
 *      the body.</li>
 *  </ol>
 *
 *  <h2>What it does, each with its own pose</h2>
 *  Lying hauled out with its head up or down on the shingle; heaped over onto a neighbour; shoving; the land lurch,
 *  which is a hump and not a walk; the swim, the hind flippers sweeping side to side in turn; the dive; rooting on the
 *  bottom with the whisker pad sweeping; the heave out on its tusks; the threat in the water; the BELLOW, neck up and
 *  the throat swelling; and two bulls SPARRING, reared on their fore flippers and jabbing down with the tusks.
 *
 *  <h2>Standing on its own box</h2>
 *  A walrus lying down lies ON the floor of its box. Every nose-down attitude lifts the body by what it tips it, so the
 *  muzzle on the sea bed puts the hind end up rather than through the floor. */
public final class WalrusModel extends EntityModel<WalrusRenderState> {
    /** One stride of the lurch per this much walk position. */
    public static final float STRIDE=2.4F;
    /** Where the body pivot hangs lying down (the belly exactly on the floor) and swimming (higher, legs trailing). */
    static final float LIE=15F,FLOAT=12F;
    /** How far above the floor of the box the lowest point of a tusk is kept: the tusks rest on the shingle, they do
     *  not go into it. */
    static final float TUSK_CLEAR=1.3F;

    private final ModelPart body,rear,tail,hindLeft,hindRight,neck,fold,head,browLeft,browRight,muzzle;
    private final ModelPart whiskersLeft,whiskersRight,bristles,tuskLeft,tuskRight,tipLeft,tipRight;
    private final ModelPart foreLeft,foreRight,handLeft,handRight;

    public WalrusModel(ModelPart root) {
        super(root,RenderTypes::entityCutout);
        body=root.getChild("body");
        rear=body.getChild("rear");
        tail=rear.getChild("tail");
        hindLeft=rear.getChild("hind_left");
        hindRight=rear.getChild("hind_right");
        neck=body.getChild("neck");
        fold=neck.getChild("fold");
        head=neck.getChild("head");
        browLeft=head.getChild("brow_left");
        browRight=head.getChild("brow_right");
        muzzle=head.getChild("muzzle");
        whiskersLeft=muzzle.getChild("whiskers_left");
        whiskersRight=muzzle.getChild("whiskers_right");
        bristles=muzzle.getChild("bristles");
        tuskLeft=muzzle.getChild("tusk_left");
        tuskRight=muzzle.getChild("tusk_right");
        tipLeft=tuskLeft.getChild("tip");
        tipRight=tuskRight.getChild("tip");
        foreLeft=body.getChild("fore_left");
        foreRight=body.getChild("fore_right");
        handLeft=foreLeft.getChild("hand");
        handRight=foreRight.getChild("hand");
    }

    public static LayerDefinition createBodyLayer() {
        // Packed, not typed: see BrownBearModel. The tusks and the brisket below were resized half a dozen times and
        // a hand-kept texOffs table goes stale on every one of them.
        var uv=new UvPack(128,256);
        var mesh=new MeshDefinition();var root=mesh.getRoot();

        var barrel=uv.box(-11,-4,-13,22,13,17);
        uv.box(barrel,-10,-3,-19,20,12,6);                   // the brisket, forward and down under the head
        var body=root.addOrReplaceChild("body",barrel,PartPose.offset(0,LIE,0));
        // THE HIND END: one box, hinged on the barrel's own top-rear edge so the back FALLS from the shoulder in a
        // line rather than stepping down to it, and four texels narrower, because nothing behind the shoulder is as
        // thick as the shoulder.
        var rear=body.addOrReplaceChild("rear",uv.box(-9,-1,0,18,11,13),PartPose.offsetAndRotation(0,-1,4,.10F,0,0));
        rear.addOrReplaceChild("tail",uv.box(-3,-2,0,6,4,2),PartPose.offsetAndRotation(0,5,12,.25F,0,.05F));
        // THE HIND FLIPPERS: broad, flat and lobed (the lobes are cut in alpha), trailing behind the hips.
        rear.addOrReplaceChild("hind_left",uv.box(-3,0,0,6,1,9),PartPose.offsetAndRotation(4.2F,9F,12,.10F,.30F,.06F));
        rear.addOrReplaceChild("hind_right",uv.box(-3,0,0,6,1,9),PartPose.offsetAndRotation(-4.2F,9F,12,.10F,-.26F,-.05F));
        // THE NECK, MERGED INTO THE HEAD'S MASS. It was sixteen across and sixteen deep -- as wide as the body and
        // as big as the skull -- so on the front view the body, the neck and the head ran together into one mound
        // with a face built into it, where the chosen sheet has a head sitting clearly ON a body. It is a SHORT
        // collar now, fourteen across and eight deep, stepping the width down from the barrel's twenty-two to the
        // skull's twelve. It stays a separate part because the bellow stretches it, the doze drops it and the spar
        // swings it, and merging the two outright would cost four poses to buy one silhouette.
        // THE COLLAR'S CROWN, cut from eight texels to five. It stood six or seven texels above the skull's own
        // pivot, which made it the tallest thing on the animal from three-quarter and left the head reading as hung
        // off the front of it. Its WIDTH is untouched at fourteen -- that is the step from the barrel's twenty-two
        // to the skull's twelve, and the step is what stopped the FRONT view being a featureless mound. The two
        // separate cleanly because one is the box's height and the other is its width.
        var neck=body.addOrReplaceChild("neck",uv.box(uv.box(-7,-5,-4,14,5,5),-6.5F,-6,-3.5F,13,2,3),
                PartPose.offsetAndRotation(0,0,-12,-.55F,0,0));
        // The throat fold, narrowed with it: seventeen across it was most of what made the front view a mound.
        neck.addOrReplaceChild("fold",uv.box(-6.5F,-1,-1,13,8,2),PartPose.offset(0,0,-2));
        // THE HEAD. Shortening the neck did NOT cost it its proudness, because what made the front view a mound was
        // the neck's WIDTH and not the head's height: once the collar steps down from twenty-two to fourteen to
        // twelve, the head reads as sitting on the body at any height. So it is carried LOWER than the old build's,
        // not higher -- raised to keep it proud it stood four texels out through the top of its own collision box,
        // and a head a player cannot hit is worse than a head that is merely clear of the back.
        //
        // TRIED AND BACKED OUT: seating the head on the neck's own crown (offset -7) to stop the collar standing
        // taller than the skull. It did read as more of a head on a body, and it cost four texels of height -- the
        // animal went back to twenty-six against the chosen sheet's twenty-two -- and put the skull one and a half
        // texels out through its collision ceiling again. That is trading the two things that were asked for against
        // the one that was not, so it is not mine to take.
        var head=neck.addOrReplaceChild("head",uv.box(uv.box(-6,-5,-7,12,9,7),-5,-6,-6,10,1,5),
                PartPose.offsetAndRotation(0,-2,-4,.50F,.03F,0));
        head.addOrReplaceChild("brow_left",uv.box(-1,-1,-1.5F,2,2,3),PartPose.offsetAndRotation(4.4F,-4.6F,-4.6F,0,.10F,.12F));
        head.addOrReplaceChild("brow_right",uv.box(-1,-1,-1.5F,2,2,3),PartPose.offsetAndRotation(-4.4F,-4.4F,-4.8F,0,-.10F,-.12F));
        // THE WHISKER PAD, hung BELOW the skull and as wide as it, bulging a texel proud across its front.
        var muzzle=head.addOrReplaceChild("muzzle",uv.box(uv.box(-6,-2,-4,12,7,4),-5,-1,-5,10,5,1),
                PartPose.offsetAndRotation(0,1,-7,.06F,0,0));
        muzzle.addOrReplaceChild("whiskers_left",uv.box(0,2,-4,0,4,4),PartPose.offsetAndRotation(6.05F,0,0,0,0,-.18F));
        muzzle.addOrReplaceChild("whiskers_right",uv.box(0,2,-4,0,4,4),PartPose.offsetAndRotation(-6.05F,0,0,0,0,.18F));
        muzzle.addOrReplaceChild("bristles",uv.box(-5,3,0,10,3,0),PartPose.offsetAndRotation(0,0,-5.05F,-.10F,0,0));
        // THE TUSKS, and on a bull they are HEAVY: four texels through the root where the old pair were three, and
        // fourteen long between them. Ivory is the whole of what names this animal at twenty blocks and the candidate
        // round was turned down for drawing it as two grey sticks.
        tusk(uv,muzzle,"tusk_left",3.5F,.10F);
        tusk(uv,muzzle,"tusk_right",-3.5F,-.08F);
        flipper(uv,body,"fore_left",1);
        flipper(uv,body,"fore_right",-1);
        return LayerDefinition.create(mesh,128,256);
    }
    private static void tusk(UvPack uv,PartDefinition muzzle,String name,float x,float yaw) {
        var tusk=muzzle.addOrReplaceChild(name,uv.box(-2,0,-2,4,7,4),
                PartPose.offsetAndRotation(x,3.6F,-2.6F,.14F,yaw,Math.signum(x)*-.05F));
        tusk.addOrReplaceChild("tip",uv.box(-1.5F,0,-1.5F,3,5,3),
                PartPose.offsetAndRotation(0,6.6F,0,.16F,0,Math.signum(x)*.04F));
    }
    private static void flipper(UvPack uv,PartDefinition body,String name,int side) {
        var arm=body.addOrReplaceChild(name,uv.box(-2,0,-2,4,5,4),
                PartPose.offsetAndRotation(side*9.5F,4,-9,0,0,side*-.10F));
        arm.addOrReplaceChild("hand",uv.box(-3,-1,-7,6,1,8),PartPose.offsetAndRotation(0,5,0,0,side*.55F,0));
    }

    @Override public void setupAnim(WalrusRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float out=Mth.clamp(state.hauled,0,1),wet=1-out;
        float heave=Mth.clamp(state.lever,0,1),push=Mth.clamp(state.shove,0,1);
        float bellow=Mth.clamp(state.bellow,0,1),spar=Mth.clamp(state.spar,0,1);
        float speed=Math.min(1,state.walkAnimationSpeed),gait=state.walkAnimationPos/STRIDE;
        var work=state.work;
        boolean threat=work==Walrus.Work.THREAT;
        float root=work==Walrus.Work.ROOT?1:0,dive=work==Walrus.Work.DIVE?1:0;
        float flee=work==Walrus.Work.FLEE?1:0;
        float still=(1-speed)*(1-heave)*(1-spar);
        float breath=MobAnimations.breathe(t,.045F,own);
        // Dozing: lying still and not arguing, the head comes down onto the shingle and the tusks rest on it.
        float doze=out*still*(1-push)*(1-bellow)*(state.heaped?1:.55F)*(.5F+.5F*Mth.sin(t*.004F+own));
        doze=state.doze>=0?state.doze:Mth.clamp(doze*1.6F-.3F,0,1);

        // ---- THE BARREL. Lying: the belly on the floor. Swimming: higher, level. Rooting: face in the bed, tail up,
        // and the body LIFTED by what it tips so the hind end does not go through the floor.
        float cycle=Mth.sin(gait*Mth.TWO_PI),rise=Mth.cos(gait*Mth.TWO_PI);
        float hump=out*speed*(1+.6F*flee);
        body.y=Mth.lerp(out,FLOAT,LIE)-root*9.6F-dive*1.5F-heave*4.5F-spar*2.2F-bellow*.6F;
        body.y-=hump*1.4F*Math.max(0,rise);
        // And by what the lurch's own pitch tips its ends: a front or a back end twelve texels out from the middle.
        body.y-=out*12F*Mth.sin(Math.abs(hump*.10F*cycle));
        float lean0=(state.heaped?out:0)*.55F;
        // A barrel rolled onto its side lifts by what the roll tips its low edge: eleven texels out from the middle.
        body.y-=out*11F*Mth.sin(Math.abs(lean0*.27F)+Math.abs(push*.05F));
        float lean=(state.heaped?out:0)*.55F;
        body.zRot=lean*(.24F+.03F*breath)+push*.05F*Mth.sin(t*.42F+own)+wet*.06F*Mth.sin(MobAnimations.lag(t,4)*.12F+own);
        body.xRot=root*.42F+dive*.20F-heave*.30F-spar*.22F+hump*.10F*cycle+wet*.04F*Mth.sin(t*.09F+own)
                +.012F*breath-bellow*.06F;
        body.yRot=still*.03F*Mth.sin(t*.021F+own*1.7F)+wet*.05F*Mth.sin(t*.07F+own);
        // The chest heaves with the breath by rotation, never by scale -- a scaled body drags its flippers with it.
        rear.xRot=.04F-hump*.24F*cycle+wet*.08F*Mth.sin(MobAnimations.lag(t,3)*.14F+own)+heave*.20F+root*.18F
                +spar*.10F;
        rear.yRot=wet*.20F*Mth.sin(t*(.12F+.06F*dive)+own)+hump*.06F*Mth.sin(gait*Mth.TWO_PI+1.4F)+lean*.10F;
        rear.zRot=-lean*.10F;
        tail.xRot=.20F+.14F*Mth.sin(MobAnimations.lag(t,5)*.12F+own)+hump*.20F*cycle;
        tail.yRot=wet*.25F*Mth.sin(MobAnimations.lag(t,5)*.12F+own);

        // ---- THE NECK AND HEAD. Lying awake, the head is carried up off the shingle; dozing, it comes down onto it.
        // The bellow stretches the neck up and swells the throat; the threat levels the tusks.
        float lagged=MobAnimations.lag(t,4);
        neck.xRot=-.55F+wet*.35F+doze*.33F+root*.25F-heave*.25F-(threat?.20F:0)-bellow*.35F
                +spar*.30F+still*.04F*Mth.sin(t*.031F+own)+.02F*breath;
        neck.yRot=push*.32F*Mth.sin(t*.42F+own)+still*.10F*Mth.sin(t*.017F+own*2.3F)*(1-doze)
                +wet*.08F*Mth.sin(t*.05F+own+1.1F);
        neck.zRot=-lean*.14F+push*.08F*Mth.sin(t*.42F+own+.7F);
        head.xRot=.50F-wet*.28F+doze*.22F+root*.30F-heave*.22F-(threat?.35F:0)-bellow*.55F
                +still*.05F*Mth.sin(lagged*.031F+own)+.02F*breath;
        head.yRot=.03F+push*.24F*Mth.sin(lagged*.42F+own)+still*.12F*Mth.sin(lagged*.017F+own*2.3F)*(1-doze);
        head.zRot=lean*.10F+push*.10F*Mth.sin(lagged*.42F+own+.4F);
        // THE BELLOW: the throat fold swells and slackens on the call's own pulse.
        float pulse=bellow*Math.max(0,Mth.sin(state.phase*Mth.TWO_PI*3));
        fold.yScale=1+.12F*pulse+.015F*breath;
        fold.zScale=1+.30F*pulse;
        fold.xScale=1+.06F*pulse;
        // ROOTING: the pad sweeps SIDE TO SIDE through the sediment, the bristles leading it.
        float sweep=root*Mth.sin(t*.30F+own);
        muzzle.xRot=.06F+root*.10F+.03F*breath-(threat?.10F:0)+heave*.20F+bellow*.25F;
        muzzle.yRot=sweep*.30F;
        muzzle.zRot=sweep*.10F+lean*.05F;
        float twitch=.10F*Mth.sin(t*.21F+own)+.30F*root;
        whiskersLeft.zRot=-.18F-twitch*.5F-.05F*Mth.sin(t*.17F+own*1.6F);
        whiskersRight.zRot=.18F+twitch*.5F+.05F*Mth.sin(t*.19F+own*2.1F);
        bristles.xRot=-.10F-twitch*.6F;
        // A blink on the brows, on its own clock, and the brows down in a threat.
        float blink=Mth.clamp((Mth.sin(t*.031F+own*3.1F)-.93F)*14,0,1);
        browLeft.yScale=1-.5F*blink;browRight.yScale=1-.5F*Mth.clamp((Mth.sin(t*.031F+own*3.1F+.18F)-.93F)*14,0,1);
        browLeft.zRot=.12F-(threat?.25F:0)+.03F*Mth.sin(t*.05F+own);
        browRight.zRot=-.12F+(threat?.25F:0)-.03F*Mth.sin(t*.05F+own+1.3F);

        // ---- THE TUSKS. Hanging, a hair apart, on the head's own motion; driven down and forward in a heave, where
        // they take the weight; levelled at the threat; swung in the shove; jabbed down in the spar.
        float jab=spar*MobAnimations.stroke(state.phase*4%1,.25F);
        float hang=.14F-heave*.85F-(threat?.55F:0)+doze*.35F;
        tuskLeft.xRot=hang+push*.18F*Mth.sin(t*.42F+own)-jab*.25F+still*.02F*Mth.sin(lagged*.05F+own);
        tuskRight.xRot=hang+.02F-push*.16F*Mth.sin(t*.42F+own)-jab*.22F+still*.02F*Mth.sin(lagged*.05F+own+2.2F);
        tuskLeft.zRot=-.05F+push*.12F*Mth.sin(t*.42F+own+.9F);
        tuskRight.zRot=.05F-push*.11F*Mth.sin(t*.42F+own+.9F);
        tipLeft.xRot=.16F-heave*.10F;tipRight.xRot=.17F-heave*.10F;
        if(spar>0) {
            // Reared on the fore flippers, the head swung down and to the side on each jab.
            neck.xRot+=jab*.45F;
            head.xRot+=jab*.25F;
            neck.yRot+=spar*.30F*Mth.sin(state.phase*Mth.TWO_PI*2+own);
        }

        // ---- THE FORE FLIPPERS. Ashore they prop the chest, hands flat and turned out; in the lurch they pull
        // together on the stance half; in the water they lie back along the flanks and steer.
        float pull=hump*cycle;
        float prop=out*(1-doze*.6F);
        for(int s=0;s<2;s++) {
            var arm=s==0?foreLeft:foreRight;var hand=s==0?handLeft:handRight;float side=s==0?1:-1;
            arm.xRot=-pull*.45F+heave*-.70F+spar*-.50F+wet*(1.15F+.12F*Mth.sin(t*.10F+own+s*.6F))
                    +doze*.20F-body.xRot*prop;
            arm.yRot=side*(wet*.35F);
            arm.zRot=side*(-wet*.35F-doze*.20F)-out*body.zRot;
            hand.xRot=-arm.xRot-body.xRot*prop+wet*.30F;
            hand.yRot=side*(.55F*out+.10F*wet+pull*.20F);
            hand.zRot=side*(wet*.20F*Mth.sin(t*.08F+own+s))-(arm.zRot+body.zRot)*out;
            // ON THE GROUND, whatever the barrel is doing: the hand's real lowest corner is found through the parts'
            // own transforms and the arm's root is moved along the body until that corner is on the floor. Out of the
            // water only; in it the arm hangs from where it is built.
            arm.y=4;
            if(out>0) for(int pass=0;pass<2;pass++) {
                float low=lowest(HAND,body,arm,hand);
                arm.y=Mth.clamp(arm.y-(low-(24-.1F))*out,1,7);
            }
        }

        // ---- THE HIND FLIPPERS. In the water they are the engine: they sweep side to side IN TURN, the power stroke
        // one and then the other, and the hind end yaws a beat behind them. Ashore they trail, or come forward under
        // the body on the gather half of the lurch.
        float beat=t*(dive>0?.20F:.14F)+own;
        float gather=hump*Math.max(0,-cycle);
        hindLeft.yRot=.28F+wet*.55F*Mth.sin(beat)+gather*.30F;
        hindRight.yRot=-.24F+wet*.55F*Mth.sin(beat+Mth.PI)-gather*.30F;
        hindLeft.xRot=.10F+wet*.12F*Mth.sin(beat+1.3F)-gather*.40F+heave*.25F+root*.20F;
        hindRight.xRot=.10F+wet*.12F*Mth.sin(beat+Mth.PI+1.3F)-gather*.38F+heave*.25F+root*.20F;
        hindLeft.zRot=.06F+wet*.35F*Mth.sin(beat+.6F)-out*body.zRot*.5F;
        hindRight.zRot=-.05F-wet*.35F*Mth.sin(beat+Mth.PI+.6F)-out*body.zRot*.5F;
        rest(tuskLeft,tipLeft);
        rest(tuskRight,tipRight);
    }

    /** A TUSK RESTS ON THE GROUND. The tip's real lowest corner is found through the parts' own transforms, and if it
     *  is under {@link #TUSK_CLEAR} over the floor the tusk is swung FORWARD -- the way a walrus's tusks lie out along
     *  the ice when it puts its head down -- a little at a time until it is not. Forward is a negative turn: a positive
     *  one swings the tip back under the chin, into the chest. */
    private void rest(ModelPart tusk,ModelPart tip) {
        for(int turn=0;turn<26;turn++) {
            if(lowest(TIP,body,neck,head,muzzle,tusk,tip)<=24-TUSK_CLEAR) return;
            tusk.xRot-=.12F;
        }
    }
    /** The corners of a tusk's tip and of a fore flipper's hand, in their own parts' units. */
    private static final float[][] TIP=corners(-1.5F,0,-1.5F,1.5F,5,1.5F),HAND=corners(-3,-1,-7,3,0,1);
    private static float[][] corners(float x0,float y0,float z0,float x1,float y1,float z1) {
        var out=new float[8][];
        for(int i=0;i<8;i++) out[i]=new float[]{(i&1)==0?x0:x1,(i&2)==0?y0:y1,(i&4)==0?z0:z1};
        return out;
    }
    private final PoseStack pose=new PoseStack();
    private final Vector3f corner=new Vector3f();
    /** The lowest of these corners on the animal, in model y (which runs DOWN, so the largest), through the chain of
     *  parts from the body out: the parts' real transforms, so a roll, a yaw and a pitch are all paid for. */
    private float lowest(float[][] corners,ModelPart... chain) {
        pose.pushPose();
        for(var part:chain) part.translateAndRotate(pose);
        var m=pose.last().pose();
        float low=-1e9F;
        for(var c:corners) {
            corner.set(c[0]/16F,c[1]/16F,c[2]/16F);
            m.transformPosition(corner);
            low=Math.max(low,corner.y*16);
        }
        pose.popPose();
        return low;
    }
}
