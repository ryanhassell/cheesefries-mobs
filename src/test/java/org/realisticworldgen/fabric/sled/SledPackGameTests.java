package org.realisticworldgen.fabric.sled;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.HerdContent;

import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Full teams, one Survival driver and an 8x8 snow course. Only the driver is a mock. */
public class SledPackGameTests {
    private static final Input DRIVE = new Input(true, false, false, false, false, false, false);
    private static final Input LEFT = new Input(true, false, true, false, false, false, false);
    private static final Input BRAKE = new Input(false, false, false, false, true, false, false);
    private enum Course { TURN, STEP, DROP }

    @GameTest(maxTicks = 70)
    public void fourWolvesTurnAndBrakeInPairs(GameTestHelper h) {
        new Run(h, false, Course.TURN).start();
    }

    @GameTest(maxTicks = 70)
    public void twoReindeerTurnAndBrakeTogether(GameTestHelper h) {
        new Run(h, true, Course.TURN).start();
    }

    @GameTest(maxTicks = 70)
    public void bothReindeerAndRunnersClimbOneBlock(GameTestHelper h) {
        new Run(h, true, Course.STEP).start();
    }

    @GameTest(maxTicks = 70)
    public void dropInOneLaneStopsBothReindeerAndRunners(GameTestHelper h) {
        new Run(h, true, Course.DROP).start();
    }

    private static final class Run {
        private final GameTestHelper h;
        private final boolean deer;
        private final Course course;
        private final Vec3 start;
        private final Mob[] team;
        private final Vec3[] before, parked;
        private ServerPlayer driver;
        private Sled sled;
        private Vec3 stopped;

        Run(GameTestHelper h, boolean deer, Course course) {
            this.h = h;
            this.deer = deer;
            this.course = course;
            // The reindeer's front edge starts at z=3.925, just short of the step at z=4.
            start = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3, 3, 0))).add(.5, 0, .2);
            team = new Mob[deer ? 2 : 4];
            before = new Vec3[team.length];
            parked = new Vec3[team.length];
        }

        @SuppressWarnings("removal") // The in-level mock has a real input packet listener.
        void start() {
            for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) {
                boolean cliff = course == Course.DROP && x >= 4 && z >= 5;
                h.setBlock(x, cliff ? 0 : 2, z, Blocks.SNOW_BLOCK);
                if (course == Course.STEP && z >= 4) h.setBlock(x, 3, z, Blocks.SNOW_BLOCK);
            }
            driver = h.makeMockServerPlayerInLevel();
            try {
                driver.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
                driver.setGameMode(GameType.SURVIVAL);
                driver.snapTo(start.add(1.5, 0, 0), 0, 0);
                driver.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
                input(Input.EMPTY);
                var origin = new BlockPos(3, 3, 0);
                sled = h.spawn(deer ? SledContent.REINDEER_SLEIGH : SledContent.DOG_SLED, origin);
                sled.snapTo(start, 0, 0);
                for (int i = 0; i < team.length; i++) {
                    Mob m = team[i] = deer ? h.spawn(HerdContent.REINDEER, origin) : h.spawn(EntityTypes.WOLF, origin);
                    m.setBaby(false);
                    if (m instanceof Wolf wolf) {
                        wolf.tame(driver);
                        wolf.setOrderedToSit(false);
                        wolf.setInSittingPose(false);
                    }
                    // Break distance ties so the nearest-first hitch never depends on random UUIDs.
                    m.snapTo(start.add(Sled.slotOffset(i, team.length, deer)).add(.04, 0, 0), 0, 0);
                    m.setLeashedTo(driver, true);
                }
                driver.interactOn(sled, MAIN_HAND, Vec3.ZERO);
                h.assertTrue(!driver.isPassenger(), "one interaction hitches the entire team");
                driver.interactOn(sled, MAIN_HAND, Vec3.ZERO);
                for (int tick = 1; tick <= 55; tick++) {
                    int t = tick;
                    h.runAtTickTime(t, () -> {
                        try {
                            check(t);
                        } catch (RuntimeException | Error e) {
                            release();
                            throw e;
                        }
                        if (t == 55) {
                            release();
                            h.succeed();
                        }
                    });
                }
            } catch (RuntimeException | Error e) {
                release();
                throw e;
            }
        }

        void check(int t) {
            h.assertTrue(sled.isAlive() && driver.getVehicle() == sled, "driver lost sled at " + t);
            for (int i = 0; i < team.length; i++) {
                Mob m = team[i];
                Vec3 slot = sled.towPoint(m);
                h.assertTrue(m.isAlive() && m.getLeashHolder() == sled && slot != null, "lost animal " + i + " at " + t);
                if (course == Course.DROP) {
                    h.assertTrue(Math.abs(m.getY() - start.y) < .05, "animal fell at " + t);
                    if (i == 1) h.assertTrue(m.getBoundingBox().maxZ <= start.z + 4.3 + 1e-5,
                            "outside hoof over drop at " + t + " " + m.position());
                } else if (t >= 12) {
                    h.assertTrue(slot.subtract(m.position()).horizontalDistance() < .9,
                            "animal " + i + " left formation at " + t + " " + m.position() + " slot " + slot);
                }
                if (t == 12) {
                    before[i] = m.position();
                    h.assertTrue(before[i].distanceTo(slot) < .1, "failed to settle animal " + i);
                }
                if (t == 30 && course == Course.TURN) {
                    Vec3 run = m.position().subtract(before[i]);
                    h.assertTrue(run.z > 1.2 && run.x > .4 && Math.abs(Mth.wrapDegrees(m.getYRot() - sled.getYRot())) < 20,
                            "animal " + i + " missed left turn " + run + " yaw " + m.getYRot());
                }
                if (t == 48) {
                    parked[i] = m.position();
                    if (course != Course.DROP) h.assertTrue(parked[i].distanceTo(slot) < .12,
                            "animal " + i + " stopped off its hitch " + parked[i] + " slot " + slot);
                }
                if (t > 48) h.assertTrue(m.position().distanceTo(parked[i]) < .06, "animal " + i + " drifted");
            }
            if (t == 12) input(DRIVE);
            if (course == Course.TURN) {
                if (t == 15) input(LEFT);
                if (t == 20) input(DRIVE);
                if (t == 30) {
                    Vec3 run = sled.position().subtract(start);
                    float yaw = Mth.wrapDegrees(sled.getYRot());
                    h.assertTrue(run.z > 1.5 && run.x > .2 && yaw < -8 && yaw > -20 && sled.travelSpeed() > .18,
                            "full team left turn " + run + " yaw " + yaw + " speed " + sled.travelSpeed());
                    input(BRAKE);
                }
            }
            if (course == Course.STEP && t == 36) input(BRAKE);
            if (t == 42) {
                stopped = sled.position();
                if (course == Course.DROP) {
                    h.assertTrue(team[1].getZ() > before[1].z + .5 && team[0].getZ() > team[1].getZ() + .8,
                            "only one lane should be blocked " + team[0].position() + " " + team[1].position());
                } else {
                    input(Input.EMPTY);
                    if (course == Course.STEP) h.assertTrue(stopped.z > start.z + 3.3 && Math.abs(stopped.y - start.y - 1) < .05,
                            "runners failed to climb the step " + stopped.subtract(start));
                }
            }
            if (t >= 42) {
                if (course == Course.DROP) h.assertTrue(driver.getLastClientInput().forward(), "lost throttle at drop");
                h.assertTrue(Math.abs(sled.travelSpeed()) < 1e-5 && sled.position().distanceTo(stopped) < .03,
                        "sled kept moving at " + t + " " + sled.position());
            }
        }

        void input(Input keys) {
            driver.connection.handlePlayerInput(new ServerboundPlayerInputPacket(keys));
        }

        void release() {
            try {
                driver.stopRiding();
                for (Mob m : team) if (m != null && !m.isRemoved()) {
                    m.removeLeash();
                    m.discard();
                }
                if (sled != null && !sled.isRemoved()) sled.discard();
            } finally {
                var players = h.getLevel().getServer().getPlayerList();
                if (players.getPlayer(driver.getUUID()) == driver) players.remove(driver);
            }
        }
    }
}
