package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.BirdFlock;
import java.util.Set;

/** A two-frame atlas. Front and back share a panel. No edge cubes, shadows or individual entities. */
public final class ButterflyModel extends EntityModel<FlockRenderState> {
    static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"puddling_butterflies"),"main");
    static final int LIMIT=30;
    private final ModelPart[] members=new ModelPart[LIMIT];
    private final float[] offsets=new float[FlockDraw.SIZE];

    ButterflyModel(ModelPart root) {
        super(root);
        for(int i=0;i<LIMIT;i++) members[i]=root.getChild("m"+i);
    }

    static CubeListBuilder sprite(int u,int v) {
        return CubeListBuilder.create().texOffs(u,v).addBox(-4,-4,0,8,8,0,Set.of(Direction.NORTH))
                .texOffs(u-8,v).addBox(-4,-4,0,8,8,0,Set.of(Direction.SOUTH));
    }

    static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        for(int i=0;i<LIMIT;i++) {
            var group=mesh.getRoot().addOrReplaceChild("m"+i,CubeListBuilder.create(),PartPose.ZERO);
            int row=i%3==0?8:0;
            group.addOrReplaceChild("spread",sprite(0,row),PartPose.ZERO);
            group.addOrReplaceChild("folded",sprite(8,row),PartPose.ZERO);
        }
        return LayerDefinition.create(mesh,16,16);
    }

    @Override public void setupAnim(FlockRenderState s) {
        super.setupAnim(s);
        // Flower groups always have six butterflies. They dodge in the air and
        // never form the seated mineral signal, even during an alarm.
        boolean meadow=s.mode==BirdFlock.Mode.ROOST||s.count==BirdFlock.COUNT_MIN;
        for(int i=0;i<LIMIT;i++) {
            var group=members[i];
            group.visible=i<s.count;
            if(!group.visible) continue;
            float phase=FlockDraw.flapPhase(s.seed,i);
            float t=s.ageInTicks;
            float cycle=t*(.068F+.006F*(i%5))+phase;
            // Start all three displays at the same stable point on the patch.
            FlockDraw.place(BirdFlock.Mode.FEED,s.seed,i,0,0,1,0,0,3,s.face,offsets);
            // FlockDraw's world frame maps model +X to east and -Z to south.
            // Preserve the existing mirrored X layout of these sprites.
            float x=-offsets[FlockDraw.X]*.72F,z=offsets[FlockDraw.Z]*.72F;
            float air=wave(s.butterflyFlight,x*s.fx+z*s.fz);
            if(!meadow&&air<1&&s.butterflyEdges!=0) {
                // Draw the landing in along a narrow bank, leaving open sides spread.
                // A fully spread corner reaches sqrt(2)/8. Keep .18 clear of a lip
                // by drawing the affected half from .90 blocks down to .315.
                int dx=x<0?-1:1,dz=z<0?-3:3;
                boolean cutX=(s.butterflyEdges&(1<<(4+dx)))!=0;
                boolean cutZ=(s.butterflyEdges&(1<<(4+dz)))!=0;
                if(!cutX&&!cutZ&&(s.butterflyEdges&(1<<(4+dx+dz)))!=0) {
                    if(Math.abs(x)<Math.abs(z))cutX=true;
                    else cutZ=true;
                }
                float gather=Mth.lerp(air,.35F,1F);
                if(cutX)x*=gather;
                if(cutZ)z*=gather;
            }
            float fast=(float)Math.sin(phase+t*(1.19F+i%4*.07F));
            float beat=meadow?fast:Mth.lerp(air,(float)Math.sin(phase+t*.116F),fast);
            float width=meadow?1.25F:.8F*air;
            float drift=meadow?.72F*air:1.8F*air*(1-air);
            x+=s.fx*drift-width*(float)Math.cos(cycle);
            z+=s.fz*drift+width*(float)Math.sin(cycle);
            float bob=.33F*(float)Math.sin(cycle*1.47F)+.10F*(i%4);
            float rise=meadow?.86F+bob+.48F*air:air*(1.38F+bob);
            boolean open=beat>(meadow?-.12F:Mth.lerp(air,.34F,-.12F));
            group.x=x*16;
            group.z=-z*16;
            group.yRot=meadow?-cycle:phase+air*(float)Math.sin(cycle)*.95F;
            group.xScale=group.yScale=group.zScale=.5F;
            var spread=group.getChild("spread");
            var folded=group.getChild("folded");
            spread.visible=open;
            folded.visible=!open;
            spread.xRot=Mth.HALF_PI+beat*.18F;
            folded.yRot=Mth.HALF_PI;
            folded.zRot=beat*.13F;
            // The folded panel is taller than the spread one. Rest its lowest
            // corner just above the crust and share a single pivot in flight.
            float foot=open?.44F:2*(Mth.cos(folded.zRot)+Math.abs(Mth.sin(folded.zRot)))+.04F;
            group.y=24-16*rise-(meadow?(open?.58F:1.66F):Mth.lerp(air,foot,1.1F));
        }
    }

    private static float wave(float progress,float distance) {
        // The nearest edge rises first. Traversing the same curve backwards
        // lets the far edge touch down first and an interruption reverse in place.
        float delay=Math.clamp(.12F+.085F*distance,0F,.24F);
        float t=Math.clamp((progress-delay)/.76F,0F,1F);
        return t*t*(3-2*t);
    }
}
