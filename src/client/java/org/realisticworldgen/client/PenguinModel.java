package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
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
         *  eye, a short stubby bill, pink feet. Four tapering body sections and a crowned head. */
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
            case ADELIE->new Rig(-3F,-.5F,4F,.25F,5F,.10F,64,64);
            case EMPEROR->new Rig(-8F,-1F,4F,.17F,5.5F,.12F,128,64);
            case ADELIE_CHICK->new Rig(-3.5F,-.5F,3F,.25F,5F,.08F,128,64);
            case EMPEROR_CHICK->new Rig(-4.5F,-.5F,3.5F,.25F,5.5F,.08F,128,64);
        };
    }

    private final Rig rig;
    private final boolean young,adelie;
    private final ModelPart body,head,bill,billLower,pebble,lidRight,lidLeft,tail,egg;
    private final BirdBody.Feathers[] flippers=new BirdBody.Feathers[2];
    private final ModelPart[] thighs=new ModelPart[2],shanks=new ModelPart[2],feet=new ModelPart[2];
    private final Gait.Foot foot=new Gait.Foot();

    public PenguinModel(ModelPart root,Design design) {
        super(root);
        rig=rig(design);
        young=design.chick;
        adelie=design==Design.ADELIE;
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

    public static LayerDefinition createBodyLayer(Design design) {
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
            case ADELIE->{
                // THE ADELIE: 15 units, head to toe, a third of it head. Seen from the front the outline runs 6, 7, 8,
                // 9 and in to 7 -- a skittle -- and from the side the back is one line from the nape to the tail while
                // the belly is carried forward of it.
                sheet.slab(shape,9,4,8,0,-5);                       // THE BELLY, the widest, carried forward
                sheet.slab(shape,8,2,7,-2,-4.5F);                   // the chest
                sheet.slab(shape,7,1,6,-3,-3.5F);                   // the shoulders, the root of the head
                sheet.slab(shape,7,1,6,4,-3.5F);                    // rounding under to the feet
                body=root.addOrReplaceChild("body",shape,PartPose.offset(0,STAND_Y,0));
                // THE HEAD: a round black hood -- a skull with its FRONT CORNERS whole, because the eyes sit on them,
                // and a crown rounding the top.
                sheet.slab(skull,6,5,5,-5,-3);
                sheet.slab(skull,4,1,4,-6,-2.5F);
                head=body.addOrReplaceChild("head",skull,PartPose.offset(0,rig.neckY(),rig.neckZ()));
                billY=-1.5F;billZ=-3F;
                mandible(sheet,head,"bill_upper",true,billY,billZ,2,1,2,1,1,1);
                mandible(sheet,head,"bill_lower",false,billY,billZ,2,1,2,0,0,0);
                eyeY=-3.5F;eyeZ=-2.5F;halfHead=3;
                wing=new BirdBody.Wing(2,3,2,2,2,2);
                wingX=4.5F;wingY=-2F;wingZ=-2F;
                back=2.7F;tailW=4;tailL=2;
            }
            case EMPEROR->{
                // THE EMPEROR: 19 units, a bottle -- 9 wide at the belly, 8, 7 at the neck and a small sleek head of 6
                // on it, under half as wide as it is tall; slate grey behind, the black head, the long bill.
                sheet.slab(shape,9,6,9,-2,-5.5F);                   // THE BELLY
                sheet.slab(shape,8,4,8,-6,-5);                      // the chest
                sheet.slab(shape,7,2,7,-8,-4.5F);                   // the neck
                sheet.slab(shape,7,1,7,4,-4);                       // rounding under
                body=root.addOrReplaceChild("body",shape,PartPose.offset(0,STAND_Y,0));
                sheet.slab(skull,6,4,6,-4,-3.5F);
                sheet.slab(skull,4,1,5,-5,-3F);
                head=body.addOrReplaceChild("head",skull,PartPose.offset(0,rig.neckY(),rig.neckZ()));
                billY=-1.5F;billZ=-3.5F;
                // A LONG BILL, a little down-curved at its tip.
                mandible(sheet,head,"bill_upper",true,billY,billZ,2,1,3,1,1,2);
                mandible(sheet,head,"bill_lower",false,billY,billZ,2,1,3,1,1,1);
                eyeY=-2.5F;eyeZ=-3F;halfHead=3;
                wing=new BirdBody.Wing(3,3,3,2,2,2);
                wingX=4.5F;wingY=-6F;wingZ=-2.5F;
                back=3.2F;tailW=4;tailL=2;
                // THE EGG ON ITS FEET. An emperor makes no nest: the egg rides on the tops of its feet all winter, under
                // the fold of belly skin that is its brood pouch, and what a player sees is the white of it peeping out
                // between the toes under the belly. Hung off the ROOT, not the body, so it stays on the feet while the
                // bird leans back over it; drawn only while the bird is carrying one.
                int[] e=sheet.box(2,2,2);
                root.addOrReplaceChild("egg",CubeListBuilder.create().texOffs(e[0],e[1]).addBox(-1,21.6F,-4.6F,2,2,2),
                        PartPose.ZERO);
            }
            case ADELIE_CHICK->{
                // THE ADELIE CHICK: a pear of down twice as wide for its height as its parent, a small head sat down in
                // it with no shoulders to speak of, flippers that are stubs, and a stub of a bill.
                sheet.slab(shape,10,5,9,-1,-5);                     // THE BALL OF DOWN
                sheet.slab(shape,8,4,11,-.5F,-6);                   // crossed, so it bulges fore and aft and is round
                sheet.slab(shape,9,2,8,-3,-4.5F);                   // its top
                sheet.slab(shape,7,1,6,-4,-3.5F);                   // where the head sits down into it
                sheet.slab(shape,7,1,6,4,-3.5F);                    // rounding under to the feet
                body=root.addOrReplaceChild("body",shape,PartPose.offset(0,STAND_Y,0));
                sheet.slab(skull,5,4,5,-4,-3);
                head=body.addOrReplaceChild("head",skull,PartPose.offset(0,rig.neckY(),rig.neckZ()));
                billY=-1.5F;billZ=-3F;
                mandible(sheet,head,"bill_upper",true,billY,billZ,1,1,1,0,0,0);
                mandible(sheet,head,"bill_lower",false,billY,billZ,1,1,1,0,0,0);
                eyeY=-2.5F;eyeZ=-2.5F;halfHead=2.5F;
                wing=new BirdBody.Wing(2,2,1,2,1,2);
                wingX=5F;wingY=-2.5F;wingZ=-1.5F;
                back=3.6F;tailW=3;tailL=1;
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
        float up=Mth.clamp(state.upright,0,1),flat=Mth.clamp(state.belly,0,1),wet=Mth.clamp(state.wet,0,1);
        float brood=Mth.clamp(state.brood,0,1),stone=Mth.clamp(state.pebble,0,1);
        float huddle=Mth.clamp(state.huddle,0,1),call=Mth.clamp(state.call,0,1),hop=Mth.clamp(state.hop,0,1);
        float arc=Mth.clamp(state.arc,0,1),dive=Mth.clamp(state.dive,0,1);
        float beg=Mth.clamp(state.beg,0,1),shelter=Mth.clamp(state.shelter,0,1),pouch=Mth.clamp(state.pouch,0,1);
        float speed=Math.min(1,state.walkAnimationSpeed),pos=state.walkAnimationPos;
        var cycle=Gait.Cycle.between(Mth.clamp((speed-.10F)/.12F,0,1),WADDLE,HURRY);
        float hurry=Mth.clamp((cycle.ground()-WADDLE.ground())/(HURRY.ground()-WADDLE.ground()),0,1);
        float drive=Gait.settle(speed)*up*(1-huddle*.7F);
        float still=up*(1-drive)*(1-brood)*(1-beg)*(1-shelter);
        float breath=MobAnimations.breathe(t,young?.09F:.062F,own);
        float down=Math.max(flat,wet);
        float beat=state.beat-Mth.floor(state.beat);
        float[] preen=BirdAnimations.preen(BirdAnimations.bout(t*.0034F+own*.8F,.28F));
        float preening=still*(young?0:1)*(1-stone)*(1-huddle)*(1-call)*(1-pouch)*(preen[0]>0?1:0);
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
        float land=leap*MobAnimations.ease(Mth.clamp((hop-.65F)/.35F,0,1));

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
        body.zScale=1+(young?.035F:.02F)*breath*(1-drive);

        // ---- THE TAIL: propping it upright, lying flat when it slides or swims, flicking in the display ----
        tail.xRot=TAIL+.70F*down*(1-rise)+1.20F*brood+.10F*sky+.06F*Mth.sin(t*.05F+own)*still+.30F*pouch;
        tail.yRot=.08F*roll+.05F*wave;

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
            float carried=Mth.clamp(state.egg,0,1)*up;
            egg.xScale=egg.yScale=egg.zScale=carried;
            egg.visible=carried>.01F;
        }

        // ---- THE FLIPPERS ----
        // LYING ALONG THE SIDES standing: hung from the shoulder, the arm splayed off the flank only as far as the belly
        // bulges and the hand straightened back down it, the blade tipped a little back. Out walking for balance, out
        // and rowing on a toboggan, beating in the water, flung out in the leap, waving slowly in the display, and
        // fluttering in a chick that begs.
        float open=Mth.clamp(.04F*BirdAnimations.ruffle(t*.0045F+own)*still
                +drive*(.10F+.12F*hurry)+flat*.55F+wet*.95F+arc*.3F+rise*.45F+land*.20F+call*.40F+beg*.30F,0,1);
        float lying=1-Mth.clamp(open*1.6F,0,1);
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
            feet[s].yRot=side*.16F;
            thighs[s].yScale=1-.8F*brood;
        }
    }
}
