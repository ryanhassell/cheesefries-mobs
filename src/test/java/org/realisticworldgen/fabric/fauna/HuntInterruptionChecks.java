package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.Crayfish;
import org.realisticworldgen.fabric.CrayfishContent;
import org.realisticworldgen.fabric.CrayfishVariant;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.StalkGoal;

/** Independent scenarios for a temporary Fabric GameTest world. */
public final class HuntInterruptionChecks {
    private HuntInterruptionChecks() {}

    public static void hummingbirdLosesFlowerInFlight(GameTestHelper helper) {sip(helper,"approach");}
    public static void hummingbirdLosesFlowerWhileSipping(GameTestHelper helper) {sip(helper,"flower");}
    public static void hummingbirdLeavesRivalBloom(GameTestHelper helper) {sip(helper,"rival");}
    public static void hummingbirdStopsAfterDisplacement(GameTestHelper helper) {sip(helper,"moved");}
    public static void hummingbirdStopsOnBoat(GameTestHelper helper) {sip(helper,"boat");}
    public static void hummingbirdFinishesRealVisit(GameTestHelper helper) {sip(helper,"normal");}

    private static void sip(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var flower=helper.absolutePos(new BlockPos(3,18,3));
        var original=level.getBlockState(flower);
        var soil=level.getBlockState(flower.below());
        var bird=FaunaTwoContent.HUMMINGBIRD.create(level,EntitySpawnReason.COMMAND);
        var boat=EntityTypes.OAK_BOAT.create(level,EntitySpawnReason.COMMAND);
        var goal=bird.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(g->g.getClass().getEnclosingClass()==Hummingbird.class).findFirst().orElseThrow();
        var claims=Spots.Claims.of(level);
        var rival=java.util.UUID.randomUUID();
        long now=level.getGameTime();
        // A reused GameTest world can enter the birds' sleeping hours.
        long originalClock=level.getDefaultClockTime();
        try {
            helper.setTime(6000);
            level.setBlock(flower.below(),Blocks.DIRT.defaultBlockState(),18);
            level.setBlock(flower,Blocks.DANDELION.defaultBlockState(),18);
            bird.snapTo(Vec3.atCenterOf(flower));
            boolean found=false;
            for(int i=0;i<FlowerVisit.SCAN_EVERY&&!found;i++)found=goal.canUse();
            helper.assertTrue(found&&claims.held(flower,FlowerVisit.CLAIM,now),"reserved the dandelion");
            goal.start();
            bird.snapTo(bird.hoverPoint());
            if(!change.equals("approach"))goal.tick();
            switch(change) {
                case "approach","flower" -> level.setBlock(flower,Blocks.AIR.defaultBlockState(),18);
                case "rival" -> {
                    claims.release(flower,FlowerVisit.CLAIM,bird.getUUID());
                    helper.assertTrue(claims.claim(flower,FlowerVisit.CLAIM,rival,1,now),"rival reserved the dandelion");
                }
                case "moved" -> bird.snapTo(bird.position().add(5,0,0));
                case "boat" -> {
                    boat.snapTo(bird.position());
                    helper.assertTrue(bird.startRiding(boat,true,true),"hummingbird boarded");
                }
            }
            for(int i=0;i<20;i++) {bird.tickCount++;goal.tick();}
            if(change.equals("normal")) {
                helper.assertTrue(goal.canContinueToUse()&&bird.hoverPoint()!=null,"still sipping");
                for(int i=0;i<FlowerVisit.HOVER_MOST&&goal.canContinueToUse();i++) {bird.tickCount++;goal.tick();}
            }
            helper.assertFalse(goal.canContinueToUse(),"flower visit ended after "+change);
            goal.stop();
            helper.assertTrue(bird.hoverPoint()==null,"no stale hover target");
            helper.assertTrue(claims.holders(flower,FlowerVisit.CLAIM,null,now)==(change.equals("rival")?1:0),
                    "only the visiting bird's claim released");
        } finally {
            helper.setTime(originalClock);
            claims.releaseAll(bird.getUUID());
            claims.releaseAll(rival);
            bird.discard();
            boat.discard();
            level.setBlock(flower,original,18);
            level.setBlock(flower.below(),soil,18);
        }
        helper.succeed();
    }

    public static void pikaInspectsHeldFlower(GameTestHelper helper) {
        var level=helper.getLevel();
        var bed=new BlockPos(2,2,2);
        var hand=InteractionHand.OFF_HAND;
        helper.setBlock(bed.below(),Blocks.STONE);
        helper.setBlock(bed.east(2).below(),Blocks.STONE);
        helper.setBlock(bed.south().below(),Blocks.STONE);
        helper.setBlock(bed.south(),Blocks.LEAF_LITTER);
        var pile=helper.absolutePos(bed.south());
        var before=level.getBlockState(pile);
        var pika=PikaContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        pika.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(bed)));
        var visitor=helper.makeMockPlayer(GameType.SURVIVAL);
        visitor.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(bed.east(2))));
        visitor.setShiftKeyDown(true);
        visitor.setItemInHand(hand,new ItemStack(Items.POPPY,3));
        var sniff=pika.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(Pika.FlowerOffer.class::isInstance).findFirst().orElseThrow();
        try {
            helper.assertTrue(level.addFreshEntity(visitor),"survival visitor in level");
            visitor.setOnGround(true);
            visitor.setDeltaMovement(Vec3.ZERO);
            for(int i=0;i<2;i++) {pika.tickCount++;pika.aiStep();}
            helper.assertTrue(pika.onGround()&&!visitor.isCreative(),"grounded pika and survival walker");
            helper.assertFalse(sniff.canUse(),"holding alone is quiet");
            helper.assertTrue(pika.interact(visitor,hand,Vec3.ZERO).consumesAction(),"flower shown");
            helper.assertTrue(sniff.canUse(),"pika recognizes the visitor");
            sniff.start();
            double high=0;
            for(int i=1;i<=13;i++) {
                pika.tickCount++;
                sniff.tick();
                if(i==12)high=pika.getLookControl().getWantedPosition().y;
            }
            helper.assertTrue(pika.getLookControl().getWantedPosition().y<high-.3,"nose dips toward the flower");
            visitor.setShiftKeyDown(false);
            helper.assertFalse(sniff.canContinueToUse(),"standing ends the visit");
            helper.assertTrue(visitor.getItemInHand(hand).getCount()==3&&pika.sprig().isAir()
                    &&level.getBlockState(pile)==before,"flower and pile undisturbed");
        } finally {
            sniff.stop();
            visitor.discard();
            pika.discard();
        }
        helper.succeed();
    }

    public static void pikaRefusesReplacedFlower(GameTestHelper helper) {sprig(helper,"stone");}
    public static void pikaAbandonsLostCache(GameTestHelper helper) {sprig(helper,"cache");}
    public static void pikaCannotFinishOnLead(GameTestHelper helper) {sprig(helper,"lead");}
    public static void pikaStopsWhenHurt(GameTestHelper helper) {sprig(helper,"hurt");}
    public static void pikaCannotFinishAfterStop(GameTestHelper helper) {sprig(helper,"stop");}
    public static void pikaKeepsClippedSprig(GameTestHelper helper) {sprig(helper,"carried");}

    private static void sprig(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var home=helper.absolutePos(new BlockPos(3,18,3));
        var rock=home.east();
        var flower=home.west();
        var cells=java.util.List.of(home,rock,home.below(),flower,flower.below());
        var original=cells.stream().map(level::getBlockState).toList();
        var pika=PikaContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var attacker=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.COMMAND);
        var goal=pika.getGoalSelector().getAvailableGoals().stream().filter(g->g.getPriority()==2)
                .findFirst().orElseThrow().getGoal();
        try {
            level.setBlock(rock,Blocks.STONE.defaultBlockState(),18);
            level.setBlock(home.below(),Blocks.STONE.defaultBlockState(),18);
            level.setBlock(flower.below(),Blocks.DIRT.defaultBlockState(),18);
            level.setBlock(flower,Blocks.DANDELION.defaultBlockState(),18);
            pika.snapTo(Vec3.atBottomCenterOf(flower));
            pika.setOnGround(true);
            pika.setHealth(2);
            helper.assertTrue(goal.canUse(),"found a flower and a cache");
            goal.start();
            for(int i=0;i<12;i++) {pika.tickCount++;goal.tick();}
            helper.assertTrue(pika.clipping()&&pika.sprig().isAir(),"about to clip");
            if(change.equals("stone")) {
                level.setBlock(flower,Blocks.STONE.defaultBlockState(),18);
                goal.tick();
                helper.assertTrue(pika.sprig().isAir(),"replacement cannot become the carried sprig");
            } else {
                goal.tick();
                helper.assertTrue(pika.sprig().is(Blocks.DANDELION),"clipped a sprig");
                pika.snapTo(Vec3.atBottomCenterOf(home));
                for(int i=0;i<12;i++) {pika.tickCount++;goal.tick();}
                switch(change) {
                    case "cache" -> level.setBlock(rock,Blocks.AIR.defaultBlockState(),18);
                    case "lead" -> pika.setLeashedTo(attacker,false);
                    case "hurt" -> helper.assertTrue(pika.hurtServer(level,pika.damageSources().generic(),1),"hurt carrying sprig");
                    case "stop" -> goal.stop();
                    case "carried" -> level.setBlock(flower,Blocks.AIR.defaultBlockState(),18);
                }
                float before=pika.getHealth();
                goal.tick();
                if(change.equals("carried"))helper.assertTrue(pika.getHealth()==before+1,"carried sprig survives loss of rooted plant");
                else {
                    helper.assertTrue(pika.getHealth()==before,"interrupted trip cannot heal after "+change);
                    helper.assertTrue(level.getBlockState(home).isAir(),"no interrupted cache");
                }
            }
            goal.stop();
            helper.assertTrue(!pika.clipping()&&pika.sprig().isAir(),"carrying pose cleared");
        } finally {
            pika.discard();
            attacker.discard();
            for(int i=0;i<cells.size();i++)level.setBlock(cells.get(i),original.get(i),18);
        }
        helper.succeed();
    }

    public static void gerenukStopsAtMissingLeaves(GameTestHelper helper) {browse(helper,"leaves");}
    public static void gerenukStopsAtMissingTrunk(GameTestHelper helper) {browse(helper,"trunk");}
    public static void gerenukStopsAtMissingFloor(GameTestHelper helper) {browse(helper,"floor");}
    public static void gerenukStopsAtBlockedGap(GameTestHelper helper) {browse(helper,"gap");}
    public static void gerenukStopsWhenHurt(GameTestHelper helper) {browse(helper,"hurt");}
    public static void gerenukCannotBrowseAfterStop(GameTestHelper helper) {browse(helper,"stop");}
    public static void gerenukFinishesValidBite(GameTestHelper helper) {browse(helper,"normal");}

    private static void browse(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var stand=helper.absolutePos(new BlockPos(3,18,3));
        var trunk=stand.east(2);
        var leaf=stand.east().above(2);
        var cells=java.util.List.of(stand.below(),stand.east(),trunk,leaf);
        var original=cells.stream().map(level::getBlockState).toList();
        var animal=GerenukContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var goal=animal.getGoalSelector().getAvailableGoals().stream().filter(g->g.getPriority()==6)
                .findFirst().orElseThrow().getGoal();
        try {
            level.setBlock(stand.below(),Blocks.DIRT.defaultBlockState(),18);
            level.setBlock(trunk,Blocks.ACACIA_LOG.defaultBlockState(),18);
            level.setBlock(leaf,Blocks.ACACIA_LEAVES.defaultBlockState(),18);
            animal.snapTo(Vec3.atBottomCenterOf(stand));
            animal.setOnGround(true);
            animal.setHealth(10);
            helper.assertTrue(goal.canUse(),"acacia in reach");
            goal.start();
            for(int i=0;i<41;i++) {animal.tickCount++;goal.tick();}
            helper.assertTrue(animal.browsing()&&animal.getHealth()==10,"braced for the healing bite");
            switch(change) {
                case "leaves" -> level.setBlock(leaf,Blocks.AIR.defaultBlockState(),18);
                case "trunk" -> level.setBlock(trunk,Blocks.AIR.defaultBlockState(),18);
                case "floor" -> level.setBlock(stand.below(),Blocks.AIR.defaultBlockState(),18);
                case "gap" -> level.setBlock(stand.east(),Blocks.STONE.defaultBlockState(),18);
                case "hurt" -> helper.assertTrue(animal.hurtServer(level,animal.damageSources().generic(),1),"hurt mid-browse");
                case "stop" -> goal.stop();
            }
            float before=animal.getHealth();
            animal.tickCount++;
            goal.tick();
            helper.assertTrue(animal.getHealth()==before+(change.equals("normal")?1:0),"bite eligibility after "+change);
            if(!change.equals("normal"))helper.assertFalse(goal.canContinueToUse(),"interrupted browse over");
            goal.stop();
            helper.assertFalse(animal.browsing(),"back on all fours");
        } finally {
            animal.discard();
            for(int i=0;i<cells.size();i++)level.setBlock(cells.get(i),original.get(i),18);
        }
        helper.succeed();
    }

    static void crayfishBait(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var water=helper.absolutePos(new BlockPos(3,18,3));
        var saved=level.getBlockState(water);
        var floor=level.getBlockState(water.below());
        var at=Vec3.atBottomCenterOf(water).add(0,.15,0);
        var cray=CrayfishContent.CRAYFISH.create(level,EntitySpawnReason.COMMAND);
        var bait=new ItemEntity(level,at.x,at.y,at.z,new ItemStack(Items.COD,3));
        var eat=cray.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(g->g.getClass().getSimpleName().equals("BaitGoal")).findFirst().orElseThrow();
        try {
            level.setBlock(water.below(),Blocks.STONE.defaultBlockState(),18);
            level.setBlock(water,Blocks.WATER.defaultBlockState(),18);
            cray.setVariant(CrayfishVariant.GHOST);
            cray.snapTo(at);
            cray.setNoAi(true);
            cray.tick();
            cray.setNoAi(false);
            cray.tickCount=101;
            bait.setDeltaMovement(Vec3.ZERO);
            helper.assertTrue(level.addFreshEntity(bait),"bait added");
            bait.tick();
            helper.assertTrue(eat.canUse(),"awake crayfish finds submerged bait");
            eat.start();
            for(int i=1;i<Crayfish.BAIT_EAT;i++) eat.tick();
            helper.assertTrue(cray.working()==Crayfish.Work.EAT&&bait.getItem().getCount()==3,"full feeding time");
            switch(change) {
                case "swap" -> bait.setItem(new ItemStack(Items.DIAMOND,3));
                case "drift" -> bait.setPos(at.add(3,0,0));
                case "normal" -> {}
                default -> throw new IllegalArgumentException(change);
            }
            bait.getEntityData().packDirty();
            eat.tick();
            if(change.equals("normal")) {
                helper.assertTrue(bait.getItem().getCount()==2&&bait.getEntityData().isDirty(),"one bite syncs remaining cod");
            } else {
                helper.assertTrue(bait.getItem().getCount()==3,"interrupted feeding leaves stack intact");
                eat.stop();
                bait.setPos(at);
                bait.setItem(new ItemStack(Items.COD,3));
                cray.tickCount+=Crayfish.BAIT_SCAN;
                helper.assertTrue(eat.canUse(),"interruption does not grant a full meal cooldown");
            }
        } finally {
            eat.stop();
            bait.discard();
            cray.discard();
            level.setBlock(water,saved,18);
            level.setBlock(water.below(),floor,18);
        }
        helper.succeed();
    }

    public static void dipperIgnoresTickAfterStop(GameTestHelper helper) {bedWalk(helper,"stop");}
    public static void dipperKeepsItsOnlySpot(GameTestHelper helper) {bedWalk(helper,"claim");}
    public static void dipperLeavesRivalSpot(GameTestHelper helper) {bedWalk(helper,"rival");}
    public static void dipperStopsOnDryBed(GameTestHelper helper) {bedWalk(helper,"dry");}
    public static void dipperStopsForInjury(GameTestHelper helper) {bedWalk(helper,"hurt");}
    public static void dipperStopsAfterAgeChange(GameTestHelper helper) {bedWalk(helper,"baby");}
    public static void dipperKeepsBoatPosition(GameTestHelper helper) {bedWalk(helper,"boat");}
    public static void dipperStopsFlyingToDryBed(GameTestHelper helper) {bedWalk(helper,"approach");}
    public static void dipperKeepsEscapeFlight(GameTestHelper helper) {bedWalk(helper,"escape");}
    public static void dipperReturnsFromRiverbed(GameTestHelper helper) {bedWalk(helper,"normal");}

    private static void bedWalk(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var water=helper.absolutePos(new BlockPos(3,18,3));
        var original=level.getBlockState(water);
        var ground=level.getBlockState(water.below());
        var bird=DipperContent.DIPPER.create(level,EntitySpawnReason.COMMAND);
        var boat=EntityTypes.OAK_BOAT.create(level,EntitySpawnReason.COMMAND);
        var attacker=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.COMMAND);
        var claims=Spots.Claims.of(level);
        long now=level.getGameTime();
        var rival=java.util.UUID.randomUUID();
        var columns=java.util.List.of(water);
        var walk=bird.goalOf(Dipper.BedWalkGoal.class);
        try {
            level.setBlock(water.below(),Blocks.STONE.defaultBlockState(),18);
            level.setBlock(water,Blocks.WATER.defaultBlockState(),18);
            for(var p:DipperForage.spots(columns))if(!p.equals(water))
                helper.assertTrue(claims.claim(p,DipperForage.CLAIM,rival,1,now),"reserve surrounding spots");
            bird.setForageForTest(new DipperForage.Columns(columns,0));
            boolean airborne=change.equals("approach")||change.equals("escape");
            bird.snapTo(Vec3.atBottomCenterOf(airborne?water.west(6):water));
            bird.tickCount=19;
            walk.start();
            helper.assertTrue(walk.canContinueToUse()&&(airborne?bird.flight().flying():bird.bedActive()),"bird starts foraging");
            switch(change) {
                case "stop" -> walk.stop();
                case "rival" -> {
                    claims.release(water,DipperForage.CLAIM,bird.getUUID());
                    helper.assertTrue(claims.claim(water,DipperForage.CLAIM,rival,1,now),"rival now has the spot");
                }
                case "dry","approach" -> level.setBlock(water,Blocks.AIR.defaultBlockState(),18);
                case "escape" -> bird.flight().flyTo(water.north(8));
                case "hurt" -> {
                    attacker.snapTo(bird.position().add(1,0,0));
                    helper.assertTrue(bird.hurtServer(level,bird.damageSources().mobAttack(attacker),1),"hit during dive");
                }
                case "baby" -> bird.setBaby(true);
                case "boat" -> {
                    boat.snapTo(bird.position().add(2,0,0));
                    helper.assertTrue(bird.startRiding(boat,true,true),"bird riding");
                    bird.snapTo(boat.position());
                }
            }
            var before=bird.position();
            bird.tickCount++;
            walk.tick();
            if(change.equals("claim")||change.equals("normal")) {
                bird.tickCount++;
                walk.tick();
                if(change.equals("claim")) {
                    helper.assertTrue(walk.canContinueToUse()&&claims.refresh(water,DipperForage.CLAIM,bird.getUUID(),now),
                            "reselecting the same spot keeps its claim");
                } else {
                    for(int i=0;i<110&&walk.canContinueToUse();i++) {bird.tickCount++;walk.tick();}
                    helper.assertFalse(walk.canContinueToUse()||bird.bedActive(),"bird came up");
                }
            } else {
                helper.assertTrue(before.equals(bird.position()),"no movement from the old dive after "+change);
                helper.assertFalse(walk.canContinueToUse(),"walk cancelled after "+change);
            }
            walk.stop();
            if(change.equals("approach"))helper.assertFalse(bird.flight().flying(),"stale destination dropped");
            if(change.equals("escape"))helper.assertTrue(bird.flight().flying()&&water.north(8).equals(bird.flight().target()),
                    "the newer flight survives");
            helper.assertFalse(bird.bedActive(),"normal travel restored");
            helper.assertTrue(claims.holders(water,DipperForage.CLAIM,null,now)==(change.equals("rival")?1:0),
                    "released only the bird's spot");
        } finally {
            claims.releaseAll(bird.getUUID());
            claims.releaseAll(rival);
            bird.discard();
            boat.discard();
            attacker.discard();
            level.setBlock(water,original,18);
            level.setBlock(water.below(),ground,18);
        }
        helper.succeed();
    }

    public static void lynxHuntRestUsesGameTime(GameTestHelper helper) {ambush(helper,"rest");}
    public static void lynxStopsAtMissingCover(GameTestHelper helper) {ambush(helper,"walk");}
    public static void lynxLeavesMissingCover(GameTestHelper helper) {ambush(helper,"fern");}
    public static void lynxLeavesMissingGround(GameTestHelper helper) {ambush(helper,"ground");}
    public static void lynxLeavesRivalClaim(GameTestHelper helper) {ambush(helper,"claim");}
    public static void lynxLosesConcealmentWhenMoved(GameTestHelper helper) {ambush(helper,"moved");}
    public static void kittenCannotKeepAmbushing(GameTestHelper helper) {ambush(helper,"kitten");}
    public static void lynxKeepsIntactCover(GameTestHelper helper) {ambush(helper,"normal");}

    private static void ambush(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var feet=helper.absolutePos(new BlockPos(3,20,3));
        var original=level.getBlockState(feet);
        var ground=level.getBlockState(feet.below());
        var cat=LynxContent.LYNX.create(level,EntitySpawnReason.COMMAND);
        var claims=Spots.Claims.of(level);
        var rival=java.util.UUID.randomUUID();
        cat.snapTo(Vec3.atBottomCenterOf(feet));
        cat.setOnGround(true);
        var hunt=new LynxGoals.Hunt(cat);
        try {
            level.setBlockAndUpdate(feet.below(),Blocks.DIRT.defaultBlockState());
            level.setBlockAndUpdate(feet,Blocks.FERN.defaultBlockState());
            hungry(cat);
            helper.assertTrue(hunt.canUse(),"adult ready to hunt");
            hunt.start();
            helper.assertTrue(feet.equals(hunt.cover()),"fern selected");
            if(change.equals("rest")) {
                hunt.stop();
                for(int i=0;i<=LynxGoals.HUNT_REST;i++)
                    helper.assertFalse(hunt.canUse(),"selector polls cannot spend the whole rest in one tick");
            } else {
                if(!change.equals("walk")) {
                    hunt.tick();
                    var move=cat.getMoveControl();
                    if(!hunt.waiting()&&move.hasWanted()) {
                        cat.snapTo(new Vec3(move.getWantedX(),move.getWantedY(),move.getWantedZ()));
                        hunt.tick();
                    }
                    helper.assertTrue(hunt.waiting()&&cat.concealed(),"concealed at the fern");
                }
                switch(change) {
                    case "walk","fern" -> level.setBlockAndUpdate(feet,Blocks.AIR.defaultBlockState());
                    case "ground" -> level.setBlock(feet.below(),Blocks.AIR.defaultBlockState(),18);
                    case "claim" -> {
                        claims.release(feet,LooseSpots.LURK,cat.getUUID());
                        helper.assertTrue(claims.claim(feet,LooseSpots.LURK,rival,1,level.getGameTime()),"rival took the fern");
                    }
                    case "moved" -> cat.snapTo(Vec3.atBottomCenterOf(feet.east(5)));
                    case "kitten" -> cat.setBaby(true);
                }
                cat.tickCount=60;
                hunt.tick();
                if(change.equals("normal")) {
                    helper.assertTrue(hunt.canContinueToUse()&&hunt.waiting()&&cat.concealed(),"still hidden in intact cover");
                } else helper.assertFalse(hunt.canContinueToUse(),"ambush cancelled after "+change);
                hunt.stop();
                helper.assertFalse(cat.concealed(),"concealment cleared");
                helper.assertTrue(claims.holders(feet,LooseSpots.LURK,null,level.getGameTime())==(change.equals("claim")?1:0),
                        "released only the lynx's claim");
            }
        } finally {
            hunt.stop();
            claims.releaseAll(rival);
            cat.discard();
            level.setBlock(feet.below(),ground,18);
            level.setBlock(feet,original,18);
        }
        helper.succeed();
    }

    public static void hornbillLeavesRemovedBranch(GameTestHelper helper) {delivery(helper,"pick");}
    public static void hornbillLosesNestBeforePass(GameTestHelper helper) {delivery(helper,"tree");}
    public static void hornbillStopsForLead(GameTestHelper helper) {delivery(helper,"lead");}
    public static void hornbillStopsForInjury(GameTestHelper helper) {delivery(helper,"hurt");}
    public static void hornbillKeepsPickedFruit(GameTestHelper helper) {delivery(helper,"carried");}
    public static void hornbillDeliversOneFruit(GameTestHelper helper) {delivery(helper,"normal");}

    private static void delivery(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,20,3));
        var branch=at.above(5);
        var tree=at.east(5).above(3);
        var blocks=java.util.List.of(branch,tree,tree.above(),tree.below());
        var original=blocks.stream().map(level::getBlockState).toList();
        var bird=HornbillContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var attacker=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.COMMAND);
        bird.snapTo(Vec3.atBottomCenterOf(at));
        bird.setOnGround(true);
        bird.tickCount=20;
        var trip=bird.displayGoal();
        try {
            for(var p:blocks)level.setBlockAndUpdate(p,(p.equals(branch)?Blocks.OAK_LEAVES:Blocks.OAK_LOG).defaultBlockState());
            int attempts=0;
            while(!trip.canUse())helper.assertTrue(++attempts<25,"fruit and unobstructed nest found");
            trip.start();
            helper.assertTrue(tree.equals(bird.nest()),"nest opening selected");
            bird.setOnGround(false);
            bird.snapTo(Vec3.atBottomCenterOf(branch).add(0,-1.32,0));
            trip.tick();
            for(int i=1;i<13;i++)trip.tick();
            helper.assertTrue(bird.stage()==Hornbill.PICK,"one tick before picking fruit");
            if(change.equals("pick")) {
                level.setBlockAndUpdate(branch,Blocks.AIR.defaultBlockState());
                trip.tick();
                helper.assertTrue(!bird.carrying()&&!trip.canContinueToUse(),"missing branch yields no fruit");
            } else {
                trip.tick();
                helper.assertTrue(bird.carrying(),"fruit picked");
                if(change.equals("carried"))level.setBlockAndUpdate(branch,Blocks.AIR.defaultBlockState());
                var face=bird.opening();
                bird.snapTo(Vec3.atCenterOf(tree).add(face.getStepX()*1.74,-.82,face.getStepZ()*1.74));
                trip.tick();
                for(int i=1;i<20;i++)trip.tick();
                helper.assertTrue(bird.stage()==Hornbill.PASS&&bird.deliveries()==0,"one tick before passing fruit");
                if(change.equals("tree"))level.setBlockAndUpdate(tree,Blocks.AIR.defaultBlockState());
                if(change.equals("lead"))bird.setLeashedTo(attacker,false);
                if(change.equals("hurt")) {
                    attacker.snapTo(bird.position().add(1,0,0));
                    helper.assertTrue(bird.hurtServer(level,level.damageSources().mobAttack(attacker),1),"bird injured");
                }
                trip.tick();
                if(change.equals("normal")||change.equals("carried"))helper.assertTrue(bird.deliveries()==1,"one fruit delivered");
                else helper.assertTrue(bird.deliveries()==0&&!trip.canContinueToUse(),"no delivery after interruption");
            }
            trip.stop();
            helper.assertTrue(bird.stage()==Hornbill.REST&&bird.nest()==null&&!bird.carrying(),"trip cleared");
        } finally {
            trip.stop();
            for(int i=0;i<blocks.size();i++)level.setBlockAndUpdate(blocks.get(i),original.get(i));
        }
        helper.succeed();
    }

    public static void badgerStopsAtReplacedFloor(GameTestHelper helper) {dig(helper,false,"floor");}
    public static void badgerYieldsDigToRival(GameTestHelper helper) {dig(helper,false,"claim");}
    public static void badgerCannotDigFromAfar(GameTestHelper helper) {dig(helper,false,"moved");}
    public static void badgerStopsOnThreatDisplay(GameTestHelper helper) {dig(helper,false,"alarm");}
    public static void badgerFinishesDryDig(GameTestHelper helper) {dig(helper,false,"normal");}
    public static void meerkatStopsAtReplacedFloor(GameTestHelper helper) {dig(helper,true,"floor");}
    public static void meerkatYieldsDigToRival(GameTestHelper helper) {dig(helper,true,"claim");}
    public static void meerkatCannotDigFromAfar(GameTestHelper helper) {dig(helper,true,"moved");}
    public static void meerkatStopsOnAlarm(GameTestHelper helper) {dig(helper,true,"alarm");}
    public static void meerkatFinishesDryDig(GameTestHelper helper) {dig(helper,true,"normal");}

    private static void dig(GameTestHelper helper,boolean meerkat,String change) {
        var level=helper.getLevel();
        var cell=helper.absolutePos(new BlockPos(3,24,3));
        var at=Vec3.atBottomCenterOf(cell);
        var old=level.getBlockState(cell.below());
        long clock=level.getDefaultClockTime();
        var claims=Spots.Claims.of(level);
        var rival=java.util.UUID.randomUUID();
        var badger=BadgerContent.BADGER.create(level,EntitySpawnReason.COMMAND);
        var scout=MeerkatContent.MEERKAT.create(level,EntitySpawnReason.COMMAND);
        var animal=meerkat?scout:badger;
        animal.snapTo(at);
        animal.setOnGround(true);
        animal.getRandom().setSeed(42);
        var forage=new MeerkatForageGoal(scout);
        var snuffle=badger.new SnuffleGoal();
        var goal=meerkat?forage:snuffle;
        try {
            helper.setTime(meerkat?6000:18000);
            level.setBlockAndUpdate(cell.below(),Blocks.DIRT.defaultBlockState());
            if(meerkat)hungry(scout);else hungry(badger);
            int attempts=0;
            while(!goal.canUse())helper.assertTrue(++attempts<200,"available dry patch");
            goal.start();
            helper.assertTrue(claims.held(cell,LooseSpots.ROOT,level.getGameTime()),"dig site claimed");
            goal.tick();
            var move=animal.getMoveControl();
            if(move.hasWanted()) {
                animal.snapTo(new Vec3(move.getWantedX(),at.y,move.getWantedZ()));
                goal.tick();
            }
            if(meerkat)helper.assertTrue(forage.digPose()>0,"meerkat started digging");
            else {
                helper.assertTrue(snuffle.mode()==Badger.SnuffleGoal.Mode.DRY,"dry dig started");
                goal.tick();
                helper.assertTrue(badger.doing()==MobBehaviour.Doing.DIG,"badger arrived at dig site");
                for(int n=2;n<Badger.DRY_DIG;n++)goal.tick();
            }
            float before=animal.mind().hunger();
            switch(change) {
                case "floor"->level.setBlockAndUpdate(cell.below(),Blocks.STONE.defaultBlockState());
                case "moved"->animal.snapTo(at.add(7,0,0));
                case "alarm"->{if(meerkat)scout.setAlarm(true);else badger.setDisplaying(true);}
                case "claim"->{
                    claims.release(cell,LooseSpots.ROOT,animal.getUUID());
                    helper.assertTrue(claims.claim(cell,LooseSpots.ROOT,rival,1,level.getGameTime()),"rival took patch");
                }
                case "normal"->{}
                default->throw new IllegalArgumentException(change);
            }
            goal.tick();
            if(change.equals("normal")) {
                if(meerkat) {
                    helper.assertTrue(forage.phase()==MeerkatForageGoal.Phase.DIG,"ordinary dig continues");
                    for(int i=0;i<MeerkatForageGoal.DIG_MAX;i++)goal.tick();
                    helper.assertTrue(forage.phase()!=MeerkatForageGoal.Phase.DIG,"ordinary dig completes");
                } else helper.assertTrue(animal.mind().hunger()<before,"ordinary dig gives food");
                helper.assertTrue(level.getBlockState(cell.below()).is(Blocks.DIRT),"soil stays intact");
            } else helper.assertTrue(!goal.canContinueToUse()&&animal.mind().hunger()==before,"no further digging or food");
            goal.stop();
            helper.assertTrue(claims.held(cell,LooseSpots.ROOT,level.getGameTime())==change.equals("claim"),
                    "release only the original claim");
        } finally {
            goal.stop();
            claims.release(cell,LooseSpots.ROOT,rival);
            helper.setTime(clock);
            level.setBlockAndUpdate(cell.below(),old);
        }
        helper.succeed();
    }

    public static void lionHandlesStopInsideDamage(GameTestHelper helper) {lion(helper,"stop",0);}
    public static void lionAbandonsPounceForAlarm(GameTestHelper helper) {lion(helper,"alarm",1);}
    public static void lionSkipsRemovedPrey(GameTestHelper helper) {lion(helper,"remove",2);}
    public static void lionSharesRealKill(GameTestHelper helper) {lion(helper,"kill",3);}

    private static void lion(GameTestHelper helper,String change,int layer) {
        var level=helper.getLevel();
        // Separate concurrent prey boxes during the eight game ticks of the pounce.
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,15+layer*40,3)));
        var cat=LionContent.LION.create(level,EntitySpawnReason.COMMAND);
        cat.snapTo(at);
        var hunt=cat.hunt;
        var prey=new Animal(OstrichContent.OSTRICH,level) {
            @Override public boolean isFood(ItemStack stack) {return false;}
            @Override public AgeableMob getBreedOffspring(ServerLevel server,AgeableMob partner) {return null;}
            @Override public boolean hurtServer(ServerLevel server,DamageSource source,float amount) {
                if(change.equals("stop"))hunt.stop();
                if(change.equals("remove")) {discard();return true;}
                return super.hurtServer(server,source,amount);
            }
        };
        prey.snapTo(at.add(1,0,0));
        prey.setHealth(1);
        prey.setNoAi(true);
        prey.setNoGravity(true);
        long clock=level.getDefaultClockTime();
        boolean started=false;
        try {
            helper.setTime(18000);
            hungry(cat);
            helper.assertTrue(level.addFreshEntity(prey)&&LionHunt.prey(prey),"wild ostrich in range");
            helper.assertTrue(hunt.canUse(),"lioness chose a target");
            hunt.start();
            hunt.tick();
            helper.assertTrue(hunt.pose()==Lion.Work.POUNCE,"pounce in progress");
            started=true;
        } finally {
            helper.setTime(clock);
            if(!started) {hunt.stop();prey.discard();}
        }
        helper.runAfterDelay(9,()->{
            try {
                if(change.equals("alarm"))cat.setAlarm(true);
                hunt.tick();
                if(change.equals("alarm"))helper.assertTrue(prey.isAlive()&&!hunt.canContinueToUse(),"alarm interrupts pounce");
                if(change.equals("kill"))helper.assertTrue(prey.isDeadOrDying()&&cat.lastMeal()==level.getGameTime()
                        &&hunt.guarding()!=null,"real kill shared");
                else helper.assertTrue(cat.lastMeal()<0&&hunt.guarding()==null,"interrupted hunt gives no meal");
            } finally {
                hunt.stop();
                if(!prey.isRemoved())prey.discard();
            }
            helper.succeed();
        });
    }

    private static <T extends Mob & Mind.Holder> void hungry(T hunter) {
        var data=new CompoundTag();
        var mind=new CompoundTag();
        mind.putFloat("Hunger",1);
        mind.putFloat("Thirst",0);
        mind.putFloat("Fatigue",0);
        data.put("Mind",mind);
        hunter.mind().load(TagValueInput.create(ProblemReporter.DISCARDING,hunter.level().registryAccess(),data));
        for(int i=0;i<40;i++) {hunter.tickCount++;hunter.mind().tick(hunter);}
    }

    public static void stalkHandlesStopInsideDamage(GameTestHelper helper) {stalk(helper,"stop");}
    public static void stalkCannotEatRemovedQuarry(GameTestHelper helper) {stalk(helper,"remove");}
    public static void stalkCannotClaimOtherDeath(GameTestHelper helper) {stalk(helper,"other");}
    public static void stalkCancelsForAlarm(GameTestHelper helper) {stalk(helper,"alarm");}
    public static void stalkCancelsWhenHunterDies(GameTestHelper helper) {stalk(helper,"dead");}
    public static void stalkCooldownUsesGameTime(GameTestHelper helper) {stalk(helper,"cool");}
    public static void stalkRegistersRealKill(GameTestHelper helper) {stalk(helper,"kill");}

    private static void stalk(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,4,3)));
        var cat=SnowLeopardContent.SNOW_LEOPARD.create(level,EntitySpawnReason.COMMAND);
        cat.snapTo(at);
        hungry(cat);
        var hunt=new SnowLeopardHunt(cat);
        // Simulate a damage callback without installing any global event handlers.
        var rabbit=new Rabbit(EntityTypes.RABBIT,level) {
            @Override public boolean hurtServer(ServerLevel server,DamageSource source,float amount) {
                if(change.equals("stop"))hunt.stop();
                if(change.equals("remove")) {discard();return false;}
                if(change.equals("other"))return super.hurtServer(server,server.damageSources().fall(),100);
                return super.hurtServer(server,source,amount);
            }
        };
        rabbit.snapTo(at.add(1,0,0));
        rabbit.setHealth(1);
        helper.assertTrue(level.addFreshEntity(rabbit),"wild rabbit present");
        try {
            helper.assertTrue(hunt.canUse()&&hunt.quarry()==rabbit,"rabbit selected");
            hunt.start();
            for(int n=1;n<12;n++)hunt.tick();
            if(change.equals("alarm"))cat.setAlarm(true);
            if(change.equals("dead"))cat.discard();
            if(change.equals("cool")) {
                hunt.stop();
                for(int i=0;i<1300;i++)helper.assertFalse(hunt.canUse(),"repeated polls cannot advance time");
            } else {
                hunt.tick();
                if(change.equals("kill")) {
                    helper.assertTrue(hunt.stage()==StalkGoal.Stage.EAT&&rabbit.isDeadOrDying()
                            &&cat.lastKill()==level.getGameTime(),"first killing hit records a meal");
                } else {
                    if(change.equals("alarm")||change.equals("dead"))helper.assertTrue(rabbit.isAlive(),"interruption prevented attack");
                    helper.assertTrue(!hunt.canContinueToUse()&&hunt.stage()!=StalkGoal.Stage.EAT&&cat.lastKill()<0,
                            "no meal or kill clock for an interrupted strike");
                }
            }
        } finally {
            hunt.stop();
            hunt.stop();
            if(!rabbit.isRemoved())rabbit.discard();
        }
        helper.succeed();
    }

    public static void foxGetsCreditOnSelectorStop(GameTestHelper helper) {fox(helper,"stop");}
    public static void foxGetsCreditOnRunningTick(GameTestHelper helper) {fox(helper,"kill");}
    public static void foxDoesNotEatUnloadedHare(GameTestHelper helper) {fox(helper,"unload");}
    public static void foxDoesNotEatAccidentalDeath(GameTestHelper helper) {fox(helper,"fall");}
    public static void foxPausesAfterTargetLoss(GameTestHelper helper) {fox(helper,"lost");}
    public static void foxPausesForNameTag(GameTestHelper helper) {fox(helper,"name");}
    public static void foxPausesWhenUnableToPursue(GameTestHelper helper) {fox(helper,"unable");}
    public static void foxKeepsReplacementTarget(GameTestHelper helper) {fox(helper,"other");}
    public static void foxEndsLongChase(GameTestHelper helper) {fox(helper,"timeout");}

    private static void fox(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,4,3)));
        var fox=EntityTypes.FOX.create(level,EntitySpawnReason.COMMAND);
        var hare=SnowshoeHareContent.SNOWSHOE_HARE.create(level,EntitySpawnReason.NATURAL);
        var other=EntityTypes.RABBIT.create(level,EntitySpawnReason.COMMAND);
        fox.snapTo(at);
        hare.snapTo(at.add(1,0,0));
        other.snapTo(at);
        boolean[] able={true};
        var hunt=new HareHuntGoal(fox,()->able[0]);
        helper.assertTrue(level.addFreshEntity(hare),"wild hare in range");
        try {
            helper.assertTrue(hunt.canUse()&&fox.getTarget()==hare,"fox selected hare");
            hunt.start();
            long now=level.getGameTime();
            switch(change) {
                case "kill","stop"->{
                    helper.assertTrue(hare.hurtServer(level,level.damageSources().mobAttack(fox),100)&&hare.isDeadOrDying(),"fox kill");
                    if(change.equals("stop"))fox.setTarget(null);
                }
                case "unload","fall"->{
                    helper.assertTrue(hare.hurtServer(level,level.damageSources().mobAttack(fox),1)&&hare.isAlive(),"nonfatal wound");
                    if(change.equals("unload"))hare.discard();
                    else helper.assertTrue(hare.hurtServer(level,level.damageSources().fall(),100)&&hare.isDeadOrDying(),"accidental death");
                }
                case "lost"->fox.setTarget(null);
                case "other"->fox.setTarget(other);
                case "name"->hare.setCustomName(Component.literal("Flake"));
                case "unable"->able[0]=false;
                case "timeout"->{for(int i=1;i<HareHuntGoal.CHASE_MAX;i++)hunt.tick();}
                default->throw new IllegalArgumentException(change);
            }
            if(change.equals("stop"))helper.assertFalse(hunt.canContinueToUse(),"selector ends chase");
            else {
                hunt.tick();
                helper.assertFalse(hunt.canContinueToUse(),"running tick ends chase");
            }
            hunt.stop();
            hunt.stop();
            helper.assertTrue(fox.getTarget()==(change.equals("other")?other:null),"release only the hare target");
            if(change.equals("kill")||change.equals("stop")) {
                long elapsed=hunt.satedUntil()-now;
                helper.assertTrue(elapsed>=HareHuntGoal.SATED_LEAST&&elapsed<=HareHuntGoal.SATED_MOST
                        &&hunt.breakUntil()==0,"fox gets one meal cooldown");
            } else helper.assertTrue(hunt.breakUntil()==now+HareHuntGoal.BREAK&&hunt.satedUntil()==0,
                    "lost chase gets a break and no meal");
        } finally {
            hunt.stop();
            if(!hare.isRemoved())hare.discard();
        }
        helper.succeed();
    }
}
