package org.realisticworldgen.fabric.fauna;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** SF-6 / R397. Intercept the drift below freshly worked gravel, then slip back
 * facing upstream. The trout never raids the buried clutch or spends an item. */
record TroutRoeDrift(BlockPos mound,BlockState eggs,Vec3 origin,Vec3 intercept,long start) {
    static final int OUT=9,PAUSE=5,END=OUT+PAUSE+11;
    private static final ResourceKey<Block> REDD=ResourceKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath("realistic_worldgen","redd"));

    // Wildlife has no ReddBlock class. Read the paired block's saved properties by name.
    static boolean fresh(BlockState state) {
        if(!state.is(REDD)||!state.getValueOrElse(BlockStateProperties.WATERLOGGED,false)) return false;
        boolean tail=false,fresh=false;
        for(var property:state.getProperties()) {
            if(!(state.getValue(property) instanceof StringRepresentable value)) continue;
            switch(property.getName()) {
                case "part" -> tail=value.getSerializedName().equals("tail");
                case "stage" -> fresh=value.getSerializedName().equals("fresh");
            }
        }
        return tail&&fresh;
    }

    /** At most twelve bed samples on a dart decision. Check both sides of the
     * current because a redd can have more than one tail. */
    static TroutRoeDrift find(LevelReader water,AABB body,Vec3 flow,long now,Predicate<BlockState> fresh) {
        if(flow==null||!BrookTroutRules.faces(flow.horizontalDistance())) return null;
        var from=body.getBottomCenter();
        var up=flow.multiply(-1,0,-1).normalize();
        var side=new Vec3(-up.z,0,up.x);
        for(int range=2;range<=3;range++) for(int i=0;i<3;i++) {
            var above=BlockPos.containing(from.add(up.scale(range)).add(side.scale(i==2?-1:i)));
            if(!water.hasChunkAt(above)) continue;
            for(int depth=1;depth<=2;depth++) {
                var bed=above.below(depth);
                var state=water.getBlockState(bed);
                if(!fresh.test(state)) continue;
                // Aim downstream of the mound, leaving the egg pocket to the guard.
                var target=Vec3.atBottomCenterOf(bed.above()).add(0,.13,0).subtract(up.scale(1.1));
                var delta=target.subtract(from);
                if(delta.dot(up)<.6||delta.lengthSqr()>4||Math.abs(delta.y)>1.1) continue;
                var lane=body.expandTowards(delta).expandTowards(up.scale(1.1));
                if(clear(water,lane)) return new TroutRoeDrift(bed,state,from,target,now);
            }
        }
        return null;
    }

    private static boolean clear(LevelReader water,AABB lane) {
        var lo=BlockPos.containing(lane.minX,lane.minY,lane.minZ);
        var hi=BlockPos.containing(lane.maxX-1e-6,lane.maxY-1e-6,lane.maxZ-1e-6);
        if(!water.hasChunksAt(lo,hi)) return false;
        for(var p:BlockPos.betweenClosed(lo,hi)) {
            var s=water.getBlockState(p);
            if(!s.is(Blocks.WATER)||!s.getFluidState().isSource()) return false;
            if(p.getY()==hi.getY()&&lane.maxY>p.getY()+s.getFluidState().getOwnHeight()
                    &&!water.getBlockState(p.above()).is(Blocks.WATER)) return false;
        }
        return true;
    }

    boolean darting(long now) {return now-start<OUT;}

    float turn(float yaw,long now) {
        var heading=darting(now)?intercept.subtract(origin):Vec3.atCenterOf(mound).subtract(intercept);
        return Mth.approachDegrees(yaw,(float)(Mth.atan2(heading.z,heading.x)*Mth.RAD_TO_DEG)-90,24);
    }

    Vec3 move(LevelReader water,AABB body,long now,boolean calm) {
        long age=now-start;
        if(!calm||age<0||age>=END) return null;
        var feet=body.getBottomCenter();
        // Leave the last tick to brake at the station before handing back control.
        double t=age<OUT?age/(double)OUT:Math.min(1,(END-1-age)/(double)(END-1-OUT-PAUSE));
        if(feet.distanceToSqr(origin.lerp(intercept,t))>.55*.55||!water.hasChunkAt(mound)
                ||water.getBlockState(mound)!=eggs) return null;
        var goal=age<OUT+PAUSE?intercept:origin;
        long left=age<OUT?OUT-age:age<OUT+PAUSE?1:Math.max(1,END-1-age);
        var delta=goal.subtract(feet).scale(1.0/left);
        var motion=delta.scale(Math.min(1,.24/Math.max(.001,delta.length())));
        var above=water.getBlockState(mound.above());
        if(!above.is(Blocks.WATER)||!above.getFluidState().isSource()||!clear(water,body.expandTowards(motion))) return null;
        return motion;
    }
}
