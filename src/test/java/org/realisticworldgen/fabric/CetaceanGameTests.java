package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.BelugaContent;
import org.realisticworldgen.fabric.fauna.GreySealContent;
import org.realisticworldgen.fabric.fauna.KrillContent;
import org.realisticworldgen.fabric.fauna.MantaRay;
import org.realisticworldgen.fabric.fauna.MantaRayContent;
import org.realisticworldgen.fabric.fauna.WhaleSharkContent;
import org.realisticworldgen.fabric.mob.BaitBallGoal;
import org.realisticworldgen.fabric.mob.BreathingHoleGoal;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.OrcaSealChaseGoal;
import org.realisticworldgen.fabric.mob.Shoal;
import org.realisticworldgen.fabric.mob.WhaleRouteGoal;

/** Exercises real water, movement and collision checks on the server. */
public class CetaceanGameTests {
    @GameTest
    public void orcaCanRecheckAProvokingPlayerWithoutRecursiveTargetValidation(GameTestHelper h) {
        var orca=GreatWhales.ORCA.create(h.getLevel(),EntitySpawnReason.COMMAND);
        var attacker=h.makeMockPlayer(GameType.SURVIVAL);
        var bystander=h.makeMockPlayer(GameType.SURVIVAL);
        orca.snapTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3,3,3))));
        attacker.snapTo(orca.position().add(2,0,0));
        bystander.snapTo(orca.position().add(-2,0,0));
        orca.setTarget(bystander);
        h.assertTrue(orca.getTarget()==null,"a swimmer is safe before provocation");
        orca.setLastHurtByMob(attacker);
        orca.setTarget(attacker);
        h.assertTrue(orca.getTarget()==attacker,"the orca can read back the target it just acquired");
        orca.setLastHurtByMob(null);
        for(int i=0;i<16;i++) {
            h.assertTrue(orca.getTarget()==attacker&&orca.canAttack(attacker),"retaliation persists");
            h.assertTrue(!orca.canAttack(bystander),"retaliation does not spread to other players");
        }
        orca.setTarget(null);
        h.assertTrue(!orca.canAttack(attacker)&&orca.getTarget()==null,"retaliation ends with the target");
        h.succeed();
    }

    @GameTest
    public void whaleCalfKeepsItsParentAndStopsAtReefs(GameTestHelper h) {
        var level=h.getLevel();
        // Keep both swimmers and all the guard's water samples inside one tracked chunk.
        var origin=h.absolutePos(new BlockPos(3,124,3));
        var at=new BlockPos((origin.getX()&~15)+3,origin.getY(),(origin.getZ()&~15)+8);
        var pool=BlockPos.betweenClosed(at.offset(-2,-2,-6),at.offset(11,5,5));
        var parent=GreatWhales.WHALE.create(level,EntitySpawnReason.COMMAND);
        var newborn=GreatWhales.WHALE.create(level,EntitySpawnReason.BREEDING);
        newborn.setAge(-24000);
        newborn.setParent(parent.getUUID());
        var calf=GreatWhales.WHALE.create(level,EntitySpawnReason.LOAD);
        reload(calf,save(newborn));
        h.assertTrue(calf.isBaby()&&parent.getUUID().equals(calf.parent()),"saved escort link");
        var side=at.offset(8,1,-3);
        try {
            for(var p:pool) level.setBlock(p,Blocks.WATER.defaultBlockState(),18);
            for(var w:new Whale[]{parent,calf}) {
                var pos=Vec3.atBottomCenterOf(w==parent?at:side);
                w.setNoAi(true);
                w.snapTo(pos);
                h.assertTrue(level.addFreshEntity(w),"swimmer tracked");
                w.tick();
                w.tick();
                w.snapTo(pos);
                w.setNoAi(false);
                w.yBodyRot=w.yBodyRotO=0;
                w.setDeltaMovement(0,0,.105);
                h.assertTrue(w.isUnderWater()&&w.isInWater(),"submerged swimmer");
            }
            var goal=calf.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                    .filter(WhaleCalfGoal.class::isInstance).map(WhaleCalfGoal.class::cast).findFirst().orElseThrow();
            h.assertTrue(goal.canUse(),"clear crossing beside the saved parent");
            goal.start();
            goal.tick();
            var swim=calf.getMoveControl();
            h.assertTrue(swim.getWantedZ()>calf.getZ()+1,"calf makes forward progress");
            for(int z=-3;z<=0;z++) for(int y=0;y<=3;y++)
                level.setBlock(at.offset(4,y,z),Blocks.STONE.defaultBlockState(),18);
            goal.tick();
            h.assertFalse(goal.canContinueToUse(),"reef separates the pair");
            h.assertTrue(swim.getWantedZ()==calf.getZ(),"stale swim order cancelled");
            h.assertTrue(parent.getUUID().equals(calf.parent()),"separation preserves the parent");
            calf.setAge(0);
            h.assertTrue(calf.parent()==null,"independent at adulthood");
        } finally {
            calf.discard();
            parent.discard();
            for(var p:pool) level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
        }
        h.succeed();
    }

    @GameTest
    public void whalesTurnOffShoalsAndAvoidIce(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,3,3)).above(35);
        // A narrow eastbound channel. The only clear course is east of the initial heading.
        var box=BlockPos.betweenClosed(at.offset(-2,-2,-2),at.offset(17,4,2));
        try {
            for(var p:box) level.setBlock(p,Blocks.WATER.defaultBlockState(),18);
            var whale=GreatWhales.WHALE.create(level,EntitySpawnReason.COMMAND);
            whale.setNoAi(true);
            whale.snapTo(Vec3.atBottomCenterOf(at));
            whale.tick();
            whale.setYRot(0);
            whale.setNoAi(false);
            var route=new WhaleRouteGoal(whale,1);
            helper.assertTrue(route.canUse()&&whale.getMoveControl().getWantedX()>at.getX()+20,
                    "turn into the only deep channel on a vanilla world");
            helper.assertTrue(whale.canBreach(),"open air over whale");
            level.setBlock(at.above(5),Blocks.ICE.defaultBlockState(),18);
            helper.assertFalse(whale.canBreach(),"no breaching through the ice");
            route.stop();
            level.setBlock(at.east(8).below(2),Blocks.STONE.defaultBlockState(),18);
            helper.assertFalse(route.canUse(),"avoid the shoal after a dive");
        } finally {
            level.setBlock(at.above(5),Blocks.AIR.defaultBlockState(),18);
            for(var p:box) level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
        }
        helper.succeed();
    }

    @GameTest
    public void sealRefugeAndLastMomentProtection(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(2,3,3));
        var pool=BlockPos.betweenClosed(at.offset(-1,-1,-1),at.offset(4,1,1));
        try {
            for(var p:pool) level.setBlock(p,Blocks.WATER.defaultBlockState(),18);
            for(int scenario=0;scenario<4;scenario++) {
                var orca=GreatWhales.ORCA.create(level,EntitySpawnReason.COMMAND);
                var seal=GreySealContent.GREY_SEAL.create(level,EntitySpawnReason.COMMAND);
                orca.setNoAi(true);
                seal.setNoAi(true);
                orca.snapTo(Vec3.atBottomCenterOf(at));
                seal.snapTo(Vec3.atBottomCenterOf(at.east(4)));
                level.addFreshEntity(seal);
                orca.tick();
                seal.tick();
                orca.setNoAi(false);
                var tag=new CompoundTag();
                var mind=new CompoundTag();
                mind.putFloat("Hunger",1);
                tag.put("Mind",mind);
                orca.mind().load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),tag));
                var chase=chase(orca);
                helper.assertTrue(chase.canUse(),"hungry orca spots seal");
                chase.start();
                seal.setDeltaMovement(0,0,.1);
                chase.tick();
                helper.assertTrue(orca.getMoveControl().getWantedZ()>seal.getZ(),"leads moving seal");
                seal.snapTo(Vec3.atBottomCenterOf(at.east(2)));
                if(scenario==0) seal.setCustomName(Component.literal("Safe"));
                if(scenario==1) level.setBlock(at.east(2).below(),Blocks.STONE.defaultBlockState(),18);
                if(scenario==2) for(int i=0;i<2;i++)
                    level.setBlock(at.east().above(i),Blocks.STONE.defaultBlockState(),18);
                chase.tick();
                helper.assertTrue(seal.isAlive()==(scenario!=3)&&!chase.pursuing(),"seal protection "+scenario);
                chase.stop();
                long until=OrcaSealChaseGoal.stampAfter(scenario==3,level.getGameTime());
                var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
                orca.addAdditionalSaveData(out);
                var reloaded=GreatWhales.ORCA.create(level,EntitySpawnReason.LOAD);
                reloaded.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult()));
                helper.assertTrue(chase(reloaded).satedUntil()==until,"cooldown survives reload");
                seal.discard();
                for(var p:pool) level.setBlock(p,Blocks.WATER.defaultBlockState(),18);
            }
        } finally {
            for(var p:pool) level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
        }
        helper.succeed();
    }

    @GameTest
    public void iceBreathRequiresOpenAir(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,3,3)).above(16);
        var pool=BlockPos.betweenClosed(at.offset(-2,-3,-2),at.offset(2,0,2));
        var rules=level.getGameRules();
        boolean old=rules.get(GameRules.MOB_GRIEFING);
        try {
            rules.set(GameRules.MOB_GRIEFING,true,level.getServer());
            for(var p:pool) level.setBlock(p,(p.getY()==at.getY()?Blocks.ICE:Blocks.WATER).defaultBlockState(),18);
            level.setBlock(at.above(),Blocks.ICE.defaultBlockState(),18);
            helper.assertFalse(BreathingHoleGoal.canOpen(level,at),"never cut into the underside of thick ice");
            level.setBlock(at.above(),Blocks.AIR.defaultBlockState(),18);
            for(var type:java.util.List.of(PackIceLife.NARWHAL,BelugaContent.BELUGA)) {
                var swimmer=type.create(level,EntitySpawnReason.COMMAND);
                swimmer.setNoAi(true);
                swimmer.snapTo(Vec3.atBottomCenterOf(at.below(2)));
                swimmer.tick();
                var kept=(MobBehaviour.Keeps)swimmer;
                kept.keep(at);
                var goal=new BreathingHoleGoal(swimmer,1,3,1,20,s->{},null);
                helper.assertTrue(goal.canUse(),"remembered thin ice");
                goal.start();
                level.setBlock(at,Blocks.STONE.defaultBlockState(),18);
                goal.tick();
                helper.assertFalse(goal.surfacing()||kept.kept()!=null,"a blocked opening cannot give air");
                goal.stop();
                rules.set(GameRules.MOB_GRIEFING,false,level.getServer());
                level.setBlock(at,Blocks.ICE.defaultBlockState(),18);
                kept.keep(at);
                goal=new BreathingHoleGoal(swimmer,1,3,1,20,s->{},null);
                helper.assertFalse(goal.canUse(),"protected sheet stays closed");
                level.setBlock(at,Blocks.WATER.defaultBlockState(),18);
                kept.keep(at);
                goal=new BreathingHoleGoal(swimmer,1,3,1,20,s->{},null);
                helper.assertTrue(goal.canUse(),"an open hole still works");
                goal.start();
                goal.tick();
                helper.assertTrue(goal.surfacing(),"animal breathes at opening");
                level.setBlock(at.above(),Blocks.STONE.defaultBlockState(),18);
                goal.tick();
                helper.assertFalse(goal.surfacing(),"a new roof interrupts the breath");
                goal.stop();
                rules.set(GameRules.MOB_GRIEFING,true,level.getServer());
                level.setBlock(at.above(),Blocks.AIR.defaultBlockState(),18);
                level.setBlock(at,Blocks.ICE.defaultBlockState(),18);
                kept.keep(at);
                goal=new BreathingHoleGoal(swimmer,1,3,1,20,s->{},null);
                helper.assertTrue(goal.canUse(),"reopen thin ice");
                goal.start();
                goal.tick();
                helper.assertTrue(goal.surfacing()&&level.getBlockState(at).is(Blocks.WATER),"maintained breathing hole");
                goal.stop();
                level.setBlock(at,Blocks.ICE.defaultBlockState(),18);
            }
        } finally {
            rules.set(GameRules.MOB_GRIEFING,old,level.getServer());
            for(var p:pool) level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
            level.setBlock(at.above(),Blocks.AIR.defaultBlockState(),18);
        }
        helper.succeed();
    }

    @GameTest
    public void filterFeedersCannotEatThroughGlass(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,3,3)).above(6);
        var pool=BlockPos.betweenClosed(at.offset(-1,-1,-1),at.offset(1,4,3));
        var krill=KrillContent.KRILL_SWARM.create(level,EntitySpawnReason.COMMAND);
        try {
            for(var p:pool) level.setBlock(p,Blocks.WATER.defaultBlockState(),18);
            var shark=WhaleSharkContent.TYPE.create(level,EntitySpawnReason.COMMAND);
            var ray=MantaRayContent.MANTA_RAY.create(level,EntitySpawnReason.COMMAND);
            shark.setNoAi(true);
            ray.setNoAi(true);
            krill.setNoAi(true);
            krill.setCount(40);
            shark.snapTo(Vec3.atBottomCenterOf(at));
            ray.snapTo(Vec3.atBottomCenterOf(at.above(2)));
            krill.snapTo(Vec3.atBottomCenterOf(at.above(2).south(2)));
            level.addFreshEntity(krill);
            shark.tick();
            ray.tick();
            krill.tick();
            shark.setYRot(0);
            var feed=shark.getGoalSelector().getAvailableGoals().stream().filter(g->g.getPriority()==1)
                    .findFirst().orElseThrow().getGoal();
            helper.assertTrue(MantaRay.mayTake(ray,krill),"manta can see prey in same pool");
            for(int y=0;y<=4;y++) level.setBlock(at.south().above(y),Blocks.GLASS.defaultBlockState(),18);
            feed.start();
            for(int i=1;i<100;i++) feed.tick();
            helper.assertTrue(krill.count()==40,"whale shark cannot eat through glass");
            helper.assertFalse(MantaRay.mayTake(ray,krill),"manta cannot eat through glass");
            for(int y=0;y<=4;y++) level.setBlock(at.south().above(y),Blocks.WATER.defaultBlockState(),18);
            for(int i=0;i<80;i++) feed.tick();
            helper.assertTrue(krill.count()<40,"whale shark takes krill in open water");
            feed.stop();
        } finally {
            krill.discard();
            for(var p:pool) level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
        }
        helper.succeed();
    }

    private static CompoundTag save(Cetacean animal) {
        var output=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,animal.registryAccess());
        animal.saveWithoutId(output);
        return output.buildResult();
    }

    private static void reload(Cetacean animal,CompoundTag data) {
        animal.load(TagValueInput.create(ProblemReporter.DISCARDING,animal.registryAccess(),data));
    }

    @GameTest
    public void calfGrowthSurvivesReloadAndRestoresAdultCollision(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,3,3)).above(24);
        for(var type:java.util.List.of(GreatWhales.WHALE,GreatWhales.ORCA)) {
            var young=type.create(level,EntitySpawnReason.BREEDING);
            young.snapTo(Vec3.atBottomCenterOf(at));
            young.setNoAi(true);
            float adult=young.getBbWidth();
            young.setAge(-24000);
            helper.assertTrue(young.isBaby()&&young.getAgeScale()==.5F,"ageable newborn "+type);
            helper.assertTrue(young.getScale()==1,"no second reduction by attribute");
            if(young instanceof Orca orca) helper.assertTrue(orca.learner(),"newborn watches the pod");
            var data=save(young);
            if(young instanceof Whale) helper.assertTrue(data.getLongOr("WhaleAge",-1)==0,"newborn lifespan starts at zero");
            var copy=type.create(level,EntitySpawnReason.LOAD);
            reload(copy,data);
            boolean whale=copy instanceof Whale;
            helper.assertTrue(copy.getAge()==-24000&&copy.isBaby(),"growth saved "+type);
            helper.assertTrue(Math.abs(copy.getBbWidth()-(whale?1.8F:1.1F))<.001F
                    &&Math.abs(copy.getBbHeight()-(whale?1.8F:.9F))<.001F,"calf dimensions "+type);
            var ceiling=at.above(whale?2:1);
            try {
                level.setBlock(ceiling,Blocks.STONE.defaultBlockState(),18);
                helper.assertTrue(level.noCollision(copy,copy.getBoundingBox()),"calf fits below shelf");
                copy.setAge(-1);
                copy.aiStep();
                copy.snapTo(Vec3.atBottomCenterOf(at));
                helper.assertTrue(!copy.isBaby()&&copy.getBbWidth()==adult,"growth updates the box");
                helper.assertFalse(level.noCollision(copy,copy.getBoundingBox()),"adult too tall for shelf");
            } finally {
                level.setBlock(ceiling,Blocks.AIR.defaultBlockState(),18);
            }
            copy.setAge(6000);
            reload(young,save(copy));
            helper.assertTrue(!young.isBaby()&&young.getAge()==6000,"parent cooldown survives reload");
        }
        helper.succeed();
    }

    @GameTest
    public void oldLifetimesAndGrowingTagsMigrateOnce(GameTestHelper helper) {
        var level=helper.getLevel();
        var adult=GreatWhales.WHALE.create(level,EntitySpawnReason.COMMAND);
        var data=save(adult);
        data.remove("WhaleAge");
        data.putLong("Age",87654L);
        data.putLong("Lifespan",Whale.OLD_AGE);
        var copy=GreatWhales.WHALE.create(level,EntitySpawnReason.LOAD);
        reload(copy,data);
        helper.assertTrue(copy.getAge()==0&&!copy.isBaby(),"legacy lifetime is not a breeding cooldown");
        var migrated=save(copy);
        helper.assertTrue(migrated.getLongOr("WhaleAge",-1)==87654L
                &&migrated.getLongOr("Lifespan",-1)==Whale.OLD_AGE,"lifetime and death threshold retained");
        for(var type:java.util.List.of(GreatWhales.WHALE,GreatWhales.ORCA)) {
            var animal=type.create(level,EntitySpawnReason.COMMAND);
            var tag="cf_growing_"+(level.getGameTime()+321);
            animal.addTag(tag);
            animal.addTag("cf_growing_other");
            var old=save(animal);
            old.remove("WhaleAge");
            old.putLong("Age",12345L);
            var calf=type.create(level,EntitySpawnReason.LOAD);
            reload(calf,old);
            helper.assertTrue(calf.getAge()==-321&&calf.isBaby(),"remaining growth clock "+type);
            helper.assertTrue(!calf.entityTags().contains(tag)&&calf.entityTags().contains("cf_growing_other"),
                    "only the valid legacy timer was consumed");
            reload(animal,save(calf));
            helper.assertTrue(animal.getAge()==-321&&animal.getScale()==1,"no compounded age scaling");
        }
        helper.succeed();
    }


    @GameTest
    public void podSearchRespectsChangesInRange(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,3,3)).above(35);
        var cow=GreatWhales.ORCA.create(level,EntitySpawnReason.COMMAND);
        var calf=GreatWhales.ORCA.create(level,EntitySpawnReason.BREEDING);
        try {
            calf.setBaby(true);
            cow.snapTo(Vec3.atBottomCenterOf(at));
            // The test arena can end on a chunk boundary. Keep both animals in its
            // active chunk so the six-block test measures pod range on the first tick.
            var beside=(at.getX() & 15)<8?at.east(6):at.west(6);
            calf.snapTo(Vec3.atBottomCenterOf(beside));
            helper.assertTrue(level.addFreshEntity(cow)&&level.addFreshEntity(calf),"both orcas spawned");
            helper.assertTrue(level.getEntity(calf.getUUID())==calf,"calf visible to entity queries");
            helper.assertFalse(cow.pod(2).contains(calf),"small search excludes calf");
            helper.assertTrue(cow.pod(24).contains(calf),"larger search includes calf immediately");
            helper.assertFalse(cow.pod(2).contains(calf),"search can also shrink");
        } finally {
            cow.discard();
            calf.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void podRefreshesWhenAPartnerLeaves(GameTestHelper helper) {
        var level=helper.getLevel();
        var origin=helper.absolutePos(new BlockPos(3,3,3)).above(35);
        var at=new BlockPos((origin.getX()&~15)+4,origin.getY(),(origin.getZ()&~15)+8);
        var lead=GreatWhales.ORCA.create(level,EntitySpawnReason.COMMAND);
        var partner=GreatWhales.ORCA.create(level,EntitySpawnReason.COMMAND);
        var other=GreatWhales.ORCA.create(level,EntitySpawnReason.COMMAND);
        try {
            lead.snapTo(Vec3.atBottomCenterOf(at));
            partner.snapTo(Vec3.atBottomCenterOf(at.east(6)));
            other.snapTo(Vec3.atBottomCenterOf(at.east(5)));
            helper.assertTrue(level.addFreshEntity(lead)&&level.addFreshEntity(partner),"pair tracked");
            var first=lead.pod(20);
            helper.assertTrue(first.contains(partner)&&lead.pod(20)==first,"stable pod reuses search");
            partner.discard();
            helper.assertTrue(level.addFreshEntity(other),"replacement tracked");
            var next=lead.pod(20);
            helper.assertTrue(!next.contains(partner)&&next.contains(other),"replacement joins at unchanged range");
            other.setHealth(0);
            helper.assertFalse(lead.pod(20).contains(other),"dying partner cannot take a turn");
        } finally {
            lead.discard();
            partner.discard();
            other.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void orcaCalfWatchesTwoPassesThenPractisesBeforeFeeding(GameTestHelper helper) {
        lesson(helper,0,false);
    }

    @GameTest
    public void lateOrcaCalfCannotCountAPartialPass(GameTestHelper helper) {
        lesson(helper,7,false);
    }

    @GameTest
    public void orcaCalfFollowsOneTeacherInALargerPod(GameTestHelper helper) {
        lesson(helper,0,true);
    }

    private static void lesson(GameTestHelper helper,int delay,boolean secondAdult) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,3,3)).above(85);
        var pool=BlockPos.betweenClosed(at.offset(-2,-1,-2),at.offset(2,2,2));
        var cow=GreatWhales.ORCA.create(level,EntitySpawnReason.COMMAND);
        var aunt=secondAdult?GreatWhales.ORCA.create(level,EntitySpawnReason.COMMAND):null;
        var calf=GreatWhales.ORCA.create(level,EntitySpawnReason.BREEDING);
        Shoal shoal=null;
        try {
            for(var pos:pool) level.setBlock(pos,Blocks.WATER.defaultBlockState(),18);
            calf.setBaby(true);
            var animals=secondAdult?java.util.List.of(cow,aunt,calf):java.util.List.of(cow,calf);
            for(var animal:animals) {
                animal.setNoAi(true);
                animal.snapTo(Vec3.atBottomCenterOf(animal==cow?at.west():animal==aunt?at.south():at.east()));
                animal.tick();
            }
            // All join together before the calf has selected an adult to follow.
            for(var animal:animals) level.addFreshEntity(animal);
            shoal=Shoal.start(level,at.getX()+.5,at.getY()+.5,at.getZ()+.5,24,123L);
            helper.assertTrue(shoal!=null,"a real school of cod");
            var adult=cow.baitBallGoal();
            var young=calf.baitBallGoal();
            for(var animal:animals) {
                var goal=animal.baitBallGoal();
                helper.assertTrue(goal.canUse()&&goal.shoal()==shoal,"both animals work the same shoal");
                if(goal==young) {
                    for(int i=0;i<delay;i++) {
                        adult.tick();
                        shoal.tick();
                    }
                }
                goal.start();
            }
            int pass=BaitBallGoal.PASS;
            int round=pass*animals.size();
            int rounds=delay==0?3:4;
            int practiceEnd=round*(rounds-1);
            for(int t=1+delay;t<=rounds*round;t++) {
                int passing=0;
                for(var animal:animals) {
                    var goal=animal.baitBallGoal();
                    goal.tick();
                    if(goal.passing()) passing++;
                }
                if(t<=practiceEnd-pass) helper.assertFalse(young.passing(),"must watch two complete passes by one teacher at tick "+t);
                if(t==practiceEnd-pass/2) helper.assertTrue(young.passing(),"calf takes its own practice turn");
                if(t==practiceEnd) helper.assertTrue(young.taken()==0,"practice leaves the shoal intact");
                helper.assertTrue(passing<=1,"one pass at a time");
            }
            helper.assertTrue(adult.taken()==rounds*BaitBallGoal.PER_PASS,"one meal per completed adult pass");
            helper.assertTrue(young.taken()==BaitBallGoal.PER_PASS,"the calf can feed on its next turn");
            adult.tick();
            helper.assertTrue(adult.passing(),"new adult pass");
            cow.snapTo(Vec3.atBottomCenterOf(at.west(20)));
            adult.tick();
            helper.assertFalse(adult.passing(),"swimming away cancels the pass");
            cow.snapTo(Vec3.atBottomCenterOf(at.west()));
            adult.tick();
            helper.assertFalse(adult.passing(),"no resuming an interrupted pass");
        } finally {
            cow.discard();
            if(aunt!=null) aunt.discard();
            calf.discard();
            if(shoal!=null) shoal.vanish();
            for(var pos:pool) level.setBlock(pos,Blocks.AIR.defaultBlockState(),18);
        }
        helper.succeed();
    }

    private static OrcaSealChaseGoal chase(Orca orca) {
        return orca.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(OrcaSealChaseGoal.class::isInstance).map(OrcaSealChaseGoal.class::cast).findFirst().orElseThrow();
    }
}
