package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import org.joml.Vector3d;
import org.joml.Vector3f;

/** Sample the submerged pose, during extraction only. */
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

    // A ledge can pass between all eight corners of the solid jaw. Raising the
    // whole animal only at first contact can also make it jump by a block.
    // Fade the jaw depth outside a shelf, within half a block even at large scales.
    // At a 0.025-block move, 2.5 limits a normal diagonal approach to <0.09 block.
    private static final double SLOPE=2.5;
    private final Vector3d[] jaw=vectors(8),lines=vectors(9),planes=vectors(30);
    private final Long2FloatOpenHashMap cornerDepth=new Long2FloatOpenHashMap();
    private float crown;

    // A near-surface bank may have no room to raise the whole animal.
    // Check only the water above the body, and only if the jaw needs extra lift.
    private float headroom(BlockGetter terrain) {
        // The last wet cell ends at its own fluid height, below the first
        // dry block. Look one cell above the highest possible crown.
        double surface=Mth.floor(y);
        int last=Mth.floor(y+crown+deepest)+1;
        for(int by=Mth.floor(y)+1;by<=last;by++) {
            block.set(Mth.floor(x),by,Mth.floor(z));
            var fluid=terrain.getFluidState(block);
            if(fluid.isEmpty()) return (float)Math.max(0,surface-y-crown-.002);
            surface=by+(double)fluid.getOwnHeight();
        }
        return deepest;
    }

    private static Vector3d[] vectors(int count) {
        var v=new Vector3d[count];
        for(int i=0;i<count;i++) v[i]=new Vector3d();
        return v;
    }

    // For each cell, maximize jaw depth minus a penalty for distance outside
    // its X/Z edges. A plane with slopes a,b above the jaw has intercept
    // max(depth-a*x-b*z) over its corners. Its highest point over a cell
    // is its centre value plus (|a|+|b|)/2. Take the tightest such bound.
    // Limiting the slopes makes first contact continuous, even for a vertical edge.
    private void jawColumns() {
        double x0=jaw[0].x,x1=x0,z0=jaw[0].z,z1=z0,depth=0;
        for(var v:jaw) {
            x0=Math.min(x0,v.x);x1=Math.max(x1,v.x);
            z0=Math.min(z0,v.z);z1=Math.max(z1,v.z);
            depth=Math.max(depth,v.y);
        }
        if(depth<=0) return;
        double limit=Math.max(SLOPE,2*depth),reach=depth/limit;

        // The bound is piecewise linear in (a,b). Test intersections of its
        // break lines a*dx+b*dz=dy for the three jaw edges, the two axes,
        // and the four slope limits. At most 9 + 18 + 3 pairs are non-parallel.
        for(int i=0;i<3;i++) {
            jaw[1<<i].sub(jaw[0],lines[i]);
            lines[i+3].set(1,(i-1)*limit,0);
            lines[i+6].set(0,(i-1)*limit,1);
        }
        int n=0;
        for(int i=0;i<lines.length;i++) for(int j=0;j<i;j++) {
            var p=lines[i];
            var q=lines[j];
            double det=p.x*q.z-p.z*q.x;
            if(det==0) continue;
            // Use the exact limit on each axis. A rounded ratio can reject a boundary plane.
            double a=i>=3&&i<6?p.y:(p.y*q.z-p.z*q.y)/det;
            double b=i>=6?p.y:(p.x*q.y-p.y*q.x)/det;
            if(Math.abs(a)>limit||Math.abs(b)>limit) continue;
            double d=Double.NEGATIVE_INFINITY;
            for(var v:jaw) d=Math.max(d,v.y-a*v.x-b*v.z);
            planes[n++].set(a,d+.5*(Math.abs(a)+Math.abs(b)),b);
        }
        for(int bx=Mth.floor(x+x0-reach);bx<x+x1+reach;bx++)
            for(int bz=Mth.floor(z+z0-reach);bz<z+z1+reach;bz++) {
                double cx=bx+.5-x,cz=bz+.5-z,d=depth;
                for(int i=0;i<n&&d>0;i++) {
                    var p=planes[i];
                    d=Math.min(d,p.y+p.x*cx+p.z*cz);
                }
                if(d<=0) continue;
                long key=BlockPos.asLong(bx,0,bz);
                float old=columns.get(key);
                if((float)d>old) {
                    cornerDepth.put(key,old);
                    columns.put(key,(float)d);
                }
            }
    }

    private final ModelPart.Visitor sample=(pose,path,id,box)->{
        var matrix=pose.pose();
        boolean solidJaw=path.endsWith("/jaw"),head=path.endsWith("/head");
        // Skip the duplicate side of a paper-thin fin.
        int mask=(box.minX==box.maxX?1:0)|(box.minY==box.maxY?2:0)|(box.minZ==box.maxZ?4:0);
        for(int i=0;i<8;i++) {
            if((i&mask)!=0) continue;
            matrix.transformPosition(((i&1)==0?box.minX:box.maxX)/16,
                    ((i&2)==0?box.minY:box.maxY)/16,((i&4)==0?box.minZ:box.maxZ)/16,point);
            float depth=(point.y-1.5F+margin)*scale;
            deepest=Math.max(deepest,depth);
            if(solidJaw) jaw[i].set(point.x*cos+point.z*sin,depth,point.x*sin-point.z*cos);
            if(head||solidJaw) crown=Math.max(crown,(1.501F-point.y)*scale);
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
        crown=0;
        root.visit(stack,sample);
        cornerDepth.clear();
        jawColumns();
        // Several parts often share a column. Read each block at most once, stopping
        // as soon as the current lift clears the remaining water in that column.
        float lift=0,room=-1;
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
                double height=shape.max(Direction.Axis.Y);
                float water=(float)Math.max(0,y-by-height);
                float old=cornerDepth.getOrDefault(entry.getLongKey(),depth);
                lift=Math.max(lift,old-water);
                if(old<depth) {
                    // Only the additional jaw support fades past the lip. A
                    // lower block can still support the jaw below an overhang.
                    float target=height>y-by?Mth.lerp((float)((y-by)/height),old,depth):depth-water;
                    if(target>lift) {
                        if(room<0) room=headroom(terrain);
                        lift=Math.max(lift,Math.min(target,room));
                    }
                    if(height>y-by) continue;
                }
                break;
            }
        }
        // Give the existing whole-body clearance code the equivalent flat floor.
        // A ridge beneath a high fin cannot push the much lower jaw out of open water.
        return lift>0?deepest-lift:Float.POSITIVE_INFINITY;
    }
}
