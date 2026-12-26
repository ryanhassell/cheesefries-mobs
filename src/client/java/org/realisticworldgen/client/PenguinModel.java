package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.BirdAnimations;
import org.realisticworldgen.client.mob.BirdBody;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;

public final class PenguinModel extends EntityModel<PenguinRenderState> {
    /** THE FOUR BIRDS: two species, grown and young. */
    public enum Design {
        /** THE ADELIE: black hood and back, a crisp white front from the throat down, the small white ring round the
         *  eye, a short stubby bill, pink feet. Single breast and continuous hood. */
        ADELIE("adelie_penguin",false),
        /** THE EMPEROR: taller and sleek, a slate-grey back under a black head, the orange-yellow ear patch running down
         *  into a pale yellow blush on the upper chest, a long bill with its orange stripe, black feet. */
        EMPEROR("emperor_penguin",false),
        /** THE ADELIE CHICK: a pear of sooty grey down, darker at the head. */
        ADELIE_CHICK("adelie_penguin_chick",true),
        /** THE EMPEROR CHICK: silver-grey down, a black head and a white face mask. */
        EMPEROR_CHICK("emperor_penguin_chick",true);

        public final String skin;
        public final boolean chick;
        Design(String skin,boolean chick) {this.skin=skin;this.chick=chick;}
    }

    /** TWO GAITS on its feet: the WADDLE (four units a cycle at a duty of .80, the roll IS the walk) and the HURRY. */
    public static final Gait.Cycle WADDLE=new Gait.Cycle(Gait.Pattern.WALK,.80F,4),
            HURRY=new Gait.Cycle(Gait.Pattern.WALK,.54F,8);
    public static final float STRIDE=4/Gait.UNITS_PER_POS;
    /** The body's pivot: at the hips. Model y 24 is the ground. */
    static final float STAND_Y=18F;
    /** The leg, the same on all four: hip up inside the body, a short shank, webbed feet. */
    static final float HIP_Y=1F,UPPER=3F,LOWER=2F,TOE=3F,SOLE=1F,CLEAR=1.1F;
    static final float[] LEG_X={2.0F,-2.0F},LEG_Z={.4F,.8F};
    /** How far the column tips from vertical to lie down: a right angle and a little past it. */
    static final float LIE_DOWN=1.62F;
    /** How far a flipper strokes under water. */
    static final float STROKE=1.05F;
    /** The display's head-up: the bill to the sky. */
    static final float SKY=1.30F;
    /** The tail's rest angle: down and back to the ground behind the feet, where it props the bird. */
    static final float TAIL=-.72F;

    /** WHAT THE ANIMATION NEEDS TO KNOW OF A DESIGN: where the head is hung, how far it rides over the shoulders, how
     *  far the flipper is splayed off the flank to clear the belly, where the belly's front is (so a bird laid on it
     *  lies ON the ground), and the sheet. */
    record Rig(float neckY,float neckZ,float headUp,float splay,float bellyFront,float flipperFlex,int width,int height) {}
    static Rig rig(Design d) {
        return switch(d) {
            case ADELIE->new Rig(-3.25F,-.75F,4F,.045F,4.5F,.10F,64,64);
            case EMPEROR->new Rig(-8F,-1F,4F,.17F,5.05F,.12F,128,64);
            case ADELIE_CHICK->new Rig(-1.25F,-.75F,3F,.06F,4F,.08F,64,64);
            case EMPEROR_CHICK->new Rig(-4.5F,-.5F,3.5F,.25F,5.5F,.08F,128,64);
        };
    }

    private final Rig rig;
    private final boolean young,adelie,adelieLegs;
    private final ModelPart body,head,bill,billLower,pebble,lidRight,lidLeft,tail,egg;
    private final BirdBody.Feathers[] flippers=new BirdBody.Feathers[2];
    private final ModelPart[] thighs=new ModelPart[2],shanks=new ModelPart[2],feet=new ModelPart[2];
    private final Gait.Foot foot=new Gait.Foot();

    public PenguinModel(ModelPart root,Design design) {
        super(root);
        rig=rig(design);
        young=design.chick;
        adelie=design==Design.ADELIE;
        adelieLegs=adelie||design==Design.ADELIE_CHICK;
        body=root.getChild("body");
        head=body.getChild("head");
        bill=head.getChild("bill_upper");
        billLower=head.getChild("bill_lower");
        pebble=bill.getChild("pebble");
        lidRight=head.getChild("lid_right");
        lidLeft=head.getChild("lid_left");
        tail=body.getChild("tail");
        egg=root.hasChild("egg")?root.getChild("egg"):null;
        for(int s=0;s<2;s++) {
            flippers[s]=BirdBody.feathers(body,s==0?1:-1);
            thighs[s]=body.getChild(s==0?"thigh_right":"thigh_left");
            shanks[s]=thighs[s].getChild(s==0?"shank_right":"shank_left");
            feet[s]=shanks[s].getChild(s==0?"foot_right":"foot_left");
        }
    }

    // ================================================================ the sheet

    /** THE SHEET, packed in shelves as the parts are built, so a design is its shapes and not a page of texel
     *  arithmetic -- and the skin script reads where everything landed from the studio's own uv.txt. */
    static final class Sheet {
        final int width,height;
        int u,v,shelf;
        Sheet(int width,int height) {this.width=width;this.height=height;}
        int[] take(int w,int h) {
            if(u+w>width) {u=0;v+=shelf;shelf=0;}
            if(v+h>height) throw new IllegalStateException("penguin sheet full at "+u+","+v+" for "+w+"x"+h);
            int[] at={u,v};
            u+=w;shelf=Math.max(shelf,h);
            return at;
        }
        /** A box's unwrapped block. */
        int[] box(int w,int h,int d) {return take(2*(w+d),d+h);}
        /** A box centred on the midline, {@code top} and {@code front} its top and front in the part's frame. */
        CubeListBuilder slab(CubeListBuilder into,int w,int h,int d,float top,float front) {
            int[] at=box(w,h,d);
            return into.texOffs(at[0],at[1]).addBox(-w/2F,top,front,w,h,d);
        }
    }

    /** A MANDIBLE's two sections, as {@link BirdBody#mandible} lays them. */
    private static PartDefinition mandible(Sheet sheet,PartDefinition head,String name,boolean upper,float y,float z,
                                           int w,int d,int l,int tw,int td,int tl) {
        int[] at=sheet.take(Math.max(2*(l+w),2*(tl+tw)),(l+d)+(tl>0?tl+td:0));
        return BirdBody.mandible(head,name,upper,at[0],at[1],y,z,w,d,l,tw,td,tl);
    }
    /** A FLIPPER, on {@link BirdBody#wing}: arm, hand and a tip whose round end is cut in the skin. */
    private static void flipper(Sheet sheet,PartDefinition body,int side,float x,float y,float z,BirdBody.Wing w) {
        int[] arm=sheet.box(w.armSpan(),1,w.armChord());
        int[] hand=sheet.box(w.handSpan(),1,w.handChord());
        int[] tip=sheet.take(2*(w.tipSpan()+w.tipChord()),w.tipChord());
        BirdBody.wing(body,side,x,y,z,w,arm[0],arm[1],hand[0],hand[1],tip[0],tip[1]);
    }
    /** A LEG, on {@link BirdBody#leg}: two units thick, a knee inside the body, three toes and a hallux. */
    private static void leg(Sheet sheet,PartDefinition body,int side,float x,float z) {
        int t=2,thigh=Math.round(Math.max(1,Math.round(UPPER*.58F)));
        int[] a=sheet.box(t,thigh,t),b=sheet.box(1,(int)LOWER,1),c=sheet.box(2,1,2);
        int toes=(int)TOE;
        int[] d=sheet.take(2*(toes+1),4*(toes+1));
        BirdBody.leg(body,side,x,HIP_Y,z,UPPER,LOWER,TOE,t,a[0],a[1],b[0],b[1],c[0],c[1],d[0],d[1]);
    }

    // ================================================================ the four birds

    /** One breast, one hood, two halves of the bill, two paddles and two
     * webbed feet. The existing rig still drives the shoulder and ankle. */
    private static LayerDefinition adelieLayer(boolean chick) {
        var mesh=new MeshDefinition();
        var body=mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0)
                .addBox(-4,chick?-1.85F:-3.85F,chick?-4F:-4.5F,8,chick?7:9,8),PartPose.offset(0,STAND_Y,0));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create().texOffs(32,0)
                .addBox(-3,chick?-4.8F:-5.8F,chick?-2.75F:-3.25F,6,chick?5:6,chick?5:6),
                PartPose.offset(0,chick?-1.25F:-3.25F,-.75F));
        int uv=chick?15:17;
        var hinge=PartPose.offset(0,-1.8F,chick?-2.65F:-3.15F);
        var upper=head.addOrReplaceChild("bill_upper",CubeListBuilder.create().texOffs(36,uv)
                .addBox(-1,-1.04F,chick?-1.6F:-1.95F,2,1,2,new CubeDeformation(.04F)),hinge);
        head.addOrReplaceChild("bill_lower",CubeListBuilder.create().texOffs(44,uv)
                .addBox(-1,chick?-.52F:-.39F,chick?-1.32F:-1.67F,2,1,2),hinge);
        upper.addOrReplaceChild("pebble",CubeListBuilder.create().texOffs(0,29).addBox(-1,0,-1,2,2,2),
                PartPose.offset(0,.2F,-2F));
        BirdBody.lids(head,8,29,3,chick?-2.3F:-3.3F,chick?-2.25F:-2.75F,1);
        body.addOrReplaceChild("tail",CubeListBuilder.create(),PartPose.ZERO);
        for(int i=0;i<2;i++) {
            int side=i==0?1:-1;
            String suffix=side==1?"right":"left";
            var wing=body.addOrReplaceChild("wing_"+suffix,CubeListBuilder.create(),
                    PartPose.offset(side*4.4F,chick?-.65F:-2.65F,-.5F));
            var arm=wing.addOrReplaceChild("arm_"+suffix,CubeListBuilder.create(),PartPose.ZERO);
            // Undo the 90 degree fold at rest because the painted blade
            // already points down. The wrist and tip carry no geometry.
            arm.addOrReplaceChild("blade_"+suffix,CubeListBuilder.create()
                    .texOffs(side==1?0:chick?54:56,side==1?uv:0)
                    .addBox(-.5F,chick?-.3F:-.33F,-1.5F,1,chick?4:6,3),
                    PartPose.offsetAndRotation(0,0,0,0,0,-side*(float)(Math.PI/2)));
            var wrist=arm.addOrReplaceChild("hand_"+suffix,CubeListBuilder.create(),PartPose.ZERO);
            wrist.addOrReplaceChild("tip_"+suffix,CubeListBuilder.create(),PartPose.ZERO);
            var thigh=body.addOrReplaceChild("thigh_"+suffix,CubeListBuilder.create(),
                    PartPose.offset(LEG_X[i],HIP_Y,LEG_Z[i]));
            var ankle=thigh.addOrReplaceChild("shank_"+suffix,CubeListBuilder.create(),PartPose.offset(0,UPPER,0));
            ankle.addOrReplaceChild("foot_"+suffix,CubeListBuilder.create().texOffs(side==1?22:8,uv)
                    .addBox(-1.5F,0,-4.85F-LEG_Z[i],3,1,4),PartPose.offset(0,LOWER,0));
        }
        return LayerDefinition.create(mesh,64,64);
    }

    public static LayerDefinition createBodyLayer(Design design) {
        if(design==Design.ADELIE||design==Design.ADELIE_CHICK)return adelieLayer(design.chick);
        var rig=rig(design);
        var sheet=new Sheet(rig.width(),rig.height());
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var shape=CubeListBuilder.create();
        PartDefinition body,head;
        var skull=CubeListBuilder.create();
        float billY,billZ,eyeY,eyeZ,halfHead,wingX,wingY,wingZ,back;
        int tailW,tailL;
        BirdBody.Wing wing;
        switch(design) {
            case EMPEROR->{
                body=root.addOrReplaceChild("body",CubeListBuilder.create()
                        .texOffs(0,0).addBox(-4.5F,-1.65F,-5.05F,9F,6F,9F)
                        .texOffs(36,0).addBox(-4F,-6.25F,-4.95F,8F,6F,8F)
                        .texOffs(68,0).addBox(-3F,-9F,-4.85F,6F,4F,7F,new CubeDeformation(0.03F))
                        .texOffs(0,15).addBox(-3.5F,3F,-4.6F,7F,2F,7F),PartPose.offset(0F,18F,0F));
                head=body.addOrReplaceChild("head",CubeListBuilder.create()
                        .texOffs(96,0).addBox(-3F,-4.8F,-3.55F,6F,5F,6F),PartPose.offset(0F,-8F,-1F));
                head.addOrReplaceChild("bill_upper",CubeListBuilder.create()
                        .texOffs(28,15).addBox(-1F,-1F,-5.05F,2F,1F,5F),PartPose.offset(0F,-1.65F,-3.1F));
                head.addOrReplaceChild("bill_lower",CubeListBuilder.create()
                        .texOffs(42,15).addBox(-1F,0F,-4.85F,2F,1F,5F),PartPose.offset(0F,-1.65F,-3.1F));
                // Keep the accessory UVs fixed for the two separate adult atlases.
                sheet.u=62;sheet.v=15;sheet.shelf=10;
                eyeY=-2.30F;eyeZ=-3.05F;halfHead=3;
                wing=new BirdBody.Wing(3,3,3,2,2,2);
                wingX=4.5F;wingY=-6F;wingZ=-2.5F;
                back=3.2F;tailW=4;tailL=2;
                // THE EGG ON ITS FEET. An emperor makes no nest: the egg rides on the tops of its feet all winter, under
                // the fold of belly skin that is its brood pouch, and what a player sees is the white of it peeping out
                // between the toes under the belly. Hung off the ROOT, not the body, so it stays on the feet while the
                // bird leans back over it; drawn only while the bird is carrying one.
                int[] e=sheet.box(2,2,2);
                root.addOrReplaceChild("egg",CubeListBuilder.create().texOffs(e[0],e[1]).addBox(-1,21.0F,-5.85F,2,2,2),
                        PartPose.ZERO);
            }
            default->{
                // THE EMPEROR CHICK: bigger and rounder again, the down silver-grey and thick, the head black with the
                // white mask of its face, and a short dark bill.
                sheet.slab(shape,11,5,10,-1,-5.5F);                 // THE BALL OF DOWN
                sheet.slab(shape,9,4,12,-.5F,-6.5F);                // crossed, so it bulges fore and aft and is round
                sheet.slab(shape,10,3,9,-4,-5);                     // its top
                sheet.slab(shape,8,1,7,-5,-4);                      // where the head sits down into it
                sheet.slab(shape,8,1,7,4,-4);                       // rounding under
                body=root.addOrReplaceChild("body",shape,PartPose.offset(0,STAND_Y,0));
                sheet.slab(skull,6,5,6,-5,-3.5F);
                head=body.addOrReplaceChild("head",skull,PartPose.offset(0,rig.neckY(),rig.neckZ()));
                billY=-2F;billZ=-3.5F;
                mandible(sheet,head,"bill_upper",true,billY,billZ,2,1,1,0,0,0);
                mandible(sheet,head,"bill_lower",false,billY,billZ,2,1,1,0,0,0);
                eyeY=-3.5F;eyeZ=-3F;halfHead=3;
                wing=new BirdBody.Wing(2,2,2,2,1,2);
                wingX=5.5F;wingY=-3.5F;wingZ=-2F;
                back=4.3F;tailW=3;tailL=1;
            }
        }
        // THE PEBBLE, a real part in the bill, scaled away when there is none: the theft is WATCHED (R362).
        var upper=body.getChild("head").getChild("bill_upper");
        int[] stone=sheet.box(2,2,2);
        upper.addOrReplaceChild("pebble",CubeListBuilder.create().texOffs(stone[0],stone[1]).addBox(-1,0,-1,2,2,2),
                PartPose.offset(0,.2F,-2.4F));
        // The lids over the painted eye.
        int[] lids=sheet.take(5,2);
        BirdBody.lids(body.getChild("head"),lids[0],lids[1],halfHead,eyeY,eyeZ,1);
        // THE TAIL, a short stiff wedge off the bottom of the back that props the bird.
        int[] t=sheet.box(tailW,1,tailL);
        body.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(t[0],t[1]).addBox(-tailW/2F,-.5F,0,tailW,1,tailL),
                PartPose.offsetAndRotation(0,3.6F,back,TAIL,0,0));
        // THE FLIPPERS off the shoulders.
        flipper(sheet,body,1,wingX,wingY,wingZ,wing);
        flipper(sheet,body,-1,-wingX,wingY,wingZ,wing);
        leg(sheet,body,1,LEG_X[0],LEG_Z[0]);
        leg(sheet,body,-1,LEG_X[1],LEG_Z[1]);
        return LayerDefinition.create(mesh,rig.width(),rig.height());
    }

    // ================================================================ the animation

    @Override public void setupAnim(PenguinRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float up=Math.clamp(state.upright,0,1),flat=Math.clamp(state.belly,0,1),wet=Math.clamp(state.wet,0,1);
        float brood=Math.clamp(state.brood,0,1),stone=Math.clamp(state.pebble,0,1);
        float huddle=Math.clamp(state.huddle,0,1),call=Math.clamp(state.call,0,1),hop=Math.clamp(state.hop,0,1);
        float arc=Math.clamp(state.arc,0,1),dive=Math.clamp(state.dive,0,1);
        float beg=Math.clamp(state.beg,0,1),shelter=Math.clamp(state.shelter,0,1),pouch=Math.clamp(state.pouch,0,1);
        float speed=Math.min(1,state.walkAnimationSpeed),pos=state.walkAnimationPos;
        var cycle=Gait.Cycle.between(Math.clamp((speed-.10F)/.12F,0,1),WADDLE,HURRY);
        float hurry=Math.clamp((cycle.ground()-WADDLE.ground())/(HURRY.ground()-WADDLE.ground()),0,1);
        float drive=Gait.settle(speed)*up*(1-huddle*.7F);
        float still=up*(1-drive)*(1-brood)*(1-beg)*(1-shelter);
        float breath=MobAnimations.breathe(t,young?.09F:.062F,own);
        float down=Math.max(flat,wet);
        float beat=state.beat-Mth.floor(state.beat);
        // A brief shake once the feet are planted. Each joint follows the one above
        // it a little later. Keep the bill clear of the idle preening pose.
        float shake=0,twist=0,neck=0,tip=0;
        if(!young&&state.drying>0&&state.drying<1&&wet==0&&hop==0&&flat==0&&arc==0&&stone==0
                &&pouch==0&&state.egg==0&&huddle==0&&call==0&&brood==0) {
            float p=state.drying;
            float k=Mth.sin(p*Mth.PI);
            shake=still*k*k;
            float angle=p*Mth.TWO_PI*(adelie?4:3);
            neck=shake*Mth.sin(angle);
            twist=shake*Mth.sin(angle-.95F);
            tip=shake*Mth.sin(angle-1.85F);
        }
        float[] preen=BirdAnimations.preen(BirdAnimations.bout(t*.0034F+own*.8F,.28F));
        float preening=still*(1-shake)*(young?0:1)*(1-stone)*(1-huddle)*(1-call)*(1-pouch)*(preen[0]>0?1:0);
        // BEGGING is quick and never still: the head bobbing up at the parent's bill, the stubs of flippers fluttering.
        float plead=beg*(.5F+.5F*Mth.sin(t*.55F+own));

        // ---- THE DISPLAY: head up to the sky and back, the bill braying in pulses, the flippers beating slowly ----
        float cp=state.callPhase-Mth.floor(state.callPhase);
        float sky=call*MobAnimations.ease(Math.min(cp/.22F,1))*MobAnimations.ease(Math.min((1-cp)/.18F,1));
        float bray=sky*Math.max(0,Mth.sin(cp*Mth.TWO_PI*6));
        // Adults fan the flippers in four quick beats or two long sweeps per display.
        float wave=call*Mth.sin(cp*Mth.TWO_PI*(young?3:adelie?4:2)+own);

        // ---- THE HOP OUT: nose up out of the water, stood on end by the leap, feet first onto the ice ----
        float leap=hop>0&&hop<1?1:0;
        float rise=leap*MobAnimations.ease(Math.min(hop/.35F,1));
        float land=leap*MobAnimations.ease(Math.clamp((hop-.65F)/.35F,0,1));

        // ---- THE BODY ----
        float roll=Gait.roll(cycle,pos,2)*drive;
        // Laid down, the column turns about its hips and the belly's front is then its underside: it lies ON the
        // ground, which is where the belly's front is for each design. In the water it rides in the middle of its box.
        float lay=rig.bellyFront()-5F;
        body.y=STAND_Y+Gait.sink(cycle,pos,2,UPPER+LOWER)*drive
                +((.6F-lay)*flat*(1-wet)-2.0F*wet-4.5F*dive*wet)*(1-rise)
                +.9F*brood-6F*arc+.8F*huddle+.6F*land*(1-land)
                // A sheltering chick is pressed down small against its parent; a begging one stretches up to it.
                +.9F*shelter-.4F*plead;
        float lean=.06F*drive+.16F*hurry*drive+.10F*huddle-.14F*sky+.08F*preening*preen[0]
                +.10F*shelter-.10F*beg
                // ON ITS HEELS WITH THE EGG: an emperor carrying an egg or a small chick rocks back onto its heels so
                // the toes -- and what is on them -- come up off the ice under the fold of its belly.
                -.10F*pouch;
        body.xRot=(LIE_DOWN*down-.34F*arc*Mth.cos(beat*Mth.TWO_PI)+.45F*dive*wet)*(1-rise)
                +lean*up+.03F*breath-.30F*brood;
        // A WADDLE IS A ROLL: the column swings over whichever foot carries it and twists against it.
        body.zRot=roll*.26F+.015F*breath+still*.015F*BirdAnimations.shift(t,own)*(1-huddle)
                +down*wet*.10F*Mth.sin(t*.10F+own)+huddle*.04F*Mth.sin(t*.021F+own*2.1F)
                +beg*.05F*Mth.sin(t*.31F+own);
        body.yRot=still*.05F*Mth.sin(t*.024F+own*1.8F)*(1-huddle);
        float hipTurn=.035F*twist;
        body.yRot+=hipTurn;
        body.zScale=1+(young?.035F:.02F)*breath*(1-drive);

        // ---- THE TAIL: propping it upright, lying flat when it slides or swims, flicking in the display ----
        tail.xRot=TAIL+.70F*down*(1-rise)+1.20F*brood+.10F*sky+.06F*Mth.sin(t*.05F+own)*still+.30F*pouch;
        tail.yRot=.08F*roll+.05F*wave+.15F*tip;

        // ---- THE HEAD: held LEVEL over the waddle, looking about, drawn down in a huddle, thrown up in the display ----
        float look=BirdAnimations.look(state.yRot,80)*up*(1-brood)*(1-sky)*(1-shelter);
        // Laid down -- sliding or swimming -- the head is brought back into line with the column, so the bill leads
        // and the bird is one streamlined shape; left alone it would point the bill at the ground.
        head.xRot=-LIE_DOWN*down*.80F*(1-rise)+.40F*brood+.18F*huddle
                -SKY*sky+.10F*sky*Mth.sin(cp*Mth.TWO_PI*6)
                +still*.05F*Mth.sin(t*.032F+own)*(1-huddle)*(1-call)
                +flat*.08F*Mth.sin(MobAnimations.lagPhase(beat,.18F)*Mth.TWO_PI)
                +Gait.level(body.xRot-LIE_DOWN*down*(1-rise),.6F)*up
                +.75F*preening*preen[0]
                // Begging, the bill is held UP at the parent's; sheltering, the head is tucked down into its down; on
                // its heels over the egg an emperor bows its head to look at what it is carrying.
                -.85F*beg-.20F*plead+.30F*shelter+.30F*pouch;
        head.yRot=look+still*(young?.6F:1)*(1-preening)*(1-huddle)*(1-call)*BirdAnimations.headTurn(t*.0051F+own,.50F)
                +preening*preen[1]*1.2F+.12F*wave;
        head.zRot=still*.06F*Mth.sin(t*.017F+own*3.1F)*(1-call)+Gait.levelRoll(body.zRot,.85F)*up
                +preening*preen[1]*.35F+beg*.10F*Mth.sin(t*.23F+own);
        if(shake>0) head.yRot+=Math.clamp(1.4F-Math.abs(head.yRot),0,.30F)*neck;
        head.zRot+=.09F*twist;
        head.x=Gait.heldOver(rig.headUp(),body.zRot,.60F)*up;
        head.y=rig.neckY()+1.0F*huddle-.5F*sky+.5F*shelter-.4F*beg;
        head.z=rig.neckZ();
        bill.xRot=.08F*stone;
        billLower.xRot=.06F+.30F*stone+.55F*bray+still*.14F*Math.max(0,Mth.sin(t*.031F+own*2.7F)-.7F)/.3F
                +preening*preen[2]*.25F+beg*(.15F+.35F*Math.max(0,Mth.sin(t*.9F+own)));
        float blink=BirdAnimations.blink(t*.0081F+own*1.7F);
        lidRight.yScale=lidLeft.yScale=blink;
        lidRight.zScale=lidLeft.zScale=blink>0?1:0;

        // ---- THE PEBBLE, AND THE EGG ON THE FEET ----
        pebble.xScale=pebble.yScale=pebble.zScale=stone;
        pebble.zRot=stone*.22F*Mth.sin(t*.14F+own);
        if(egg!=null) {
            float carried=Math.clamp(state.egg,0,1)*up;
            egg.xScale=egg.yScale=egg.zScale=carried;
            egg.visible=carried>.01F;
        }

        // ---- THE FLIPPERS ----
        // LYING ALONG THE SIDES standing: hung from the shoulder, the arm splayed off the flank only as far as the belly
        // bulges and the hand straightened back down it, the blade tipped a little back. Out walking for balance, out
        // and rowing on a toboggan, beating in the water, flung out in the leap, waving slowly in the display, and
        // fluttering in a chick that begs.
        float open=Math.clamp(.04F*BirdAnimations.ruffle(t*.0045F+own)*still
                +shake*.25F+drive*(.10F+.12F*hurry)+flat*.55F+wet*.95F+arc*.3F+rise*.45F+land*.20F+call*.40F+beg*.30F,0,1);
        float lying=1-Math.clamp(open*1.6F,0,1);
        for(int s=0;s<2;s++) {
            int side=s==0?1:-1;
            var f=flippers[s];
            // A small counter-swing on the short bird. The emperor holds its blades closer in.
            // Both fade out with the legs so the swim, brood and chick poses stay intact.
            float balance=-side*roll*(young?.9F:adelie?1.20F:.68F);
            var held=new BirdAnimations.Beat(-.05F+balance*up-.10F*hurry*drive+.30F*wave,0,0,1,0,0);
            BirdAnimations.wing(f,side,BirdBody.Fold.flipper(rig.flipperFlex()),open,held,held,0,0);
            // Splayed off the flank at the shoulder and straightened at the wrist: the blade lies ON the belly.
            float tight=1-huddle*.5F-pouch*.4F;
            f.arm().zRot-=side*rig.splay()*lying*tight;
            f.hand().zRot+=side*rig.splay()*lying*tight;
            // Tipped back a little standing, and swept back in a hurry and in the leap.
            f.root().xRot=.10F*lying*up;
            if(adelie) f.root().xRot+=side*roll*.15F*(1-stone)*(1-brood);
            f.root().yRot+=side*(.30F*hurry*drive+.40F*rise*(1-land));
            f.root().xRot+=side*.16F*tip;
            // IN THE WATER THEY BEAT: a wingbeat, not a paddle. Laid flat, the column's long axis is y, so the stroke is
            // a turn about y -- and the blade feathers through it.
            var b=BirdAnimations.beat(beat+s*.04F,STROKE,.20F);
            float swim=wet*(1-rise);
            f.root().yRot+=side*swim*(b.elevation()-.1F);
            f.arm().xRot+=-b.twist()*swim;
            f.hand().yRot-=side*swim*b.flex()*.8F;
            // Sliding, they ROW, the two out of phase.
            f.root().yRot+=side*flat*(1-wet)*(.10F+.34F*MobAnimations.stroke(MobAnimations.lagPhase(beat,s*.5F),.35F));
            f.arm().zRot+=side*call*.30F*Mth.sin(cp*Mth.TWO_PI*3);
            // A begging chick flaps its stubs, the two not quite together.
            f.arm().zRot-=side*beg*.28F*Math.max(0,Mth.sin(t*1.1F+own+s*.6F));
        }

        // ---- THE FEET, SOLVED FROM WHERE THEY MUST BE ----
        float standing=Math.max(up*(1-rise*(1-land)),land);
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            float leanIn=Gait.againstRoll(body.zRot,HIP_Y,UPPER+LOWER);
            float stand=Gait.toGround(body.y,LEG_X[s],HIP_Y,LEG_Z[s],body.xRot,body.zRot,SOLE);
            Gait.path(foot,cycle.phase(pos,s,2),cycle.duty(),cycle.reach()*drive,stand,CLEAR*drive);
            foot.back-=1.75F*pouch;
            Gait.intoBody(foot,body.xRot);
            Gait.solve(foot,UPPER,LOWER,false);
            float kick=MobAnimations.stroke(MobAnimations.lagPhase(beat,.25F+s*.5F),.30F);
            thighs[s].xRot=foot.upper*standing
                    +down*(1-rise)*(-.10F*wet-(1-wet)*(.45F+.30F*kick))
                    -1.25F*brood+rise*(1-land)*-.25F;
            thighs[s].zRot=side*.06F+leanIn*standing+side*.10F*foot.clearance/CLEAR+side*.12F*land;
            shanks[s].xRot=foot.lower*standing+down*(1-rise)*(1-wet)*.35F;
            // On its heels the toes lift, which is where an emperor's egg rides.
            feet[s].xRot=(foot.ankle-body.xRot-foot.clearance*.10F)*standing+down*(1-rise)*(wet*.1F-(1-wet)*.5F)
                    -.35F*pouch;
            // Counter the small hip twist at the ankles, keeping the toes planted.
            feet[s].yRot=side*.16F-hipTurn*.45F;
            // Both Adélie rigs have bare pivots between the belly and each web.
            // Keep the heel seated while swimming and while the legs are drawn
            // up in the hop, even after the water pose has faded.
            if(adelieLegs) thighs[s].y=HIP_Y-Math.max(wet*wet,Math.min(.5F,rise*(1-land)));
            thighs[s].yScale=1-.8F*brood;
        }
    }
}
