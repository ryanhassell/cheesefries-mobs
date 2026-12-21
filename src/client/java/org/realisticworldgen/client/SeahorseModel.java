package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

/** SMALL FAUNA 2.21 (SF2-56). The seahorse, the picked look D (user, 2026-10-20: "Seahorse D", sf2/look-seahorse-r2, 9c80deb1a), in
 *  the game: the S in nine boxed parts (the look calls them eight: trunk and chest are one), 13 texels (.81 of a block) tall, hitbox .3 x .85. The trunk is pitched forward 11 degrees so the
 *  chest pushes out and the back is ONE convex curve from the coronet to the tail root; the neck arches back against that pitch and
 *  the head nods to a world pitch of 30 degrees, so the snout (a 2-long tube after a 2-deep skull) points down and forward. The
 *  dorsal is a thin pale plane hugging the back. The tail is a chain of four (hang, sweep forward, rise, curl in) joined with half a
 *  texel of overlap, and the HOLD bends links 3 and 4 round the plant. The eye is painted on the skull (one dark texel with a pale
 *  one beside it), never a part.
 *
 *  <p>Eight parts: body (trunk + chest), neck, head (skull + snout), coronet, dorsal, tail_1 to tail_4. UV sheet 32 x 32, six skins
 *  (YELLOW, BROWN, ORANGE, each NORMAL and BRIGHT) on ONE layout: {@code textures/entity/seahorse/<variant>[_bright].png}.
 *
 *  <p>The HOLD: the seahorse is pinned on the plant's x/z, so the whole body is carried {@link #BLADE_X} and {@link #BLADE_Z} so that
 *  the curl of the tail closes on the plant's centre; it then leans and sways with {@code sway} (the plant's phase). The studio adds
 *  a stem of its own ({@code studio_blade}, {@link #addStudioBlade}); the game has none, and the texels at 28,0 of the skins (the
 *  stem's) are the studio's only. */
public final class SeahorseModel extends EntityModel<SeahorseRenderState> {
    private static final float W=Mth.TWO_PI/90F;
    /** Where the plant's centre is, from the body's own origin, model units (the curl of the held tail closes on it). */
    public static final float BLADE_X=-.2F,BLADE_Z=1.8F;
    private final ModelPart body,neck,head,coronet,dorsal,tail1,tail2,tail3,tail4,blade;

    public SeahorseModel(ModelPart root) {
        super(root,RenderTypes::entityCutout);
        body=root.getChild("body");neck=body.getChild("neck");head=neck.getChild("head");coronet=head.getChild("coronet");
        dorsal=body.getChild("dorsal");tail1=body.getChild("tail_1");tail2=tail1.getChild("tail_2");
        tail3=tail2.getChild("tail_3");tail4=tail3.getChild("tail_4");
        blade=root.hasChild("studio_blade")?root.getChild("studio_blade"):null;
    }

    /** The mesh of the real seahorse (the studio adds its stem to a copy). */
    public static MeshDefinition mesh() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // trunk 2x5x2 with the chest swelling one forward over its middle three rows; the whole body leans 11 degrees forward
        var body=root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-1,-2.5F,-1,2,5,2)
                .texOffs(8,0).addBox(-1,-1.5F,-2,2,3,2),PartPose.offsetAndRotation(0,16.2F,0,.2F,0,0));
        // the neck arches back against the lean; the head nods to 30 degrees world
        var neck=body.addOrReplaceChild("neck",CubeListBuilder.create().texOffs(16,0).addBox(-1,-2,-1,2,2,2,new CubeDeformation(.03F)),
                PartPose.offsetAndRotation(0,-2F,.4F,-.2F,0,0));
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create().texOffs(0,8).addBox(-1,-1,-2,2,2,2,new CubeDeformation(.06F))
                .texOffs(10,8).addBox(-.5F,0,-4,1,1,2),PartPose.offsetAndRotation(0,-2,0,.52F,0,0));
        head.addOrReplaceChild("coronet",CubeListBuilder.create().texOffs(18,8).addBox(-.5F,-1,-2,1,1,2),
                PartPose.offsetAndRotation(0,-1,.5F,.12F,0,0));
        // a thin pale plane low on the back, angled back and down so it hugs the outline
        body.addOrReplaceChild("dorsal",CubeListBuilder.create().texOffs(24,0).addBox(0,0,0,0,3,1),PartPose.offsetAndRotation(0,-.2F,1,-.2F,0,0));
        // the tail: down (3), forward-down (2), forward-up (2), the tip curling in (1); each pivot half a texel inside the last link
        var t1=body.addOrReplaceChild("tail_1",CubeListBuilder.create().texOffs(0,14).addBox(-.5F,0,-.5F,1,3,1),
                PartPose.offsetAndRotation(0,2.3F,.5F,.1F,0,0));
        var t2=t1.addOrReplaceChild("tail_2",CubeListBuilder.create().texOffs(6,14).addBox(-.5F,0,-.5F,1,2,1,new CubeDeformation(.03F)),
                PartPose.offsetAndRotation(0,2.6F,0,-.75F,0,0));
        var t3=t2.addOrReplaceChild("tail_3",CubeListBuilder.create().texOffs(10,14).addBox(-.5F,0,-.5F,1,2,1,new CubeDeformation(.06F)),
                PartPose.offsetAndRotation(0,1.6F,0,-.85F,0,0));
        t3.addOrReplaceChild("tail_4",CubeListBuilder.create().texOffs(14,14).addBox(-.5F,0,-.5F,1,1,1,new CubeDeformation(.03F)),
                PartPose.offsetAndRotation(0,1.6F,0,-.85F,0,0));
        return mesh;
    }

    public static LayerDefinition createBodyLayer() {return LayerDefinition.create(mesh(),32,32);}

    /** The studio's seagrass stem (the texels are laid at 28,0 of every skin), standing on the plant's centre. Studio only. */
    public static void addStudioBlade(MeshDefinition mesh) {
        mesh.getRoot().addOrReplaceChild("studio_blade",CubeListBuilder.create().texOffs(28,0).addBox(-.5F,-14,-.5F,1,14,1),PartPose.offset(0,24,0));
    }

    @Override public void setupAnim(SeahorseRenderState s) {
        super.setupAnim(s);
        float t=s.ageInTicks,ind=s.individual*Mth.TWO_PI,hold=s.hold,swim=s.swim,calm=1-hold;
        float sway=s.sway*hold;
        if(blade!=null) {
            blade.visible=hold>0;
            blade.xRot=sway;blade.zRot=.05F*Mth.sin(t*W*2+ind)*hold;
        }
        // the tail curls on the plant's centre, so the held body is carried to it
        body.x-=BLADE_X*hold;body.z-=BLADE_Z*hold;
        body.y+=calm*.3F*Mth.sin(t*W+ind)-swim*.3F;
        body.xRot+=.05F*calm*Mth.sin(t*W+ind+.4F)+swim*.16F+hold*.12F+sway*.9F;
        body.z-=2.7F*Mth.sin(sway);
        body.yRot+=.14F*Mth.sin(t*W*2+ind+1F)*(.35F+swim)+s.greet*.6F*Mth.sin(t*W*2+ind)+hold*.5F;
        body.zRot+=.05F*Mth.sin(t*W+ind*1.7F)+hold*.05F*Mth.sin(t*W*2+ind+.9F);
        neck.xRot+=.05F*Mth.sin(t*W*3+ind)-hold*.06F+s.snick*.2F;
        head.xRot+=-.07F*Mth.sin(t*W*2+ind+.5F)-s.snick*.7F+s.greet*.3F*Mth.sin(t*W*2+ind+1.2F);
        head.yRot+=.12F*Mth.sin(t*W+ind+2F)*calm;
        // Keep the tail fixed on the blade. The neck leads the snout
        // through the existing six-tick click and releases with it.
        if(s.isInWater&&!s.bright&&s.greet==0&&s.snickTurn!=0) {
            float angle=s.snickTurn*s.snick*hold;
            neck.yRot-=angle*.38F;
            head.yRot-=angle*.62F;
        }
        coronet.xRot+=-s.snick*.3F+.1F*Mth.sin(t*W*2+ind+2.2F);
        dorsal.yRot+=s.fin*.55F*Mth.sin(t*W*9+ind);
        dorsal.xRot+=s.fin*.12F*Mth.sin(t*W*9+ind+1.2F);
        // the tail is a chain of four, each link a beat behind the one before; swimming loosens it a little. HOLDING lays link 2
        // forward and bends links 3 and 4 round the plant (zRot is the horizontal bend once link 2 lies forward): a U closing on the stem
        tail1.xRot+=calm*.08F*Mth.sin(t*W*2+ind-.8F)-swim*.1F-hold*.1F;
        tail2.xRot+=calm*.12F*Mth.sin(t*W*2+ind-1.4F)+swim*.1F-hold*.45F;
        tail3.xRot+=calm*.18F*Mth.sin(t*W*2+ind-2F)+swim*.1F+hold*.55F;
        tail4.xRot+=calm*.24F*Mth.sin(t*W*2+ind-2.6F)+swim*.1F+hold*.85F;
        tail3.zRot+=hold*(1.3F+.1F*Mth.sin(t*W*2+ind));
        tail4.zRot+=hold*(1.4F+.1F*Mth.sin(t*W*2+ind-.6F));
    }
}
