package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.BirdFlock;

import static org.junit.jupiter.api.Assertions.*;

class RockDoveFlightPoseTests {
    private final RockDoveModel model=new RockDoveModel(RockDoveModel.createBodyLayer().bakeRoot());
    private final FlockRenderState state=new FlockRenderState();

    private void fly(BirdFlock.Mode mode,float yaw,int seed,float spread,float t) {
        FlockRenderer.fill(state,mode,20,seed,3,Direction.NORTH,yaw,0,mode==BirdFlock.Mode.WHEEL?.28F:.32F);
        state.ageInTicks=t;
        state.doveSpread=spread;
        state.doveOrbit=t%200;
        model.setupAnim(state);
    }

    @Test void feedingHopsLeadWithTheBillAndLeaveRestingBirdsAlone() {
        FlockRenderer.fill(state,BirdFlock.Mode.FEED,6,847,5,Direction.UP,0,0,0);
        float[] x=new float[6],z=new float[6];
        boolean[] raised=new boolean[6];
        int seen=0;
        for(int tick=0;tick<=150;tick++) {
            state.ageInTicks=tick;
            model.setupAnim(state);
            for(int i=0;i<6;i++) {
                var g=model.root().getChild("m"+i);
                float dx=g.x-x[i],dz=g.z-z[i];
                // Both vectors are measured in model space, before the same world reflection.
                if(raised[i]&&g.y<23&&Math.hypot(dx,dz)>.02) {
                    var bill=new Vector3f(Float.NaN);
                    var tail=new Vector3f(Float.NaN);
                    g.visit(new PoseStack(),(pose,path,index,box)->{
                        if(path.endsWith("/bill")||path.endsWith("/tail"))
                            pose.pose().transformPosition((box.minX+box.maxX)/32,(box.minY+box.maxY)/32,
                                    (box.minZ+box.maxZ)/32,path.endsWith("/bill")?bill:tail);
                    });
                    bill.sub(tail);
                    double dot=(dx*bill.x+dz*bill.z)/(Math.hypot(dx,dz)*Math.hypot(bill.x,bill.z));
                    assertTrue(dot>.95,"hop reversal at tick "+tick+" bird "+i+" alignment "+dot);
                    seen|=1<<i;
                }
                raised[i]=g.y<23;
                x[i]=g.x;
                z[i]=g.z;
            }
        }
        assertEquals(63,seen,"every member hopped");

        // A wing twitch at the wall must never turn the bird around.
        FlockRenderer.fill(state,BirdFlock.Mode.ROOST,6,847,5,Direction.NORTH,0,0,0);
        float yaw=0;
        for(int tick=0;tick<60;tick++) {
            state.ageInTicks=tick;
            model.setupAnim(state);
            var g=model.root().getChild("m0");
            if(tick==0)yaw=g.yRot;
            assertEquals(yaw,g.yRot);
        }
    }

    @Test void billLeadsTheActualPathOnBothSidesOfTheYawBoundary() {
        for(int kind=0;kind<3;kind++)for(float yaw:new float[]{0,90,-90,179.99F,-179.99F})for(int seed:new int[]{3,7}) {
            var mode=kind==0?BirdFlock.Mode.WHEEL:BirdFlock.Mode.STREAM;
            float loose=kind==2?1:0;
            fly(mode,yaw,seed,loose,199.875F);
            float[] x=new float[20],z=new float[20];
            for(int i=0;i<20;i++) {
                var group=model.root().getChild("m"+i);
                x[i]=group.x/16;
                z[i]=-group.z/16;
            }
            fly(mode,yaw,seed,loose,200.125F);
            for(int i=0;i<20;i++) {
                var group=model.root().getChild("m"+i);
                float vx=state.fx*state.speed+4*(group.x/16-x[i]);
                float vz=state.fz*state.speed+4*(-group.z/16-z[i]);
                var tail=FlockDraw.facingInWorld(group.yRot,0);
                double alignment=-(vx*tail[0]+vz*tail[1])/Math.hypot(vx,vz);
                assertTrue(alignment>.995,"bill alignment "+alignment+" mode "+mode+" loose "+loose+" yaw "+yaw+" bird "+i);
            }
        }
    }

    @Test void diversionOpensBeyondAnAlarmWheelWithoutPoppingOrStacking() {
        float[] x=new float[20],y=new float[20],z=new float[20];
        for(int seed=0;seed<8;seed++) {
            for(int i=0;i<=240;i++) {
                float f=Math.min(1,Math.min(i,240-i)/40F);
                float loose=f*f*(3-2*f);
                state.doveChange=(i<40?1:i>200?-1:0)*6*f*(1-f)/40;
                fly(BirdFlock.Mode.STREAM,178,seed,loose,i);
                double radius=0;
                for(int j=0;j<20;j++) {
                    var g=model.root().getChild("m"+j);
                    float nextX=g.x/16,nextY=(24-g.y)/16,nextZ=-g.z/16;
                    if(i>0)assertTrue(distance(x[j]-nextX,y[j]-nextY,z[j]-nextZ)<.45);
                    x[j]=nextX;y[j]=nextY;z[j]=nextZ;
                    radius+=Math.hypot(nextX,nextZ);
                    if(loose==1)for(int k=0;k<j;k++)
                        assertTrue(distance(x[j]-x[k],y[j]-y[k],z[j]-z[k])>.65);
                }
                if(loose==1)assertTrue(radius/20>3.1);
                if(loose==0)assertTrue(radius/20<3.1);
            }
        }
    }

    @Test void alarmRoostAndFeedingDiscardResidualSpread() {
        for(var mode:new BirdFlock.Mode[]{BirdFlock.Mode.WHEEL,BirdFlock.Mode.ROOST,BirdFlock.Mode.FEED}) {
            state.doveChange=.035F;
            fly(mode,178,0,1,33);
            var after=model.root().getAllParts().stream().map(p->p.storePose()).toList();
            state.doveChange=0;
            fly(mode,178,0,0,33);
            assertEquals(after,model.root().getAllParts().stream().map(p->p.storePose()).toList());
        }
    }

    private static double distance(float x,float y,float z) {return Math.sqrt(x*x+y*y+z*z);}

    @Test void onlyTheCommuteExtendsToTheBriefsViewingDistance() {
        var member=model.root().getChild("m0");
        for(var mode:BirdFlock.Mode.values()) {
            state.distanceToCameraSq=96*96;
            fly(mode,0,9,1,3);
            assertEquals(mode==BirdFlock.Mode.STREAM,member.visible);
            state.distanceToCameraSq=97*97;
            fly(mode,0,9,1,3);
            assertFalse(member.visible);
        }
    }
}
