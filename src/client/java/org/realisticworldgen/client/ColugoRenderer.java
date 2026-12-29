package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Colugo;

public final class ColugoRenderer extends MobRenderer<Colugo,ColugoRenderer.State,ColugoRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"malayan_colugo");
    private static final Identifier STANDARD=ID.withPath("textures/entity/malayan_colugo.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float hang,fly,reach,feed,phase;
        public boolean landed;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public ColugoRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.18F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public void scale(State state,com.mojang.blaze3d.vertex.PoseStack pose) {
        super.scale(state,pose);
        if(state.isBaby)pose.scale(state.ageScale,state.ageScale,state.ageScale);
    }
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Colugo e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.hang=Mth.lerp(partial,e.hangingO,e.hanging);
        s.fly=Mth.lerp(partial,e.spreadO,e.spread);
        s.reach=Mth.lerp(partial,e.reachO,e.reach);
        s.feed=Mth.lerp(partial,e.feedO,e.feed);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
        s.landed=e.onGround();
    }
    static final class Model extends EntityModel<State> {
        final ModelPart body,head,snout,ear_r,ear_l,web_r,web_l,fold_r,fold_l,rudder,brace_r,brace_l;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            head=body.getChild("head");
            snout=head.getChild("snout");
            ear_r=head.getChild("ear_r");
            ear_l=head.getChild("ear_l");
            web_r=body.getChild("web_r");
            web_l=body.getChild("web_l");
            fold_r=web_r.getChild("fold_r");
            fold_l=web_l.getChild("fold_l");
            rudder=body.getChild("rudder");
            brace_r=body.getChild("brace_r");
            brace_l=body.getChild("brace_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-2,-2,-4.5F,4,4,9,0,0,15.4F,0);
            var head=box(body,"head",26,25,-2.5F,-2,-3.1F,5,4,4,0,0,-0.4F,-4);
            box(head,"snout",44,35,-1,-0.95F,-2.05F,2,2,2,0,0,0.5F,-2.4F);
            box(head,"ear_r",52,35,-1.35F,-1.65F,-0.5F,2,2,1,0,2,-1,-0.05F);
            box(head,"ear_l",58,35,-0.65F,-1.65F,-0.5F,2,2,1,0,-2,-1,-0.05F);
            var web_r=box(body,"web_r",26,0,-0.42F,-0.5F,-5,5,1,11,0,1.7F,0.45F,0);
            var web_l=box(body,"web_l",0,13,-4.58F,-0.5F,-5,5,1,11,0,-1.7F,0.45F,0);
            box(web_r,"fold_r",32,13,-0.15F,-0.5F,-4.4F,4,1,9,0.045F,4.3F,0,0);
            box(web_l,"fold_l",0,25,-3.85F,-0.5F,-4.4F,4,1,9,0.045F,-4.3F,0,0);
            box(body,"rudder",44,25,-2,-0.5F,-0.05F,4,1,5,0.075F,0,0.5F,3.7F);
            box(body,"brace_r",0,35,-0.5F,-1.18F,-1.1F,9,2,2,0,1.5F,0.4F,-3.8F);
            box(body,"brace_l",22,35,-8.5F,-1.18F,-1.1F,9,2,2,0,-1.5F,0.4F,-3.8F);
            return LayerDefinition.create(mesh,64,64);
        }
        private static void angle(ModelPart part,float pitch,float yaw,float roll) {
            part.xRot=-pitch*Mth.DEG_TO_RAD;
            part.yRot=yaw*Mth.DEG_TO_RAD;
            part.zRot=-roll*Mth.DEG_TO_RAD;
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks+s.phase*17;
            float open=s.fly,fold=1-open,bank=Mth.sin(t*.17F);
            float ground=s.landed?1:0,vertical=fold*(1-ground)*(1-s.hang);
            float low=fold*ground;
            angle(body,90*vertical-9*open,0,180*s.hang+open*bank*10);
            body.y=15.4F+6.5F*low+6.25F*s.hang*(1-open);
            float bite=s.feed*vertical;
            float nod=Mth.sin(t*.65F)*bite;
            // Fold the neck slightly as the muzzle turns up, keeping the face below the leaves.
            head.z+=bite*(2-bite);
            angle(head,13+35*vertical+4*Mth.sin(t*.12F)-24*bite+4*nod,16*Mth.sin(.09F*t)*(1-bite),0);
            angle(snout,8+1.8F*Mth.sin(.46F*t)+7*nod,0,0);
            angle(ear_r,-14,0,-34);
            angle(ear_l,-21,0,28);
            angle(web_r,0,0,7+72*vertical+62*low);
            angle(web_l,0,0,-7-72*vertical-62*low);
            angle(fold_r,0,6*open,-17-143*(vertical+low)+bank*4);
            angle(fold_l,0,-6*open,17+143*(vertical+low)+bank*4);
            angle(brace_r,0,10+41*vertical,1-49*vertical-11*low);
            angle(brace_l,0,-10-41*vertical,-1+49*vertical+11*low);
            angle(rudder,-5+19*vertical+8*bank*open,0,0);
            if(s.landed)contact.settle(body);
        }
        private final CanopyRenderer contact=new CanopyRenderer();
    }
}
