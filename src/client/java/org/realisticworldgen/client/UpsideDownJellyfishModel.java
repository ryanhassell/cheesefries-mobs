package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

/** R212. Cassiopea, the upside-down jellyfish, lying bell-down, at vanilla's level of detail: a small square core with a low
 *  mound on it, eight hinged pieces of margin round the core (four square to it, four across its corners), and the oral arms
 *  as three crossed flat planes rising from the mound in two hinged lengths, their frills painted in the texture rather than
 *  built.
 *
 *  Nothing here is still. The bell pulses at each individual's own rate: the margin sweeps up fast and falls open slowly, the
 *  core squashing and stretching under it, and the animal lifting a little on the stroke. The arms ride that pulse a beat
 *  later, flexing and drawing in, and wave on their own besides -- each arm out of step with its neighbours, each upper length
 *  trailing its lower one, so the rosette ripples rather than swings as one piece. Lifted off the bed it pulses harder and
 *  rocks as it drifts. */
public final class UpsideDownJellyfishModel extends EntityModel<UpsideDownJellyfishRenderState> {
    static final int FLAPS=4,CORNERS=4,ARMS=3;
    /** A fixed irregular sequence, -1 to 1, that puts every margin piece and arm on its own beat. */
    static final float[] VARY={.7F,-.45F,.95F,-.85F,.2F,-.1F,-.65F,.5F};
    private final ModelPart bell,mound;
    private final ModelPart[] flaps=new ModelPart[FLAPS],corners=new ModelPart[CORNERS];
    private final ModelPart[] arms=new ModelPart[ARMS],tips=new ModelPart[ARMS];

    public UpsideDownJellyfishModel(ModelPart root) {
        super(root,RenderTypes::entityTranslucent);
        bell=root.getChild("bell");
        for(int i=0;i<FLAPS;i++) flaps[i]=bell.getChild("flap"+i);
        for(int i=0;i<CORNERS;i++) corners[i]=bell.getChild("corner"+i);
        mound=bell.getChild("mound");
        for(int i=0;i<ARMS;i++) {arms[i]=mound.getChild("arm"+i);tips[i]=arms[i].getChild("tip");}
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var bell=root.addOrReplaceChild("bell",CubeListBuilder.create().texOffs(0,0).addBox(-2,-1,-2,4,1,4),PartPose.offset(0,24,0));
        var mound=bell.addOrReplaceChild("mound",CubeListBuilder.create().texOffs(16,0).addBox(-1.5F,-1,-1.5F,3,1,3),PartPose.offset(0,-1,0));
        // The margin: four pieces hinged on the core's sides and four on its corners, which lie a hair lower so that where a
        // corner passes under its neighbour the two never fight for the same plane.
        var flap=CubeListBuilder.create().texOffs(0,6).addBox(-2,-1,0,4,1,2);
        var corner=CubeListBuilder.create().texOffs(12,6).addBox(-1,-1,0,2,1,2);
        for(int i=0;i<FLAPS;i++) {
            float a=i*Mth.HALF_PI;
            bell.addOrReplaceChild("flap"+i,flap,PartPose.offsetAndRotation(Mth.sin(a)*2,0,Mth.cos(a)*2,0,a,0));
        }
        for(int i=0;i<CORNERS;i++) {
            float a=(i+.5F)*Mth.HALF_PI;
            bell.addOrReplaceChild("corner"+i,corner,PartPose.offsetAndRotation(Mth.sin(a)*2.6F,.1F,Mth.cos(a)*2.6F,0,a,0));
        }
        // Three planes through the mound's middle, sixty degrees apart, each in two hinged lengths; a plane is a box of no
        // depth, drawn both sides.
        var lower=CubeListBuilder.create().texOffs(0,10).addBox(-4,-2,0,8,2,0);
        var upper=CubeListBuilder.create().texOffs(0,13).addBox(-4,-2,0,8,2,0);
        for(int i=0;i<ARMS;i++) {
            var arm=mound.addOrReplaceChild("arm"+i,lower,PartPose.offsetAndRotation(0,-1,0,0,i*Mth.PI/ARMS+.3F,0));
            arm.addOrReplaceChild("tip",upper,PartPose.offset(0,-2,0));
        }
        return LayerDefinition.create(mesh,32,32);
    }

    /** The bell's contraction at a point of the pulse, 0 open to 1 closed: a quick sweep closed over the first quarter of the
     *  cycle, then falling open over the rest, as a jellyfish's stroke and recovery go. */
    static float closing(float pulse) {
        float p=pulse-Mth.floor(pulse);
        return p<.25F?Mth.sin(p/.25F*Mth.HALF_PI):Mth.cos((p-.25F)/.75F*Mth.HALF_PI);
    }

    @Override public void setupAnim(UpsideDownJellyfishRenderState state) {
        super.setupAnim(state);
        float flight=state.flight;
        float rest=state.rest*(1-flight);
        // In darkness the bell spreads over the bed and the rim stays slightly cupped.
        float stroke=1-.38F*rest,breadth=1+.16F*rest,rim=.23F*rest;
        float c=closing(state.pulse)*stroke,lag=closing(state.pulse-.06F)*stroke;
        // The bell: margin up, core squat and wide, the animal riding up on the stroke and rocking when it is off the bed.
        float sweep=rim+(.7F+.5F*flight)*c;
        for(int i=0;i<FLAPS;i++) flaps[i].xRot+=sweep*(1+.12F*VARY[i]);
        for(int i=0;i<CORNERS;i++) corners[i].xRot+=(rim+lag*(.78F+.5F*flight))*(1+.12F*VARY[i+4]);
        bell.xScale=bell.zScale=(1-(.1F+.05F*flight)*c)*breadth;
        bell.yScale=(1+(.2F+.12F*flight)*c)*(1-.34F*rest);
        bell.y-=(.55F+1.7F*flight)*c*(1-.65F*rest);
        float drift=state.ageInTicks*.05F+state.individual*Mth.TWO_PI;
        bell.zRot+=(.03F+.09F*flight)*stroke*Mth.sin(drift);
        bell.xRot+=(.02F+.07F*flight)*stroke*Mth.cos(drift*.77F);
        // A corner hangs .1 units below the core. Account for the
        // low edge of the rocking margin as the bell opens on the bed.
        float tilt=(float)Math.hypot(Mth.sin(bell.xRot),Mth.sin(bell.zRot));
        bell.y=Math.min(bell.y,24F-.1F*bell.yScale-4.72F*tilt*breadth);
        // The arms: the pulse reaches them a beat late, and under it each waves at its own pace, its upper length trailing.
        float flex=closing(state.pulse-.16F),draw=closing(state.pulse-.26F);
        // Let the rosette settle towards the mound. Keep each tip on
        // its own hinge so its curl follows the lower arm through the beat.
        mound.yScale=1-.54F*rest;
        for(int i=0;i<ARMS;i++) {
            float wave=state.ageInTicks*(.06F+.05F*flight)+i*2.1F+state.individual*Mth.TWO_PI;
            float amount=1+.45F*flight-.52F*rest;
            arms[i].zRot+=amount*(.17F*Mth.sin(wave)+.06F*Mth.sin(wave*1.7F+VARY[i]));
            arms[i].xRot+=amount*(.11F*Mth.sin(wave*.8F+1.1F))+.24F*flex;
            arms[i].yRot+=amount*.13F*Mth.sin(wave*.6F+VARY[(i+2)%VARY.length]);
            arms[i].yScale=(1+.12F*flex)*(1-.24F*rest);
            tips[i].zRot+=amount*(.23F*Mth.sin(wave-.9F)+.08F*Mth.sin(wave*1.9F));
            tips[i].xRot+=amount*(.14F*Mth.sin(wave*.8F+.2F))+.34F*draw+rest*(.62F+.10F*draw);
            tips[i].yRot+=amount*.16F*Mth.sin(wave*.6F-.7F);
            tips[i].yScale=1+.16F*draw;
        }
    }
}
