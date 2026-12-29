package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Unit;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Walrus.Work;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WalrusPairedTusksTests {
    private final ModelPart root=WalrusModel.createBodyLayer().bakeRoot();
    private final WalrusModel model=new WalrusModel(root);
    private final ModelPart jaw=pad(root);
    private final WalrusRenderState state=new WalrusRenderState();

    private static ModelPart pad(ModelPart root) {
        return root.getChild("body").getChild("neck").getChild("head").getChild("pad");
    }

    private static List<ModelPart.Vertex> vertices(ModelPart part) {
        var mesh=new ArrayList<ModelPart.Vertex>();
        part.visit(new PoseStack(),(pose,path,index,box)->{
            for(var face:box.polygons) mesh.addAll(List.of(face.vertices()));
        });
        return mesh;
    }

    @Test void bothRearSocketsAreInsideThePadAndSeparatedInProfileAtBothAges() {
        for(boolean calf:new boolean[]{false,true,false}) {
            state.pairedExtraTusks=true;
            state.isBaby=calf;
            state.ageScale=calf?.5F:1;
            model.setupAnim(state);
            for(String side:List.of("L","R")) {
                var front=jaw.getChild("tooth"+side);
                var back=jaw.getChild("backTooth"+side);
                assertTrue(front.visible&&back.visible);
                assertEquals(vertices(front),vertices(back),"same ivory faces and UVs");
                assertEquals(24,vertices(back).size());
                assertEquals(calf?.22F:1,back.yScale);
                assertEquals(front.y,back.y);
                assertEquals(front.x,back.x,.1F);
                assertTrue(front.z-front.zScale-Math.abs(front.xRot)>-5);
                assertTrue(back.z+back.zScale<0);
                float tip=front.z+front.zScale+6*front.yScale*(float)Math.sin(front.xRot);
                assertTrue(back.z-back.zScale-tip>.55F,"air between front and rear canine");
            }
        }
        assertEquals(-jaw.getChild("backToothL").x,jaw.getChild("backToothR").x);
        assertEquals(-jaw.getChild("backToothL").zRot,jaw.getChild("backToothR").zRot);
    }

    @Test void rareCalfAndAdultNeverMoveTheNextOrdinaryAnimalsJawOrFloor() {
        state.hauled=1;
        state.doze=1;
        state.heapLean=1;
        state.ageInTicks=56.5F;
        model.setupAnim(state);
        var expected=positions(root);
        for(boolean calf:new boolean[]{true,false,true}) {
            state.pairedExtraTusks=true;
            state.isBaby=calf;
            state.ageScale=calf?.5F:1;
            model.setupAnim(state);
            state.pairedExtraTusks=state.isBaby=false;
            state.ageScale=1;
            model.setupAnim(state);
            assertFalse(jaw.getChild("backToothL").visible);
            assertFalse(jaw.getChild("backToothR").visible);
            assertEquals(-3,jaw.getChild("toothL").z);
            assertEquals(1,jaw.getChild("toothR").zScale);
            assertEquals(expected,positions(root));
        }
    }

    private static List<Matrix4f> positions(ModelPart root) {
        var out=new ArrayList<Matrix4f>();
        root.visit(new PoseStack(),(p,path,i,b)->out.add(new Matrix4f(p.pose())));
        return out;
    }

    @Test void switchingStudyFormsPreservesAllEarlierAnimals() {
        for(String form:List.of("base","shiny","base")) {
            var muzzle=pad(FaunaStudies.build("walrus",form));
            assertTrue(muzzle.getChild("toothL").visible&&muzzle.getChild("toothR").visible);
            assertEquals(form.equals("shiny"),muzzle.getChild("backToothL").visible);
            assertEquals(form.equals("shiny"),muzzle.getChild("backToothR").visible);
        }
        assertEquals(14,FaunaStudyView.openingPitch("walrus","base"));
        assertEquals(-68,FaunaStudyView.openingPitch("walrus","shiny"));
        assertEquals(14,FaunaStudyView.openingPitch("giraffe","shiny"));
        assertEquals(42,FaunaStudyView.openingPitch("narwhal","shiny"));
    }

    @Test void theOpeningStudyAndIndexShowAirBehindEachFrontTusk() {
        var frame=new FaunaStudyView.Frame("walrus","shiny");
        for(int h:new int[]{24,72,134}) {
            if(h==24) frame.portrait(-54,h,h);
            else {
                frame.fit(23,12,124,h);
                frame.fit(-52,124,h);
            }
            frame.model.setupAnim(Unit.INSTANCE);
            for(String side:List.of("L","R")) {
                float[] limits={-Float.MAX_VALUE,Float.MAX_VALUE};
                frame.incline.visit(new PoseStack(),(p,path,i,cube)->{
                    boolean front=path.endsWith("/tooth"+side);
                    if(!front&&!path.endsWith("/backTooth"+side)) return;
                    var point=new Vector3f();
                    for(var face:cube.polygons) for(var v:face.vertices()) {
                        float x=p.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point).x;
                        if(front) limits[0]=Math.max(limits[0],x);
                        else limits[1]=Math.min(limits[1],x);
                    }
                });
                float gap=(limits[1]-limits[0])*frame.zoom;
                assertTrue(Float.isFinite(gap)&&gap>0,()->"profile overlap "+side+" at height "+h);
            }
        }
    }

    // Face normals and cross products of the edges are the separating axes of two transformed boxes.
    // This also covers the small, nonuniform breathing stretch inherited from the neck.
    private record Box(String name,Vector3f center,Vector3f[] edge) {
        Box(String name,Matrix4f m,ModelPart.Cube b) {
            this(name,m.transformPosition((b.minX+b.maxX)/32,(b.minY+b.maxY)/32,(b.minZ+b.maxZ)/32,new Vector3f()),
                    new Vector3f[]{m.transformDirection((b.maxX-b.minX)/32,0,0,new Vector3f()),
                            m.transformDirection(0,(b.maxY-b.minY)/32,0,new Vector3f()),
                            m.transformDirection(0,0,(b.maxZ-b.minZ)/32,new Vector3f())});
        }
        float extent(Vector3f axis) {
            return Math.abs(edge[0].dot(axis))+Math.abs(edge[1].dot(axis))+Math.abs(edge[2].dot(axis));
        }
        boolean separate(Box other,Vector3f axis) {
            return Math.abs(center.dot(axis)-other.center.dot(axis))>extent(axis)+other.extent(axis);
        }
        boolean clears(Box other) {
            var axis=new Vector3f();
            for(int i=0;i<3;i++) {
                if(separate(other,edge[i].cross(edge[(i+1)%3],axis))) return true;
                if(separate(other,other.edge[i].cross(other.edge[(i+1)%3],axis))) return true;
                for(var v:other.edge) if(separate(other,edge[i].cross(v,axis))) return true;
            }
            return false;
        }
    }

    @Test void allFourTeethClearTheFlippersNeckAndFloorAcrossWorkAndRest() {
        var down=new Vector3f(0,1,0);
        for(boolean calf:new boolean[]{false,true}) for(var work:Work.values()) for(int i=0;i<128;i++) {
            var s=new WalrusRenderState();
            s.pairedExtraTusks=true;
            s.work=work;
            s.isBaby=calf;
            s.ageScale=calf?.5F:1;
            s.individual=.77F;
            s.ageInTicks=i+101.5F;
            s.walkAnimationPos=.08F*i;
            s.hauled=switch(work) {case HAUL,SHOVE,BELLOW,SPAR->1;default->0;};
            float amount=Math.min(1,Math.min(i,127-i)/12F);
            switch(work) {
                case ROOT -> s.root=amount;
                case DIVE -> s.dive=amount;
                case SPAR -> s.spar=amount;
                case BELLOW -> s.bellow=amount;
                case SHOVE -> s.shove=amount;
                case THREAT -> s.threat=amount;
                case LEVER -> s.lever=amount;
                case HAUL -> {
                    if(i<32) s.shelter=(i%2==0?1:-1)*amount;
                    else if(i<96) s.heapLean=s.doze=amount;
                    else s.walkAnimationSpeed=amount;
                }
                default -> s.walkAnimationSpeed=amount;
            }
            model.setupAnim(s);
            var boxes=new ArrayList<Box>();
            root.visit(new PoseStack(),(p,path,index,b)->boxes.add(new Box(path,p.pose(),b)));
            float bottom=-100;
            for(var box:boxes) {
                bottom=Math.max(bottom,box.center.y+box.extent(down));
                if(!box.name.contains("/backTooth")&&!box.name.contains("/tooth")) continue;
                for(var other:boxes) {
                    if(other==box||other.name.endsWith("/pad")||other.name.endsWith("/head")) continue;
                    assertTrue(box.clears(other),()->work+" "+s.ageInTicks+" "+box.name+" crossed "+other.name);
                }
            }
            assertTrue(bottom<=1.50001F);
            if(s.hauled==1||s.root==1) assertEquals(1.5F,bottom,.00001F);
        }
    }
}
