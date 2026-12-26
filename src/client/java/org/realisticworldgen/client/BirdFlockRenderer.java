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
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.BirdFlock;
import org.realisticworldgen.fabric.fauna.BuntingFlock;
import org.realisticworldgen.fabric.fauna.ButterflyCloud;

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
