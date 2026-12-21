package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.BirdAnimations;
import org.realisticworldgen.client.mob.BirdBody;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.client.mob.ModelShapes;

/** R307, R430. THE GREAT SPOTTED WOODPECKER, on the second {@link BirdBody}: a TRIPOD of two feet and a stiff tail, the
 *  bird hung upright between them on the side of a tree.
 *
 *  The R402 woodpecker's angle sheets showed a jumble: a grey box tipped on end with boxes stuck to it at angles, a neck
 *  of two kinked cubes, three primaries splayed out of its flank and a red plank off the back of its head. A great
 *  spotted woodpecker is PIED: a black back with two big white OVALS on the shoulders, the wings black barred with rows
 *  of white spots, a white face crossed by a black moustache that runs back to the nape, a black crown and in the male a
 *  red patch on the nape, buff-white underparts and a RED VENT under the tail. The bill is a grey chisel as long as the
 *  head; the feet grip the bark with two toes forward and two back; the tail is stiff and black and props it.
 *
 *  THE BODY IS A BEAM stood on end by the pose, and the cling is turned a quarter radian PAST upright, which stands the
 *  head OUT from the bark and brings the tail IN to it. The neck and head are written, as on every bird here, as leans
 *  in the world -- so on the bark the neck carries on up the body's own line and the head looks up the trunk, and to
 *  drum or chisel the neck throws the head AT the bark and the body stays rigid behind it. In the air it BOUNDS: a burst
 *  of beats that fold on the upstroke, and then the wings SHUT and it falls a little before the next burst. */
public final class WoodpeckerModel extends EntityModel<WoodpeckerRenderState> {
    static final BirdBody.Link[] NECK_LINKS={new BirdBody.Link(2,3,0)};
    public static final int NECK=1;
    public static final int TAIL=3;
    /** The cling: the body pitched a quarter-radian past upright, and hung where the tripod touches the bark. */
    static final float CLING_PITCH=-1.75F,CLING_Y=14.9F,CLING_Z=.2F;
    /** Standing on a branch or the ground: tipped up, the feet on the floor, the tail cocked up clear of it. */
    static final float PERCH_PITCH=-.60F,PERCH_Y=18.0F;
    /** Flying: level, and a little over the floor. */
    static final float FLY_PITCH=.04F,FLY_Y=15.5F;
    /** In a hole: the body back in the cavity, near level, and the head at the opening. */
    static final float HOLE_PITCH=-.25F,HOLE_Y=20.6F,HOLE_Z=3.6F;
    /** The tail's set against the body: into the bark on a trunk, cocked up clear of the ground on a perch. */
    static final float TAIL_BRACE=-.20F,TAIL_COCK=.70F;
    /** A short broad rounded wing, for dodging through trees. */
    static final BirdBody.Wing WING=new BirdBody.Wing(5,3,4,3,2,3);
    static final BirdBody.Fold FOLD=new BirdBody.Fold(Mth.HALF_PI,Mth.HALF_PI+.08F,.30F,.6F,.5F);
    /** The bound: this share of a cycle is beating, three beats in it, and the rest the wings are SHUT. */
    static final float BURST=.55F,BEAT_SWING=1.0F,BEAT_FOLD=.85F;
    static final int BEATS=3;
    static final float HIP_Y=.8F,UPPER=2F,LOWER=2F,TOE=2F;
    static final float[] LEG_X={1.3F,-1.3F},LEG_Z={.6F,.9F};
    /** Where the bark is, in model units in front of the animal. */
    public static final float BARK=-(float)(org.realisticworldgen.fabric.Woodpecker.HALF*16+.16);

    private final ModelPart body,head,billUpper,billLower,nape,grub,lidRight,lidLeft;
    private final ModelPart[] neck=new ModelPart[NECK],tail=new ModelPart[TAIL];
    private final BirdBody.Feathers[] wings=new BirdBody.Feathers[2];
    private final ModelPart[] thighs=new ModelPart[2],shanks=new ModelPart[2],feet=new ModelPart[2];

    public WoodpeckerModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        for(int i=0;i<TAIL;i++) tail[i]=body.getChild("tail"+i);
        var at=body;
        for(int i=0;i<NECK;i++) {neck[i]=at.getChild("neck"+i);at=neck[i];}
        head=neck[NECK-1].getChild("head");
        billUpper=head.getChild("bill_upper");
        billLower=head.getChild("bill_lower");
        nape=head.getChild("nape");
        grub=billUpper.getChild("grub");
        lidRight=head.getChild("lid_right");
        lidLeft=head.getChild("lid_left");
        for(int s=0;s<2;s++) {
            wings[s]=BirdBody.feathers(body,s==0?1:-1);
            thighs[s]=body.getChild(s==0?"thigh_right":"thigh_left");
            shanks[s]=thighs[s].getChild(s==0?"shank_right":"shank_left");
            feet[s]=shanks[s].getChild(s==0?"foot_right":"foot_left");
        }
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // THE BODY: a compact core, a breast under and in front of it, a short rump. A woodpecker is a short bird on a
        // long stiff prop.
        var shape=BirdBody.slab(0,0,4,-2,4,-3.5F,7);
        BirdBody.slab(shape,22,0,3,-1,4,-4.5F,4);
        BirdBody.slab(shape,36,0,3,-1,3,2,3);
        var body=root.addOrReplaceChild("body",shape,PartPose.offset(0,PERCH_Y,0));
        // THE TAIL: three stiff feathers off the underside of the rump, the leg of the tripod that presses the bark.
        BirdBody.tail(body,48,0,0,.6F,4.5F,TAIL,5,2,TAIL_COCK);
        var links=BirdBody.neck(body,0,12,0,-1,-3.2F,NECK_LINKS);
        // A big head for the bird, and the CHISEL as long as it.
        var head=BirdBody.skull(links[NECK-1],12,12,-2,0,0,3,3,4,1,1);
        var upper=BirdBody.mandible(head,"bill_upper",true,26,12,0,-3,2,1,1,1,1,2);
        BirdBody.mandible(head,"bill_lower",false,36,12,0,-3,1,1,2,0,0,0);
        // THE NAPE: a small flat crest off the back of the crown that lifts as the head strikes -- red on the male.
        head.addOrReplaceChild("nape",ModelShapes.plane(44,12,ModelShapes.Axis.X,0,-1,0,2,2),
                PartPose.offsetAndRotation(0,-1.6F,.4F,.12F,0,0));
        // A grub, held crosswise at the bill tip when there is one.
        upper.addOrReplaceChild("grub",CubeListBuilder.create().texOffs(44,24).addBox(-1,-.5F,-.5F,2,1,1),
                PartPose.offsetAndRotation(0,.5F,-2.6F,0,.25F,0));
        BirdBody.lids(head,56,24,1.5F,-.5F,-1.5F,1);
        BirdBody.wing(body,1,2.55F,-1.8F,-2.5F,WING,0,20,16,20,32,20);
        BirdBody.wing(body,-1,-2.55F,-1.8F,-2.5F,WING,0,24,16,24,32,24);
        BirdBody.leg(body,1,LEG_X[0],HIP_Y,LEG_Z[0],UPPER,LOWER,TOE,1,true,0,30,4,30,8,30,12,30);
        BirdBody.leg(body,-1,LEG_X[1],HIP_Y,LEG_Z[1],UPPER,LOWER,TOE,1,true,20,30,24,30,28,30,32,30);
        return LayerDefinition.create(mesh,64,64);
    }

    @Override public void setupAnim(WoodpeckerRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float cling=Math.clamp(state.clung,0,1),fly=Math.clamp(state.fly,0,1),hole=Math.clamp(state.hole,0,1);
        // Flight, bark and cavity ease at different rates. Overlap must not add a second share of body height.
        float total=cling+fly+hole;
        if(total>1) {
            cling/=total;
            fly/=total;
            hole/=total;
        }
        float perch=Math.max(0,1-total);
        float drum=Math.clamp(state.drum,0,1),peck=Math.clamp(state.peck,0,1),hop=Math.clamp(state.hop,0,1);
        float chick=state.chick,beg=Math.clamp(state.beg,0,1)*chick;
        float breath=MobAnimations.breathe(t,.11F,own);
        float work=Math.max(drum,peck);
        // Ease idle turns, calls and preening out with the catch and back in after delivery.
        float carry=Math.clamp(state.grub,0,1);
        float still=(1-work)*(1-fly)*(1-carry);
        float launching=state.launch>0&&state.launch<1?1:0;
        float[] off=BirdAnimations.takeOff(state.launch);
        float crouch=off[0]*launching,spring=off[1]*launching;
        float[] preen=BirdAnimations.preen(BirdAnimations.bout(t*.0052F+own*1.2F,.22F));
        float preening=still*(1-hole)*(1-chick)*(preen[0]>0?1:0);

        // ---- THE BODY: four poses blended, which is how a bird goes from the air onto the bark ----
        body.xRot=cling*CLING_PITCH+perch*PERCH_PITCH+fly*FLY_PITCH+hole*HOLE_PITCH+.02F*breath*(1-fly);
        body.y=cling*CLING_Y+perch*PERCH_Y+fly*FLY_Y+hole*HOLE_Y+.8F*crouch;
        body.z=cling*CLING_Z+hole*HOLE_Z;
        // A HITCH: the tail comes off the bark and the body kicks out and up, and settles back as the feet take hold
        // again -- a woodpecker going up a tree, in one short arc.
        float kick=Mth.sin(hop*Mth.PI),kickLate=Mth.sin(Math.clamp(hop-.2F,0,1)*Mth.PI);
        body.xRot-=cling*.10F*kick;
        body.z+=cling*.7F*kick;
        // Drumming, the body is RIGID and the whole of it drives a hair into each blow; chiselling, it rocks.
        float stroke=MobAnimations.stroke(state.strike,.28F);
        body.xRot+=cling*(drum*.04F*stroke+peck*.10F*(stroke-.4F))+.10F*preening*preen[0];
        body.zRot=.03F*Mth.sin(t*.031F+own)*still+.012F*BirdAnimations.shift(t,own)*perch;

        // ---- THE TAIL: braced, spread as it takes the weight, cocked on a perch, a closed blade in the air ----
        float fan=Math.clamp(cling*(1-kickLate)*.7F+perch*.2F,0,1);
        for(int i=0;i<TAIL;i++) {
            float side=i==0?0:i==1?1:-1;
            tail[i].xRot=cling*(TAIL_BRACE+.55F*kickLate)+perch*TAIL_COCK+fly*(.06F+.05F*Mth.sin(t*.5F+i))
                    +hole*.10F+.03F*breath*(1-fly);
            tail[i].yRot=side*(.05F+fan*.24F)+fly*.08F*Mth.sin(t*.37F+own);
            tail[i].zRot=side*.04F;
        }

        // ---- THE NECK AND THE HEAD, as leans in the world ----
        // The neck carries on up the body's own line and looks up the trunk; working, it THROWS the head at the bark,
        // rigidly and flickering for a drum, drawn back and driven in for a chisel stroke.
        float line=Mth.HALF_PI+body.xRot;
        float atBark=cling*(drum*(.95F+.10F*stroke)+peck*(.45F+.65F*stroke));
        float lean=Mth.lerp(perch,line+.10F,.35F)+.80F*atBark-.8F*beg-.30F*preening*preen[0];
        lean=Mth.lerp(beg,lean,0);
        neck[0].xRot=lean-body.xRot+still*.02F*Mth.sin(t*.06F+own);
        // The head HOLDS an angle and SNAPS to the next: a woodpecker's head moves in jerks.
        float jerk=still*(1-preening)*BirdAnimations.headTurn(t*.013F+own,1);
        neck[0].yRot=.30F*jerk+preening*preen[1]*.3F+BirdAnimations.look(state.yRot,70)*.2F*(1-cling);
        float pitchWorld=cling*Mth.lerp(atBark,-1.05F,-.05F)+perch*.05F+fly*body.xRot+hole*0
                -beg*(1.0F+.25F*Math.abs(Mth.sin(t*.9F)))+.6F*preening*preen[0];
        head.xRot=pitchWorld-lean;
        head.yRot=.40F*jerk+preening*preen[1]*1.0F+BirdAnimations.look(state.yRot,70)*.6F*(1-cling);
        head.zRot=still*.14F*ModelShapes.jitter(Mth.floor(t/11F+own*5),9)+preening*preen[1]*.3F;
        // The mandibles: shut, parted for a call now and then, and wide open for a begging chick.
        float call=Math.clamp(Mth.sin(t*.07F+own*3)*4-3,0,1)*still;
        billUpper.xRot=-.05F*call-.30F*beg;
        billLower.xRot=.20F*call+.60F*beg*(.6F+.4F*Mth.sin(t*1.3F))+preening*preen[2]*.2F;
        // The nape lifts as the head strikes and settles a beat later.
        nape.xRot=.12F+.40F*MobAnimations.stroke(MobAnimations.lagPhase(state.strike,.2F),.3F)*work+.04F*Mth.sin(t*.09F+own);
        grub.visible=carry>0;
        grub.xScale=grub.yScale=grub.zScale=carry;
        float blink=BirdAnimations.blink(t*.011F+own*1.9F);
        lidRight.yScale=lidLeft.yScale=blink;
        lidRight.zScale=lidLeft.zScale=blink>0?1:0;
        head.xScale=head.yScale=head.zScale=1+.35F*chick;
        if(chick>0&&hole>0)nestling(chick*hole,beg,state.retreat,t,own);

        // ---- THE WINGS: flat against the flank, flicked on a hitch, and in the air a BURST AND A SHUT ----
        float b=state.beat-Mth.floor(state.beat);
        boolean bursting=b<BURST;
        float folded=Math.max(0,Math.min(b-BURST,1-b));
        float spread=1-MobAnimations.ease(Math.clamp(folded/.14F,0,1));
        float open=Math.clamp(fly*spread+cling*.25F*kick+crouch+spring,0,1);
        float phase=bursting?(b/BURST)*BEATS:0;
        var beat=BirdAnimations.beat(phase,BEAT_SWING,BEAT_FOLD);
        var handBeat=BirdAnimations.beat(phase-.06F,BEAT_SWING,BEAT_FOLD);
        float settle=still*(1-fly)*BirdAnimations.ruffle(t*.0061F+own*2.4F);
        for(int s=0;s<2;s++) {
            int side=s==0?1:-1;
            BirdAnimations.wing(wings[s],side,FOLD,open,beat,handBeat,0,
                    settle+.3F*preening*preen[0]*(preen[1]*side>0?1:0));
            float hide=hole>.5F?0:1;
            wings[s].root().xScale=wings[s].root().yScale=wings[s].root().zScale=(1-.55F*chick)*hide;
        }

        // ---- THE FEET: gripping the bark with the knees drawn up, standing, or tucked in the air ----
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            thighs[s].xRot=cling*(.55F-.35F*kick)+perch*(-PERCH_PITCH*.85F)+fly*1.55F;
            thighs[s].zRot=side*(-.06F-.14F*cling);
            shanks[s].xRot=cling*(1.40F-.30F*kickLate)+perch*.10F+fly*-.55F;
            feet[s].xRot=cling*(-1.77F+.45F*kickLate)-perch*(PERCH_PITCH*.1F+.10F)+fly*.90F;
            thighs[s].xScale=thighs[s].yScale=thighs[s].zScale=hole>.5F?0:1;
        }
    }

    // Brood pins the chick 4.8 pixels behind a six-by-eight opening. Keep the gape
    // visible under the lintel, then tuck the bill and settle back when danger comes.
    private void nestling(float weight,float beg,float retreat,float t,float own) {
        float hide=MobAnimations.ease(retreat);
        float ask=beg*(1-hide);
        float gape=.5F+.5F*Mth.sin(t*.9F+own);
        // Four pin offsets share the entrance. Nestlings have short tail feathers.
        body.xScale=1-.48F*weight;
        body.yScale=body.zScale=1-.4F*weight;
        body.zRot*=1-weight;
        for(var feather:tail)feather.zScale=1-.84F*weight;
        body.y=Mth.lerp(weight,body.y,21.7F+.12F*hide-.2F*ask*gape);
        body.z=Mth.lerp(weight,body.z,1.2F+1.6F*hide-.35F*ask);
        float lean=1.34F-.18F*ask-.52F*hide;
        neck[0].xRot=Mth.lerp(weight,neck[0].xRot,lean-body.xRot);
        head.xRot=Mth.lerp(weight,head.xRot,.12F-.41F*ask+.48F*hide-lean);
        neck[0].yRot*=1-weight;
        head.yRot*=1-weight;
        head.zRot*=1-weight;
        billUpper.xRot=Mth.lerp(weight,billUpper.xRot,-.17F*ask);
        billLower.xRot=Mth.lerp(weight,billLower.xRot,(.20F+.25F*gape)*ask);
    }
}
