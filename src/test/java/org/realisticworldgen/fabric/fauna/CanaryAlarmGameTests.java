package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.BirdContent;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.Brood;
import org.realisticworldgen.fabric.bird.EggClock;

public class CanaryAlarmGameTests {
    private static Canary bird(GameTestHelper helper,int x,int z,boolean baby) {
        var level=helper.getLevel();
        var pos=new BlockPos(x,2,z);
        helper.setBlock(pos.below(),Blocks.STONE);
        var bird=CanaryContent.CANARY.create(level,EntitySpawnReason.BREEDING);
        bird.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(pos)));
        bird.setBaby(baby);
        bird.setOnGround(true);
        helper.assertTrue(level.addFreshEntity(bird),"canary added");
        return bird;
    }

    @GameTest
    public void canaryCourtshipWaitsOnlyForTheCornerItsSightlineCrosses(GameTestHelper helper) {
        var west=new Vec3(-.25,82.22,.5);
        var north=new Vec3(.5,82.22,-.25);
        java.util.function.Predicate<BlockPos> loaded=p->p.getX()<0||p.getZ()<0;
        helper.assertFalse(Canary.courtshipLoaded(west,north,loaded),"missing scrape chunk between loaded adults");
        helper.assertFalse(Canary.courtshipLoaded(north,west,loaded),"same guard when the other parent ticks first");
        helper.assertTrue(Canary.courtshipLoaded(west,north,p->true),"the same pair can resume");
        helper.assertTrue(Canary.courtshipLoaded(west.add(-.5,0,0),north.add(0,0,-.5),loaded),
                "a clear path through the other corner stays available");
        helper.succeed();
    }

    private static void breedBesideScrape(GameTestHelper helper,boolean eggs) {
        var local=new BlockPos(2,2,2);
        var nest=helper.absolutePos(local);
        var level=helper.getLevel();
        var state=BirdContent.BIRD_NEST.defaultBlockState().setValue(BirdNestBlock.KIND,BirdNestBlock.Kind.SCRAPE)
                .setValue(BirdNestBlock.SPECIES,BirdEggs.Species.CANARY).setValue(BirdNestBlock.BUILT,BirdNestBlock.STAGES)
                .setValue(BirdNestBlock.EGGS,eggs?1:0).setValue(BirdNestBlock.HATCH,eggs?1:0);
        helper.setBlock(local.below(),Blocks.GRASS_BLOCK);
        helper.setBlock(local,state);
        var a=bird(helper,1,2,false);
        var b=bird(helper,3,2,false);
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        var hand=InteractionHand.MAIN_HAND;
        player.setItemInHand(hand,new ItemStack(Items.WHEAT_SEEDS,3));
        WildlifeCourtship.offer(player,hand,a);
        WildlifeCourtship.offer(player,hand,b);
        helper.assertTrue(WildlifeCourtship.birth(level,a,b),"fed pair breeds once");
        WildlifeCourtship.offer(player,hand,a);
        helper.assertTrue(player.getItemInHand(hand).getCount()==1&&a.getAge()==WildlifeCourtship.REST
                &&b.getAge()==WildlifeCourtship.REST&&!WildlifeCourtship.birth(level,b,a),"two seeds, one cooldown");
        var brood=level.getEntitiesOfClass(Canary.class,new AABB(nest).inflate(1),Canary::isBaby);
        helper.assertTrue(brood.size()==1&&level.getBlockState(nest)==state,"one chick, nest untouched");
        var chick=brood.getFirst();
        if(eggs) {
            helper.assertTrue(chick.position().equals(a.position()),"leave the incubating clutch alone");
        } else {
            helper.assertTrue(chick.blockPosition().equals(nest),"chick placed in the vacant scrape");
            chick.getGoalSelector().tick();
            helper.assertTrue(chick.pinPoint()!=null&&chick.beg()&&!chick.isPushable(),"settled chick begs near parents");
            helper.setBlock(local,Blocks.AIR);
            chick.getGoalSelector().tick();
            helper.assertTrue(chick.pinPoint()==null&&!chick.beg()&&chick.isPushable(),"removed scrape releases chick");
        }
        helper.succeed();
    }

    @GameTest
    public void seedFedCanariesRaiseOneChickInTheirVacantScrape(GameTestHelper helper) {
        breedBesideScrape(helper,false);
    }

    @GameTest
    public void seedFedCanariesLeaveAnIncubatingScrapeAlone(GameTestHelper helper) {
        breedBesideScrape(helper,true);
    }

    @GameTest
    public void canaryChickRespectsNewClutchAndUnresolvedLeash(GameTestHelper helper) {
        var local=new BlockPos(2,2,2);
        var nest=helper.absolutePos(local);
        var vacant=BirdContent.BIRD_NEST.defaultBlockState().setValue(BirdNestBlock.KIND,BirdNestBlock.Kind.SCRAPE)
                .setValue(BirdNestBlock.SPECIES,BirdEggs.Species.CANARY).setValue(BirdNestBlock.BUILT,BirdNestBlock.STAGES)
                .setValue(BirdNestBlock.EGGS,0).setValue(BirdNestBlock.HATCH,0);
        var clutch=BirdNestBlock.laid(vacant,BirdEggs.Species.CANARY);
        var chick=bird(helper,2,2,true);
        helper.setBlock(local.below(),Blocks.GRASS_BLOCK);
        helper.setBlock(local,vacant);
        chick.getGoalSelector().tick();
        helper.assertTrue(chick.pinPoint()!=null,"vacant scrape takes a chick");
        helper.setBlock(local,clutch);
        chick.getGoalSelector().tick();
        helper.assertTrue(chick.pinPoint()==null&&chick.isPushable()&&helper.getLevel().getBlockState(nest)==clutch,
                "relaid clutch releases the chick without disturbing the egg");
        chick.discard();

        for(boolean pending:new boolean[]{false,true}) {
            var arriving=bird(helper,2,2,true);
            helper.setBlock(local.below(),Blocks.GRASS_BLOCK);
            helper.setBlock(local,pending?vacant:clutch);
            if(pending) {
                var out=TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
                out.child("leash").store("UUID",UUIDUtil.CODEC,new java.util.UUID(23,64));
                arriving.readLeashData(TagValueInput.create(ProblemReporter.DISCARDING,helper.getLevel().registryAccess(),out.buildResult()));
                helper.assertTrue(arriving.mayBeLeashed()&&!arriving.isLeashed(),"saved holder is pending");
            }
            var leash=arriving.getLeashData();
            var before=arriving.position();
            arriving.getGoalSelector().tick();
            helper.assertTrue(arriving.pinPoint()==null&&arriving.position().equals(before)&&arriving.getLeashData()==leash,
                    "no new pin over an egg or before the holder resolves");
            arriving.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void wrenNestlingsReleaseABrokenLedgeOrADistantPin(GameTestHelper helper) {
        var local=new BlockPos(1,2,2);
        var nest=helper.absolutePos(local);
        var ledge=BirdContent.BIRD_NEST.defaultBlockState().setValue(BirdNestBlock.KIND,BirdNestBlock.Kind.LEDGE)
                .setValue(BirdNestBlock.SPECIES,BirdEggs.Species.CANYON_WREN);
        helper.setBlock(local.below(),Blocks.STONE);
        for(boolean moved:new boolean[]{false,true}) {
            helper.setBlock(local,ledge);
            var chick=FaunaTwoContent.CANYON_WREN.create(helper.getLevel(),EntitySpawnReason.BREEDING);
            chick.setAge(EggClock.CHICK_AGE);
            chick.snapTo(Vec3.atBottomCenterOf(nest).add(0,.125,0));
            helper.assertTrue(helper.getLevel().addFreshEntity(chick),"wren hatchling added");
            try {
                var brood=chick.goalsForTest().stream().filter(Brood.NestlingGoal.class::isInstance)
                        .findFirst().orElseThrow();
                helper.assertTrue(brood.canUse(),"the registered wren goal finds its ledge");
                brood.start();
                var pin=chick.pinPoint();
                helper.setBlock(local,ledge.setValue(BirdNestBlock.EGGS,1));
                chick.snapTo(pin.add(.12,0,0));
                brood.tick();
                helper.assertTrue(pin.equals(chick.position()),"ordinary drift corrected after an egg count change");

                chick.beg(true);
                chick.setCrouch(10);
                if(moved) chick.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(local.east(3))));
                else helper.setBlock(local,Blocks.AIR);
                var here=chick.position();
                var motion=new Vec3(.1,-.01,0);
                chick.setDeltaMovement(motion);
                brood.tick(); // interruption after selection, before the next selector cleanup
                helper.assertTrue(chick.pinPoint()==null&&!chick.beg()&&!chick.crouching(),"release the old pose");
                helper.assertTrue(!brood.canContinueToUse()&&chick.isPushable(),"release the old nest");
                helper.assertTrue(here.equals(chick.position())&&motion.equals(chick.getDeltaMovement()),
                        "stale nest must not move or stop the chick");
                brood.stop();
            } finally {
                chick.discard();
            }
        }
        helper.succeed();
    }

    @GameTest
    public void onlyVisibleFledglingsDuckAndASecondFlushCannotProlongIt(GameTestHelper helper) {
        var adult=bird(helper,1,1,false);
        var other=bird(helper,1,2,false);
        var chick=bird(helper,1,4,true);
        var hidden=bird(helper,4,1,true);
        helper.setBlock(new BlockPos(2,2,1),Blocks.STONE);
        chick.beg(true);
        adult.flushed();
        helper.assertTrue(!other.crouching()&&!hidden.crouching(),"adult and hidden chick unaffected");
        helper.assertTrue(chick.crouching()&&!chick.beg(),"chick hides instead of begging");
        for(int i=1;i<Brood.CROUCH_TICKS;i++) chick.tickOwn();
        other.flushed();
        helper.assertTrue(chick.crouch()==1,"another adult cannot restart the timer");
        chick.tickOwn();
        helper.assertTrue(!chick.crouching(),"chick stands again");
        helper.succeed();
    }

    @GameTest
    public void oneVisibleFledglingAnswersThenTakesCover(GameTestHelper helper) {
        var adult=bird(helper,1,1,false);
        var other=bird(helper,1,2,false);
        var chick=bird(helper,1,4,true);
        var farther=bird(helper,1,5,true);
        var hidden=bird(helper,3,1,true);
        helper.setBlock(new BlockPos(2,2,1),Blocks.STONE);
        adult.finishSong();
        helper.assertTrue(chick.sing()>0&&farther.sing()==0&&hidden.sing()==0,"nearest visible chick answers");
        adult.finishSong();
        helper.assertTrue(farther.sing()==0,"one answer per adult");
        other.flushed();
        helper.assertTrue(chick.crouching()&&chick.sing()==0,"takeoff interrupts reply");
        helper.succeed();
    }

    @GameTest
    public void hurtOrAirborneChickImmediatelyGetsUp(GameTestHelper helper) {
        var adult=bird(helper,1,1,false);
        var hurt=bird(helper,2,1,true);
        var falls=bird(helper,3,1,true);
        adult.flushed();
        helper.assertTrue(hurt.crouching()&&falls.crouching(),"both saw the takeoff");
        hurt.hurtTime=5;
        falls.setOnGround(false);
        hurt.tickOwn();
        falls.tickOwn();
        helper.assertTrue(!hurt.crouching()&&!falls.crouching(),"free to move");
        helper.succeed();
    }
}
