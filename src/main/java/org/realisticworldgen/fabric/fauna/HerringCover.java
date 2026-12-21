package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** SF-10. A free herring can break into the nearest fronds when a fish-eater closes.
 * Only the existing alarm can start a dart. Never hold an entity, goal, path or chunk. */
record HerringCover(int hunter,long start,Vec3 target) {
    static final int DURATION=16,RETRY=20,COOLDOWN=100;
    private static final double SPEED=.17;
    private static final float FAN=.69F;

    static boolean hunter(String species,double scale) {
        return FoodWeb.allows(species,FoodWeb.HERRING,scale);
    }

    static boolean closing(Vec3 away,Vec3 pursuit) {
        double d=away.lengthSqr();
        return d>=.25&&d<=16&&away.horizontalDistanceSqr()>=.16
                &&Math.abs(away.y)<=2&&pursuit.dot(away)>.025*Math.sqrt(d);
    }

    static HerringCover find(LevelReader sea,AABB body,Vec3 danger,Vec3 pursuit,int id,long now,float individual) {
        Vec3 centre=body.getCenter(),away=centre.subtract(danger);
        if(body.getXsize()>.501||!closing(away,pursuit)||!open(sea,new AABB(centre,danger))
                ||plant(sea.getBlockState(BlockPos.containing(centre))))return null;
        Vec3 axis=away.multiply(1,0,1).normalize();
        float side=individual<.5F?-FAN:FAN;
        // Sample six short sight lines. A fish can duck one block, never head toward the hunter.
        for(int band=1;band<=2;band++)for(int ray=0;ray<3;ray++) {
            Vec3 dir=ray==0?axis:axis.yRot(ray==1?side:-side);
            var stem=BlockPos.containing(centre.add(dir.scale(band)));
            if(!sea.hasChunkAt(stem))continue;
            for(int drop=0;drop<=1;drop++) {
                var at=stem.below(drop);
                if(!plant(sea.getBlockState(at)))continue;
                // Fan out across the fronds rather than steering the whole school onto one point.
                var aim=Vec3.atCenterOf(at).add(-dir.z*.4*(individual-.5),0,dir.x*.4*(individual-.5));
                var delta=aim.subtract(centre);
                if(delta.lengthSqr()>2.5*2.5||delta.dot(away)<=0||Math.abs(delta.y)>1.15)continue;
                if(open(sea,body.expandTowards(delta)))return new HerringCover(id,now,aim);
            }
        }
        return null;
    }

    /** One short thrust at a time. On interruption the vanilla school immediately steers again. */
    Vec3 stroke(LevelReader sea,AABB body,Vec3 danger,Vec3 pursuit,int id,long now) {
        if(body.getXsize()>.501||id!=hunter||now<start||now-start>=DURATION)return null;
        var centre=body.getCenter();
        var to=target.subtract(centre);
        var away=centre.subtract(danger);
        double distance=to.length();
        if(distance<.16||distance>2.5||to.dot(away)<=0||!closing(away,pursuit))return null;
        if(!open(sea,body.expandTowards(to))||!plant(sea.getBlockState(BlockPos.containing(target)))
                ||!open(sea,new AABB(centre,danger)))return null;
        // Ease the last few strokes so the fish rejoins the school without shooting out the other side.
        return to.scale(Math.min(.36,SPEED/distance));
    }

    private static boolean plant(BlockState s) {
        return s.is(Blocks.SEAGRASS)||s.is(Blocks.TALL_SEAGRASS)||s.is(Blocks.KELP)||s.is(Blocks.KELP_PLANT);
    }

    private static boolean open(LevelReader sea,AABB box) {
        var lo=BlockPos.containing(box.minX,box.minY,box.minZ);
        var hi=BlockPos.containing(box.maxX,box.maxY,box.maxZ);
        if(!sea.hasChunksAt(lo,hi))return false;
        for(var p:BlockPos.betweenClosed(lo,hi)) {
            var s=sea.getBlockState(p);
            if(!plant(s)&&!(s.is(Blocks.WATER)&&s.getFluidState().isSource()))return false;
        }
        return true;
    }
}
