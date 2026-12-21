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
import org.realisticworldgen.fabric.fauna.StarMole;

public final class StarMoleRenderer extends MobRenderer<StarMole,StarMoleRenderer.State,StarMoleRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"star_nosed_mole");
    private static final Identifier STANDARD=ID.withPath("textures/entity/star_nosed_mole.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,feel,dig,pull;
        public boolean grounded,chew;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public StarMoleRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.13F);
        addLayer(new HeldMeat.Layer<>(this,m->new ModelPart[]{m.body,m.head,m.muzzle},
                new HeldMeat.Mouth(0,1.89F,-1.89F,.49F,HeldMeat::otterTurn)));
    }
    @Override public void scale(State state,com.mojang.blaze3d.vertex.PoseStack pose) {
        super.scale(state,pose);
        pose.scale(.5F,.5F,.5F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(StarMole e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.feel=Mth.lerp(partial,e.feelO,e.feel);
        s.dig=Mth.lerp(partial,e.digO,e.dig);
        s.pull=Mth.lerp(partial,e.pullO,e.pull);
        s.chew=e.action()==StarMole.FEED;
        net.minecraft.client.renderer.item.ItemStackRenderState worm=null;
        if(s.chew) {
            worm=new net.minecraft.client.renderer.item.ItemStackRenderState();
            net.minecraft.client.Minecraft.getInstance().getItemModelResolver().updateForLiving(worm,
                    org.realisticworldgen.fabric.fauna.Earthworm.picked(),net.minecraft.world.item.ItemDisplayContext.NONE,e);
        }
        ((net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState)s).setData(HeldMeat.KEY,worm);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,head,muzzle,star,scoop_r,scoop_l,hind_r,hind_l,tail,end;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            head=body.getChild("head");
            muzzle=head.getChild("muzzle");
            star=muzzle.getChild("star");
            scoop_r=body.getChild("scoop_r");
            scoop_l=body.getChild("scoop_l");
            hind_r=body.getChild("hind_r");
            hind_l=body.getChild("hind_l");
            tail=body.getChild("tail");
            end=tail.getChild("end");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-3,-2.5F,-4.5F,6,5,9,0,0,20.58F,0);
            var head=box(body,"head",0,14,-2.5F,-1.91F,-3.37F,5,4,4,0,0,-0.06F,-3.91F);
            var muzzle=box(head,"muzzle",0,40,-1.5F,-1,-2.26F,3,2,3,0,0,0.25F,-2.85F);
            var star=box(muzzle,"star",0,28,-2.5F,-1.5F,-0.84F,5,3,1,0,0,0,-2.06F);
            box(star,"ray1",0,46,-1.61F,-2.5F,-0.84F,1,5,1,0.176F,0,0,0);
            box(star,"ray2",4,46,0.61F,-2.5F,-0.84F,1,5,1,0.176F,0,0,0);
            box(body,"scoop_r",0,22,-0.4F,-1.09F,-3.03F,3,2,4,0,2.35F,0.56F,-2.89F);
            box(body,"scoop_l",14,22,-2.6F,-1.09F,-3.03F,3,2,4,0,-2.35F,0.56F,-2.89F);
            box(body,"hind_r",12,28,-0.5F,-0.42F,-1.06F,2,2,4,0,2.18F,1.26F,3.21F);
            box(body,"hind_l",0,34,-1.5F,-0.42F,-1.06F,2,2,4,0,-2.18F,1.26F,3.21F);
            var tail=box(body,"tail",18,14,-1,-1,-0.42F,2,2,5,0,0,0.53F,3.83F);
            box(tail,"end",12,34,-0.5F,-0.5F,-0.56F,1,1,5,0.095F,0,0,4.14F);
            return LayerDefinition.create(mesh,32,64);
        }
        private static void angle(ModelPart part,float pitch,float yaw,float roll) {
            part.xRot=-pitch*Mth.DEG_TO_RAD;
            part.yRot=yaw*Mth.DEG_TO_RAD;
            part.zRot=-roll*Mth.DEG_TO_RAD;
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks+s.phase*9;
            float speed=Math.min(1,s.walkAnimationSpeed*1.7F);
            float feel=s.feel,dig=s.dig;
            float walk=Mth.sin(1.19F*s.walkAnimationPos)*speed;
            float stroke=Mth.sin(.72F*s.ageInTicks)*dig;
            float twitch=Mth.sin(1.32F*t);
            float sweep=Mth.sin(.47F*t);
            angle(body,0,0,2*walk);
            angle(head,-4-4*feel+11*dig+(s.chew?13:0),
                    Math.clamp(s.yRot,-26,26)*(1-feel)+11*feel*sweep,-3*stroke);
            angle(muzzle,6+3*feel+2*twitch,4*twitch,0);
            angle(star,12*feel,4*twitch,4+(3+13*feel)*twitch);
            angle(scoop_r,-18+19*walk+37*stroke,-17+22*stroke-23*dig,-21+4*stroke);
            angle(scoop_l,-18-19*walk-37*stroke,17+22*stroke+23*dig,21-4*stroke);
            if(s.grounded&&s.pull>0&&!s.chew) {
                // Close both palms around a surfaced worm while the star feels the ground.
                float close=s.pull*Mth.DEG_TO_RAD;
                head.xRot+=.5F*close;
                muzzle.xRot+=1.1F*close;
                star.zRot+=6*close*twitch;
                scoop_r.xRot+=5*close;
                scoop_l.xRot+=5*close;
                scoop_r.yRot+=40*close;
                scoop_l.yRot-=40*close;
                scoop_r.z-=.8F*s.pull;
                scoop_l.z-=.8F*s.pull;
            }
            angle(hind_r,10-21*walk,-18-7*dig,-16);
            angle(hind_l,10+21*walk,18+7*dig,16);
            angle(tail,11-4*dig,-9+17*walk+12*Mth.sin(.13F*t),0);
            angle(end,2-6*dig,-17+19*Mth.sin(.13F*t-.76F),0);
            if(s.grounded)contact.settle(body);
        }
    }
}
