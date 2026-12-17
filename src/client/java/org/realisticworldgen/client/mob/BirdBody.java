package org.realisticworldgen.client.mob;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.PartDefinition;

public final class BirdBody {
    private BirdBody() {}

    // ================================================================= the body

    /** One SLAB of a body: a box symmetric about the midline. A bird's body is a few of these laid OVER one another --
     *  a core that carries the back line, a breast hung below and forward of it, a rump carried up behind it -- and never
     *  laid end to end, which is what stepped the old ones.
     *
     *  @param top the slab's top in model y (which runs downward), @param front its front in model z (a bird faces -z) */
    public static CubeListBuilder slab(CubeListBuilder into,int u,int v,int width,float top,int height,float front,int length) {
        return into.texOffs(u,v).addBox(-width/2F,top,front,width,height,length);
    }
    /** A slab as the first box of a new part. */
    public static CubeListBuilder slab(int u,int v,int width,float top,int height,float front,int length) {
        return slab(CubeListBuilder.create(),u,v,width,top,height,front,length);
    }

    // ================================================================= the neck

    /** One link of a neck: how long it is, how thick, and how far it leans off the link under it (positive is
     *  FORWARD, toward the bill). */
    public record Link(int length,int girth,float bend) {}

    /** How far each link sits down inside the one under it, so a bend never opens a wedge of daylight at the joint. */
    public static final int LAP=1;

    /** A NECK THAT GROWS UP OFF THE SHOULDERS. Each link is a square column standing on its pivot, reaching {@code
     *  length} up and {@link #LAP} down into the link below, and the next link's pivot is at its top. A lean of zero
     *  stands the whole neck straight up; the rest bends are what make it a heron's S or a duck's short stalk.
     *
     *  Links are named {@code neck0} upward and returned in that order; hang the head off the last. Their texels stack
     *  down the sheet from {@code u,v}, each block its own unwrapped height. */
    public static PartDefinition[] neck(PartDefinition from,int u,int v,float x,float y,float z,Link... links) {
        var built=new PartDefinition[links.length];
        var at=from;
        int row=v;
        for(int i=0;i<links.length;i++) {
            var l=links[i];
            int g=l.girth();
            built[i]=at.addOrReplaceChild("neck"+i,CubeListBuilder.create().texOffs(u,row)
                            .addBox(-g/2F,-l.length(),-g/2F,g,l.length()+LAP,g),
                    i==0?PartPose.offsetAndRotation(x,y,z,l.bend(),0,0)
                        :PartPose.offsetAndRotation(0,-links[i-1].length(),0,l.bend(),0,0));
            at=built[i];
            row+=g+l.length()+LAP;
        }
        return built;
    }
    /** The rest bend of every link together: what the head has to take back out to hold itself level. */
    public static float lean(Link... links) {
        float sum=0;
        for(var l:links) sum+=l.bend();
        return sum;
    }

    // ================================================================= the head

    /** THE SKULL, hung off the tip of the neck. The pivot is the joint -- where the neck comes into the back of the head,
     *  low down -- and the skull reaches FORWARD of it by most of its length and UP by most of its height, which is how
     *  a bird's head sits on its neck and why a head turned on this pivot turns like one.
     *
     *  @param back how far the skull reaches behind the joint, @param below how far below it */
    public static PartDefinition skull(PartDefinition at,int u,int v,float y,float z,float pitch,
                                       int width,int height,int length,float back,float below) {
        return at.addOrReplaceChild("head",CubeListBuilder.create().texOffs(u,v)
                        .addBox(-width/2F,below-height,back-length,width,height,length),
                PartPose.offsetAndRotation(0,y,z,pitch,0,0));
    }

    /** ONE MANDIBLE, in two sections: a base as wide and deep as the gape and a TIP narrower and shallower beyond it, so a
     *  bill tapers to its point as a real one does instead of ending square. The pivot is the hinge at the back of the
     *  gape; the upper mandible stands above it and the lower hangs below, so dropping the lower one opens the bill.
     *
     *  The tip's texels start below the base's own unwrapped height. */
    public static PartDefinition mandible(PartDefinition head,String name,boolean upper,int u,int v,float y,float z,
                                          int width,int depth,int length,int tipWidth,int tipDepth,int tipLength) {
        var shape=CubeListBuilder.create().texOffs(u,v)
                .addBox(-width/2F,upper?-depth:0,-length,width,depth,length);
        if(tipLength>0) shape.texOffs(u,v+length+depth)
                .addBox(-tipWidth/2F,upper?-tipDepth:0,-length-tipLength,tipWidth,tipDepth,tipLength);
        return head.addOrReplaceChild(name,shape,PartPose.offset(0,y,z));
    }

    /** THE EYELIDS. The eye itself is painted on the skull, where it is flush and reads as an eye at every distance; each
     *  lid is a flat plane the colour of the face laid over it a hair proud, drawn at a scale of NOTHING while the eye is
     *  open and swung shut over it to blink. {@code size} is the painted eye's own size, one or two texels.
     *
     *  Named {@code lid_right} (+x) and {@code lid_left}; the left lid's texels sit {@code 2*size+1} to the right. */
    public static void lids(PartDefinition head,int u,int v,float halfWidth,float y,float z,int size) {
        for(int e=0;e<2;e++) {
            float side=e==0?1:-1;
            head.addOrReplaceChild(e==0?"lid_right":"lid_left",
                    CubeListBuilder.create().texOffs(u+e*(2*size+1),v).addBox(0,-size/2F,-size/2F,0,size,size),
                    PartPose.offset(side*(halfWidth+.03F),y,z));
        }
    }

    // ================================================================= the wing

    /** ONE WING'S MEASUREMENTS, spread. The ARM is the inner wing and carries the secondaries, so it is short and DEEP;
     *  the HAND carries the primaries and is long and narrower; the TIP is a flat plane beyond the hand whose outline is
     *  CUT in the skin -- a heron's round end, a woodpecker's rounded fingers -- because a wing's tip is its most
     *  telling shape and three separate primaries fanned off it read as a brush.
     *
     *  The arm's span is its SPREAD span. A folded arm is shorter -- the elbow folds -- and {@link Fold#pack} is how
     *  much; so folded, the wing hangs {@code armSpan*pack} down the flank. */
    public record Wing(int armSpan,int armChord,int handSpan,int handChord,int tipSpan,int tipChord) {}

    /** HOW A WING IS PUT AWAY: the pose it holds when {@code open} is 0.
     *
     *  @param drop the arm's swing DOWN from level, about the body's length -- about a right angle, so the arm lies on
     *      the flank with its upper surface outward
     *  @param flex the hand's sweep BACK in the wing's own plane, about a right angle, so it lies along the bottom of the
     *      folded arm and runs on past the rump
     *  @param tuck how far the folded wing's TIP is turned in at its hinge, so the tips cross over the tail
     *  @param pack how much of its spread span the arm keeps when folded: the elbow folds, so a folded arm is short.
     *  @param stack how much of its chord the hand shows when folded: the primaries slide over one another into a
     *      narrow stack, so behind the arm a folded wing is only the depth of its primaries and not the depth of the
     *      whole hand -- without this the back half of a bird is a slab of flight feathers.
     *
     *  A flex a little PAST a right angle lifts the hand's far end, which is how the tips are laid up over the tail
     *  rather than down along the flank. */
    public record Fold(float drop,float flex,float tuck,float pack,float stack,float under) {
        /** A fold whose primaries stack to half their chord. */
        public Fold(float drop,float flex,float tuck,float pack) {this(drop,flex,tuck,pack,.5F,UNDER);}
        /** A feathered wing's fold, the hand tucked {@link #UNDER} the arm. */
        public Fold(float drop,float flex,float tuck,float pack,float stack) {this(drop,flex,tuck,pack,stack,UNDER);}
        /** A STIFF FLIPPER's: hung straight down the flank in one blade, the hand in line with the arm and not tucked
         *  under it, because a flipper has no flight feathers to slide over one another. */
        public static Fold flipper(float flex) {return new Fold((float)(Math.PI/2),flex,0,1,1,0);}
    }

    /** The baked parts of one wing: the root (the shoulder's yaw), the arm, the hand and the cut tip. */
    public record Feathers(ModelPart root,ModelPart arm,ModelPart hand,ModelPart tip) {}

    /** How far inside the arm the folded hand lies, so the primaries run UNDER the secondaries as they do on a bird and
     *  the two never share a plane. Eased to nothing as the wing opens. */
    public static final float UNDER=1F;

    /** ONE WING.
     *  <pre>
     *  wing_&lt;side&gt;       the SHOULDER'S YAW: the tuck folded, the fore-and-aft sweep of a beat spread
     *    arm_&lt;side&gt;      the ARM: its swing down (the fold, and the flap), and its twist about its own span
     *      hand_&lt;side&gt;   the WRIST: the hand's sweep back in the wing's own plane, and its bend
     *        tip_&lt;side&gt;  the cut outline of the primaries
     *  </pre>
     *  Built spread, with its leading edge on the pivot and its chord running back. {@code side} is +1 for the wing on
     *  +x and -1 for the one on -x. The pivot belongs half a unit outside the flank at the top of it: folded, the arm then
     *  lies on the body and the hand just inside it.
     *
     *  @param uv three texel offsets in pairs: arm, hand, tip */
    public static void wing(PartDefinition body,int side,float x,float y,float z,Wing w,int... uv) {
        if(uv.length!=6) throw new IllegalArgumentException("A wing takes three pieces' worth of texels: "+uv.length);
        String s=side>0?"right":"left";
        var root=body.addOrReplaceChild("wing_"+s,CubeListBuilder.create(),PartPose.offset(x,y,z));
        var arm=root.addOrReplaceChild("arm_"+s,CubeListBuilder.create().texOffs(uv[0],uv[1])
                .addBox(side>0?0:-w.armSpan(),-.5F,0,w.armSpan(),1,w.armChord()),PartPose.ZERO);
        var hand=arm.addOrReplaceChild("hand_"+s,CubeListBuilder.create().texOffs(uv[2],uv[3])
                        .addBox(side>0?0:-w.handSpan(),-.5F,0,w.handSpan(),1,w.handChord()),
                PartPose.offset(side*w.armSpan(),0,0));
        hand.addOrReplaceChild("tip_"+s,ModelShapes.plane(uv[4],uv[5],ModelShapes.Axis.Y,
                        side>0?0:-w.tipSpan(),0,0,w.tipSpan(),w.tipChord()),
                PartPose.offset(side*w.handSpan(),0,0));
    }
    /** The baked parts of the wing {@link #wing} built on this side. */
    public static Feathers feathers(ModelPart body,int side) {
        String s=side>0?"right":"left";
        var root=body.getChild("wing_"+s);
        var arm=root.getChild("arm_"+s);
        var hand=arm.getChild("hand_"+s);
        return new Feathers(root,arm,hand,hand.getChild("tip_"+s));
    }

    // ================================================================= the tail

    /** A TAIL THAT FANS: {@code feathers} flat planes hinged at one point off the rump. The middle one lies on top and
     *  the outer ones a hair under it in turn, so shut they stack into one blade without two ever sharing a plane, and
     *  spread they sweep a fan. Named {@code tail0} (the middle) outward, and returned in that order.
     *
     *  @param droop the rest angle; positive LIFTS the tail's tip */
    public static PartDefinition[] tail(PartDefinition body,int u,int v,float x,float y,float z,
                                        int feathers,int length,int width,float droop) {
        var built=new PartDefinition[feathers];
        for(int i=0;i<feathers;i++) {
            built[i]=body.addOrReplaceChild("tail"+i,
                    ModelShapes.plane(u,v+i*(length+1),ModelShapes.Axis.Y,-width/2F,i*.06F,0,width,length),
                    PartPose.offsetAndRotation(x,y,z,droop,0,0));
        }
        return built;
    }

    // ================================================================= the leg

    /** How far below the ankle the toes lie -- the depth of the foot's own box, so the toes spread on the GROUND. */
    public static final float SOLE_Y=1F;

    /** ONE LEG, WITH THE KNEE INSIDE THE BIRD. Unchanged from R402, where it was right: the pivot passed in as {@code
     *  hipY} is up inside the flank ({@link Gait#hip}) and the drawn box starts well below it, so the lever is long
     *  enough to reach while the leg still looks like it comes out of the feathers; three toes forward and a hallux back.
     *
     *  Returns {@code {thigh, shank, foot}}. */
    public static PartDefinition[] leg(PartDefinition body,int side,float x,float hipY,float z,
                                       float upper,float lower,float toe,float thickness,int... uv) {
        return leg(body,side,x,hipY,z,upper,lower,toe,thickness,false,uv);
    }
    /** The same leg with a CLIMBER'S FOOT when {@code zygodactyl}: two toes forward and two back, a woodpecker's. */
    public static PartDefinition[] leg(PartDefinition body,int side,float x,float hipY,float z,
                                       float upper,float lower,float toe,float thickness,boolean zygodactyl,int... uv) {
        return leg(body,side,x,hipY,z,upper,lower,toe,thickness,.58F,zygodactyl,uv);
    }
    /** The same leg with {@code drawn} of the thigh DRAWN, from the knee up: all of it on a bird whose belly is higher
     *  than the default thigh box reaches, so the leg never stands a wedge of daylight off the body. */
    public static PartDefinition[] leg(PartDefinition body,int side,float x,float hipY,float z,
                                       float upper,float lower,float toe,float thickness,float drawn,boolean zygodactyl,
                                       int... uv) {
        if(uv.length!=8) throw new IllegalArgumentException("A leg takes four pieces' worth of texels: "+uv.length);
        String s=side>0?"right":"left";
        float t=whole(thickness),up=whole(upper),low=whole(lower),toes=whole(toe);
        int thighBox=Math.round(whole(up*drawn));
        var thigh=body.addOrReplaceChild("thigh_"+s,CubeListBuilder.create().texOffs(uv[0],uv[1])
                        .addBox(-t/2,up-thighBox,-t/2,Math.round(t),thighBox,Math.round(t)),
                PartPose.offsetAndRotation(x,hipY,z,0,0,side>0?-.05F:.06F));
        var shank=thigh.addOrReplaceChild("shank_"+s,CubeListBuilder.create().texOffs(uv[2],uv[3])
                        .addBox(-t*.35F,0,-t*.35F,Math.round(whole(t*.7F)),Math.round(low),
                                Math.round(whole(t*.7F))),
                PartPose.offset(0,up,0));
        var foot=shank.addOrReplaceChild("foot_"+s,CubeListBuilder.create().texOffs(uv[4],uv[5])
                        .addBox(-t*.4F,0,-t*.4F,Math.round(whole(t*.8F)),1,Math.round(whole(t*.8F))),
                PartPose.offsetAndRotation(0,low,0,0,side>0?.10F:-.13F,0));
        int step=Math.round(toes)+1;
        if(zygodactyl) {
            for(int i=0;i<4;i++) {
                boolean back=i>=2;
                float fan=(i%2==0?-1:1)*(back?.34F:.26F)+ModelShapes.jitter(i,side+4)*.06F;
                float len=back&&i==3?whole(toes*1.15F):toes;
                foot.addOrReplaceChild(i<3?"toe_"+s+i:"hallux_"+s,
                        ModelShapes.plane(uv[6],uv[7]+i*step,ModelShapes.Axis.Y,-.5F,0,back?0:-len,1,len),
                        PartPose.offsetAndRotation(0,SOLE_Y,back?t*.3F:-t*.3F,0,fan,0));
            }
            return new PartDefinition[]{thigh,shank,foot};
        }
        for(int i=0;i<3;i++) {
            float fan=(i-1)*.42F+ModelShapes.jitter(i,side)*.07F;
            foot.addOrReplaceChild("toe_"+s+i,
                    ModelShapes.plane(uv[6],uv[7]+i*step,ModelShapes.Axis.Y,-.5F,0,-toes,1,toes),
                    PartPose.offsetAndRotation(0,SOLE_Y,-t*.3F,0,fan,0));
        }
        foot.addOrReplaceChild("hallux_"+s,
                ModelShapes.plane(uv[6],uv[7]+3*step,ModelShapes.Axis.Y,-.5F,0,0,1,whole(toes*.45F)),
                PartPose.offsetAndRotation(0,SOLE_Y,t*.3F,0,side>0?.14F:-.12F,0));
        return new PartDefinition[]{thigh,shank,foot};
    }

    /** A size rounded to a whole unit and never below one: a half-unit box unwraps onto half texels. */
    static float whole(float v) {return Math.max(1,Math.round(v));}
}
