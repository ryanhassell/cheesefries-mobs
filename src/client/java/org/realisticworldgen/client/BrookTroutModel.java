package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;

/** SMALL FAUNA 2.6 (SF-25). The picked look A of the brook trout (a char of cold, clean streams): SEVEN PARTS built to the
 *  vanilla salmon's idea, a body in a FRONT and a BACK half so a wave runs down the fish, everything else a plane.
 *
 *  <pre>
 *   front      3 x 4 x 4 box, the pivot of the fish
 *   head       2 x 3 x 3 box on the front of it (the snout)
 *   dorsal     one plane, tallest at its front
 *   pectoral   ONE plane across the belly: its two ends are the two fins; it fans in the hold and the leap, is furled swimming
 *   back       2 x 3 x 4 box hinged on the front half (the wave, and the arch of a leap)
 *   caudal     one plane, 4 tall, hinged on the back half
 *   anal       one plane under the back half, orange with the black edge
 *  </pre>
 *
 *  Fourteen texels long. The animal's actions (hold, dart, leap, rise) are poses blended on the swim; the amplitudes of the wave
 *  grow from the hold (a slow small beat, the head nearly still) through the cruise to the dart (hard beats with the fins pinned),
 *  and the dart opens with a C-bend. One texel is one model unit, 32 by 16. */
public final class BrookTroutModel extends EntityModel<BrookTroutRenderState> {
    private final ModelPart front,head,back,caudal,dorsal,anal,pectoral;

    public BrookTroutModel(ModelPart root) {
        super(root);
        front=root.getChild("front");head=front.getChild("head");dorsal=front.getChild("dorsal");
        pectoral=front.getChild("pectoral");back=front.getChild("back");
        caudal=back.getChild("caudal");anal=back.getChild("anal");
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // The front half is the pivot of the fish; every other part hangs off it or off the back half.
        var front=root.addOrReplaceChild("front",CubeListBuilder.create().texOffs(0,0).addBox(-1.5F,-2,-2,3,4,4),PartPose.offset(0,20.5F,-2));
        front.addOrReplaceChild("head",CubeListBuilder.create().texOffs(14,0).addBox(-1,-1.5F,-3,2,3,3),PartPose.offset(0,0,-2));
        front.addOrReplaceChild("dorsal",CubeListBuilder.create().texOffs(12,8).addBox(0,-2,0,0,2,3),PartPose.offset(0,-1,1));
        front.addOrReplaceChild("pectoral",CubeListBuilder.create().texOffs(12,8).addBox(-3,0,0,6,0,3),PartPose.offset(0,1.5F,-1));
        var back=front.addOrReplaceChild("back",CubeListBuilder.create().texOffs(0,8).addBox(-1,-1.5F,0,2,3,4),PartPose.offset(0,0,2));
        back.addOrReplaceChild("caudal",CubeListBuilder.create().texOffs(24,0).addBox(0,-2,0,0,4,3),PartPose.offset(0,0,4));
        back.addOrReplaceChild("anal",CubeListBuilder.create().texOffs(18,8).addBox(0,0,0,0,2,3),PartPose.offset(0,.25F,.5F));
        return LayerDefinition.create(mesh,32,16);
    }

    /** Wave amplitudes (front, back, caudal, dorsal) of a held station, a cruise and a dart. */
    static final float[] HOLD={.035F,.12F,.26F,.07F},CRUISE={.07F,.22F,.42F,.10F},DART={.14F,.34F,.60F,.12F};
    static float amp(int i,float swim,float hit) {return Mth.lerp(hit,Mth.lerp(swim,HOLD[i],CRUISE[i]),DART[i]);}

    @Override public void setupAnim(BrookTroutRenderState s) {
        super.setupAnim(s);
        float t=s.ageInTicks,own=s.individual*Mth.TWO_PI;
        float sw=Math.clamp(Math.max(s.swim,s.flee),0,1);
        float hit=Math.clamp(Math.max(s.dart,s.flee*.7F),0,1);
        float b=s.beat+own;
        float side=s.individual<.5F?1F:-1F,c=Math.clamp(s.dartRise,0,1)*side;
        float leap=Math.clamp(s.leap,0,1),rise=Math.clamp(s.rise,0,1),hold=Math.clamp(s.hold,0,1);
        // how far the pectoral plane is spread: furled swimming, fanned holding and in a leap, half open rising
        float spread=Mth.lerp(hold,.2F,.55F+.2F*Mth.sin(t*.1F+own));
        spread=Mth.lerp(rise,spread,.7F);
        spread=Mth.lerp(leap,spread,.9F);
        float gulp=Math.max(0,Mth.sin(t*.35F+own));

        // nose up is a negative pitch: up on the way out of a leap, down on the way back in, tipped to the surface rising
        float tip=Math.clamp(s.climb*3.5F,-.9F,.9F);
        front.xRot=-.04F*hold-.42F*rise-tip*leap;
        // Out of the water the whole fish rides above its box (the entity is in the air); lifted by what the tipped nose or tail would
        // otherwise sink under the floor of it, and by the arch, so a leap never puts a texel through the bed.
        front.y+=.25F*Mth.sin(t*.08F+own)*hold-.5F*rise-leap*(2.5F+3.5F*Math.abs(Mth.sin(tip)));
        front.yRot=amp(0,sw,hit)*Mth.sin(b)+.16F*c;
        back.yRot=amp(1,sw,hit)*Mth.sin(b-1F)+.42F*c;
        back.xRot=.42F*leap+.10F*rise;
        caudal.yRot=amp(2,sw,hit)*Mth.sin(b-2F)+.5F*c;
        caudal.xRot=(.04F+.16F*leap)*Mth.sin(b);
        dorsal.yRot=amp(3,sw,hit)*Mth.sin(b-1F);
        dorsal.xRot=-.08F*spread;
        anal.yRot=-dorsal.yRot*.8F;
        head.yRot=-front.yRot*.6F;
        head.xRot=-.18F*rise*gulp;
        pectoral.xScale=.4F+.4F*spread;
        pectoral.xRot=.35F-.5F*spread;
        pectoral.yRot=.12F*Mth.sin(t*.2F+own);
    }
}
