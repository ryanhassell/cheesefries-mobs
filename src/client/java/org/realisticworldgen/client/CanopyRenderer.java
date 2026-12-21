package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;

import java.util.ArrayList;
import java.util.List;

/** A grounded animal can settle on a folded wrist, a hind claw or the breast as its balance changes. */
final class CanopyRenderer {
    // ModelPart.visit builds a path string for each child. The baked hierarchy belongs
    // to this model, but every joint still needs its live transform for every animal.
    static final class Branch {
        final ModelPart part;
        final List<ModelPart.Cube> cubes=new ArrayList<>(1);
        final List<Branch> children=new ArrayList<>();

        Branch(ModelPart part) {this.part=part;}

        boolean capture(String path,int i,ModelPart.Cube cube) {
            var branch=at(path,0);
            // Unknown or ambiguous paths (e.g. a slash in a part name) stay on the visitor.
            if(branch==null||branch.part.isEmpty()||branch.cubes.size()!=i)return false;
            branch.cubes.add(cube);
            return true;
        }

        private Branch at(String path,int start) {
            if(start==path.length())return this;
            if(path.charAt(start)!='/')return null;
            int end=path.indexOf('/',start+1);
            if(end<0)end=path.length();
            String name=path.substring(start+1,end);
            if(!part.hasChild(name))return null;
            var child=part.getChild(name);
            for(int i=children.size()-1;i>=0;i--) {
                var branch=children.get(i);
                if(branch.part==child)return branch.at(path,end);
            }
            var branch=new Branch(child);
            children.add(branch);
            return branch.at(path,end);
        }
    }

    private final PoseStack transforms=new PoseStack();
    private ModelPart source;
    private Branch root;
    private float low;
    void settle(ModelPart body) {
        low=Float.NEGATIVE_INFINITY;
        if(body==source&&root!=null) {
            measure(root);
        } else {
            if(body!=source) {
                source=body;
                root=new Branch(body);
            }
            body.visit(transforms,(pose,path,i,cube)->{
                if(root!=null&&!root.capture(path,i,cube))root=null;
                measure(pose,cube);
            });
        }
        body.y+=24-16*low;
    }

    private void measure(Branch branch) {
        transforms.pushPose();
        branch.part.translateAndRotate(transforms);
        for(int i=0;i<branch.cubes.size();i++)measure(transforms.last(),branch.cubes.get(i));
        for(int i=0;i<branch.children.size();i++)measure(branch.children.get(i));
        transforms.popPose();
    }

    private void measure(PoseStack.Pose pose,ModelPart.Cube cube) {
        var p=pose.pose();
        // On a complete vanilla box the first two faces are down and up. Two
        // opposite points on the bottom and one on top span all three axes,
        // including any inflation and mirroring applied when the box was baked.
        var sides=cube.polygons;
        if(cube.getClass()==ModelPart.Cube.class&&sides.length==6
                &&sides[0].normal().y()==-1F&&sides[1].normal().y()==1F) {
            var a=sides[0].vertices()[0];
            var b=sides[0].vertices()[2];
            var c=sides[1].vertices()[0];
            // The maximum world Y is the sum of the maximum contributions of each axis.
            float y=Math.max(p.m01()*a.worldX(),p.m01()*b.worldX())
                    +Math.max(p.m11()*a.worldY(),p.m11()*c.worldY())
                    +Math.max(p.m21()*a.worldZ(),p.m21()*b.worldZ())+p.m31();
            low=Math.max(low,y);
            return;
        }
        // A partial face may omit the extreme corner of its bounding box.
        for(var side:sides)for(var v:side.vertices()) {
            float y=p.m01()*v.worldX()+p.m11()*v.worldY()+p.m21()*v.worldZ()+p.m31();
            low=Math.max(low,y);
        }
    }
}
