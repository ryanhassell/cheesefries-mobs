package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.CaveWoodrat;
import org.realisticworldgen.fabric.fauna.WoodratMidden;

/** Crossed sticks and a bone, submitted in world space after the rat's own transforms have been popped. */
record WoodratPile(BlockPos floor,ItemStackRenderState stick,ItemStackRenderState bone) {
    record Piece(float x,float y,float z,float angle,float size) {
        void place(PoseStack pose) {
            pose.translate(x,y,z);
            pose.rotateDegrees(Axis.YP,angle);
            pose.rotateDegrees(Axis.XP,90);
            pose.scale(size,size,.08F);
        }
    }
    static final Piece LOWER=new Piece(-.045F,.008F,.01F,12,.39F);
    static final Piece UPPER=new Piece(.055F,.016F,-.03F,98,.36F);
    static final Piece BONE=new Piece(-.02F,.024F,-.055F,-27,.28F);
    static WoodratPile at(CaveWoodrat rat) {
        var pos=rat.middenFloor();
        if(pos==null||rat.isInvisible()||!WoodratMidden.clear(rat.level(),pos)
                ||rat.position().distanceToSqr(Vec3.atBottomCenterOf(pos.above()))>16)return null;
        var items=Minecraft.getInstance().getItemModelResolver();
        var sticks=new ItemStackRenderState();
        var bone=new ItemStackRenderState();
        items.updateForLiving(sticks,Items.STICK.getDefaultInstance(),ItemDisplayContext.FIXED,rat);
        items.updateForLiving(bone,Items.BONE.getDefaultInstance(),ItemDisplayContext.FIXED,rat);
        return new WoodratPile(pos,sticks,bone);
    }
    void submit(CaveWoodratRenderState s,PoseStack pose,SubmitNodeCollector nodes) {
        pose.pushPose();
        anchor(pose,floor,s);
        piece(stick,pose,nodes,s.lightCoords,LOWER);
        piece(stick,pose,nodes,s.lightCoords,UPPER);
        piece(bone,pose,nodes,s.lightCoords,BONE);
        pose.popPose();
    }
    static void anchor(PoseStack pose,BlockPos pos,CaveWoodratRenderState s) {
        pose.translate(pos.getX()+.5-s.x,pos.getY()+1-s.y,pos.getZ()+.5-s.z);
    }
    private static void piece(ItemStackRenderState item,PoseStack pose,SubmitNodeCollector nodes,int light,Piece part) {
        pose.pushPose();
        part.place(pose);
        item.submit(pose,nodes,light,OverlayTexture.NO_OVERLAY,0);
        pose.popPose();
    }
}
