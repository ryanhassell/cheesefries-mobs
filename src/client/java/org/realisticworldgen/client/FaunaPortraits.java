package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.GuiEntityRenderer;
import net.minecraft.client.gui.render.pip.GuiSkinRenderer;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.state.gui.pip.GuiEntityRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiSkinRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;

/** One page of fixed views. Fabric pools the render targets, the book owns only the visible poses. */
final class FaunaPortraits {
    private static volatile int generation;
    private final Portrait[] slots = new Portrait[FaunaIndex.PAGE];

    static void register() {
        PictureInPictureRendererRegistry.register(context -> new Renderer(context.minecraft().getEntityRenderDispatcher()));
    }

    static void invalidate() { generation++; }
    void clear() { java.util.Arrays.fill(slots,null); }

    void draw(GuiGraphicsExtractor g, int slot, String species, String form, int x, int y, int size) {
        var p = slots[slot];
        int revision = generation;
        if (p == null || !p.matches(species,form,revision,x,y,size)) {
            float yaw = species.equals("minecraft_bat") ? 0 : -54;
            var view = new FaunaStudyView().picture(g,species,form,x,y,size,size,yaw,Float.NaN,true);
            if (view == null) return;
            slots[slot] = p = new Portrait(species,form,revision,view,new Object());
        }
        g.guiRenderState.addPicturesInPictureState(p);
    }

    record Portrait(String species, String form, int revision, PictureInPictureRenderState view,
                    Object token) implements PictureInPictureRenderState {
        boolean matches(String animal, String coat, int version, int x, int y, int size) {
            return revision == version && species.equals(animal) && form.equals(coat)
                    && x0()==x && y0()==y && x1()==x+size && y1()==y+size;
        }
        public int x0() { return view.x0(); }
        public int y0() { return view.y0(); }
        public int x1() { return view.x1(); }
        public int y1() { return view.y1(); }
        public float scale() { return view.scale(); }
        public ScreenRectangle scissorArea() { return view.scissorArea(); }
        public ScreenRectangle bounds() { return view.bounds(); }
    }

    // Reuse the game's two draw paths, including custom skins, vanilla layers and their lighting.
    private static final class Skin extends GuiSkinRenderer {
        @Override public void renderToTexture(GuiSkinRenderState state, PoseStack pose, SubmitNodeCollector output) {
            super.renderToTexture(state,pose,output);
        }
    }
    private static final class Entity extends GuiEntityRenderer {
        Entity(EntityRenderDispatcher dispatcher) { super(dispatcher); }
        @Override public void renderToTexture(GuiEntityRenderState state, PoseStack pose, SubmitNodeCollector output) {
            super.renderToTexture(state,pose,output);
        }
    }

    private static final class Renderer extends PictureInPictureRenderer<Portrait> {
        private final Skin skin = new Skin();
        private final Entity entity;
        // Retain only the token, never a model, player or world after a screen is closed.
        private Object painted;
        Renderer(EntityRenderDispatcher dispatcher) { entity = new Entity(dispatcher); }
        @Override public Class<Portrait> getRenderStateClass() { return Portrait.class; }
        @Override protected String getTextureLabel() { return "Fauna index"; }
        @Override protected boolean textureIsReadyToBlit(Portrait p) { return painted == p.token(); }
        @Override protected void renderToTexture(Portrait p, PoseStack pose, SubmitNodeCollector output) {
            if (p.view() instanceof GuiEntityRenderState animal) {
                // The entity renderer centres the origin vertically. Skin views use bottom centre.
                pose.translate(0,-(p.y1()-p.y0())/(2f*p.scale()),0);
                entity.renderToTexture(animal,pose,output);
            } else {
                skin.renderToTexture((GuiSkinRenderState)p.view(),pose,output);
            }
            painted = p.token();
        }
        @Override public void close() {
            painted = null;
            skin.close();
            entity.close();
            super.close();
        }
    }
}
