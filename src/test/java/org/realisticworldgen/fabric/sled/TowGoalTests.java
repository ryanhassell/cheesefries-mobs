package org.realisticworldgen.fabric.sled;

import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.ScatterGoal;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.sled.TowGoal.*;
import static org.realisticworldgen.fabric.sled.TowGoal.Passage.*;

class TowGoalTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void aPreviouslyFleeingReindeerYieldsOnlyWithAResolvedHitch() {
        var selector = new GoalSelector();
        // Replace the random escape route with a continuous threat. Keep ScatterGoal's
        // actual flags and interrupt policy and the real vanilla priority arbitration.
        var flee = new ScatterGoal(null, 1, 8, 100, e -> true) {
            int starts, stops;
            @Override public boolean canUse() { return true; }
            @Override public boolean canContinueToUse() { return true; }
            @Override public void start() { starts++; }
            @Override public void stop() { stops++; }
            @Override public void tick() {}
        };
        var hitch = new Goal() {
            boolean linked;
            int ticks;
            @Override public boolean canUse() { return linked; }
            @Override public void tick() { ticks++; }
        };
        hitch.setFlags(EnumSet.of(Goal.Flag.MOVE));
        selector.addGoal(1, flee);
        selector.addGoal(0, hitch);
        selector.tick();
        hitch.linked = true;
        selector.tick();
        assertEquals(0, hitch.ticks, "priority alone cannot interrupt scatter");
        hitch.linked = false;
        guardScatter(selector, hitch::canUse);
        selector.tick();
        assertEquals(1, flee.starts);
        assertEquals(0, flee.stops);
        assertSame(flee, selector.getAvailableGoals().iterator().next().getGoal());
        for (int cycle = 1; cycle <= 3; cycle++) {
            hitch.linked = true;
            selector.tick();
            selector.tick();
            assertEquals(cycle * 2, hitch.ticks);
            assertEquals(cycle, flee.stops);
            hitch.linked = false;
            selector.tick();
            assertEquals(cycle + 1, flee.starts);
        }
        selector.removeGoal(flee);
        assertEquals(1, selector.getAvailableGoals().size());
        assertEquals(4, flee.stops);
    }

    @Test void atSlotSignedVelocityUsesMinecraftYawAndIgnoresVerticalSeparation() {
        assertEquals(.48, steer(0, 0, 0, .48).z, 1e-9);
        assertEquals(-.42, steer(0, 0, 90, .42).x, 1e-9);
        assertEquals(.09, steer(0, 0, 180, -.09).z, 1e-9);
        for (int yaw = -360; yaw <= 360; yaw += 5) {
            var v = steer(-6, 8, yaw, .48);
            assertEquals(.48, v.length(), 1e-9);
            assertEquals(0, v.y);
        }
        assertEquals(Vec3.ZERO, steer(Double.NaN, 0, 0, .48));
        assertEquals(Vec3.ZERO, steer(1, 0, Float.NaN, .25));
        assertEquals(Vec3.ZERO, steer(1, 0, 0, Double.POSITIVE_INFINITY));
    }

    @Test void straightIceCruiseThenStationarySlotDoesNotHuntOrOvershoot() {
        double actual = 0, slot = 0;
        for (int tick = 0; tick < 100; tick++) {
            actual += steer(0, slot - actual, 0, .48).z;
            slot += .48;
        }
        assertEquals(48, actual, 1e-9);
        assertEquals(Vec3.ZERO, steer(0, slot - actual, 0, 0));
        for (double gap : new double[]{-5, -.15, .02, .3, 7}) {
            for (int i = 0; i < 50; i++) {
                double dz = steer(0, gap, 0, 0).z;
                assertTrue(Math.abs(dz) <= .24 + 1e-9);
                assertTrue(dz * gap >= 0 && Math.abs(dz) <= Math.abs(gap));
                gap -= dz;
            }
            assertTrue(Math.abs(gap) < .03);
            assertEquals(Vec3.ZERO, steer(0, gap, 0, 0));
        }
    }

    private final Map<BlockPos, BlockState> blocks = new HashMap<>();
    private int missing = Integer.MIN_VALUE;
    private final LevelReader level = (LevelReader) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{LevelReader.class}, (proxy, method, args) -> {
                if (method.getName().equals("hasChunk"))
                    return (int) args[0] != missing || (int) args[1] != missing;
                assertEquals("getBlockState", method.getName());
                BlockPos p = (BlockPos) args[0];
                assertFalse((p.getX() >> 4) == missing && (p.getZ() >> 4) == missing, "unloaded read");
                return blocks.getOrDefault(p, (p.getY() == 63 ? Blocks.ICE : Blocks.AIR).defaultBlockState());
            });

    private static final Vec3 EAST = new Vec3(.48, 0, 0);
    private static final AABB WOLF = new AABB(.2, 64, .2, .8, 64.85, .8);
    private static final AABB DEER = new AABB(.025, 64, .025, .975, 65.85, .975);
    private static final BlockPos NEXT = new BlockPos(1, 64, 0);

    @Test void stepUpReservesActualHeadroomAndDoesNotRepeatMidair() {
        blocks.put(NEXT, Blocks.SNOW_BLOCK.defaultBlockState());
        assertEquals(JUMP, passage(level, WOLF, EAST, .6, true));
        assertEquals(JUMP, passage(level, DEER, EAST, .6, true));
        for (double rise : new double[]{.42, .75, 1.01, 1.252}) {
            assertEquals(WALK, passage(level, DEER.move(0, rise, 0), EAST, .6, false));
        }
        blocks.put(new BlockPos(0, 67, 0), Blocks.STONE.defaultBlockState());
        assertEquals(BLOCKED, passage(level, DEER, EAST, .6, true));
        assertEquals(JUMP, passage(level, WOLF, EAST, .6, true));
        blocks.put(NEXT.above(), Blocks.STONE.defaultBlockState());
        assertEquals(BLOCKED, passage(level, WOLF, EAST, .6, true));
    }

    @Test void naturalSnowCollisionLayersAndIceAboveWater() {
        blocks.put(NEXT.below(2), Blocks.WATER.defaultBlockState());
        for (int layers = 1; layers <= 8; layers++) {
            blocks.put(NEXT, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, layers));
            assertEquals(layers <= 5 ? WALK : JUMP, passage(level, WOLF, EAST, .6, true));
        }
        blocks.remove(NEXT);
        assertEquals(WALK, passage(level, DEER, EAST, .6, true));
        blocks.remove(NEXT.below(2));
        blocks.put(NEXT.below(), Blocks.AIR.defaultBlockState());
        assertEquals(BLOCKED, passage(level, WOLF, EAST, .6, true));
        blocks.put(NEXT.below(2), Blocks.PACKED_ICE.defaultBlockState());
        assertEquals(WALK, passage(level, WOLF, EAST, .6, true));
        blocks.put(NEXT.below(2), Blocks.AIR.defaultBlockState());
        blocks.put(NEXT.below(3), Blocks.PACKED_ICE.defaultBlockState());
        assertEquals(BLOCKED, passage(level, WOLF, EAST, .6, true));
    }

    @Test void anExistingOverhangCanBackOutButCannotAdvanceAcrossTheEdge() {
        blocks.put(NEXT.below(), Blocks.AIR.defaultBlockState());
        AABB rim = WOLF.move(.33, 0, 0);
        assertEquals(BLOCKED, passage(level, rim, EAST, .6, true));
        assertEquals(WALK, passage(level, rim, new Vec3(-.09, 0, 0), .6, true));
        assertEquals(BLOCKED, passage(level, rim, new Vec3(0, 0, .09), .6, true));
    }

    @Test void hazardsAreRejectedAtFootAndFloorEvenBeforeCenterCrosses() {
        for (var block : new Block[]{Blocks.LAVA, Blocks.FIRE,
                Blocks.CAMPFIRE, Blocks.POWDER_SNOW, Blocks.WATER, Blocks.MAGMA_BLOCK, Blocks.CACTUS}) {
            for (BlockPos p : new BlockPos[]{NEXT, NEXT.below()}) {
                blocks.put(p, block.defaultBlockState());
                assertEquals(BLOCKED, passage(level, DEER, EAST, .6, true), block.toString());
                blocks.remove(p);
            }
        }
    }

    @Test void diagonalFootprintCannotProbeMissingPositiveOrNegativeChunks() {
        for (int chunk : new int[]{-2, 1}) {
            missing = chunk;
            int offset = chunk * 16 - 1;
            AABB corner = DEER.move(offset, 0, offset);
            Vec3 diagonal = new Vec3(.32, 0, .32);
            assertEquals(BLOCKED, passage(level, corner, diagonal, .6, true));
            missing = Integer.MIN_VALUE;
            assertEquals(WALK, passage(level, corner, diagonal, .6, true));
            var p = new BlockPos(offset + 1, 63, offset + 1);
            blocks.put(p, Blocks.LAVA.defaultBlockState());
            assertEquals(BLOCKED, passage(level, corner, diagonal, .6, true));
        }
    }
}
