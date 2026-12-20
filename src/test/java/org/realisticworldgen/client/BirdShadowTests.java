package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class BirdShadowTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static EntityRendererProvider.Context context(Supplier<LayerDefinition> layer) {
        return new EntityRendererProvider.Context(null,null,null,null,null,null,null,null,null,null,null) {
            @Override public ModelPart bakeLayer(ModelLayerLocation key) {return layer.get().bakeRoot();}
        };
    }

    // Vanilla calls this hook after any radius written in extractRenderState.
    private static float radius(EntityRenderer<?,?> renderer,EntityRenderState state) throws ReflectiveOperationException {
        var hook=EntityRenderer.class.getDeclaredMethod("getShadowRadius",EntityRenderState.class);
        hook.setAccessible(true);
        return (float)hook.invoke(renderer,state);
    }

    private static void checkAge(EntityRenderer<?,? extends LivingEntityRenderState> renderer) throws ReflectiveOperationException {
        var state=renderer.createRenderState();
        state.scale=state.ageScale=1;
        float radius=radius(renderer,state);
        assertTrue(radius>0);
        state.isBaby=true;
        state.ageScale=.5F;
        assertEquals(radius*.5F,radius(renderer,state),.00001F);
        state.scale=1.5F;
        assertEquals(radius*.75F,radius(renderer,state),.00001F);
    }

    @Test void chicksInheritOneAgeMultiplier() {
        assertAll(
                ()->checkAge(new BurrowingOwlRenderer(context(BurrowingOwlModel::createBodyLayer))),
                ()->checkAge(new CanyonWrenRenderer(context(CanyonWrenModel::createBodyLayer))),
                ()->checkAge(new CondorRenderer(context(CondorModel::createBodyLayer))),
                ()->checkAge(new DuckRenderer(context(DuckModel::createBodyLayer))),
                ()->checkAge(new FlamingoRenderer(context(FlamingoModel::createBodyLayer))),
                ()->checkAge(new HeronRenderer(context(HeronModel::createBodyLayer))),
                ()->checkAge(new KingfisherRenderer(context(KingfisherModel::createBodyLayer))),
                ()->checkAge(new HummingbirdRenderer(context(HummingbirdModel::createBodyLayer))),
                ()->checkAge(new PtarmiganRenderer(context(PtarmiganModel::createBodyLayer))),
                ()->checkAge(new RobinRenderer(context(RobinModel::createBodyLayer))),
                ()->checkAge(new WoodpeckerRenderer(context(WoodpeckerModel::createBodyLayer))));
    }

    @Test void canyonWrenClingingToStoneHasNoGroundShadow() throws ReflectiveOperationException {
        var renderer=new CanyonWrenRenderer(context(CanyonWrenModel::createBodyLayer));
        var state=renderer.createRenderState();
        state.scale=state.ageScale=1;
        float standing=radius(renderer,state);
        state.cling=.51F;
        assertEquals(0F,radius(renderer,state));
        state.cling=.5F;
        assertEquals(standing,radius(renderer,state));
    }

    @Test void woodpeckerLosesItsShadowOnBarkAndInItsHole() throws ReflectiveOperationException {
        var renderer=new WoodpeckerRenderer(context(WoodpeckerModel::createBodyLayer));
        var state=renderer.createRenderState();
        state.scale=state.ageScale=1;
        float standing=radius(renderer,state);
        state.clung=.51F;
        assertEquals(0F,radius(renderer,state));
        state.clung=0;
        state.hole=1;
        assertEquals(0F,radius(renderer,state));
        state.hole=.5F;
        assertEquals(standing,radius(renderer,state));
    }
}
