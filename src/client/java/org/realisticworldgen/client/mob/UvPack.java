package org.realisticworldgen.client.mob;

import net.minecraft.client.model.geom.builders.CubeListBuilder;

/** A candidate model's UV layout, packed as the boxes are typed. A studio candidate is rebuilt many times before the
 *  user picks one, and a hand-kept texOffs table goes stale on every changed box; this lays each box's net (the
 *  vanilla cross, {@code 2(x+z)} wide and {@code z+y} tall) left to right in shelves, so no two nets overlap and the
 *  skin is laid afterwards from the studio's own uv.txt. Whole units only: a box of fractional size has no honest net. */
public final class UvPack {
    private final int width,height;
    private int x,y,shelf;

    public UvPack(int width,int height) {this.width=width;this.height=height;}

    /** A box of these whole-unit sizes at this corner, its net placed on the next free stretch of the sheet. */
    public CubeListBuilder box(CubeListBuilder builder,float x0,float y0,float z0,int sx,int sy,int sz) {
        int w=2*(sx+sz),h=sz+sy;
        if(x+w>width) {x=0;y+=shelf+1;shelf=0;}
        if(y+h>height||w>width)
            throw new IllegalStateException("UV sheet "+width+"x"+height+" is full at a "+sx+"x"+sy+"x"+sz+" box");
        builder.texOffs(x,y).addBox(x0,y0,z0,sx,sy,sz);
        x+=w+1;shelf=Math.max(shelf,h);
        return builder;
    }
    /** A new builder holding one box. */
    public CubeListBuilder box(float x0,float y0,float z0,int sx,int sy,int sz) {return box(CubeListBuilder.create(),x0,y0,z0,sx,sy,sz);}
}
