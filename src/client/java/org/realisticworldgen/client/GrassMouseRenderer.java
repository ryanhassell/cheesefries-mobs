package org.realisticworldgen.client;

import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.Minecraft;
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
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.Items;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.GrassMouse;
import org.realisticworldgen.fabric.fauna.GrassMouseForage;

public final class GrassMouseRenderer extends MobRenderer<GrassMouse,GrassMouseRenderer.State,GrassMouseRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"grass_mouse");
    private static final Identifier STANDARD=ID.withPath("textures/entity/grass_mouse.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,sniff;
        public float forage=-1;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public GrassMouseRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.12F);
        addLayer(new HeldMeat.Layer<>(this,m->new ModelPart[]{m.body,m.head},Model.SEEDS));
    }
    @Override public State createRenderState() {return new State();}
    @Override public void scale(State state,com.mojang.blaze3d.vertex.PoseStack pose) {
        super.scale(state,pose);
        pose.scale(.68F,.68F,.68F);
    }
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(GrassMouse e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.sniff=Mth.lerp(partial,e.sniffO,e.sniff);
        s.forage=e.onGround()&&s.walkAnimationSpeed<.15F?e.forageTicks(partial):-1;
        ItemStackRenderState seeds=null;
        if(GrassMouseForage.holding(s.forage)) {
            seeds=new ItemStackRenderState();
            Minecraft.getInstance().getItemModelResolver().updateForLiving(seeds,Items.WHEAT_SEEDS.getDefaultInstance(),
                    ItemDisplayContext.NONE,e);
        }
        ((FabricRenderState)s).setData(HeldMeat.KEY,seeds);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        static final HeldMeat.Mouth SEEDS=new HeldMeat.Mouth(0,1.78F,-3.32F,.18F,pose->{
            pose.rotateDegrees(Axis.ZP,180);
            pose.rotateDegrees(Axis.YP,17);
        });
        final ModelPart body,head,earR,earL,tail,tip,nose;
        final ModelPart[] legs;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            head=body.getChild("head");
            nose=head.getChild("nose");
            earR=head.getChild("ear_r");earL=head.getChild("ear_l");
            tail=body.getChild("tail");
            tip=tail.getChild("tip");
            legs=new ModelPart[]{body.getChild("fore_r"),body.getChild("fore_l"),
                    body.getChild("hind_r"),body.getChild("hind_l")};
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-2,-2.22F,-2.8F,4,4,6,0,0,21.5F,0);
            var head=box(body,"head",0,10,-1.5F,-1.4F,-2.7F,3,3,4,0,0,-0.1F,-2);
            box(head,"nose",6,22,-0.5F,-0.6F,-1.75F,1,1,2,0.18F,0,0.6F,-2.3F);
            box(head,"ear_r",12,22,-0.98F,-1.65F,-0.5F,2,2,1,0,1.3F,-1,-1.1F);
            box(head,"ear_l",18,22,-1.02F,-1.65F,-0.5F,2,2,1,0,-1.3F,-1,-1.1F);
            box(body,"fore_r",26,17,-0.43F,-0.66F,-1.35F,1,2,2,0,1.23F,1.16F,-2);
            box(body,"fore_l",0,22,-0.57F,-0.66F,-1.35F,1,2,2,0,-1.23F,1.16F,-2);
            box(body,"hind_r",10,17,-0.44F,-0.4F,-2.03F,1,2,3,0,1.63F,0.9F,1.8F);
            box(body,"hind_l",18,17,-0.56F,-0.4F,-2.03F,1,2,3,0,-1.63F,0.9F,1.8F);
            var tail=box(body,"tail",14,10,-0.5F,-0.5F,-0.46F,1,1,4,0.09F,0,0.5F,2.76F);
            box(tail,"tip",0,17,-0.5F,-0.5F,-0.47F,1,1,4,0,0,0,3.36F);
            return LayerDefinition.create(mesh,32,32);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks,p=s.phase;
            boolean gathering=s.forage>=0&&s.forage<GrassMouseForage.END;
            float move=gathering?0:Gait.settle(s.walkAnimationSpeed),stride=3.45F*s.walkAnimationPos;
            float sniff=gathering?1:s.sniff*(1-move);
            float twitch=Mth.sin(1.36F*t+p);
            body.xRot=-.27925F*sniff;
            body.y-=.67F*sniff+.125F*move*Math.abs(Mth.cos(stride));
            head.yRot=Math.clamp(s.yRot,-29,29)*Mth.DEG_TO_RAD+.14F*sniff*Mth.sin(t*.31F+p);
            head.xRot=.14F*sniff+.043F*twitch+.05F*move*Mth.cos(stride);
            nose.xRot=.175F+.069F*twitch;
            earR.zRot=.437F+.087F*twitch*sniff;
            earL.zRot=-.437F;
            earR.xRot=.21F-.33F*move;
            earL.xRot=earR.xRot+.088F*sniff;
            earR.yRot=-.384F;
            earL.yRot=.384F;
            tail.xRot=-.332F+.41F*sniff+.16F*move;
            tail.yRot=-.17F+.33F*Mth.sin(.21F*t+p)+.19F*move*Mth.cos(stride);
            tip.xRot=.314F-.24F*sniff;
            tip.yRot=.375F*Mth.sin(.21F*t+p-1.1F)+.33F*move*Mth.sin(stride);
            for(int i=0;i<4;i++) {
                float beat=Mth.sin(stride+(i==0||i==3?0:Mth.PI))*move;
                legs[i].xRot=.37F*beat+(i<2?.46F:0)*sniff;
                legs[i].y-=Math.abs(beat)*(i<2?.45F:.71F);
            }
            if(gathering)gather(s.forage);
        }

        private static float ease(float u) {
            u=Math.clamp(u,0,1);
            return u*u*(3-2*u);
        }

        private void gather(float age) {
            float lower=ease(age/GrassMouseForage.DIP);
            float lift=ease((age-GrassMouseForage.DIP)/(GrassMouseForage.LIFT-GrassMouseForage.DIP));
            float settle=ease((age-GrassMouseForage.SWALLOW)/(GrassMouseForage.END-GrassMouseForage.SWALLOW));
            float hold=lower-settle,cup=lift-settle;
            float chew=Mth.sin((age-GrassMouseForage.LIFT)*Mth.PI/3)*cup;
            // Bring the nose down first, then sit back on the rear corners of both hind feet.
            body.xRot=Mth.lerp(hold,body.xRot,-.48F*lift);
            body.y=24-2.5F*Mth.cos(body.xRot)+2.77F*Mth.sin(body.xRot);
            head.yRot*=1-hold;
            head.xRot=Mth.lerp(hold,head.xRot,.24F+.19F*lift+.048F*chew);
            nose.xRot=Mth.lerp(hold,nose.xRot,.16F+.095F*chew);
            earR.xRot-=.19F*cup;
            earL.xRot-=.15F*cup;
            tail.xRot=Mth.lerp(hold,tail.xRot,-.13F+.61F*lift);
            tip.xRot=Mth.lerp(hold,tip.xRot,.16F-.08F*lift);
            float clasp=ease((age-GrassMouseForage.DIP)/(GrassMouseForage.GRIP-GrassMouseForage.DIP))-settle;
            for(int i=0;i<2;i++) {
                var paw=legs[i];
                paw.xRot=Mth.lerp(hold,paw.xRot,-.09F*lift+.05F*chew);
                paw.x+=(i==0?-.42F:.42F)*clasp;
                paw.y+=.26F*clasp+.08F*chew;
                paw.z-=1.36F*clasp-.07F*chew;
            }
        }
    }
}
