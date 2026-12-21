package org.realisticworldgen.fabric.mob;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.BrownBearModel;
import org.realisticworldgen.client.BrownBearRenderState;

import static org.junit.jupiter.api.Assertions.*;

class BearBarkContactTests {
    private static final BlockPos TREE=new BlockPos(-16,65,-1);

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void slopeChangesTheLogAndClawsAlternateOnEveryFace() {
        for(var side:Direction.Plane.HORIZONTAL)for(int rise=-1;rise<=1;rise++) {
            var feet=TREE.relative(side).above(rise);
            for(int i=-1;i<5;i++) {
                var hit=RubTreeGoal.contact(TREE,feet,i,1);
                var middle=Vec3.atCenterOf(feet).relative(side.getOpposite(),.46);
                var tangent=side.getClockWise();
                var expected=middle.relative(tangent,i<0?0:i%2==0?5/16D:-5/16D);
                assertEquals(expected.x,hit.x,1e-6);
                assertEquals(expected.z,hit.z,1e-6);
                assertEquals(TREE.getY()+rise+1,(int)Math.floor(hit.y));
                assertEquals(feet.above(),BlockPos.containing(hit));
            }
        }
    }

    @Test void actualLeadingCornersMeetTheFlecksOnBothAdultModels() {
        assertArrayEquals(BrownBearModel.RAKE_TICKS,BarkStrip.RAKE_TICKS);
        var stack=new PoseStack();
        var point=new Vector3f();
        for(boolean black:new boolean[]{false,true}) {
            var root=BrownBearModel.createBodyLayer(black).bakeRoot();
            var model=new BrownBearModel(root,false);
            var s=new BrownBearRenderState();
            s.black=black;
            for(float fat:new float[]{0,.35F,1})for(int strike=-1;strike<5;strike++) {
                int tick=strike<0?64:BarkStrip.RAKE_TICKS[strike];
                s.fat=fat;
                s.ageInTicks=tick;
                s.rub=strike<0?1:0;
                s.mark=1-s.rub;
                s.phase=(int)((tick-1F)/BarkStrip.RAKE_LENGTH*100)/100F;
                model.setupAnim(s);
                boolean rub=strike<0;
                String part=rub?"/body":"/leg"+strike%2;
                float[] tip={0,0,0,0};
                root.visit(stack,(pose,path,index,cube)->{
                    if(!path.endsWith(part)||rub&&index!=1)return;
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point).mul(16);
                        float reach=rub?point.z:-point.z;
                        if(reach>tip[0]+.001F) {tip[0]=reach;tip[1]=tip[2]=tip[3]=0;}
                        if(reach>=tip[0]-.001F) {tip[1]+=point.x;tip[2]+=24-point.y;tip[3]++;}
                    }
                });
                var hit=RubTreeGoal.contact(TREE,TREE.north(),strike,1);
                assertEquals(8,tip[0],.01);
                assertEquals(tip[1]/tip[3],(hit.x-TREE.getX()-.5)*16,.5);
                assertEquals(tip[2]/tip[3],(hit.y-TREE.getY())*16,.4);
            }
        }
    }

    @Test void noShoulderKnocksWhileRisingOrSteppingAway() {
        for(int duration=120;duration<=200;duration++) {
            int beats=0;
            for(int t=1;t<=duration;t++)if(RubTreeGoal.shoulderBeat(t,duration)) {
                assertEquals(0,t%16);
                float phase=(int)((t-1F)/duration*100)/100F;
                assertTrue(phase>=.17F&&phase<=.8F);
                beats++;
            }
            assertTrue(beats>=4);
        }
    }

    @Test void lowCanopyOrWaterInterruptsAnOtherwiseOpenStand() {
        var feet=TREE.north();
        var air=Blocks.AIR.defaultBlockState();
        BlockState[] cells={air,air,air};
        var level=(BlockGetter)Proxy.newProxyInstance(BlockGetter.class.getClassLoader(),new Class<?>[]{BlockGetter.class},
                (proxy,method,args)->{
                    assertEquals("getBlockState",method.getName());
                    var p=(BlockPos)args[0];
                    assertEquals(feet.atY(p.getY()),p);
                    return cells[p.getY()-feet.getY()];
                });
        assertTrue(RubTreeGoal.roomToRear(level,feet));
        for(var block:new net.minecraft.world.level.block.Block[]{Blocks.STONE,Blocks.OAK_LEAVES,Blocks.OAK_LOG,Blocks.WATER}) {
            cells[2]=block.defaultBlockState();
            assertFalse(RubTreeGoal.roomToRear(level,feet));
        }
        cells[2]=air;
        assertTrue(RubTreeGoal.roomToRear(level,feet));
    }
}
