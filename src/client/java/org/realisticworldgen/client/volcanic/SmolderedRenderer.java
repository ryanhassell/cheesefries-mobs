package org.realisticworldgen.client.volcanic;

import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.zombie.BabyZombieModel;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.client.renderer.entity.AbstractZombieRenderer;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.monster.zombie.Zombie;

/** The Smoldered, on the Husk's renderer shape: vanilla's zombie model and armor, in its own 64 by 64 skins (the art
 *  lane's "most texture" pick, user 2026-10-27). The adult wears {@link VolcanicModelLayers#SMOLDERED}, the husk's layer
 *  with the left arm and left leg on sheet areas of their own; the baby wears vanilla's husk baby layer, which already
 *  gives the baby's left limbs UVs of their own. Both skin models are baked through
 *  {@link VolcanicModelLayers#bakeSmoldered}, which flips the V of every bottom face to the art lane's order (the hand ends,
 *  the head underside and the soles); the constructor is {@code ZombieRenderer}'s own with only that bake changed.
 *  The skins carry everything: there is no outer layer.
 *
 *  One layer sits on it, behind a constant:
 *  <ul>
 *  <li>{@link #EMBER_GLOW}: the full-bright ember texels ({@code smoldered_embers.png}, and the baby's
 *  {@code smoldered_baby_embers.png}), which sit exactly over the skin's glowing magma texels.</li>
 *  </ul> */
public class SmolderedRenderer extends AbstractZombieRenderer<Zombie,ZombieRenderState,ZombieModel<ZombieRenderState>> {
    /** Draw the eyes-style ember glow. Set false to remove it. */
    static final boolean EMBER_GLOW=true;

    static final Identifier SKIN=texture("smoldered");
    static final Identifier SKIN_BABY=texture("smoldered_baby");
    static final Identifier EMBERS=texture("smoldered_embers");
    static final Identifier EMBERS_BABY=texture("smoldered_baby_embers");

    static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath("realistic_worldgen","textures/entity/smoldered/"+name+".png");
    }

    public SmolderedRenderer(EntityRendererProvider.Context context) {
        super(context,new ZombieModel<>(VolcanicModelLayers.bakeSmoldered(context,VolcanicModelLayers.SMOLDERED)),
                new BabyZombieModel<>(VolcanicModelLayers.bakeSmoldered(context,ModelLayers.HUSK_BABY)),
                ArmorModelSet.bake(ModelLayers.HUSK_ARMOR,context.getModelSet(),ZombieModel::new),
                ArmorModelSet.bake(ModelLayers.HUSK_BABY_ARMOR,context.getModelSet(),part->new BabyZombieModel<ZombieRenderState>(part)));
        if(EMBER_GLOW) addLayer(new EmberGlowLayer<ZombieRenderState,ZombieModel<ZombieRenderState>>(this,EMBERS,EMBERS_BABY));
    }

    @Override public Identifier getTextureLocation(ZombieRenderState state) {
        return state.isBaby?SKIN_BABY:SKIN;
    }

    @Override public ZombieRenderState createRenderState() {return new ZombieRenderState();}
}
