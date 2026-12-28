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
import org.realisticworldgen.fabric.fauna.Pika;

public final class PikaRenderer extends MobRenderer<Pika,PikaRenderer.State,PikaRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"american_pika");
    private static final Identifier STANDARD=ID.withPath("textures/entity/american_pika.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    private static final Identifier SPECIAL=ID.withPath("textures/entity/american_pika_black.png");
    public static final class State extends LivingEntityRenderState {
        final CompanionMotion companion=new CompanionMotion();
        public float phase,nibble,sort;
        public boolean grounded,special;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public PikaRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.14F);
        addLayer(new HeldMeat.Layer<>(this,m->new ModelPart[]{m.body,m.head},
                new HeldMeat.Mouth(0,1.07F,-2.93F,.32F,HeldMeat::otterTurn)));
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return state.special?SPECIAL:STANDARD;}
    @Override public boolean shouldRender(Pika entity,net.minecraft.client.renderer.culling.Frustum frustum,
                                          double x,double y,double z,float partial) {
        return !CompanionMotion.hidden(entity)&&super.shouldRender(entity,frustum,x,y,z,partial);
    }
    @Override protected float getShadowRadius(State state) {
        return state.companion.carried?0:super.getShadowRadius(state);
    }
    @Override public void extractRenderState(Pika e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.companion.readSeat(e,s,partial);
        s.nibble=Mth.lerp(partial,e.nibbleO,e.nibble);
        s.sort=e.sprig().isAir()?Mth.lerp(partial,e.sortO,e.sort):0;
        s.special=e.black();
        net.minecraft.client.renderer.item.ItemStackRenderState plant=null;
        if(!e.sprig().isAir()) {
            plant=new net.minecraft.client.renderer.item.ItemStackRenderState();
            net.minecraft.client.Minecraft.getInstance().getItemModelResolver().updateForLiving(plant,
                    e.sprig().getBlock().asItem().getDefaultInstance(),net.minecraft.world.item.ItemDisplayContext.NONE,e);
        }
        ((net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState)s).setData(HeldMeat.KEY,plant);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
        if(s.companion.carried) {
            s.grounded=true;
            s.scale*=.82F;
            s.nibble=s.sort=0;
        }
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,head,ear_r,ear_l,fore_r,fore_l,hind_r,hind_l;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            head=body.getChild("head");
            ear_r=head.getChild("ear_r");
            ear_l=head.getChild("ear_l");
            fore_r=body.getChild("fore_r");
            fore_l=body.getChild("fore_l");
            hind_r=body.getChild("hind_r");
            hind_l=body.getChild("hind_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-2.5F,-2.5F,-3,5,5,6,0,0,20.62F,0);
            var head=box(body,"head",0,11,-2,-1.93F,-2.76F,4,4,4,0,0,-0.89F,-2.31F);
            box(head,"ear_r",22,19,-0.29F,-1.58F,-0.9F,1,2,2,0.1F,1.78F,-1.34F,-0.1F);
            box(head,"ear_l",0,25,-0.71F,-1.58F,-0.9F,1,2,2,0.1F,-1.78F,-1.34F,-0.1F);
            box(body,"fore_r",10,19,-0.5F,-0.65F,-1.34F,1,3,2,0,1.27F,1.17F,-1.95F);
            box(body,"fore_l",16,19,-0.5F,-0.65F,-1.34F,1,3,2,0,-1.27F,1.17F,-1.95F);
            box(body,"hind_r",16,11,-0.808F,-1.11F,-2.06F,2,3,3,0.037F,1.48F,1.25F,1.85F);
            box(body,"hind_l",0,19,-1.192F,-1.11F,-2.06F,2,3,3,0.037F,-1.48F,1.25F,1.85F);
            return LayerDefinition.create(mesh,32,32);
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
            float clip=s.nibble,step=Mth.sin(1.31F*s.walkAnimationPos)*speed*(1-clip);
            float bound=s.grounded?Math.max(0,step):1;
            float blink=Mth.sin(t*.94F)*Math.max(0,Mth.sin(.173F*t)-.68F);
            angle(body,6-clip+7*bound,0,step*1.9F);
            angle(head,-9-30*clip-6*bound-.55F*s.xRot*(1-clip)+3*clip*Mth.sin(.89F*t),
                    Math.clamp(s.yRot,-31,31)*(1-clip)-4*clip,0);
            angle(ear_r,-13-17*clip-36*blink,-6+7*clip,-19-4*clip);
            angle(ear_l,-13+21*blink,6,19+18*blink);
            angle(fore_r,-6+21*step+23*bound,0,3*clip);
            angle(fore_l,-6+11*step+16*bound,0,-3*clip);
            angle(hind_r,-6-17*step-28*bound,0,0);
            angle(hind_l,-6-16*step-21*bound,0,0);
            // Nose through the hay, then lift the head and cock an ear before the next pass.
            if(s.grounded&&s.sort>0&&clip==0) {
                float weight=s.sort*s.sort*(3-2*s.sort)*(1-speed);
                float beat=t*.25F;
                float dip=.5F+.5F*Mth.cos(beat);
                float sweep=Mth.sin(beat*.5F+.7F);
                head.y+=.96F*dip*weight;
                head.xRot=Mth.lerp(weight,head.xRot,(-12+54*dip)*Mth.DEG_TO_RAD);
                head.yRot=Mth.lerp(weight,head.yRot,.29F*sweep);
                head.zRot=.085F*sweep*weight;
                ear_r.xRot+=weight*(.32F*dip-.19F);
                ear_l.zRot+=weight*.25F*(1-dip);
            }
            if(s.grounded) {
                companion(s.companion,t);
                contact.settle(body);
            }
        }

        private void companion(CompanionMotion pet,float t) {
            float meal=pet.meal(),rest=pet.rest*(1-meal),hold=meal+rest;
            if(hold<=0)return;
            // Rise on the hind feet, cup a sprig, take three quick bites and perk up one ear.
            float bite=meal*(pet.beat(.27F,.09F)+pet.beat(.43F,.07F)+pet.beat(.59F,.08F));
            float perk=meal*pet.beat(.79F,.17F);
            body.xRot=body.xRot*(1-hold)-.58F*meal-.04F*rest;
            body.zRot*=1-hold;
            head.y+=.62F*rest+.21F*bite-.30F*perk;
            head.xRot=head.xRot*(1-hold)+.57F*meal+.17F*bite-.19F*perk+.14F*rest;
            head.zRot=.18F*perk+.09F*rest;
            head.yRot=head.yRot*(1-hold)-.24F*perk+.09F*rest*Mth.sin(t*.08F);
            ear_r.xRot+=.71F*rest+.34F*bite-.37F*perk;
            ear_l.xRot+=.79F*rest-.14F*bite+.43F*perk;
            fore_l.xRot=fore_l.xRot*(1-hold)-1.42F*meal-.54F*rest+.15F*bite;
            fore_r.xRot=fore_r.xRot*(1-hold)-1.42F*meal-.54F*rest+.15F*bite;
            fore_l.x+=.58F*meal;
            fore_r.x-=.58F*meal;
            fore_r.y-=.42F*rest;
            fore_l.y-=.42F*rest;
            hind_l.xRot=hind_l.xRot*(1-hold)+.51F*meal;
            hind_r.xRot=hind_r.xRot*(1-hold)+.51F*meal;
        }
    }
}
