package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.BirdFlock;
import org.realisticworldgen.fabric.fauna.BuntingFlock;
import org.realisticworldgen.fabric.fauna.BuntingPlan;
import org.realisticworldgen.fabric.fauna.ButterflyCloud;
import org.realisticworldgen.fabric.fauna.SwiftletFlock;

import java.util.function.Function;
import java.util.function.Supplier;

/** SMALL FAUNA 2 (SF2-54). The renderer of the two flock birds once their picked looks are installed: the swiftlet ({@link SwiftletFlockModel}, one
 *  skin) and the snow bunting ({@link BuntingFlockModel}, two skins by plumage). It replaces the temporary {@link FlockRenderer} for both. The
 *  entity's contract is copied into a {@link FlockRenderState} by {@link FlockRenderer#fill} (pure, shared with the temporary renderer) and the
 *  skin is {@link #skin}'s choice, pure. */
public final class BirdFlockRenderer<T extends BirdFlock> extends MobRenderer<T,FlockRenderState,EntityModel<FlockRenderState>> {
    public static final Identifier SWIFTLET_SKIN=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/cave_swiftlet/adult.png");
    public static final Identifier BUNTING_WINTER=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/snow_bunting/adult_winter.png");
    public static final Identifier BUNTING_BREEDING=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/snow_bunting/adult_breeding.png");

    /** The swiftlet's one skin; the bunting's by its plumage byte (0 winter, 1 breeding). */
    public static Identifier skin(boolean bunting,int plumage) {
        return !bunting?SWIFTLET_SKIN:plumage==1?BUNTING_BREEDING:BUNTING_WINTER;
    }

    private final boolean bunting;
    private final boolean dove,butterfly,macaw;
    private static final Identifier SCARLET=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/macaw/scarlet.png");
    private static final Identifier BLUE=SCARLET.withPath("textures/entity/macaw/blue_yellow.png");
    private static final Identifier BUTTERFLIES=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/puddling_butterflies.png");
    private static final Identifier DOVE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/rock_dove/adult.png");

    private BirdFlockRenderer(EntityRendererProvider.Context context,EntityModel<FlockRenderState> model,boolean bunting) {
        super(context,model,model instanceof ButterflyModel?0F:.3F);
        this.butterfly=model instanceof ButterflyModel;
        this.bunting=bunting;
        this.macaw=model instanceof MacawModel;
        this.dove=model instanceof RockDoveModel;
    }
    @Override public Identifier getTextureLocation(FlockRenderState state) {return macaw?((state.seed&1)==0?SCARLET:BLUE):butterfly?BUTTERFLIES:dove?DOVE:skin(bunting,state.plumage);}

    @Override protected AABB getBoundingBoxForCulling(T entity,float partial) {
        var box=super.getBoundingBoxForCulling(entity,partial);
        if(!(entity instanceof BuntingFlock||entity instanceof SwiftletFlock))return box;
        var roll=entity instanceof BuntingFlock flock?flock.clientRoll():null;
        float age=roll==null?0:entity.tickCount+partial-roll.tick();
        var mode=entity.mode();
        float speed=mode==BirdFlock.Mode.WHEEL||mode==BirdFlock.Mode.STREAM
                ?(float)Math.hypot(entity.getX()-entity.xo,entity.getZ()-entity.zo):0;
        return visualBounds(box,entity.getScale(),mode,entity.patchSide(),entity.roostFace(),entity.getYRot(),speed,
                age>0&&age<BuntingFlockModel.ROLL_TICKS);
    }

    /** Bound FlockDraw's member origins without posing every bird during culling. */
    static AABB visualBounds(AABB box,float scale,BirdFlock.Mode mode,int patchSide,Direction face,float yaw,float speed,boolean rolling) {
        // Baked wings and tails reach <9 texels horizontally, <11 vertically including the raised chest.
        double height=11.0/16;
        double radius,low,high,trailX=0,trailZ=0;
        if(mode==BirdFlock.Mode.FEED) {
            radius=(Math.max(BirdFlock.PATCH_MIN,patchSide)-.5)*.5;
            low=-.5;
            high=(rolling?.84:FlockDraw.HOP_HEIGHT)+height;
            if(rolling) {
                // A waiting front bird keeps its cross-track offset and can fall behind by the
                // whole glide. A rear bird crosses by tick 15 (<=1.70 drift), then lands <=2.55 ahead.
                double glide=BuntingFlockModel.ROLL_TICKS*BuntingPlan.ROLL_SPEED+.35;
                radius=Math.hypot(Math.sqrt(2)*radius,glide);
            }
        } else if(mode==BirdFlock.Mode.ROOST) {
            radius=1.12;
            boolean wall=face.getAxis()!=Direction.Axis.Y;
            low=wall?-.38-height:-.5;
            high=wall?1.38+height:1.5;
        } else {
            boolean stream=mode==BirdFlock.Mode.STREAM;
            radius=stream?.54:2.3;
            low=-.35-height;high=1.35+height;
            // Lag extends only behind the current heading, including interpolated speed changes.
            double lag=(stream?12:6)*speed*scale;
            trailX=Mth.sin(yaw*Mth.DEG_TO_RAD)*lag;
            trailZ=-Mth.cos(yaw*Mth.DEG_TO_RAD)*lag;
        }
        // Vanilla adds .5 to each face after this hook. Never shrink its box.
        double x=(box.minX+box.maxX)*.5,z=(box.minZ+box.maxZ)*.5;
        double reach=(radius+9.0/16)*scale-.5;
        return new AABB(Math.min(box.minX,x-reach+Math.min(0,trailX)),
                Math.min(box.minY,box.minY+low*scale+.5),
                Math.min(box.minZ,z-reach+Math.min(0,trailZ)),
                Math.max(box.maxX,x+reach+Math.max(0,trailX)),
                Math.max(box.maxY,box.minY+high*scale-.5),
                Math.max(box.maxZ,z+reach+Math.max(0,trailZ)));
    }

    /** The members are placed in the world frame ({@link FlockDraw}), so the model is not turned by the entity's body yaw as well. */
    @Override protected void setupRotations(FlockRenderState state,com.mojang.blaze3d.vertex.PoseStack pose,float bodyRot,float scale) {
        super.setupRotations(state,pose,FlockDraw.bodyRot(bodyRot),scale);
    }
    @Override public FlockRenderState createRenderState() {return new FlockRenderState();}
    @Override public void extractRenderState(T entity,FlockRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        float speed=(float)Math.hypot(entity.getX()-entity.xo,entity.getZ()-entity.zo);
        float yaw=entity.getYRot();
        state.butterflyFlight=0;
        state.butterflyEdges=0;
        if(entity instanceof ButterflyCloud cloud) {
            state.butterflyFlight=cloud.flightHeight(partialTicks);
            state.butterflyEdges=cloud.bankEdges();
            yaw=cloud.flightHeading(partialTicks);
        }
        FlockRenderer.fill(state,entity.mode(),entity.count(),entity.seed(),entity.patchSide(),entity.roostFace(),yaw,
                Mth.wrapDegrees(entity.getYRot()-entity.yRotO),speed);
        if(entity instanceof org.realisticworldgen.fabric.fauna.MacawFlock parrots) {
            state.perches=parrots.perches();
            state.origin=parrots.blockPosition();
        }
        state.plumage=0;
        state.rollAge=0;
        if(entity instanceof BuntingFlock flock) {
            state.plumage=flock.plumage().ordinal();
            BuntingFlockModel.roll(state,flock.clientRoll());
        }
        state.doveSpread=state.doveChange=state.doveOrbit=0;
        if(entity instanceof org.realisticworldgen.fabric.fauna.RockDoveFlock flock) {
            state.doveSpread=flock.spread(partialTicks);
            state.doveChange=flock.spread(1)-flock.spread(0);
            state.doveOrbit=Math.floorMod(flock.level().getGameTime(),200)+partialTicks;
        }
    }

    /** The one registration a flock species' slot makes: its model layer and its renderer. */
    private static <T extends BirdFlock> void register(EntityType<T> type,ModelLayerLocation layer,Supplier<LayerDefinition> definition,
            Function<ModelPart,EntityModel<FlockRenderState>> model,boolean bunting) {
        ModelLayerRegistry.registerModelLayer(layer,definition::get);
        EntityRenderers.register(ENTITY_RENDERER,type,context->new BirdFlockRenderer<T>(context,model.apply(context.bakeLayer(layer)),bunting));
    }
    public static <T extends BirdFlock> void registerButterflies(EntityType<T> type) {
        register(type,ButterflyModel.LAYER,ButterflyModel::createBodyLayer,ButterflyModel::new,false);
    }
    public static <T extends BirdFlock> void registerMacaw(EntityType<T> type) {
        register(type,MacawModel.LAYER,MacawModel::createBodyLayer,MacawModel::new,false);
    }
    public static <T extends BirdFlock> void registerDove(EntityType<T> type) {
        register(type,RockDoveModel.LAYER,RockDoveModel::createBodyLayer,RockDoveModel::new,false);
    }
    public static <T extends BirdFlock> void registerSwiftlet(EntityType<T> type) {
        register(type,SwiftletFlockModel.LAYER,SwiftletFlockModel::createBodyLayer,SwiftletFlockModel::new,false);
    }
    public static <T extends BirdFlock> void registerBunting(EntityType<T> type) {
        register(type,BuntingFlockModel.LAYER,BuntingFlockModel::createBodyLayer,BuntingFlockModel::new,true);
    }
}
