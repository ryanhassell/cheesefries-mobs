package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.ModelShapes;
import org.realisticworldgen.client.mob.ModelShapes.Axis;
import org.realisticworldgen.client.mob.ModelShapes.Section;

/** SMALL FAUNA 2.7 (SF2-51, the install of SF2-13): the snail, the picked LOOK A (sf2/look-snail, r2): the closer to vanilla box economy,
 *  FOUR parts.
 *
 *  <pre>
 *   foot     one part, three boxes: a 2 x 2 x 2 head, a 2 x 1 x 4 body and a 1 x 1 x 1 tail. The head is part of the foot
 *   shell    one part, a rounded coil on its side (a 4 x 3 x 6 slab and a 2 x 1 x 4 cap above and below it): the spiral is painted on its side
 *   stalk x2 the long eye stalks, 1 x 3 x 1 boxes, the eye a dark texel painted on the tip and its upper side
 *  </pre>
 *  The two short lower tentacles are painted on the head's front. The glide is the foot breathing along its length with the shell riding
 *  it a beat late; the withdraw squeezes the foot under the shell and drops the shell over it. One geometry for the four kinds: the pond
 *  kinds are the same tiers scaled by {@link SnailPose#SHELL} (the lymnaea a tall spire laid back, the ramshorn a disc on edge); the skin
 *  per kind is {@code textures/entity/snail/<garden_brown|garden_pale|pond_lymnaea|pond_ramshorn>.png} (32 x 16). */
public final class SnailModel extends EntityModel<SnailRenderState> {
    static final float SHELL_Y=23.5F,SHELL_Z=1F,STALK_Y=22F,STALK_Z=-2.3F;
    private final ModelPart foot,shell;
    private final ModelPart[] stalks=new ModelPart[2];

    public SnailModel(ModelPart root) {
        super(root);
        foot=root.getChild("foot");shell=root.getChild("shell");
        stalks[0]=root.getChild("stalk_left");stalks[1]=root.getChild("stalk_right");
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        root.addOrReplaceChild("foot",ModelShapes.run(Axis.Z,-3,
                new Section(12,0,-1,2,2,0,-1F),
                new Section(0,0,3,2,1,0,-.5F),
                new Section(12,4,5,1,1,0,-.5F)),PartPose.offset(0,24,0));
        // r2: a rounded coil set on its side (its axis across the snail), 6 long x 5 tall x 4 wide: a mid slab and a thinner
        // cap above and below it so the side reads as an octagon, the face the spiral is painted on. Not a tower.
        root.addOrReplaceChild("shell",ModelShapes.run(Axis.Y,-5,
                new Section(20,0,-4,2,4),
                new Section(0,7,-1,4,6),
                new Section(20,5,0,2,4)),PartPose.offset(0,SHELL_Y,SHELL_Z));
        root.addOrReplaceChild("stalk_left",CubeListBuilder.create().texOffs(20,10).addBox(-.5F,-3,-.5F,1,3,1),
                PartPose.offsetAndRotation(.5F,STALK_Y,STALK_Z,.4F,0,.3F));
        root.addOrReplaceChild("stalk_right",CubeListBuilder.create().texOffs(24,10).addBox(-.5F,-3,-.5F,1,3,1),
                PartPose.offsetAndRotation(-.5F,STALK_Y,STALK_Z,.34F,0,-.34F));
        return LayerDefinition.create(mesh,32,16);
    }

    @Override public void setupAnim(SnailRenderState st) {
        super.setupAnim(st);
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        float speed=Math.min(1,st.speed),rest=1-speed;
        float body=SnailPose.bodyIn(st.withdrawn),in=SnailPose.stalksIn(st.withdrawn),out=1-body;
        float ph=st.glide*Mth.TWO_PI,breath=Mth.sin(t*.09F+own);
        var sh=SnailPose.SHELL[st.variant];

        // ---- the foot (it carries the head): a pedal wave along its length, a breath at rest ----
        foot.zScale=(1-.42F*body)*(1+.12F*speed*Mth.sin(ph*2)+.02F*breath*rest);
        foot.yScale=(1-.2F*body)*(1-.09F*speed*Mth.sin(ph*2)+.04F*breath*rest);
        foot.xRot=.06F*speed*Mth.sin(ph)+.025F*Mth.sin(t*.05F+own)*rest*out;
        foot.xScale=.88F; // narrower than the shell's bottom cap (2 wide) so their side faces never share a plane
        foot.yRot=.07F*Mth.sin(t*.031F+own*2)*rest*out+.05F*speed*Mth.sin(ph*.5F+own);

        // ---- the shell rides it a beat late; withdrawn it drops over it and tips onto its mouth ----
        shell.xScale=sh[0];shell.yScale=sh[1]*(1+.012F*breath);shell.zScale=sh[2];
        shell.x=.06F*speed*Mth.sin(ph+.9F);
        shell.y=SHELL_Y-.1F*body;
        shell.z=SHELL_Z-.9F*body+.22F*speed*Mth.sin(ph*2-.8F);
        shell.xRot=sh[3]+.40F*body+.06F*speed*Mth.sin(ph-.9F);
        shell.yRot=.05F*speed*Mth.sin(ph*.5F+own+.6F)+.03F*Mth.sin(t*.031F+own*2-.4F)*rest;

        // ---- the eye stalks: never alike, forward and wide when gliding, in first when touched ----
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            var stalk=stalks[s];
            float sway=Mth.sin(t*(.13F+.04F*s)+own+s*2.1F);
            float len=(s==0?1F:.86F)*(1-.9F*in)*(1-SnailPose.flinch(t,own,s));
            stalk.yScale=Math.max(.05F,len);
            stalk.xScale=.65F;stalk.zScale=.65F;
            stalk.visible=in<.95F;
            stalk.x=side*(.5F-.2F*in);
            stalk.y=STALK_Y+1.15F*body;
            stalk.z=STALK_Z+1.7F*body;
            stalk.xRot=(s==0?.4F:.34F)+.16F*sway*out+.25F*speed+.18F*Mth.sin(ph+s*2)*speed;
            stalk.zRot=side*((s==0?.3F:.34F)+.1F*Mth.sin(t*.09F+own*1.7F+s*4.1F)*out+.1F*speed);
            stalk.yRot=side*-.1F*Mth.sin(t*.07F+own+s)*out;
        }

        // ---- upside down under the film: the whole animal turned half about its length ----
        float plane=24-st.surface/2;
        SnailPose.flip(foot,plane,st.inverted);SnailPose.flip(shell,plane,st.inverted);
        SnailPose.flip(stalks[0],plane,st.inverted);SnailPose.flip(stalks[1],plane,st.inverted);
    }
}
