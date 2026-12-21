package org.realisticworldgen.fabric.fauna;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.ElephantModel;
import org.realisticworldgen.client.ElephantRenderState;
import org.realisticworldgen.fabric.mob.Mind.Need;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.ElephantDustGoal.*;

class ElephantDustTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void bareSoilOrDryGrassOnly() {
        var air=Blocks.AIR.defaultBlockState();
        for(var block:new net.minecraft.world.level.block.Block[]{Blocks.DIRT,Blocks.COARSE_DIRT,Blocks.SAND,Blocks.RED_SAND})
            assertTrue(loose(block.defaultBlockState(),air));
        for(var block:new net.minecraft.world.level.block.Block[]{Blocks.GRASS_BLOCK,Blocks.MUD,Blocks.GRAVEL,Blocks.STONE,Blocks.FARMLAND})
            assertFalse(loose(block.defaultBlockState(),air));
        assertTrue(loose(Blocks.GRASS_BLOCK.defaultBlockState(),Blocks.SHORT_DRY_GRASS.defaultBlockState()));
        assertFalse(open(Blocks.WATER.defaultBlockState()));
        assertFalse(open(Blocks.OAK_FENCE.defaultBlockState()));
    }

    @Test void interruptionByAlertOrCompetingNeedIsUnconditional() {
        for(var need:Need.values())for(var doing:Doing.values()) {
            assertFalse(idle(false,true,need,doing));
            assertFalse(idle(true,false,need,doing));
            assertEquals(doing==Doing.IDLE&&(need==Need.NONE||need==Need.COMPANY),idle(true,true,need,doing));
        }
    }

    @Test void wallLowRoofOrUnloadedNeighborVetoTheEntireLift() {
        Vec3 feet=new Vec3(-.5,70,13.5);
        assertTrue(clear(feet,0,1,p->true));
        assertFalse(clear(feet,0,1,p->p.getZ()<16));
        assertFalse(clear(feet,0,1,p->!p.equals(new BlockPos(-1,71,17))));
        assertFalse(clear(feet,0,1,p->p.getY()<73));
        assertFalse(clear(feet,90,1.15,p->p.getX()>-6));
        assertTrue(clear(feet,90,1.15,p->p.getX()>-8));
    }

    @Test void dustFliesBackOverTheShoulderWithOnlyEightPuffs() {
        int count=0;
        Vec3 last=null;
        for(int t=0;t<=DURATION;t++)if(puff(t)) {
            count++;
            Vec3 p=point(Vec3.ZERO,0,1,t);
            if(t==SCOOP)assertTrue(p.y<.06);
            else {
                assertTrue(p.y>2.6&&p.y<3.9&&p.x<-.4);
                assertTrue(p.z<last.z);
            }
            last=p;
        }
        assertEquals(8,count);
        assertTrue(last.z<.5);
    }

    @Test void dustMeetsTheBakedTrunkAtGroundAndReleaseWithoutClipping() {
        var root=ElephantModel.createBodyLayer().bakeRoot();
        var model=new ElephantModel(root);
        var s=new ElephantRenderState();
        for(int offset=0;offset<12;offset++) {
            s.individual=offset/12F;
            Vec3 previous=null;
            for(int i=0;i<=4*DURATION;i++) {
                float t=i/4F;
                s.ageInTicks=100+t;
                s.dustTime=t;
                s.pose=ElephantRenderState.Pose.DUST;
                model.setupAnim(s);
                var stack=new PoseStack();
                var part=root;
                for(String joint:new String[]{"head","tr1","tr2","tr3"}) {
                    part=part.getChild(joint);
                    part.translateAndRotate(stack);
                }
                var sole=stack.last().pose().transformPosition(new Vector3f(0,9F/16,0));
                Vec3 tip=new Vec3(sole.x,1.5-sole.y,-sole.z);
                if(previous!=null)assertTrue(previous.distanceTo(tip)<.11,"jump "+t);
                previous=tip;
                if(t==SCOOP||t==THROW)for(double scale:new double[]{1,Elephant.BULL_SCALE}) {
                    var emitter=point(Vec3.ZERO,0,scale,(int)t);
                    assertTrue(tip.scale(scale).distanceTo(emitter)<.005,"tip "+tip);
                }
                root.visit(new PoseStack(),(pose,path,index,cube)->{
                    if(!path.contains("/tr"))return;
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        var p=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                        assertTrue(p.y<=1.5F&&p.y>=-2.4F&&Math.abs(p.x)<.75F&&-p.z<4.2F,
                                ()->"outside sweep at "+t+" "+path+" "+p);
                    }
                });
                if(i==0||i==4*DURATION) {
                    s.pose=ElephantRenderState.Pose.IDLE;
                    model.setupAnim(s);
                    var idleStack=new PoseStack();
                    var link=root;
                    for(String joint:new String[]{"head","tr1","tr2","tr3"}) {
                        link=link.getChild(joint);
                        link.translateAndRotate(idleStack);
                    }
                    var idleTip=idleStack.last().pose().transformPosition(new Vector3f(0,9F/16,0));
                    assertTrue(sole.distance(idleTip)<1e-5);
                }
            }
        }
    }
}
