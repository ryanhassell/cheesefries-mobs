package org.realisticworldgen.fabric.mob;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.CuttlefishRules;
import org.realisticworldgen.fabric.fauna.FoodWeb;
import static org.junit.jupiter.api.Assertions.*;

class ReefInkTurnTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** Run the strike's actual meal and stop branches with the cuttlefish ink clock.
     * Substitute the entity callbacks, so no server, registry mutations or spawned mobs are needed. */
    private static final class Bite extends ReefStrikeGoal {
        final CuttlefishRules.Escape ink=new CuttlefishRules.Escape();
        final RandomSource rng=RandomSource.create(91);
        long time=100;
        boolean eligible=true,windup,charge;
        int turns,meals,sated,shakes,bursts,attempts;
        Bite() {super(null);}
        @Override protected long now() {return time;}
        @Override protected RandomSource random() {return rng;}
        @Override protected boolean night() {return true;}
        @Override protected boolean accepts(LivingEntity fish) {return eligible;}
        @Override protected boolean repelled(LivingEntity fish) {
            if(!ink.ink().ready(time))return false;
            var result=ink.struck(time,CuttlefishRules.By.MOB);
            assertTrue(result.jet()&&result.cancelled()&&result.inked());
            attempts++;
            bursts++;
            return true;
        }
        @Override protected void publish(boolean tell,boolean strike) {windup=tell;charge=strike;}
        @Override protected void breakAway(LivingEntity fish) {turns++;}
        @Override protected void consume(LivingEntity fish) {
            attempts++;
            assertFalse(ink.struck(time,CuttlefishRules.By.MOB).cancelled());
            meals++;
        }
        @Override protected void sate(int ticks) {sated=ticks;}
        @Override protected void took(LivingEntity fish) {shakes++;}
    }

    @Test void chargedInkBreaksTheStrikeWithoutCountingAMealAndOnlyTheShortRestApplies() {
        var bite=new Bite();
        bite.start();
        assertTrue(bite.windup);
        bite.eat(null);
        assertFalse(bite.telling()||bite.lunging()||bite.windup||bite.charge);
        assertEquals(1,bite.attempts);
        assertEquals(1,bite.bursts);
        assertEquals(1,bite.turns);
        assertEquals(0,bite.meals);
        assertEquals(0,bite.shakes);
        assertEquals(0,bite.sated);
        bite.stop();
        int rest=bite.cooldownLeft();
        assertTrue(rest>=200&&rest<=400);
        assertFalse(bite.scanDue());
        bite.time+=rest;
        assertTrue(bite.scanDue());
        bite.eat(null);
        assertEquals(2,bite.attempts);
        assertEquals(1,bite.meals);
        assertEquals(1,bite.turns);
        assertEquals(1,bite.shakes);
        assertTrue(bite.sated>=1200&&bite.sated<=2400);
    }

    @Test void protectedPreyCannotSpendInkAndRechargeWorksAtSixHundred() {
        assertTrue(ReefStrikeGoal.takes(FoodWeb.REEF_SHARK,FoodWeb.CUTTLEFISH,1,true,false,true,false));
        assertFalse(ReefStrikeGoal.takes(FoodWeb.REEF_SHARK,FoodWeb.CUTTLEFISH,1,true,false,true,true));
        assertFalse(ReefStrikeGoal.takes(FoodWeb.REEF_SHARK,FoodWeb.CUTTLEFISH,1,true,false,false,false));
        var bite=new Bite();
        bite.eligible=false;
        bite.eat(null);
        assertEquals(0,bite.attempts);
        bite.eligible=true;
        bite.eat(null);
        assertFalse(bite.ink.ink().ready(699));
        bite.time=700;
        bite.eat(null);
        assertEquals(2,bite.turns);
        assertEquals(2,bite.bursts);
        assertEquals(0,bite.meals);
    }

    private final Map<BlockPos,BlockState> bed=new HashMap<>();
    private boolean east=true;
    private int reads;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt" -> east||((BlockPos)args[0]).getX()<16;
                case "getBlockState" -> {
                    var p=(BlockPos)args[0];
                    assertTrue(east||p.getX()<16);
                    reads++;
                    yield bed.getOrDefault(p,Blocks.WATER.defaultBlockState());
                }
                default -> throw new AssertionError(m);
            });
    private static final AABB BODY=new AABB(15.2,42.1,7.2,15.8,42.45,7.8);

    @Test void tenTickTurnMirrorsTheCloudAndSlowsTowardsCruise() {
        for(int side:new int[]{-1,1}) {
            reads=0;
            var ink=new Vec3(side,0,1);
            var turn=ReefInkTurn.begin(sea,BODY,ink,0,80);
            assertNotNull(turn);
            AABB body=BODY;
            float previous=0;
            double speed=.15;
            for(int t=80;t<90;t++) {
                float yaw=turn.bearing(t);
                assertTrue(Math.abs(yaw-previous)<10);
                previous=yaw;
                var delta=turn.step(sea,body,t);
                assertNotNull(delta);
                assertTrue(delta.x*side<0);
                assertEquals(0,delta.y);
                assertTrue(delta.horizontalDistance()<speed);
                speed=delta.horizontalDistance();
                body=body.move(delta);
            }
            assertEquals(64*side,previous,.001);
            assertTrue(Math.abs(body.getCenter().x-BODY.getCenter().x)>.35);
            assertTrue(reads<100);
            int count=reads;
            assertNull(turn.step(sea,body,90));
            assertEquals(count,reads);
        }
    }

    @Test void checksTheOtherSideButNeverEntersAnUnloadedColumn() {
        east=false;
        var turn=ReefInkTurn.begin(sea,BODY,new Vec3(-1,0,1),0,1);
        assertNotNull(turn);
        assertTrue(turn.bearing(3)>0);
        bed.put(new BlockPos(14,42,7),Blocks.STONE.defaultBlockState());
        assertNull(ReefInkTurn.begin(sea,BODY,Vec3.ZERO,0,1));
        assertNull(turn.step(sea,BODY,8));
    }

    @Test void obstacleOrLostWaterAfterAChargeAbortsBeforeTheNextMove() {
        var body=BODY.move(0,.7,0);
        for(var block:new BlockState[]{Blocks.AIR.defaultBlockState(),Blocks.ICE.defaultBlockState(),
                Blocks.OAK_FENCE.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true),
                Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL,7)}) {
            bed.clear();
            var turn=ReefInkTurn.begin(sea,body,Vec3.ZERO,0,1);
            assertNotNull(turn);
            assertNotNull(turn.step(sea,body,1));
            bed.put(new BlockPos(15,43,8),block);
            assertNull(turn.step(sea,body,2));
        }
    }
}
