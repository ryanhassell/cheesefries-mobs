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
        boolean meadow=s.mode==BirdFlock.Mode.ROOST;
        boolean flush=s.mode==BirdFlock.Mode.WHEEL;
        for(int i=0;i<LIMIT;i++) {
            var group=members[i];
            group.visible=i<s.count;
            if(!group.visible) continue;
            float phase=FlockDraw.flapPhase(s.seed,i);
            float t=s.ageInTicks;
            float cycle=t*(.068F+.006F*(i%5))+phase;
            float beat=(float)Math.sin(phase+t*(flush||meadow?1.19F+i%4*.07F:.116F));
            // Start all three displays at the same stable point on the patch.
            FlockDraw.place(BirdFlock.Mode.FEED,s.seed,i,0,0,1,0,0,3,s.face,offsets);
            float x=offsets[FlockDraw.X]*.72F,z=offsets[FlockDraw.Z]*.72F;
            float rise=0;
            if(meadow||flush) {
                float width=meadow?1.25F:.8F;
                x+=width*(float)Math.cos(cycle);
                z+=width*(float)Math.sin(cycle);
                rise=(meadow?.86F:1.38F)+.33F*(float)Math.sin(cycle*1.47F)+.10F*(i%4);
            }
            boolean open=beat>(meadow||flush?-.12F:.34F);
            group.x=-x*16;
            group.z=-z*16;
            group.y=24-16*rise-(open?.58F:1.66F);
            group.yRot=meadow||flush?-cycle:phase;
            group.xScale=group.yScale=group.zScale=.5F;
            var spread=group.getChild("spread");
            var folded=group.getChild("folded");
            spread.visible=open;
            folded.visible=!open;
            spread.xRot=Mth.HALF_PI+beat*.18F;
            folded.yRot=Mth.HALF_PI;
            folded.zRot=beat*.13F;
        }
    }
}
