package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.BirdAnimations;
import org.realisticworldgen.client.mob.MobAnimations;

/** THE HUMMINGBIRD, THE PICKED LOOK A, EXACTLY (user, 2026-10-27: "Hummingbird A is the better looking one"; standing rule: the
 *  woodpecker base is for part NAMING, part budget and animation only, and never changes a picked look's silhouette, proportions or
 *  skin -- when they conflict the pick wins).
 *
 *  The boxes are look A's (sf2/look-hummingbird r2, HummingbirdLooks.A) in its own units, with its own offsets and UVs: a body of
 *  3 x 3 x 5, a head of 3 x 3 x 3, a one-texel NEEDLE bill three long (a box of 1 x 1 x 3: no scale hack), a tail of 3 x 1 x 3, a pair
 *  of 1 x 1 feet on one 3 x 1 x 1 box, and two flat wing PLANES of 6 x 0 x 3 that are bigger than the bird. The skin is the picked
 *  PNG, byte for byte, on look A's own 32 x 32 net.
 *
 *  SIZE. Look A drew itself eleven units tall perched; the bird the game has always drawn is about seven (hitbox .20 x .20). The whole
 *  tree hangs off {@code body}, so the one uniform {@link #SCALE} is a scale on that part: every box, offset and joint stays A's and
 *  the silhouette and proportions are A's at game size.
 *
 *  NAMING (the woodpecker's layout, where look A has the same part): {@code body}, {@code tail0}, {@code neck0} (an empty joint at the
 *  head's pivot: the game's head lead turns it), {@code head}, {@code bill_upper}, {@code wing_*} (the shoulder) {@code > arm_*} (the
 *  whole wing plane) and {@code feet}. Look A has no hand, tip, thigh or foot pair: its wing is ONE plane and its feet are one box.
 *
 *  POSES are look A's own numbers (HummingbirdLooks.pose), blended by the render state: PERCH (upright, nose to the sky, the head
 *  snapping round, the tail flicking), FLASH (chin up to the viewer), TORPOR (fluffed round, bill to the sky), HOVER and SIP (the body
 *  steep and bobbing, the bill dipping, the tail pumping, the wings a BLUR: two poses swapped every tick, no alpha), DART (level, the
 *  wings swept and short) and the chase weave. The chick is the same bird at the baby scale with a bigger head and stub wings. */
public final class HummingbirdModel extends EntityModel<HummingbirdRenderState> {
    public static final int TEX_W=32,TEX_H=32;
    /** Look A's units to the game's: A is 11 units perched, the installed bird 7 (a body of three units, as it has been). */
    public static final float SCALE=.6F;
    /** Perched upright (21 degrees off the vertical, the tail hanging), level between flowers, steep at a flower. */
    static final float PERCH_PITCH=-1.20F,DART_PITCH=-.20F,HOVER_PITCH=-.78F;
    /** Where the body's pivot sits when it is in the air. */
    static final float AIR_Y=12.5F;
    /** The tail tip hangs lowest of a perched bird: this far under and behind the body's pivot, in look A's units. */
    static final float TAIL_DOWN=1.0F,TAIL_BACK=5.5F;
    /** A wing put away: swept back and rolled up onto the flank. */
    static final float FOLD_YAW=-1.38F,FOLD_ROLL=1.45F;
    /** A wing plane (span, chord): the same for both. */
    public static final int WING_SPAN=6,WING_CHORD=3;

    private final ModelPart body,neck,head,bill,tail,feet;
    private final ModelPart[] shoulders=new ModelPart[2],arms=new ModelPart[2];

    public HummingbirdModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        tail=body.getChild("tail0");
        neck=body.getChild("neck0");
        head=neck.getChild("head");
        bill=head.getChild("bill_upper");
        feet=body.getChild("feet");
        for(int s=0;s<2;s++) {
            shoulders[s]=body.getChild(s==0?"wing_right":"wing_left");
            arms[s]=shoulders[s].getChild(s==0?"arm_right":"arm_left");
        }
    }

    /** Look A's seven boxes. */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-1.5F,-1.5F,-2.5F,3,3,5),
                PartPose.offset(0,seat(PERCH_PITCH,SCALE),0));
        var neck=body.addOrReplaceChild("neck0",CubeListBuilder.create(),PartPose.offset(0,-1,-2.5F));
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create().texOffs(16,0).addBox(-1.5F,-1.5F,-3F,3,3,3),PartPose.ZERO);
        head.addOrReplaceChild("bill_upper",CubeListBuilder.create().texOffs(0,8).addBox(-.5F,-.5F,-3F,1,1,3),PartPose.offset(0,0,-3));
        body.addOrReplaceChild("tail0",CubeListBuilder.create().texOffs(8,8).addBox(-1.5F,-.5F,0,3,1,3),PartPose.offset(0,.5F,2.5F));
        body.addOrReplaceChild("feet",CubeListBuilder.create().texOffs(20,8).addBox(-1.5F,0,-.5F,3,1,1),PartPose.offset(0,1F,1.5F));
        // The +x wing (look A's wing_left) reaches out along +x, the -x wing along -x; the shoulder is the joint, the arm the whole plane.
        var right=body.addOrReplaceChild("wing_right",CubeListBuilder.create(),PartPose.offset(1.6F,-.5F,-.5F));
        right.addOrReplaceChild("arm_right",CubeListBuilder.create().texOffs(0,12).addBox(0,0,-1.5F,WING_SPAN,0,WING_CHORD),PartPose.ZERO);
        var left=body.addOrReplaceChild("wing_left",CubeListBuilder.create(),PartPose.offset(-1.6F,-.5F,-.5F));
        left.addOrReplaceChild("arm_left",CubeListBuilder.create().texOffs(0,15).addBox(-WING_SPAN,0,-1.5F,WING_SPAN,0,WING_CHORD),PartPose.ZERO);
        return LayerDefinition.create(mesh,TEX_W,TEX_H);
    }

    /** The body's pivot height that puts a perched bird's tail tip on the floor of its box (model y 24), at this body pitch and scale. */
    static float seat(float pitch,float scale) {
        return 24F-scale*(TAIL_DOWN*Mth.cos(pitch)-TAIL_BACK*Mth.sin(pitch));
    }

    private static float clamp01(float v) {return Mth.clamp(v,0F,1F);}

    @Override public void setupAnim(HummingbirdRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float hover=clamp01(state.hover);
        float fly=Math.max(clamp01(state.fly),hover);
        float perch=1-fly;
        float fluff=clamp01(state.fluff)*perch;
        float sip=clamp01(state.sip)*hover;
        float chick=state.chick,beg=clamp01(state.beg)*chick;
        float display=clamp01(state.display);
        float chin=clamp01(state.chin)*perch*(1-fluff)*(1-chick);
        float breath=MobAnimations.breathe(t,fluff>0?.05F:.11F,own);
        float launching=state.launch>0&&state.launch<1?1:0;
        float spring=BirdAnimations.takeOff(state.launch)[1]*launching;
        float look=BirdAnimations.look(state.yRot,70);
        // Look A's two beats: the eight-tick wobble of a hover and the sixteen-tick weave of a dart.
        float s8=Mth.sin(t*.785F+own),s16=Mth.sin(t*.393F+own);

        // ---- THE BODY: upright on a perch, steep at a flower, nearly level between flowers ----
        float perchPitch=PERCH_PITCH+.02F*breath-.08F*fluff+.05F*chin;
        float airPitch=Mth.lerp(hover,DART_PITCH+.04F*s8,HOVER_PITCH+.03F*s8)+.17F*sip;
        body.xRot=perch*perchPitch+fly*airPitch;
        float bs=SCALE*(1+.13F*fluff);
        body.xScale=body.yScale=body.zScale=bs;
        // Perched, the tail tip stays on the floor whatever the pitch or the fluff; in the air it bobs (the dip of a sip lowers it).
        float bob=Mth.lerp(hover,.7F,.5F)*SCALE*s8-.9F*SCALE*sip;
        body.y=perch*seat(perchPitch,bs)+fly*(AIR_Y-bob-1.5F*spring);
        float weave=Mth.lerp(display,Mth.lerp(hover,.30F,.10F),.52F);
        body.yRot=fly*weave*s16;
        body.zRot=fly*Mth.lerp(display,Mth.lerp(hover,.26F,.05F),.62F)*Mth.sin(t*.393F+own+.3F);

        // ---- THE TAIL: a flick it never stops making on a perch, pumping with every sip, fanned to turn ----
        float flick=Math.max(0F,Mth.sin(t*.157F+own)-.55F);
        float pump=Mth.lerp(hover,-.10F,.12F+.18F*s8)+sip*(.02F+.12F*Mth.sin(t*.785F+own+.8F));
        tail.xRot=perch*(.32F*flick*(1-fluff)-.20F*fluff)+fly*pump;
        float spread=Mth.clamp(fly*.2F+hover*.3F+sip*.1F+display+state.land*.8F,0F,1F);
        tail.xScale=1+.45F*spread;

        // ---- THE HEAD: look A's glance (it dwells, then snaps round), chin up to a viewer, bill to the sky in a nest ----
        float glance=Mth.clamp(Mth.sin(t*.0524F+own)*2.4F,-1F,1F)*(1-fluff)*(1-chin);
        float perchHead=Mth.lerp(fluff,.95F+.10F*Mth.sin(t*.105F+own+1F),.30F);
        perchHead=Mth.lerp(chin,perchHead,.25F);
        perchHead=Mth.lerp(beg,perchHead,-.05F-.20F*Math.abs(Mth.sin(t*.9F)));
        float airHead=Mth.lerp(hover,.16F,.68F+.05F*Mth.sin(t*.785F+own+.5F))+.22F*sip;
        head.xRot=perch*perchHead+fly*airHead;
        head.yRot=perch*(.62F*glance+chin*.18F*Mth.sin(t*.131F+own))+look*.6F;
        head.zRot=perch*.12F*glance;
        neck.yRot=look*.2F;
        bill.xRot=-.30F*beg;
        head.xScale=head.yScale=head.zScale=1+.35F*chick;

        // ---- THE WINGS: put away on the flank (swept back and rolled up, a wing only as deep as its stacked primaries), or a BLUR:
        // two poses swapped every tick, so at twenty ticks a second there is no pose to see, only the smear of the two ----
        boolean even=(Mth.floor(t)&1)==0;
        float open=Mth.clamp(fly+spring,0F,1F);
        float fold=1-open*(1-.25F*(1-hover));
        float mean=-.5F*(1-hover);
        float sweep=Mth.lerp(hover,.40F,.82F)-.04F*sip,twist=Mth.lerp(hover,.35F,.45F),flap=Mth.lerp(hover,.15F,.62F)-.04F*sip;
        float st=even?1F:-1F;
        for(int s=0;s<2;s++) {
            float side=s==0?1F:-1F;
            float amp=s==0?1F:.9F;                                    // never mirror-symmetric
            arms[s].yRot=side*Mth.lerp(fold,mean+st*sweep*amp,FOLD_YAW);
            arms[s].xRot=Mth.lerp(fold,st*twist,FOLD_ROLL);
            arms[s].zRot=-side*Mth.lerp(fold,even?flap:-flap*.4F,0F);
            arms[s].zScale=Mth.lerp(fold,1F,.55F);
            shoulders[s].x+=side*.1F*Mth.clamp((fold-.8F)/.2F,0F,1F);   // a folded wing stands off the flank a hair
            shoulders[s].xScale=shoulders[s].yScale=shoulders[s].zScale=1-.55F*chick;
        }

        // ---- THE FEET: hung straight down under the rear belly on a perch whatever the body does, gone in the air ----
        feet.visible=perch>.3F;
        feet.xRot=-body.xRot;
    }
}
