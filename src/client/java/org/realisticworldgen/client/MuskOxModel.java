package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;

/** R298, R334, GOLD PASS (harness design/gold-pass/musk_ox-detail.md, REMODEL). The musk ox.
 *
 *  THREE THINGS MAKE A MUSK OX and the model is built to them: the hump is at the FRONT and the back falls away to the
 *  rump; the hair hangs to the GROUND and hides the legs; the head is carried LOW, under the line of the back, with the
 *  pale boss across the brow and a horn that drops beside each cheek and hooks forward and up.
 *
 *  THE GOLD PASS REBUILD. The first build carried those ideas on planes and rotated chains: eight zero-thickness skirt
 *  planes that read as loose boards and vanished from above, a head box on an angled neck that read as a separate
 *  block, tapered horn chains that left the head like raised arms. Every shape is now a SOLID, AXIS-ALIGNED box, like
 *  the vanilla cow and the mod's bison: a body of three boxes (barrel, hump, rump), four skirt slabs hinged inside the
 *  barrel's sides, two bib curtains, a neck with five units buried behind its own pivot (so its rear stays inside the
 *  hump and the barrel from the charge to the bottom of the graze), a head sunk into the neck's larger front face, a
 *  boss across the brow and each horn three boxes: root out, drop beside the cheek, hook forward and up.
 *
 *  THE CALF IS ITS OWN MESH ({@link #createCalfLayer}, {@link #CALF}): a woolly box on short legs with no horns and a
 *  short skirt, the same part names so one {@link #setupAnim} poses both. It was the adult drawn at .55. */
public final class MuskOxModel extends EntityModel<MuskOxRenderState> {
    /** Boxes in one horn: root, drop, hook. */
    public static final int HORN=3;
    /** Solid slabs of hair down each flank (was four planes). */
    public static final int SKIRT=2;
    /** THE TWO GAITS: the plod (four beats, three feet down) and the heavy trot it changes up into. Both are declared as
     *  the GROUND THEY COVER in one cycle, in model units; {@link Gait} turns that into the walk position divisor and
     *  the distance a planted hoof travels, so the feet cannot skate. */
    public static final Gait.Cycle PLOD=new Gait.Cycle(Gait.Pattern.WALK,Gait.PLOD_DUTY,11),
            HEAVY=new Gait.Cycle(Gait.Pattern.TROT,.46F,18);
    /** The calf's two gaits: the same patterns over the ground its short legs can reach. */
    public static final Gait.Cycle CALF_PLOD=new Gait.Cycle(Gait.Pattern.WALK,Gait.PLOD_DUTY,6),
            CALF_HEAVY=new Gait.Cycle(Gait.Pattern.TROT,.46F,10);
    /** The walk-position divisor at its cruising gait, for the studio. The model asks the gait it is actually in. */
    public static final float STRIDE=18/Gait.UNITS_PER_POS;
    /** THE LEG (adult, frozen by the gold pass plan): hip to knee, knee to ankle, and the hoof under the ankle. The thigh
     *  is buried in the barrel and the knee sits just inside the belly. */
    static final float HIP_Y=2.2F,UPPER=4.6F,LOWER=6.6F,HOOF=2F;
    /** How high the body rides, and how far a hoof lifts clear through a swing. */
    static final float STAND_Y=10F,CLEAR=1.9F;
    /** Where the four hips are, counted fore-right, fore-left, hind-right, hind-left. */
    static final float[] LEG_X={4.6F,-4.9F,5.0F,-4.5F},LEG_Z={-9.4F,-9.9F,8.8F,9.4F};

    /** The numbers the animation reads off the mesh, one set per layer: the leg, the body's height, the hips, the two
     *  gaits, and {@code k}, the size of the small stance offsets against the adult's. */
    public record Dims(float hipY,float upper,float lower,float hoof,float standY,float clear,float[] legX,float[] legZ,
                       Gait.Cycle plod,Gait.Cycle heavy,float k) {}
    public static final Dims ADULT=new Dims(HIP_Y,UPPER,LOWER,HOOF,STAND_Y,CLEAR,LEG_X,LEG_Z,PLOD,HEAVY,1F),
            CALF=new Dims(1.0F,2.4F,3.6F,1F,16.5F,1.0F,new float[]{2.8F,-3.0F,3.0F,-2.7F},new float[]{-4.6F,-4.9F,3.4F,3.7F},
                    CALF_PLOD,CALF_HEAVY,.5F);

    private final Gait.Foot foot=new Gait.Foot(),trotFoot=new Gait.Foot();
    private final Dims dims;
    private final Matrix4f contactPose=new Matrix4f();
    private final ModelPart.Cube skullBox,lipBox,shankBox,hoofBox;
    private final Matrix4f bodyPose=new Matrix4f(),shankPose=new Matrix4f();

    /** How far the head drops between standing and the ring, and how far to graze (.70 puts the nose on the ground in
     *  FRONT of the brisket). */
    static final float RING_HEAD=.30F,GRAZE_HEAD=.70F;

    private final ModelPart body,neck,head,muzzle,boss,tail;
    private final ModelPart[][] horns=new ModelPart[2][HORN];
    private final ModelPart[][] skirt=new ModelPart[2][SKIRT];
    private final ModelPart[] ears=new ModelPart[2];
    private final ModelPart[] thighs=new ModelPart[4],shanks=new ModelPart[4],hooves=new ModelPart[4];
    private final ModelPart chestCurtain,rumpCurtain;

    public MuskOxModel(ModelPart root) {this(root,false);}
    public MuskOxModel(ModelPart root,boolean calf) {
        super(root);
        dims=calf?CALF:ADULT;
        body=root.getChild("body");
        tail=body.getChild("tail");
        chestCurtain=body.getChild("chest_curtain");
        rumpCurtain=body.getChild("rump_curtain");
        neck=body.getChild("neck");
        head=neck.getChild("head");
        muzzle=head.getChild("muzzle");
        skullBox=contactBox(head);
        lipBox=contactBox(muzzle);
        boss=head.getChild("boss");
        for(int s=0;s<2;s++) {
            var at=boss;
            for(int i=0;i<HORN;i++) {horns[s][i]=at.getChild((s==0?"horn_right":"horn_left")+i);at=horns[s][i];}
            for(int i=0;i<SKIRT;i++) skirt[s][i]=body.getChild((s==0?"skirt_right":"skirt_left")+i);
            ears[s]=head.getChild(s==0?"ear_right":"ear_left");
        }
        for(int leg=0;leg<4;leg++) {
            thighs[leg]=body.getChild("thigh"+leg);
            shanks[leg]=thighs[leg].getChild("shank");
            hooves[leg]=shanks[leg].getChild("hoof");
        }
        // All four legs share this layer's box sizes but have different pivot rotations.
        shankBox=contactBox(shanks[0]);
        hoofBox=contactBox(hooves[0]);
    }

    /** THE ADULT: 32 parts, 34 solid boxes, 128 x 128 at one texel a unit. */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // THE BODY, one part of three boxes: the barrel everything grows from; the hump 3 proud of its front half and 1
        // proud of its front face; the rump 1 sunk in its rear, so the back line steps 24, 21, 20 and falls to the tail.
        var body=root.addOrReplaceChild("body",CubeListBuilder.create()
                        .texOffs(0,0).addBox(-8,-7,-12,16,12,26)
                        .texOffs(0,38).addBox(-7,-10,-13,14,5,13)
                        .texOffs(54,38).addBox(-7,-6,13,14,10,4),
                PartPose.offset(0,STAND_Y,0));
        // The tail is a small box lying on the rump's rear face, above the curtain.
        body.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(112,0).addBox(-1,0,0,2,4,1),
                PartPose.offsetAndRotation(0,-3,17,.10F,0,0));
        // THE SKIRT: four solid slabs, two a side, 1 inside the barrel's side and 1 proud, hinged 2 above the barrel's
        // bottom edge so a swing never opens the top. The hind slab overlaps the fore one by 1 and sits .2 inboard.
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;String name=s==0?"skirt_right":"skirt_left";
            body.addOrReplaceChild(name+0,CubeListBuilder.create().texOffs(s==0?0:32,56).addBox(-1,0,-7,2,7,14),
                    PartPose.offset(side*7.3F,3,-5F));
            body.addOrReplaceChild(name+1,CubeListBuilder.create().texOffs(s==0?64:96,56).addBox(-1,0,-7,2,7,14),
                    PartPose.offset(side*7.2F,3,7F));
        }
        // The chest and the rump carry their own bib of hair, 2 thick, 1 inside the body.
        body.addOrReplaceChild("chest_curtain",CubeListBuilder.create().texOffs(90,38).addBox(-7,0,-1,14,8,2),
                PartPose.offsetAndRotation(0,2,-12.5F,.06F,0,0));
        body.addOrReplaceChild("rump_curtain",CubeListBuilder.create().texOffs(84,0).addBox(-6,0,-1,12,7,2),
                PartPose.offsetAndRotation(0,3,15.8F,-.06F,0,0));

        // THE NECK: 12 x 12 and 11 long with FIVE units behind its own pivot. That buried end is the flesh: at every
        // pitch from the charge to the bottom of the graze its rear stays inside the hump and the barrel.
        var neck=body.addOrReplaceChild("neck",CubeListBuilder.create().texOffs(0,79).addBox(-6,-6,-6,12,12,11),
                PartPose.offsetAndRotation(0,-3,-11,.42F,0,0));
        // THE HEAD: 10 x 10 sunk into the neck's 12 x 12 front, so there is flesh all round it in every pose.
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create().texOffs(46,79).addBox(-5,-5,-8,10,10,10),
                PartPose.offsetAndRotation(0,1,-5,.16F,0,0));
        head.addOrReplaceChild("muzzle",CubeListBuilder.create().texOffs(86,79).addBox(-3,0,-4,6,5,5),
                PartPose.offsetAndRotation(0,0,-7,.10F,0,0));
        // THE BOSS: the horn bases meeting across the brow in one pale helmet, 1 proud on top and 1 past each side.
        var boss=head.addOrReplaceChild("boss",CubeListBuilder.create().texOffs(84,10).addBox(-6,-1.5F,-3,12,3,5),
                PartPose.offsetAndRotation(0,-4.5F,-5.5F,-.12F,0,0));
        // THE HORNS: root straight out of the boss's end, drop 6 beside the cheek (1.5 clear of it, leaning .08 toward
        // it), hook forward and up over the drop's bottom three rows: a J whose tip ends level with the eye.
        var rootR=boss.addOrReplaceChild("horn_right0",CubeListBuilder.create().texOffs(84,18).addBox(0,-1.5F,-2,2,3,4),
                PartPose.offset(6,0,.5F));
        var dropR=rootR.addOrReplaceChild("horn_right1",CubeListBuilder.create().texOffs(108,18).addBox(0,0,-1,2,6,2),
                PartPose.offsetAndRotation(.5F,.5F,2.5F,0,0,.08F));
        dropR.addOrReplaceChild("horn_right2",CubeListBuilder.create().texOffs(84,26).addBox(0,-5,-2,2,5,2),
                PartPose.offsetAndRotation(.25F,6,0,.78F,0,0));
        var rootL=boss.addOrReplaceChild("horn_left0",CubeListBuilder.create().texOffs(96,18).addBox(-2,-1.5F,-2,2,3,4),
                PartPose.offset(-6,0,.5F));
        var dropL=rootL.addOrReplaceChild("horn_left1",CubeListBuilder.create().texOffs(118,18).addBox(-2,0,-1,2,6,2),
                PartPose.offsetAndRotation(-.5F,.5F,2.5F,0,0,-.08F));
        dropL.addOrReplaceChild("horn_left2",CubeListBuilder.create().texOffs(94,26).addBox(-2,-5,-2,2,5,2),
                PartPose.offsetAndRotation(-.25F,6,0,.78F,0,0));
        // The ears are stubs on the head's side, behind the drop and under the root: mostly lost in hair, as on the animal.
        head.addOrReplaceChild("ear_right",CubeListBuilder.create().texOffs(104,28).addBox(0,-1,-.5F,2,2,1),
                PartPose.offset(5,-1,-2));
        head.addOrReplaceChild("ear_left",CubeListBuilder.create().texOffs(110,28).addBox(-2,-1,-.5F,2,2,1),
                PartPose.offset(-5,-1,-2));
        // THE EYES ARE PAINTED on the head's front corners, wrapping one texel onto its sides, under the boss's rim.

        // THE LEGS. Short, thick, at four different stations. Counted front-right, front-left, back-right, back-left.
        float[] lean={-.06F,.05F,.04F,-.07F};
        for(int i=0;i<4;i++) {
            var thigh=body.addOrReplaceChild("thigh"+i,CubeListBuilder.create().texOffs(i*20,102).addBox(-2.5F,0,-2.5F,5,5,5),
                    PartPose.offsetAndRotation(LEG_X[i],HIP_Y,LEG_Z[i],0,lean[i]*.5F,lean[i]*.6F));
            var shank=thigh.addOrReplaceChild("shank",CubeListBuilder.create().texOffs(i*16,112).addBox(-2,0,-2,4,7,4),
                    PartPose.offset(0,UPPER,0));
            shank.addOrReplaceChild("hoof",CubeListBuilder.create().texOffs(86+(i%2)*20,90+(i/2)*7).addBox(-2.5F,0,-2.5F,5,2,5),
                    PartPose.offsetAndRotation(0,LOWER,0,0,0,lean[i]*.8F));
        }
        return LayerDefinition.create(mesh,128,128);
    }

    /** THE CALF: its own mesh under the same part names (the horn parts carry no cube), 22 boxes, 128 x 64 at one texel a
     *  unit. A woolly box on short legs: no horns, no saddle, a short skirt that leaves the legs showing, a bud of a hump
     *  and a slightly bigger head for its body. 13 units tall and 10 wide in a .82 x .74 hit box. */
    public static LayerDefinition createCalfLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();var d=CALF;
        var body=root.addOrReplaceChild("body",CubeListBuilder.create()
                        .texOffs(0,0).addBox(-4.5F,-4.5F,-7,9,7,14)
                        .texOffs(46,0).addBox(-3.5F,-5.5F,-7.5F,7,2,6),
                PartPose.offset(0,d.standY(),0));
        body.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(96,11).addBox(-.5F,0,0,1,2,1),
                PartPose.offsetAndRotation(0,-2,7,.10F,0,0));
        int[][] skirtAt={{72,0},{90,0},{108,0},{46,8}};
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;String name=s==0?"skirt_right":"skirt_left";
            body.addOrReplaceChild(name+0,CubeListBuilder.create().texOffs(skirtAt[s][0],skirtAt[s][1]).addBox(-.5F,0,-4,1,3,8),
                    PartPose.offset(side*4.12F,1.5F,-3));
            body.addOrReplaceChild(name+1,CubeListBuilder.create().texOffs(skirtAt[2+s][0],skirtAt[2+s][1]).addBox(-.5F,0,-4,1,3,8),
                    PartPose.offset(side*4.05F,1.5F,3F));
        }
        body.addOrReplaceChild("chest_curtain",CubeListBuilder.create().texOffs(64,11).addBox(-3.5F,0,-.5F,7,3,1),
                PartPose.offsetAndRotation(0,1.5F,-6.6F,.06F,0,0));
        body.addOrReplaceChild("rump_curtain",CubeListBuilder.create().texOffs(80,11).addBox(-3.5F,0,-.5F,7,3,1),
                PartPose.offsetAndRotation(0,1.5F,6.6F,-.06F,0,0));
        var neck=body.addOrReplaceChild("neck",CubeListBuilder.create().texOffs(0,21).addBox(-3.5F,-3.5F,-3,7,7,6),
                PartPose.offsetAndRotation(0,-2.5F,-6.5F,.42F,0,0));
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create().texOffs(26,21).addBox(-3,-3,-5,6,6,6),
                PartPose.offsetAndRotation(0,.5F,-2.5F,.16F,0,0));
        head.addOrReplaceChild("muzzle",CubeListBuilder.create().texOffs(50,21).addBox(-2,0,-2,4,3,3),
                PartPose.offsetAndRotation(0,0,-4,.10F,0,0));
        // The poll: a woolly cap where the boss will grow, in hair tones.
        var boss=head.addOrReplaceChild("boss",CubeListBuilder.create().texOffs(100,11).addBox(-3,-.5F,-1.5F,6,1,3),
                PartPose.offsetAndRotation(0,-3,-3,-.12F,0,0));
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;String name=s==0?"horn_right":"horn_left";
            boss.addOrReplaceChild(name+0,CubeListBuilder.create(),PartPose.offset(side*3,0,.25F))
                    .addOrReplaceChild(name+1,CubeListBuilder.create(),PartPose.offset(side*.25F,.25F,0))
                    .addOrReplaceChild(name+2,CubeListBuilder.create(),PartPose.offset(0,3,-.75F));
        }
        head.addOrReplaceChild("ear_right",CubeListBuilder.create().texOffs(118,11).addBox(0,-1,-.5F,1,2,1),
                PartPose.offset(3,-1,-1));
        head.addOrReplaceChild("ear_left",CubeListBuilder.create().texOffs(122,11).addBox(-1,-1,-.5F,1,2,1),
                PartPose.offset(-3,-1,-1));
        float[] lean={-.06F,.05F,.04F,-.07F};
        for(int i=0;i<4;i++) {
            var thigh=body.addOrReplaceChild("thigh"+i,CubeListBuilder.create().texOffs(64+i*12,15).addBox(-1.5F,0,-1.5F,3,3,3),
                    PartPose.offsetAndRotation(d.legX()[i],d.hipY(),d.legZ()[i],0,lean[i]*.5F,lean[i]*.6F));
            var shank=thigh.addOrReplaceChild("shank",CubeListBuilder.create().texOffs(64+i*12,21).addBox(-1.5F,0,-1.5F,3,4,3),
                    PartPose.offset(0,d.upper(),0));
            shank.addOrReplaceChild("hoof",CubeListBuilder.create().texOffs(64+i*12,28).addBox(-1.5F,0,-1.5F,3,1,3),
                    PartPose.offsetAndRotation(0,d.lower(),0,0,0,lean[i]*.8F));
        }
        return LayerDefinition.create(mesh,128,64);
    }

    // Each age layer has its own head, lip and leg dimensions. Read each box once at model bake.
    private static ModelPart.Cube contactBox(ModelPart part) {
        var box=new ModelPart.Cube[1];
        part.visit(new PoseStack(),(pose,path,index,cube)->{if(path.isEmpty())box[0]=cube;});
        return box[0];
    }

    private void appendPose(ModelPart p) {
        contactPose.translate(p.x,p.y,p.z).rotateZYX(p.zRot,p.yRot,p.xRot);
    }

    // Model Y increases downwards. Project the farthest corner on that axis, including jaw roll.
    private float bottom(ModelPart.Cube box) {
        var m=contactPose;
        return m.m31()+m.m01()*(m.m01()<0?box.minX:box.maxX)
                +m.m11()*(m.m11()<0?box.minY:box.maxY)+m.m21()*(m.m21()<0?box.minZ:box.maxZ);
    }

    private void grazeContact() {
        contactPose.set(bodyPose);
        float vertical=contactPose.m11();
        appendPose(neck);
        appendPose(head);
        float chin=bottom(skullBox);
        appendPose(muzzle);
        // Lift the whole head together only where the bite crosses the grass.
        float overlap=Math.max(chin,bottom(lipBox))-(Gait.GROUND-.02F);
        if(overlap>0)neck.y-=overlap/vertical;
    }

    // The gait targets the ankle. The rolled sole and, on the calf, the corner of
    // the bent shank can reach below it. Move the buried hip vertically in model
    // space, keeping the stride and the swing height selected by Gait.path.
    private void plant(int leg) {
        var thigh=thighs[leg];
        var hoof=hooves[leg];
        contactPose.set(bodyPose);
        appendPose(thigh);
        appendPose(shanks[leg]);
        float cuff=bottom(shankBox);
        shankPose.set(contactPose);
        appendPose(hoof);
        float sole=bottom(hoofBox);
        float dy=Gait.GROUND-.005F-foot.clearance-Math.max(cuff,sole);
        // The parent is rotated and stretches along Z with each breath.
        thigh.x+=dy*bodyPose.m01();
        thigh.y+=dy*bodyPose.m11();
        thigh.z+=dy*bodyPose.m21()/(body.zScale*body.zScale);
        if(cuff>sole) {
            // Let the hoof reach the ground alongside the cuff without sliding forward.
            shankPose.invertAffine();
            hoof.x+=(cuff-sole)*shankPose.m10();
            hoof.y+=(cuff-sole)*shankPose.m11();
            hoof.z+=(cuff-sole)*shankPose.m12();
        }
    }

    private static float strideSine(float gait,float fast,float up,float offset) {
        float slow=Mth.sin((gait-offset)*Mth.TWO_PI);
        return up>0&&up<1?Mth.lerp(up,slow,Mth.sin((fast-offset)*Mth.TWO_PI)):slow;
    }

    @Override public void setupAnim(MuskOxRenderState state) {
        super.setupAnim(state);
        float t=state.ageInTicks,own=state.individual*Mth.TWO_PI;
        float ring=Math.clamp(state.ring,0,1),graze=Math.clamp(state.graze,0,1),charge=Math.clamp(state.charge,0,1);
        boolean suppress=graze>0||(!state.releasing&&(ring>0||charge>0));
        float lick=state.isBaby||dims.k()<1||suppress?0:Math.clamp(state.lick,0,1);
        float speed=Math.min(1,state.walkAnimationSpeed);
        float browse=suppress||lick>0?0:Math.clamp(state.browse,0,1)*(1-speed);
        float still=(1-speed)*(1-charge);
        // Sample the two authored strides independently. Dividing the entire distance walked
        // by a changing stride rewinds the feet and swaps the pattern mid-step.
        float up=Math.max(charge,Math.clamp((speed-.40F)/.34F,0,1));
        var trot=dims.heavy();
        var cycle=up>=1?trot:dims.plod();
        boolean blend=up>0&&up<1;
        float pos=BabyWalk.pos(state.walkAnimationPos,state.isBaby);
        // A stopped ox can still be attacking. Brace the body but put all four feet down.
        float drive=Gait.settle(speed)*(1-ring*.97F);
        float length=dims.upper()+dims.lower();
        float sink=Gait.sink(cycle,pos,4,length)*drive;
        float lean=Gait.roll(cycle,pos,4)*drive;
        float nose=Gait.pitch(cycle,pos,4,length)*drive;
        float gait=pos/cycle.stride(),fast=pos/trot.stride();
        if(blend) {
            sink=Mth.lerp(up,sink,Gait.sink(trot,pos,4,length)*drive);
            lean=Mth.lerp(up,lean,Gait.roll(trot,pos,4)*drive);
            nose=Mth.lerp(up,nose,Gait.pitch(trot,pos,4,length)*drive);
        }
        // IDLE IS NOT OPTIONAL. A musk ox at rest is a very still animal, so what it has is a slow deep breath through
        // a big chest, an ear, a tail, and a weight shift that is never on the beat -- and the SKIRT, which keeps
        // moving after everything else has stopped, because hair does.
        float breath=MobAnimations.breathe(t,.042F,own);
        // THE CALF GRAZES WITH ITS WHOLE FRONT (gold pass v2 round 2): its neck and head together are shorter than its
        // shoulder is high, so the head-drop alone left the nose a texel and a half off the grass. It dips its forehand
        // and sinks a little on all four, as a real calf does; the legs are solved to the ground and fold to suit.
        float young=dims.k()<1F?graze:0F;

        // ---- THE BODY ----
        // The heave of a heavy animal is READ OFF the feet rather than keyed: with three of the four down at every
        // moment of a plod, the back rises and falls four times a stride by a little, and rolls from side to side by
        // rather more, which is what a ton of animal on short legs actually does.
        body.y=dims.standY()+(.35F*breath-.10F*charge+.20F*ring)*dims.k()+sink*1.0F+young*.30F;
        // Ringing, the whole animal squares up and drops its front; charging, it pitches forward off its hocks. The
        // charge's pitch is kept to a sixth of a radian: a body pitching about its middle carries its feet fore and
        // aft by the whole depth of the leg, and more than this asks them for reach they have not got.
        body.xRot=.055F*breath+nose*.05F+.06F*ring+.07F*charge-.05F*graze+young*.13F;
        body.zRot=lean*.075F+still*.012F*Mth.sin(t*.023F+own*1.7F);
        body.yRot=still*.030F*Mth.sin(t*.019F+own*2.3F)+lean*.025F;
        // The chest swells rather than the whole animal scaling: a leaf part, so nothing cascades.
        body.zScale=1+.012F*breath;
        if(lick>0) {
            body.y=Mth.lerp(lick,body.y,dims.standY()+.30F);
            body.xRot=Mth.lerp(lick,body.xRot,.04F);
            body.zRot*=1-lick;
            body.yRot*=1-lick;
            body.zScale=Mth.lerp(lick,body.zScale,1);
        }
        if(browse>0) {
            body.y=Mth.lerp(browse,body.y,dims.standY());
            body.xRot*=1-browse;
            body.zRot*=1-browse;
            body.yRot*=1-browse;
            body.zScale=Mth.lerp(browse,body.zScale,1);
        }
        tail.xRot+=.10F+.12F*Mth.sin(t*.10F+own)*(1-ring*.6F)+.35F*ring;
        tail.zRot+=.16F*Mth.sin(t*.073F+own*1.4F);

        // ---- THE SKIRT: the thing that makes the animal shaggy ----
        for(int s=0;s<2;s++) for(int i=0;i<SKIRT;i++) {
            float side=s==0?1:-1;
            // Every plane reads the body's own curve a BEAT LATE, and later the further back it hangs: that lag is the
            // whole difference between hair carried by an animal and hair welded to one. The first build drove them
            // off the same tick as the body and the skirt read as a painted flank.
            float late=MobAnimations.lag(t,2.5F+i*3.4F);
            float sway=MobAnimations.breathe(late,.042F,own+s*1.9F);
            // Heavy hair, not cloth: the first walk swung these at a quarter radian and eight planes flapped like a
            // coat on a line. A musk ox's skirt SWAYS; the animal under it is what moves.
            float swing=speed*.15F*strideSine(gait-i*.26F,fast-i*.26F,up,s*.08F);
            float lift=Mth.cos((gait-i*.34F)*Mth.TWO_PI);
            if(blend)lift=Mth.lerp(up,lift,Mth.cos((fast-i*.34F)*Mth.TWO_PI));
            // Under a charge the skirt is thrown back; in the ring it hangs dead, which is what makes a ring read as
            // held rather than as frightened.
            // The skirt hangs by gravity too: most of the body's pitch comes back out of it, which is why a CHARGING
            // ox's hair is thrown back off a pitched barrel instead of being driven through the sand in front of it.
            skirt[s][i].xRot+=swing+still*.018F*sway-charge*.22F-body.xRot*.85F;
            skirt[s][i].zRot+=side*(.05F*sway+speed*.065F*lift)*(1-ring*.7F);
            skirt[s][i].yRot+=side*.02F*Mth.sin(late*.031F+i*1.1F)*(1-ring*.8F);
        }
        // HAIR HANGS BY GRAVITY, so the curtains take most of the body's own pitch back out of themselves rather than
        // swinging with the barrel: a chest curtain welded to a charging animal's pitch goes straight into the ground.
        float bib=Mth.sin(gait*Mth.TWO_PI-1.0F);
        if(blend)bib=Mth.lerp(up,bib,Mth.sin(fast*Mth.TWO_PI-1.0F));
        chestCurtain.xRot+=.10F*breath*.4F+drive*.16F*bib-charge*.18F-body.xRot*.8F;
        chestCurtain.zRot+=.04F*Mth.sin(MobAnimations.lag(t,3F)*.04F+own);
        rumpCurtain.xRot+=-.06F*breath*.4F+drive*.13F*strideSine(gait,fast,up,.25F)-body.xRot*.8F;
        rumpCurtain.zRot+=-.04F*Mth.sin(MobAnimations.lag(t,4.5F)*.035F+own*1.3F);

        // ---- THE NECK, THE HEAD AND THE HORNS ----
        // THE RING IS A HEAD-DROP. Standing, grazing and ringing are three depths of one movement, and the horns come
        // with the head because they are on it.
        float down=graze*GRAZE_HEAD+ring*RING_HEAD+charge*.10F+young*.15F;
        // THE HEAD SWINGS LOW WITH EACH STEP, and on a plodding animal that swing IS the gait seen from a distance --
        // an ox's head is a counterweight and it nods once per beat of the forehand. It is a beat behind the step and
        // it is big: a fifth of a radian, against the reindeer's twentieth, because this animal is carrying its head
        // out in front of a very heavy body and using it to do so. What it does NOT do is ride on the spine, so most
        // of the body's own pitch is taken back out at the neck first.
        neck.xRot=.42F+down*.62F+.035F*breath+Gait.level(body.xRot,.55F)
                +drive*.14F*strideSine(gait,fast,up,.22F)*(1-ring*.9F)*(1-graze*.7F);
        neck.yRot=still*(1-ring)*.10F*Mth.sin(t*.017F+own*1.1F)+ring*.05F*MobAnimations.tremble(t,.32F);
        neck.zRot=still*.03F*Mth.cos(t*.021F+own);
        // RINGING AND CHARGING, THE NECK GOES DOWN AND THE SKULL COMES BACK UP. That is what a horned animal actually
        // does with its head -- the neck drops so the boss leads, and the face stays level so the horns point FORWARD
        // at the thing in front of it rather than at the ground. It is also the only version that keeps the muzzle out
        // of the block the animal is standing in: dropping neck and skull together put the nose two and a half texels
        // under the floor of its own collision box, which the check pass measures and no side view would show.
        head.xRot=.06F+down*.46F-graze*.06F-ring*.52F-charge*.46F+.02F*breath
                // Held nerve: a ringing animal is not still, it trembles. Small and fast on top of a held pose.
                +ring*.035F*MobAnimations.tremble(t,.55F);
        head.yRot=still*(1-ring)*.16F*Mth.sin(t*.0135F+own*2.7F)+ring*.07F*MobAnimations.tremble(t,.41F);
        head.zRot=.03F+still*.05F*Mth.sin(t*.0165F+own*1.9F)-ring*.04F;
        // The muzzle works while it grazes, and blows while it rings.
        muzzle.xRot=.10F+graze*.16F*Mth.sin(t*.42F)+ring*.05F*Mth.sin(t*.22F);
        bodyPose.translation(body.x,body.y,body.z).rotateZYX(body.zRot,body.yRot,body.xRot)
                .scale(body.xScale,body.yScale,body.zScale);
        if(graze>0)grazeContact();
        if(lick>0) {
            // The ox braces its shoulders and lifts its nose between laps. One layer raises
            // the contact surface by two model pixels. See MuskOxSaltPoseTests.
            boolean raised=state.saltLayers==1;
            float lap=.5F+.5F*Mth.cos(t*Mth.TWO_PI/18F+own);
            neck.xRot=Mth.lerp(lick,neck.xRot,raised?.63F:.77F);
            head.xRot=Mth.lerp(lick,head.xRot,raised?-.0735F-.065F*lap:.1818F-.14F*lap);
            neck.yRot*=1-lick;
            neck.zRot*=1-lick;
            head.yRot*=1-lick;
            head.zRot*=1-lick;
            muzzle.xRot=Mth.lerp(lick,muzzle.xRot,.02F);
        }
        if(browse>0) {
            // Pinch a sprig, lift it free with a sideways tug, then work the lip.
            float bite=t*Mth.TWO_PI/30+own;
            float tug=Math.max(0,Mth.sin(bite));
            float chew=Mth.sin(bite*4);
            neck.xRot=Mth.lerp(browse,neck.xRot,(dims.k()<1?.20F:.23F)-.21F*tug);
            head.xRot=Mth.lerp(browse,head.xRot,.09F-.16F*tug);
            neck.yRot=Mth.lerp(browse,neck.yRot,.13F*tug);
            head.yRot=Mth.lerp(browse,head.yRot,-.22F*tug);
            neck.zRot*=1-browse;
            head.zRot=Mth.lerp(browse,head.zRot,.14F*tug);
            muzzle.xRot=Mth.lerp(browse,muzzle.xRot,.06F+chew*.14F);
        }
        boss.xRot=-.12F+charge*.10F;
        boss.zRot=ring*.02F*MobAnimations.tremble(t,.7F);
        for(int s=0;s<2;s++) for(int i=0;i<HORN;i++) {
            // The horn is bone and does not bend, so it moves only as its parent does -- but the link angles are given
            // a breath of their own so the check pass sees a part that moves and a player sees a rack that is not
            // welded stiff. The lower links follow the upper ones a beat late, which is the chain's own point.
            float late=MobAnimations.lag(t,1.6F*i);
            horns[s][i].zRot+=(s==0?1:-1)*.012F*MobAnimations.breathe(late,.042F,own)
                    +charge*.03F*(i+1)*(s==0?1:-1);
        }
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            // An ear, which R334 lists as one of the four things a resting animal must have. They flick on their own
            // clocks, never together.
            ears[s].yRot+=side*.28F*Mth.sin(t*(.09F+s*.021F)+own*(1+s))*(1-ring*.5F);
            ears[s].zRot+=side*(ring*.34F+.10F*Mth.sin(t*(.13F+s*.03F)+own*1.6F+s*2.2F));
        }

        // ---- THE LEGS, SOLVED FROM WHERE THE FEET MUST BE ----
        for(int leg=0;leg<4;leg++) {
            float stand=Gait.toGround(body.y,dims.legX()[leg],dims.hipY(),dims.legZ()[leg],body.xRot,body.zRot,dims.hoof());
            Gait.path(foot,cycle.phase(pos,leg,4),cycle.duty(),cycle.reach()*drive,stand,dims.clear()*drive);
            if(blend) {
                Gait.path(trotFoot,trot.phase(pos,leg,4),trot.duty(),trot.reach()*drive,stand,dims.clear()*drive);
                foot.back=Mth.lerp(up,foot.back,trotFoot.back);
                foot.clearance=Mth.lerp(up,foot.clearance,trotFoot.clearance);
                foot.down=stand-foot.clearance;
            }
            // RINGING, the animal squares up: the fore feet go forward under the shoulders and the hind ones brace
            // back, which is a stance and not a step, and is why the gait had to be scaled away first.
            foot.back+=((leg<2?-.6F:1.4F)+ring*(leg<2?-1.6F:1.8F))*dims.k()
                    -Gait.carriedBack(dims.hipY()+stand+dims.hoof(),dims.legZ()[leg],body.xRot);
            Gait.solve(foot,dims.upper(),dims.lower(),false);
            thighs[leg].xRot+=foot.upper;
            shanks[leg].xRot+=foot.lower;
            hooves[leg].xRot+=foot.ankle-body.xRot-foot.clearance*.12F;
            hooves[leg].zRot-=body.zRot;
            thighs[leg].zRot+=Gait.againstRoll(body.zRot,dims.hipY(),dims.upper()+dims.lower());
            thighs[leg].yRot+=(leg%2==0?1:-1)*(.03F+.05F*foot.clearance/Math.max(.1F,dims.clear()));
            // The weight shift, off the beat and different on every leg: nearly the only thing a standing musk ox
            // does, and without it the animal is furniture.
            float shift=still*.030F*Mth.sin(t*.0125F+own*3.1F+leg*1.9F);
            thighs[leg].xRot+=shift;shanks[leg].xRot-=shift*1.3F;
            plant(leg);
        }
    }
}
