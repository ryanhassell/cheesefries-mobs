package org.realisticworldgen.fabric;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.FlyingFishLantern.*;

class FlyingFishLanternTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final double TOP=10+8D/9;
    private final Map<BlockPos,BlockState> blocks=new HashMap<>();
    private int missing=Integer.MAX_VALUE,reads;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4,"read past the loaded edge");
                    reads++;
                    yield blocks.getOrDefault(p,(p.getY()<=10?Blocks.WATER:Blocks.AIR).defaultBlockState());
                }
                default->throw new AssertionError(m);
            });

    @Test void lampPutAwayAndRowingInterruptTheRise() {
        assertTrue(held(new ItemStack(Holder.direct(Items.LANTERN),1)));
        assertTrue(held(new ItemStack(Holder.direct(Items.SOUL_LANTERN),1)));
        assertFalse(held(new ItemStack(Holder.direct(Items.TORCH),1)));
        assertFalse(held(ItemStack.EMPTY));
        assertTrue(afloat(true,false,new Vec3(.01,.03,0)));
        assertFalse(afloat(true,false,new Vec3(.021,0,0)));
        assertFalse(afloat(true,true,Vec3.ZERO));
        assertFalse(afloat(false,false,Vec3.ZERO));
        assertTrue(calm(false,false,false,.79F));
        assertFalse(calm(true,false,false,0));
        assertFalse(calm(false,true,false,0));
        assertFalse(calm(false,false,true,0));
        assertFalse(calm(false,false,false,.8F));
    }

    @Test void lampCannotOverrideFlightDistanceOrPullUpDeepFish() {
        var fish=new Vec3(.5,9,.5);
        assertFalse(inRange(fish,fish.add(7,2,0)));
        assertTrue(inRange(fish,fish.add(7.25,2,0)));
        assertTrue(inRange(fish,fish.add(0,3.5,9)));
        assertFalse(inRange(fish,fish.add(9.01,1,0)));
        assertFalse(inRange(fish,fish.add(8,3.51,0)));
        assertFalse(inRange(fish,fish.add(8,0,8)));
    }

    @Test void recheckAtTakeoffStopsOnIceWallShoalOrUnloadedEdge() {
        var fish=new Vec3(12.5,8.5,.5);
        var deck=new Vec3(20.5,TOP+.26,.5);
        assertTrue(clear(sea,fish,deck));
        var tip=new Vec3(13.9,TOP+.035,.5);
        assertTrue(clear(sea,tip,deck));
        blocks.put(new BlockPos(18,10,0),Blocks.ICE.defaultBlockState());
        assertFalse(clear(sea,tip,deck));
        blocks.clear();
        blocks.put(new BlockPos(16,11,0),Blocks.GLASS.defaultBlockState());
        assertFalse(clear(sea,tip,deck));
        blocks.clear();
        blocks.put(new BlockPos(13,9,0),Blocks.SAND.defaultBlockState());
        assertFalse(clear(sea,fish,deck));
        blocks.clear();
        assertFalse(clear(sea,fish,deck.add(0,1,0)));
        missing=1;
        assertFalse(clear(sea,tip,deck));
        missing=0;
        reads=0;
        assertFalse(clear(sea,fish,deck));
        assertEquals(0,reads);
    }

    @Test void onlyAnActualDeckContactCountsAsLanding() {
        var hull=AABB.ofSize(new Vec3(0,TOP-.15*.5625,0),1.375,.5625,1.375);
        assertTrue(hull.minY+.15<TOP&&hull.maxY>TOP);
        var fish=AABB.ofSize(new Vec3(0,hull.maxY+.125,0),.35,.25,.35);
        assertTrue(FlyingFish.onDeck(fish,hull));
        assertFalse(FlyingFish.onDeck(fish.move(.9,0,0),hull));
        assertFalse(FlyingFish.onDeck(fish.move(0,0,.9),hull));
        assertFalse(FlyingFish.onDeck(fish.move(0,-.2,0),hull));
    }

    @Test void foldedRunAndLowGlideMeetTheHullAtAllBearings() {
        for(int yaw=0;yaw<360;yaw+=30)
            for(double depth:new double[]{.5,1.5,2.8})
                for(double range:new double[]{7.25,8,9})
                    for(double height:new double[]{.15,.32,.52}) {
                        double angle=Math.toRadians(yaw);
                        var heading=new Vec3(Math.cos(angle),0,Math.sin(angle));
                        var at=new Vec3(.5,TOP-depth,.5);
                        var deck=at.add(heading.scale(range)).add(0,depth+height,0);
                        var hull=Shapes.create(deck.x-.6875,deck.y-.5625,deck.z-.6875,
                                deck.x+.6875,deck.y,deck.z+.6875);
                        var flight=new FlyingFishFlight(heading.x,heading.z,12,false,p->true);
                        reads=0;
                        assertTrue(clear(sea,at,deck));
                        assertTrue(reads<=120);
                        Vec3 velocity=Vec3.ZERO;
                        boolean landed=false;
                        for(int tick=0;tick<48;tick++) {
                            boolean wet=at.y<TOP;
                            boolean release=!wet&&!flight.airborne();
                            if(release)assertTrue(clear(sea,at,deck));
                            var step=flight.next(sea,at,velocity,wet,1,release?deck:null);
                            assertNotNull(step);
                            assertFalse(flight.leadsSchool());
                            assertNull(step.splash());
                            var v=step.motion();
                            var box=AABB.ofSize(at.add(0,.125,0),.35,.25,.35);
                            double dy=hull.collide(Direction.Axis.Y,box,v.y);
                            if(Math.abs(dy-v.y)>1e-7) {
                                assertTrue(flight.airborne()&&v.y<0);
                                assertEquals(deck.y,at.y+dy,1e-6);
                                assertTrue(FlyingFish.onDeck(box.move(v.x,dy,v.z),hull.bounds()));
                                landed=true;
                                break;
                            }
                            at=at.add(v);
                            assertFalse(hull.bounds().intersects(box.move(v).deflate(1e-7)));
                            velocity=step.velocity();
                        }
                        assertTrue(landed,"yaw="+yaw+" depth="+depth+" range="+range+" height="+height);
                    }
    }
}
