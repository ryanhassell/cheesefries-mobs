package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Bowerbird;

public final class BowerbirdRenderer extends MobRenderer<Bowerbird,BowerbirdRenderer.State,BowerbirdRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"satin_bowerbird");
    private static final Identifier STANDARD=ID.withPath("textures/entity/satin_bowerbird.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    private static final Identifier OLIVE=ID.withPath("textures/entity/satin_bowerbird_female.png");
    private final ItemModelResolver items;
    public static final class State extends LivingEntityRenderState {
        ItemStackRenderState twig,hint;
        public BlockPos base;
        public boolean male;
        public int twigs,stone;
        public float phase,fly,show,place;

        void prepareSite(BlockPos base,int twigs,int stone) {
            this.base=base;
            this.twigs=twigs;
            this.stone=stone;
            twig=base!=null&&twigs>0?new ItemStackRenderState():null;
            hint=twig!=null&&stone!=0&&twigs>=8?new ItemStackRenderState():null;
        }
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public BowerbirdRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.14F);
        items=context.getItemModelResolver();
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return state.male?STANDARD:OLIVE;}
    @Override public void extractRenderState(Bowerbird e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.fly=Mth.lerp(partial,e.spreadO,e.spread);
        s.show=Mth.lerp(partial,e.danceO,e.dance);
        s.place=Mth.lerp(partial,e.bendO,e.bend);
        extractSite(e,s);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    private void extractSite(Bowerbird e,State s) {
        s.male=e.male();
        s.prepareSite(e.site(),e.twigs(),e.stone());
        if(s.twig==null)return;
        items.updateForLiving(s.twig,new ItemStack(Items.STICK),ItemDisplayContext.NONE,e);
        if(s.hint!=null) {
            var chip=switch(s.stone) {
                case 1 -> Items.DYED_TERRACOTTA.pick(net.minecraft.world.item.DyeColor.RED);
                case 2 -> Items.DYED_TERRACOTTA.pick(net.minecraft.world.item.DyeColor.GREEN);
                case 4 -> Items.DYED_TERRACOTTA.pick(net.minecraft.world.item.DyeColor.YELLOW);
                case 5 -> Items.DYED_TERRACOTTA.pick(net.minecraft.world.item.DyeColor.WHITE);
                default -> Items.DYED_TERRACOTTA.pick(net.minecraft.world.item.DyeColor.BLUE);
            };
            items.updateForLiving(s.hint,new ItemStack(chip),ItemDisplayContext.NONE,e);
        }
    }
    @Override public void submit(State s,PoseStack pose,SubmitNodeCollector collector,CameraRenderState camera) {
        super.submit(s,pose,collector,camera);
        if(s.isInvisible||s.twig==null)return;
        pose.pushPose();
        pose.translate(s.base.getX()+.5-s.x,s.base.getY()-s.y,s.base.getZ()+.5-s.z);
        for(int i=0;i<s.twigs;i++) {
            int side=i%2==0?1:-1,k=i/2;
            pose.pushPose();
            pose.translate(side*.317,.304,-.427+.164*k);
            pose.rotate(Axis.ZP.rotationDegrees(13*side));
            pose.rotate(Axis.YP.rotationDegrees(90));
            pose.rotate(Axis.ZP.rotationDegrees(k%2==0?36:53));
            float length=.69F+.031F*((k+side+1)%3);
            pose.scale(length,length,length);
            s.twig.submit(pose,collector,s.lightCoords,OverlayTexture.NO_OVERLAY,0);
            pose.popPose();
        }
        if(s.hint!=null) {
            pose.pushPose();
            pose.translate(.18,.047,-.68);
            pose.rotate(Axis.YP.rotationDegrees(23));
            pose.scale(.13F,.09F,.11F);
            s.hint.submit(pose,collector,s.lightCoords,OverlayTexture.NO_OVERLAY,0);
            pose.popPose();
        }
        pose.popPose();
    }
    static final class Model extends EntityModel<State> {
        final ModelPart body,head,bill,tail;
        final ModelPart[] arms,hands,legs,feet;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            head=body.getChild("head");
            bill=head.getChild("bill");
            tail=body.getChild("tail");
            arms=new ModelPart[]{body.getChild("arm_r"),body.getChild("arm_l")};
            hands=new ModelPart[]{arms[0].getChild("hand_r"),arms[1].getChild("hand_l")};
            legs=new ModelPart[]{body.getChild("leg_r"),body.getChild("leg_l")};
            feet=new ModelPart[]{legs[0].getChild("foot_r"),legs[1].getChild("foot_l")};
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-2,-1.95F,-3.5F,4,4,7,0,0,19.85F,0);
            var head=box(body,"head",18,11,-1.5F,-1.95F,-2.75F,3,3,4,0,0,-1.35F,-2.6F);
            var bill=box(head,"bill",42,18,-1,-0.57F,-1,2,1,1,0,0,0.05F,-2.34F);
            box(bill,"point",48,18,-0.5F,-0.6F,-0.98F,1,1,1,0,0,0,-0.87F);
            box(body,"tail",22,0,-1.5F,-0.56F,-0.55F,3,1,6,0,0,-0.55F,2.93F);
            var arm_r=box(body,"arm_r",40,0,-0.26F,-0.5F,0,3,1,6,0.08F,2.05F,-1.65F,-2.35F);
            var arm_l=box(body,"arm_l",0,11,-2.74F,-0.5F,0,3,1,6,0.08F,-2.05F,-1.65F,-2.35F);
            box(arm_r,"hand_r",32,11,-0.26F,-0.5F,0.22F,6,1,3,0,2.68F,0.84F,0);
            box(arm_l,"hand_l",0,18,-5.74F,-0.5F,0.22F,6,1,3,0,-2.68F,0.84F,0);
            var leg_r=box(body,"leg_r",34,18,-0.5F,-0.73F,-0.5F,1,3,1,0,1.07F,1.39F,0.55F);
            var leg_l=box(body,"leg_l",38,18,-0.5F,-0.73F,-0.5F,1,3,1,0,-1.07F,1.39F,0.55F);
            box(leg_r,"foot_r",18,18,-0.5F,-0.4F,-2.06F,1,1,3,0.04F,0,2.12F,0);
            box(leg_l,"foot_l",26,18,-0.5F,-0.4F,-2.06F,1,1,3,0.04F,0,2.12F,0);
            return LayerDefinition.create(mesh,64,64);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks,p=s.phase,fly=s.fly;
            float show=s.show*s.show*(3-2*s.show)*(1-fly);
            float step=s.walkAnimationPos*2.41F;
            float walk=Gait.settle(s.walkAnimationSpeed)*(1-fly)*(1-show);
            float flap=t*.81F+p,stroke=Mth.sin(flap);
            float quiver=Mth.sin(t*1.15F+p)*show;
            float look=Math.clamp(s.yRot,-48,48)*Mth.DEG_TO_RAD;
            float bob=walk*.13F*Mth.sin(2*step)+.041F*Mth.sin(.22F*t+p);
            float nod=Math.max(0,Mth.sin(t*.24F+p))*show;
            body.y+=Mth.lerp(fly,bob+.27F*nod,.29F*Mth.sin(flap-.6F));
            head.yRot=look+.11F*Mth.cos(.36F*t+p)*show;
            head.xRot=.07F+.12F*walk*Mth.sin(step)+Math.clamp(s.xRot,-18,18)*Mth.DEG_TO_RAD*(1-show)
                    +.55F*nod+.81F*s.place;
            bill.xRot=.157F+.085F*quiver;
            bill.getChild("point").xRot=.10472F;
            tail.xRot=-.192F+.61F*show+.16F*s.place+.08F*quiver;
            tail.yRot=.22F*quiver+.1F*walk*Mth.sin(step);
            for(int i=0;i<2;i++) {
                float sign=i==0?1:-1;
                float wave=sign*Mth.sin(step)*walk,lift=Math.max(0,-sign*Mth.cos(step))*walk;
                arms[i].zRot=sign*Mth.lerp(fly,1.484F-.69F*show+.13F*quiver,-.226F-.66F*stroke);
                arms[i].yRot=-sign*fly*.041F*(1+stroke);
                hands[i].y-=.84F*fly;
                hands[i].yRot=-sign*Mth.lerp(fly,1.484F-.69F*.77F*show,.155F-.048F*stroke);
                hands[i].zRot=sign*fly*(.164F+.31F*Mth.cos(flap-1.27F));
                legs[i].xRot=Mth.lerp(fly,.37F*wave,.96F+.08F*stroke);
                feet[i].xRot=-legs[i].xRot+.17F*fly;
                legs[i].y+=(1-fly)*(19.85F-body.y+2.12F*(1-Mth.cos(.37F*wave))-.66F*lift);
            }
        }
    }
}
