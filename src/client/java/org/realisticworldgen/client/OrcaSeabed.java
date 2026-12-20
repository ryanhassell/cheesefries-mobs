package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import org.joml.Vector3f;

/** Sample the submerged corners of the actual pose, during extraction only. */
final class OrcaSeabed {
    // Extraction and drawing can use different poses. Keep the measuring rig separate.
    private final ModelPart root=OrcaModel.createBodyLayer().bakeRoot();
    private final OrcaModel model=new OrcaModel(root);
    private final PoseStack stack=new PoseStack();
    private final BlockPos.MutableBlockPos block=new BlockPos.MutableBlockPos();
    private final Vector3f point=new Vector3f();
    private final Long2FloatOpenHashMap columns=new Long2FloatOpenHashMap();
    private double x,y,z,cos,sin;
    private float scale,margin,deepest;

    private final ModelPart.Visitor sample=(pose,path,id,box)->{
        var matrix=pose.pose();
        // Skip the duplicate side of a paper-thin fin.
        int mask=(box.minX==box.maxX?1:0)|(box.minY==box.maxY?2:0)|(box.minZ==box.maxZ?4:0);
        for(int i=0;i<8;i++) {
            if((i&mask)!=0) continue;
            matrix.transformPosition(((i&1)==0?box.minX:box.maxX)/16,
                    ((i&2)==0?box.minY:box.maxY)/16,((i&4)==0?box.minZ:box.maxZ)/16,point);
            float depth=(point.y-1.5F+margin)*scale;
            deepest=Math.max(deepest,depth);
            if(depth<=0) continue;
            // Mirror model X, then rotate by 180 minus the interpolated body yaw.
            int bx=Mth.floor(x+point.x*cos+point.z*sin);
            int bz=Mth.floor(z+point.x*sin-point.z*cos);
            long column=BlockPos.asLong(bx,0,bz);
            if(depth>columns.get(column)) columns.put(column,depth);
        }
    };

    float distance(BlockGetter terrain,OrcaRenderState s) {
        s.floorDistance=Float.POSITIVE_INFINITY;
        model.setupAnim(s);
        x=s.x;y=s.y;z=s.z;
        scale=s.scale;
        margin=.9F/16*s.ageScale;
        double angle=Math.toRadians(s.bodyRot);
        cos=Math.cos(angle)*scale;
        sin=Math.sin(angle)*scale;
        deepest=0;
        columns.clear();
        root.visit(stack,sample);
        // Several parts often share a column. Read each block at most once, stopping
        // as soon as the current lift clears the remaining water in that column.
        float lift=0;
        for(var it=columns.long2FloatEntrySet().fastIterator();it.hasNext();) {
            var entry=it.next();
            float depth=entry.getFloatValue();
            if(depth<=lift) continue;
            int bx=BlockPos.getX(entry.getLongKey()),bz=BlockPos.getZ(entry.getLongKey());
            int low=Mth.floor(y-(depth-lift));
            for(int by=Mth.floor(y);by>=low;by--) {
                block.set(bx,by,bz);
                var shape=terrain.getBlockState(block).getCollisionShape(terrain,block);
                if(shape.isEmpty()) continue;
                float water=(float)Math.max(0,y-by-shape.max(Direction.Axis.Y));
                lift=Math.max(lift,depth-water);
                break;
            }
        }
        // Give the existing whole-body clearance code the equivalent flat floor.
        // A ridge beneath a high fin cannot push the much lower jaw out of open water.
        return lift>0?deepest-lift:Float.POSITIVE_INFINITY;
    }
}
