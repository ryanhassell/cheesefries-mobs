package org.realisticworldgen.fabric;

import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class NarwhalReplyTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void aSingleWhistleFitsInEitherTickOrderAndNeverWaitsForAFrozenCaller() {
        for(int offset:new int[]{-1,0,1}) {
            var reply=new NarwhalReply(5,600,90,1);
            int calls=0;
            for(int t=0;t<100;t++) {
                var cue=reply.cue(600+t,90+t+offset);
                assertEquals(t<NarwhalReply.END,cue!=NarwhalReply.Cue.STOP);
                if(cue==NarwhalReply.Cue.WHISTLE) {
                    assertEquals(16,t);
                    calls++;
                }
            }
            assertEquals(1,calls);
            assertEquals(NarwhalReply.Cue.STOP,reply.cue(599,90));
            assertEquals(NarwhalReply.Cue.STOP,reply.cue(600+NarwhalReply.DELAY,90));
            assertEquals(NarwhalReply.Cue.STOP,reply.cue(600,90+NarwhalReply.DELAY));
        }
        assertFalse(NarwhalReply.dueSoon(NarwhalReply.END));
        assertTrue(NarwhalReply.dueSoon(Narwhal.POD_EVERY/2));
        assertFalse(NarwhalReply.dueSoon(Narwhal.POD_EVERY));
    }

    @Test void onlyAnswerOnTheNearFlankAndNeverReverseAcrossThePod() {
        for(int yaw=0;yaw<360;yaw+=15) {
            var f=Vec3.directionFromRotation(0,yaw);
            var left=new Vec3(f.z,0,-f.x);
            for(int sign:new int[]{-1,1}) {
                var side=left.scale(5*sign);
                assertEquals(sign,NarwhalReply.side(f,side));
                assertEquals(sign,NarwhalReply.side(f,side.add(f.scale(6))));
                assertEquals(0,NarwhalReply.side(f,side.subtract(f.scale(6))));
                assertEquals(0,NarwhalReply.side(f,side.add(0,4.1,0)));
                assertEquals(0,NarwhalReply.side(f,side.scale(.55)));
                assertEquals(0,NarwhalReply.side(f,side.scale(3)));
            }
            assertEquals(0,NarwhalReply.side(f,f.scale(5)));
        }
    }

    @Test void surfacingOrHuntingUnwindsInsteadOfSnapping() {
        for(var work:Narwhal.Work.values()) {
            if(work==Narwhal.Work.ANSWER_LEFT||work==Narwhal.Work.ANSWER_RIGHT) continue;
            for(int sign:new int[]{-1,1}) {
                float v=0;
                for(int i=0;i<12;i++) v=NarwhalReply.turn(v,sign==1?Narwhal.Work.ANSWER_LEFT:Narwhal.Work.ANSWER_RIGHT);
                assertEquals(sign,v,.001);
                for(int i=0;i<11;i++) {
                    float next=NarwhalReply.turn(v,work);
                    assertTrue(Math.abs(v-next)<.101&&sign*next>=0);
                    v=next;
                }
                assertEquals(0,v);
            }
        }
    }

    public static AABB envelope(boolean tusked) {
        return NarwhalReply.sweep(Vec3.ZERO,new Vec3(0,0,1),tusked);
    }

    @Test void iceInTheTuskArcAndUnloadedSightLinesInterruptTheExchange() {
        var reads=new AtomicInteger();
        var caller=new Vec3(-8,0,-2);
        var ice=new BlockPos(1,0,4);
        var water=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),new Class<?>[]{LevelReader.class},
                (proxy,method,args)->switch(method.getName()) {
                    case "hasChunksAt"->{
                        var min=(BlockPos)args[0];
                        var max=(BlockPos)args[1];
                        assertTrue(min.getZ()<=-3&&max.getZ()>=2);
                        yield min.getX()>=-9;
                    }
                    case "getBlockState"->{
                        reads.incrementAndGet();
                        yield (ice.equals(args[0])?Blocks.ICE:Blocks.WATER).defaultBlockState();
                    }
                    default->throw new AssertionError(method);
                });
        assertFalse(NarwhalReply.clear(water,envelope(true),caller.add(-4,0,0)));
        assertEquals(0,reads.get(),"no reads through unloaded chunks");
        assertTrue(NarwhalReply.clear(water,envelope(false),caller));
        assertFalse(NarwhalReply.clear(water,envelope(true),caller));
    }
}
