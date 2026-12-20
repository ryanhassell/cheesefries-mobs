package org.realisticworldgen.fabric.fauna;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.PatrolWaterGoal;

import static org.realisticworldgen.fabric.fauna.WhaleSharkShelter.*;

public class WhaleSharkShelterGameTests {
    // The shark samples 21 deep cells along its heading, and a clearance ring at
    // the patrol destination. Only the upper four layers need room for both fish.
    static void water(BlockPos top,Consumer<BlockPos> put) {
        for(var p:BlockPos.betweenClosed(top.offset(-4,-3,-3),top.offset(4,0,23))) put.accept(p.immutable());
        for(var p:BlockPos.betweenClosed(top.offset(0,-20,0),top.offset(0,-4,23))) put.accept(p.immutable());
        for(int x:new int[]{-5,0,5}) for(int z:new int[]{15,20,25})
            if(x!=0||z==25) put.accept(top.offset(x,0,z));
    }

    private static final class Channel implements AutoCloseable {
        final GameTestHelper helper;
        final ServerLevel level;
        final BlockPos top;
        final List<BlockPos> cells=new ArrayList<>();
        final WhaleShark shark;
        final TropicalFish fish;
        final PatrolWaterGoal patrol;
        final int goals;
        final int side;

        Channel(GameTestHelper helper,int height,int side) {
            this.helper=helper;
            this.side=side;
            level=helper.getLevel();
            shark=WhaleSharkContent.TYPE.create(level,EntitySpawnReason.COMMAND);
            fish=EntityTypes.TROPICAL_FISH.create(level,EntitySpawnReason.NATURAL);
            patrol=(PatrolWaterGoal)shark.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                    .filter(PatrolWaterGoal.class::isInstance).findFirst().orElseThrow();
            goals=fish.getGoalSelector().getAvailableGoals().size();
            var at=helper.absolutePos(new BlockPos(3,height,3));
            // Keep even the clearance ring and a one-block margin inside two
            // already-loaded chunks. Choose either neighbour, never acquire one.
            var origin=new BlockPos((at.getX()&~15)+8,at.getY(),(at.getZ()&~15)+5);
            top=loaded(origin)?origin:origin.offset(0,0,-16);
            helper.assertTrue(loaded(top),"two loaded chunks beside the test");
            water(top,cells::add);
            for(var p:cells) helper.assertTrue(level.isEmptyBlock(p),"empty channel before test");
        }
        boolean loaded(BlockPos p) {
            return level.hasChunksAt(p.offset(-7,-22,-5),p.offset(7,2,26));
        }
        static void tick(Mob animal) {animal.tickCount++;animal.tick();}
        static void immerse(Mob animal,Vec3 at,float yaw) {
            animal.setSilent(true);
            animal.setNoAi(true);
            animal.snapTo(at);
            animal.tick();
            animal.tick(); // Submersion samples the last eye-fluid state.
            animal.setNoAi(false);
            animal.setDeltaMovement(Vec3.ZERO);
            animal.setYRot(yaw);
            animal.yHeadRot=animal.yBodyRot=yaw;
            animal.setXRot(0);
        }
        void start() {
            for(var p:cells) level.setBlock(p,Blocks.WATER.defaultBlockState(),18);
            double surface=top.getY()+level.getFluidState(top).getHeight(level,top);
            // Suppress the twilight meal through the normal satiety field. Do not change the world's clock.
            var tag=new CompoundTag();
            tag.putLong("FullUntil",level.getGameTime()+1000);
            shark.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),tag));
            immerse(shark,new Vec3(top.getX()+.5,surface-shark.getBbHeight()-.12,top.getZ()+.5),0);
            helper.assertTrue(level.addFreshEntity(shark),"shark added");
            shark.getRandom().setSeed(416L);
            patrol.start();
            patrol.tick();
            helper.assertTrue(patrol.run().phase()==PatrolWaterGoal.Phase.MOVE
                    &&top.offset(0,-1,20).equals(patrol.run().legCell()),"real straight surface patrol");
            for(int t=0;t<39;t++) tick(shark);
            helper.assertTrue(shark.cruising()&&shark.full(),"cruising before the invitation");
            immerse(fish,shark.position().add(side*2,-1.3-fish.getBbHeight()*.5,-.32),-75*side);
            fish.getRandom().setSeed(71);
            helper.assertTrue(level.addFreshEntity(fish),"wild fish added");
            helper.assertTrue(MantaCleaningStation.available(fish)&&MantaCleaningStation.rested(fish)
                    &&entry(fish.getBoundingBox().getCenter().subtract(shark.position()),shark.yBodyRot),
                    "eligible lone fish at the flank");
        }
        void checkBlockedLane() {
            // Same fish and patrol as the successful approach. Change just one water cell.
            var wall=new BlockPos(fish.getBlockX()-side,top.getY()-2,fish.getBlockZ());
            helper.assertTrue(cells.contains(wall),"obstruction inside the fixture");
            level.setBlock(wall,Blocks.STONE.defaultBlockState(),18);
            helper.assertTrue(invite(shark)==null&&MantaCleaningStation.rested(fish),"blocked lane declined without cooldown");
            released();
            level.setBlock(wall,Blocks.WATER.defaultBlockState(),18);
        }
        void step() {
            var pos=fish.position();
            if(side>0) {tick(shark);tick(fish);} else {tick(fish);tick(shark);}
            helper.assertTrue(pos.distanceTo(fish.position())<.14,"swam without a jump");
        }
        double flank() {
            var delta=fish.getBoundingBox().getCenter().subtract(shark.position());
            helper.assertTrue(delta.y<-.60&&!shark.getBoundingBox().intersects(fish.getBoundingBox()),"below belly");
            return side*across(delta,shark.yBodyRot);
        }
        boolean visiting() {
            return fish.getGoalSelector().getAvailableGoals().stream()
                    .anyMatch(g->g.getGoal() instanceof WhaleSharkShelter&&g.getPriority()==3&&g.isRunning());
        }
        void join() {
            for(int t=0;t<APPROACH+6;t++) {
                step();
                helper.assertTrue(flank()>0,"same side on approach");
                if(visiting()&&flank()<.78) return;
            }
            helper.fail("visitor did not reach flank, offset "+fish.position().subtract(shark.position())
                    +", cruising "+shark.cruising()+", visitor "+visiting());
        }
        void released() {
            helper.assertTrue(!visiting()&&fish.getGoalSelector().getAvailableGoals().size()==goals
                    &&fish.getGoalSelector().getAvailableGoals().stream().noneMatch(g->g.getGoal() instanceof WhaleSharkShelter),
                    "temporary fish goal removed");
        }
        @Override public void close() {
            patrol.stop();
            shark.discard();
            fish.discard();
            for(var p:cells) level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
        }
    }

    @GameTest
    public void movingShelterOnEitherFlank(GameTestHelper helper) {
        for(int side:new int[]{-1,1}) try(var c=new Channel(helper,54,side)) {
            c.start();
            c.checkBlockedLane();
            c.join();
            var start=c.shark.position();
            int covered=0;
            for(int t=0;t<RIDE+LEAVE+16&&c.visiting();t++) {
                c.step();
                double flank=c.flank();
                helper.assertTrue(flank>0&&c.shark.cruising(),"same flank of a moving patrol");
                if(flank<.84) covered++;
            }
            helper.assertTrue(covered>=RIDE-12&&c.shark.distanceToSqr(start)>9,"kept pace for "+covered+" ticks");
            helper.assertTrue(c.flank()>2,"swam back out");
            for(int t=0;t<3;t++) c.step();
            c.released();
            helper.assertFalse(MantaCleaningStation.rested(c.fish),"shared cooldown remains");
        }
        helper.succeed();
    }

    @GameTest
    public void retreatInterruptsTheVisit(GameTestHelper helper) {
        try(var c=new Channel(helper,92,1)) {
            c.start();
            c.join();
            var y=c.shark.getY();
            helper.assertTrue(c.shark.hurtServer(c.level,c.shark.damageSources().generic(),1),"actual retreat trigger");
            c.released();
            for(int t=0;t<8;t++) Channel.tick(c.shark);
            helper.assertTrue(c.shark.diving()&&c.shark.getY()<y-.25,"shark free to dive");
            c.released();
        }
        helper.succeed();
    }

    @GameTest
    public void fishAvoidancePreemptsShelter(GameTestHelper helper) {
        try(var c=new Channel(helper,130,-1)) {
            c.start();
            c.join();
            // Same MOVE priority as vanilla player avoidance, without a player or a forced escape path.
            var avoidance=new Goal() {
                {setFlags(EnumSet.of(Flag.MOVE));}
                @Override public boolean canUse() {return true;}
            };
            var goals=c.fish.getGoalSelector();
            goals.addGoal(2,avoidance);
            for(int t=0;t<5;t++) c.step();
            helper.assertTrue(goals.getAvailableGoals().stream().anyMatch(g->g.getGoal()==avoidance&&g.isRunning()),
                    "higher-priority movement retained");
            goals.removeGoal(avoidance);
            c.released();
            helper.assertTrue(c.shark.cruising(),"host still on patrol");
        }
        helper.succeed();
    }
}
