package org.realisticworldgen.fabric.mob;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.CrayfishContent;
import org.realisticworldgen.fabric.RiverOtter;
import org.realisticworldgen.fabric.StreamLife;
import static org.realisticworldgen.fabric.mob.MobBehaviour.Doing;

/** A real catch, the parent's jaws, the pup's jaws and one swallow. */
public class OtterProvisionGameTests {
    private static ChaseFishGoal fishing(RiverOtter otter) {
        return otter.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(ChaseFishGoal.class::isInstance).map(ChaseFishGoal.class::cast).findFirst().orElseThrow();
    }

    @GameTest public void beaverWarnsAtTheWaterOnlyWhenItSeesTheOtter(GameTestHelper helper) {
        var level=helper.getLevel();
        for(int x=1;x<=6;x++) for(int z=2;z<=4;z++) {
            helper.setBlock(x,1,z,Blocks.STONE);
            helper.setBlock(x,2,z,Blocks.WATER);
            helper.setBlock(x,3,z,Blocks.WATER);
        }
        var place=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1,3,3))).add(0,.45,0);
        var beaver=StreamLife.BEAVER.create(level,EntitySpawnReason.COMMAND);
        var otter=StreamLife.RIVER_OTTER.create(level,EntitySpawnReason.COMMAND);
        try {
            beaver.snapTo(place);
            otter.snapTo(place.add(4,0,0));
            for(var mob:new net.minecraft.world.entity.Mob[]{beaver,otter}) {
                mob.setNoAi(true);
                mob.tick();
                mob.setNoAi(false);
                mob.setDeltaMovement(Vec3.ZERO);
                mob.getGoalSelector().removeAllGoals(g->true);
                helper.assertTrue(level.addFreshEntity(mob),"animal entered");
            }
            var before=beaver.slaps();
            helper.setBlock(3,3,3,Blocks.STONE);
            helper.setBlock(3,4,3,Blocks.STONE);
            beaver.tickCount=20-Math.floorMod(beaver.getId(),10);
            beaver.aiStep();
            helper.assertTrue(beaver.slaps()==before,"stone hides otter");
            helper.setBlock(3,3,3,Blocks.WATER);
            helper.setBlock(3,4,3,Blocks.AIR);
            beaver.tickCount+=10;
            beaver.aiStep();
            helper.assertTrue(beaver.slaps()==before+1&&beaver.hurried()&&beaver.homing(),
                    "visible otter raises one tail stroke and sends beaver home");
            beaver.tickCount+=10;
            beaver.aiStep();
            helper.assertTrue(beaver.slaps()==before+1&&!otter.isRemoved(),"no second stroke or attack");
        } finally {
            beaver.discard();
            otter.discard();
        }
        helper.succeed();
    }

    @GameTest public void occupiedBeaverVentStopsTheLastStrokeWithoutTakingTheFish(GameTestHelper helper) {
        var level=helper.getLevel();
        for(int x=1;x<=6;x++) for(int z=1;z<=6;z++) {
            helper.setBlock(x,1,z,Blocks.STONE);
            helper.setBlock(x,2,z,Blocks.WATER);
            helper.setBlock(x,3,z,Blocks.WATER);
        }
        var vent=helper.absolutePos(new BlockPos(3,4,5));
        level.setBlockAndUpdate(vent,StreamLife.BEAVER_LODGE_VENT.defaultBlockState());
        var lodge=(org.realisticworldgen.fabric.BeaverLodgeBlockEntity)level.getBlockEntity(vent);
        var place=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3))).add(0,.5,0);
        var otter=StreamLife.RIVER_OTTER.create(level,EntitySpawnReason.COMMAND);
        var cod=EntityTypes.COD.create(level,EntitySpawnReason.NATURAL);
        try {
            otter.snapTo(place);
            cod.snapTo(place.add(.7,0,0));
            for(var mob:new net.minecraft.world.entity.Mob[]{otter,cod}) {
                mob.setNoAi(true);
                mob.tick();
                mob.setNoAi(false);
                helper.assertTrue(level.addFreshEntity(mob),"swimmer entered");
            }
            var hunt=fishing(otter);
            helper.assertTrue(hunt.canUse(),"an empty vent does not hide fish");
            hunt.start();
            lodge.family(1,false);
            hunt.tick();
            helper.assertTrue(!hunt.hunting()&&otter.getMainHandItem().isEmpty()&&cod.isAlive(),
                    "a resident arrived at contact");
            hunt.stop();
            for(int i=0;i<ChaseFishGoal.THINK_EVERY;i++)
                helper.assertFalse(hunt.canUse(),"resident still protects the pool");
            lodge.family(0,false);
            for(int i=1;i<ChaseFishGoal.THINK_EVERY;i++) hunt.canUse();
            helper.assertTrue(hunt.canUse(),"fishing resumes after the last resident leaves");
            hunt.start();
            hunt.tick();
            helper.assertTrue(cod.isRemoved()&&otter.getMainHandItem().is(Items.COD),"normal catch");
            lodge.family(1,false);
            hunt.tick();
            helper.assertTrue(otter.getMainHandItem().is(Items.COD),"existing catch stays in the jaws");
            hunt.stop();
        } finally {
            lodge.family(0,false);
            cod.discard();
            otter.discard();
        }
        helper.succeed();
    }

    @GameTest public void reachingThePerchRadiusIsNotStandingOnTheBank(GameTestHelper helper) {
        var level=helper.getLevel();
        for(int x=1;x<=6;x++) for(int z=2;z<=4;z++) {
            helper.setBlock(x,1,z,x==5&&z==3?Blocks.WATER:Blocks.STONE);
            helper.setBlock(x,2,z,Blocks.AIR);
        }
        var parent=StreamLife.RIVER_OTTER.create(level,EntitySpawnReason.COMMAND);
        var mate=StreamLife.RIVER_OTTER.create(level,EntitySpawnReason.COMMAND);
        var pup=(RiverOtter)parent.getBreedOffspring(level,mate);
        try {
            var perch=helper.absolutePos(new BlockPos(4,1,3));
            var seat=Vec3.atBottomCenterOf(perch.above());
            pup.setBaby(true);
            pup.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2,2,3))));
            parent.snapTo(seat);
            for(var animal:new RiverOtter[]{parent,pup}) {
                animal.setAirSupply(animal.getMaxAirSupply());
                helper.assertTrue(level.addFreshEntity(animal),"family joined");
            }
            pup.setOnGround(true);
            var fish=Items.SALMON.getDefaultInstance();
            var meal=fish.copy();
            parent.setItemSlot(EquipmentSlot.MAINHAND,fish);
            parent.setDoing(Doing.HAUL);
            var offer=new OtterProvision(fish,pup.getUUID(),pup.blockPosition());
            parent.setOnGround(false);
            helper.assertTrue(offer.offer(parent,meal,false)==OtterProvision.Result.KEEP,"no invitation in midair");
            parent.setOnGround(true);
            helper.assertTrue(offer.offer(parent,meal,false)==OtterProvision.Result.APPROACH,"dry adult can invite");
            var goal=pup.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                    .filter(OtterPerchGoal.class::isInstance).findFirst().orElseThrow();
            helper.assertTrue(goal.canUse(),"pup accepts the dry invitation");
            goal.start();

            // Distance to perch.above() is sqrt(2) in block coordinates, inside meal()'s arrival radius.
            parent.setNoAi(true);
            parent.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(5,1,3))).add(0,.7,0));
            parent.tick();
            parent.setNoAi(false);
            parent.setDoing(Doing.HAUL);
            parent.setOnGround(true); // Even a reported floor contact cannot override wet feet.
            helper.assertTrue(parent.blockPosition().closerThan(perch.above(),2)&&parent.isInWater()
                    &&!parent.isUnderWater()&&parent.pupForMeal()==pup&&parent.hasLineOfSight(pup)
                    &&OtterPerchGoal.clear(level,pup.getBoundingBox(),parent.position()),"surface arrival with a clear bank");
            helper.assertTrue(offer.offer(parent,meal,false)==OtterProvision.Result.KEEP,"wet adult cannot renew");
            helper.assertFalse(goal.canContinueToUse(),"pup stops before the next parent update");
            goal.stop();
            offer.cancel(parent.getMoveControl(),parent.position());
            var wet=new OtterProvision(fish,pup.getUUID(),pup.blockPosition());
            helper.assertTrue(wet.offer(parent,meal,false)==OtterProvision.Result.KEEP,"wet adult cannot invite");
            parent.setOnGround(false);
            pup.snapTo(seat);
            helper.assertTrue(wet.offer(parent,meal,false)==OtterProvision.Result.GIVEN
                    &&pup.getMainHandItem()==fish&&parent.getMainHandItem().isEmpty(),"close transfer still works");
        } finally {
            parent.discard();mate.discard();pup.discard();
        }
        helper.succeed();
    }

    @GameTest public void aPupWalksTheLastTwoBlocksToAPerchedParent(GameTestHelper helper) {
        var level=helper.getLevel();
        for(int x=1;x<=6;x++) for(int z=2;z<=4;z++) {
            helper.setBlock(x,1,z,z==2?Blocks.WATER:Blocks.STONE);
            helper.setBlock(x,2,z,Blocks.AIR);
        }
        var parent=StreamLife.RIVER_OTTER.create(level,EntitySpawnReason.COMMAND);
        var mate=StreamLife.RIVER_OTTER.create(level,EntitySpawnReason.COMMAND);
        var pup=(RiverOtter)parent.getBreedOffspring(level,mate);
        try {
            pup.setBaby(true);
            var seat=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4,2,3)));
            parent.snapTo(seat);
            pup.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2,2,3))));
            // The test drives the adult's offer directly. Leave only the pup's response
            // goal, but give both animals normal movement, gravity and collision ticks.
            parent.getGoalSelector().removeAllGoals(g->true);
            pup.getGoalSelector().removeAllGoals(g->!(g instanceof OtterPerchGoal));
            for(var animal:new RiverOtter[]{parent,pup}) {
                animal.setAirSupply(animal.getMaxAirSupply());
                helper.assertTrue(level.addFreshEntity(animal),"family joined");
                // A fresh spawn has no downward motion. Gravity acts after its first
                // move, and only the following collision establishes ground contact.
                level.tickNonPassenger(animal);
                level.tickNonPassenger(animal);
                helper.assertTrue(OtterPerchGoal.perched(animal),"family settled on dry stone");
            }
            var start=pup.position();
            helper.assertTrue(parent.position().equals(seat)&&start.distanceTo(seat)==2,
                    "the pup starts two blocks from the perched adult");
            var fish=Items.SALMON.getDefaultInstance();
            parent.setItemSlot(EquipmentSlot.MAINHAND,fish);
            parent.setDoing(Doing.HAUL);
            var meal=fish.copy();
            var blocked=new OtterProvision(fish,pup.getUUID(),pup.blockPosition());
            helper.setBlock(3,2,3,Blocks.STONE);
            helper.assertTrue(blocked.offer(parent,meal,false)==OtterProvision.Result.KEEP,"wall closes the offer");
            helper.setBlock(3,2,3,Blocks.AIR);
            var interrupted=new OtterProvision(fish,pup.getUUID(),pup.blockPosition());
            var approach=pup.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                    .filter(OtterPerchGoal.class::isInstance).findFirst().orElseThrow();
            helper.assertTrue(interrupted.offer(parent,meal,false)==OtterProvision.Result.APPROACH
                    &&approach.canUse(),"clear approach");
            approach.start();
            approach.tick();
            helper.setBlock(3,2,3,Blocks.STONE);
            helper.assertFalse(approach.canContinueToUse(),"stop when the route closes");
            approach.stop();
            helper.assertTrue(interrupted.offer(parent,meal,false)==OtterProvision.Result.KEEP
                    &&parent.getMainHandItem()==fish&&pup.getMainHandItem().isEmpty(),"interrupted catch stays put");
            interrupted.cancel(parent.getMoveControl(),parent.position());
            helper.setBlock(3,2,3,Blocks.AIR);
            var offer=new OtterProvision(fish,pup.getUUID(),pup.blockPosition());
            var result=offer.offer(parent,meal,false);
            helper.assertTrue(result==OtterProvision.Result.APPROACH,"parent waits beyond jaw reach");
            for(int i=0;i<OtterProvision.WAIT&&result==OtterProvision.Result.APPROACH;i++) {
                level.tickNonPassenger(parent);
                level.tickNonPassenger(pup);
                helper.assertTrue(parent.position().equals(seat)&&OtterPerchGoal.perched(parent)
                        &&OtterPerchGoal.perched(pup),"dry approach with the adult still at its perch, step "+i);
                helper.assertTrue(parent.getMainHandItem()==fish&&pup.getMainHandItem().isEmpty(),
                        "the parent keeps the only salmon until handoff");
                result=offer.offer(parent,meal,false);
            }
            helper.assertTrue(result==OtterProvision.Result.GIVEN&&parent.position().equals(seat)
                    &&pup.position().distanceTo(seat)<=OtterProvision.REACH&&pup.position().distanceTo(start)>0,
                    "pup closes the gap without the adult leaving its perch, result="+result+" pup="+pup.position());
            helper.assertTrue(pup.getMainHandItem()==fish&&parent.getMainHandItem().isEmpty(),"one salmon changed mouths");
            offer.cancel(parent.getMoveControl(),parent.position());
        } finally {
            parent.discard();mate.discard();pup.discard();
        }
        helper.succeed();
    }

    private static net.minecraft.nbt.CompoundTag savedMeal(RiverOtter otter) {
        var data=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,otter.level().registryAccess());
        otter.addAdditionalSaveData(data);
        return data.buildResult();
    }

    private enum Catch { GIVE, PINCH, LEAD, REST, DIVE }

    @GameTest public void freshCrayfishFeedsOnePupAndRespectsDefenses(GameTestHelper helper) {
        for(var scenario:Catch.values()) crayfishCatch(helper,scenario);
        helper.succeed();
    }

    private static void crayfishCatch(GameTestHelper helper,Catch scenario) {
        var level=helper.getLevel();
        for(int x=1;x<=6;x++) for(int z=1;z<=6;z++) {
            helper.setBlock(x,1,z,Blocks.STONE);
            helper.setBlock(x,2,z,Blocks.WATER);
            helper.setBlock(x,3,z,Blocks.WATER);
        }
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3)));
        var parent=StreamLife.RIVER_OTTER.create(level,EntitySpawnReason.COMMAND);
        var mate=StreamLife.RIVER_OTTER.create(level,EntitySpawnReason.COMMAND);
        var pup=(RiverOtter)parent.getBreedOffspring(level,mate);
        var prey=CrayfishContent.CRAYFISH.create(level,EntitySpawnReason.NATURAL);
        var hunt=fishing(parent);
        var eat=fishing(pup);
        try {
            pup.setBaby(true);
            parent.snapTo(at.add(0,.55,0));
            pup.snapTo(at.add(scenario==Catch.DIVE?2.4:1.25,.72,0));
            prey.snapTo(at.add(-.55,.42,0));
            for(var mob:new net.minecraft.world.entity.Mob[]{parent,pup,prey}) {
                mob.setNoAi(true);
                mob.tick();
                mob.setNoAi(false);
                helper.assertTrue(level.addFreshEntity(mob),"fixture joined");
            }
            helper.assertTrue(parent.pupForMeal()==pup&&!eat.canUse()&&hunt.canUse(),"adult hunts for its own dependent pup");
            hunt.start();
            if(scenario==Catch.LEAD) {
                var leash=TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
                leash.child("leash").store("UUID",UUIDUtil.CODEC,mate.getUUID());
                prey.readLeashData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),leash.buildResult()));
                helper.assertTrue(prey.mayBeLeashed()&&!prey.isLeashed(),"saved holder still loading");
            }
            // First rolls .098 and .731 straddle both pinch thresholds.
            prey.getRandom().setSeed(scenario==Catch.PINCH?4096L:0L);
            hunt.tick();
            long now=level.getGameTime();
            if(scenario==Catch.PINCH||scenario==Catch.LEAD) {
                helper.assertTrue(prey.isAlive()&&parent.getMainHandItem().isEmpty()&&pup.getMainHandItem().isEmpty(),
                        "protected or resisting prey stays alive");
                long until=savedMeal(parent).getLongOr("CrayfishFreeAt",-1);
                helper.assertTrue(until==(scenario==Catch.PINCH?now+RiverOtter.SHY_AFTER_PINCH:0),"only a pinch imposes shyness");
                return;
            }
            var shell=parent.getMainHandItem();
            helper.assertTrue(prey.isRemoved()&&shell.is(CrayfishContent.RAW_CRAYFISH)&&shell.getCount()==1
                    &&!parent.refuses(prey)&&pup.getMainHandItem().isEmpty(),"one fresh catch still with parent");
            if(scenario==Catch.REST) pup.shy(prey,RiverOtter.SHY_AFTER_PINCH);
            hunt.tick();
            if(scenario==Catch.DIVE) {
                helper.assertTrue(parent.doing()==Doing.HAUL&&parent.isInWater()&&!parent.isUnderWater(),"surface approach");
                for(double y:new double[]{-.5,.55}) {
                    parent.snapTo(at.add(0,y,0));
                    parent.setDeltaMovement(Vec3.ZERO);
                    parent.setNoAi(true);
                    parent.tick();
                    parent.tick();
                    parent.setNoAi(false);
                    helper.assertTrue(parent.isUnderWater()==(y<0),"eyes cross the waterline");
                    if(y>0) pup.snapTo(at.add(1.25,.72,0));
                    hunt.tick();
                }
            }
            if(scenario!=Catch.GIVE) {
                helper.assertTrue(parent.getMainHandItem()==shell&&pup.getMainHandItem().isEmpty()&&!parent.refuses(prey),
                        "diving or a resting pup ends the offer without charging a donation");
                return;
            }
            long until=now+RiverOtter.CRAYFISH_REST;
            helper.assertTrue(parent.getMainHandItem().isEmpty()&&pup.getMainHandItem()==shell
                    &&savedMeal(parent).getLongOr("CrayfishFreeAt",0)==until,"hunter rests after the exact stack changes mouths");
            helper.assertTrue(eat.canUse(),"dependent can finish the gift");
            eat.start();
            for(int i=0;i<49;i++) eat.tick();
            helper.assertTrue(pup.getMainHandItem()==shell&&!pup.refuses(prey)
                    &&Math.abs(savedMeal(pup).getFloatOr("Fed",-1)-.5F)<.001F,"no advance credit");
            eat.tick();
            helper.assertTrue(pup.getMainHandItem().isEmpty(),"swallowed on tick 50");
            eat.tick();
            hunt.tick();
            var child=savedMeal(pup);
            helper.assertTrue(pup.getMainHandItem().isEmpty()&&parent.getMainHandItem().isEmpty()
                    &&child.getLongOr("CrayfishFreeAt",0)==until&&Math.abs(child.getFloatOr("Fed",-1)-.7F)<.001F
                    &&Math.abs(savedMeal(parent).getFloatOr("Fed",-1)-.5F)<.001F,"one .20 swallow, only pup fed");
        } finally {
            hunt.stop();eat.stop();
            parent.discard();mate.discard();pup.discard();prey.discard();
        }
    }

    @GameTest public void leftAdultWinsOneCrayfish(GameTestHelper h) {contest(h,0,false);}
    @GameTest public void rightAdultWinsOneCrayfish(GameTestHelper h) {contest(h,1,false);}
    @GameTest public void deliveryAlarmBeforeReload(GameTestHelper h) {contest(h,0,true);}

    private static void atSurface(RiverOtter o,Vec3 pos) {
        o.snapTo(pos);
        o.setDeltaMovement(Vec3.ZERO);
        o.setNoAi(true);
        o.tick();
        o.setNoAi(false);
        o.setDeltaMovement(Vec3.ZERO);
    }

    private static net.minecraft.nbt.CompoundTag cargoState(RiverOtter old) {
        var level=old.level();
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        old.saveWithoutId(out);
        return out.buildResult();
    }

    private static RiverOtter rejoin(GameTestHelper h,RiverOtter old,net.minecraft.nbt.CompoundTag tag,Vec3 pos) {
        var level=h.getLevel();
        var copy=StreamLife.RIVER_OTTER.create(level,EntitySpawnReason.COMMAND);
        copy.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),tag));
        h.assertTrue(copy.getUUID().equals(old.getUUID())&&copy.getAge()==old.getAge(),"preserved otter identity");
        atSurface(copy,pos);
        h.assertTrue(level.addFreshEntity(copy),"returning family member tracked");
        return copy;
    }

    private static void jaws(GameTestHelper h,RiverOtter[] family,int owner) {
        for(int i=0;i<family.length;i++) {
            var hand=family[i].getMainHandItem();
            h.assertTrue(i==owner?hand.is(CrayfishContent.RAW_CRAYFISH)&&hand.getCount()==1
                    &&family[i].getDropChances().isPreserved(EquipmentSlot.MAINHAND):hand.isEmpty(),
                    "expected only holder "+owner+", checked "+i);
        }
        h.assertTrue(h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                family[0].getBoundingBox().inflate(6),drop->drop.getItem().is(CrayfishContent.RAW_CRAYFISH)).isEmpty(),
                "catch also dropped");
    }

    private static void contest(GameTestHelper h,int winner,boolean interrupt) {
        var level=h.getLevel();
        for(int x=0;x<=6;x++)for(int z=0;z<=6;z++) {
            h.setBlock(x,1,z,Blocks.CLAY);
            for(int y=2;y<=3;y++)h.setBlock(x,y,z,x==0||z==0||x==6||z==6?Blocks.STONE:Blocks.WATER);
        }
        var at=Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3,3,3)));
        var a=StreamLife.RIVER_OTTER.create(level,EntitySpawnReason.COMMAND);
        var b=StreamLife.RIVER_OTTER.create(level,EntitySpawnReason.COMMAND);
        var family=new RiverOtter[]{a,b,(RiverOtter)a.getBreedOffspring(level,b),(RiverOtter)b.getBreedOffspring(level,a)};
        var prey=CrayfishContent.CRAYFISH.create(level,EntitySpawnReason.NATURAL);
        int other=1-winner,child=winner+2;
        // The nearer hungry pup belongs to the rival. Both adults select before either takes.
        Vec3[] pos={at.add(-.65,.62,0),at.add(.65,.62,0),at.add(.3,.78,1),at.add(-.3,.78,1)};
        try {
            for(int i=0;i<family.length;i++) {
                if(i>=2)family[i].setBaby(true);
                atSurface(family[i],i==child&&interrupt?pos[i].add(0,0,1):pos[i]);
                h.assertTrue(level.addFreshEntity(family[i])&&family[i].isInWater()&&!family[i].isUnderWater(),"eyes out");
            }
            prey.snapTo(at.add(0,.40,0));
            prey.setNoAi(true);
            prey.tick();
            prey.setNoAi(false);
            h.assertTrue(level.addFreshEntity(prey)&&prey.isInWater(),"one wild crayfish");
            float[] before=new float[4];
            for(int i=0;i<4;i++)before[i]=savedMeal(family[i]).getFloatOr("Fed",-1);
            var donor=family[winner];
            var first=fishing(donor);
            var second=fishing(family[other]);
            h.assertTrue(donor.pupForMeal()==family[child]&&family[other].pupForMeal()==family[other+2]
                    &&donor.distanceToSqr(family[other+2])<donor.distanceToSqr(family[child]),"two distinct eligible families");
            h.assertTrue(first.canUse()&&second.canUse(),"both adults acquired live prey");
            first.start();
            second.start();
            prey.getRandom().setSeed(0L);
            first.tick();
            var shell=donor.getMainHandItem();
            second.tick(); // Direct odd-tick callback after the prey was taken.
            h.assertTrue(prey.isRemoved()&&first.carrying()&&!second.canContinueToUse(),"loser retires");
            second.stop();
            jaws(h,family,winner);
            first.tick();
            if(interrupt) {
                h.assertTrue(donor.doing()==Doing.HAUL&&donor.getMoveControl().hasWanted(),"active delivery swim");
                donor.mind().told(family[other],family[other].position());
                h.assertFalse(first.canContinueToUse(),"alarm interrupts approach");
                first.tick();
                h.assertTrue(!first.carrying()&&!donor.refuses(prey),"no donation on interruption");
                jaws(h,family,winner);
            } else {
                h.assertTrue(family[child].getMainHandItem()==shell&&donor.refuses(prey),"only the linked pup receives the catch");
                jaws(h,family,child);
            }
            first.stop();
            int owner=interrupt?winner:child;
            // Replace the donor first. Its recorded child is temporarily absent during restoration.
            var parentTag=cargoState(donor);
            var childTag=cargoState(family[child]);
            donor.discard();
            family[child].discard();
            family[winner]=rejoin(h,donor,parentTag,pos[winner]);
            h.assertTrue(family[winner].pupForMeal()==null,"no adoption while the linked pup is absent");
            family[child]=rejoin(h,family[child],childTag,pos[child]);
            jaws(h,family,owner);
            h.assertTrue(savedMeal(family[winner]).read("OtterPup",UUIDUtil.CODEC).orElseThrow().equals(family[child].getUUID()),
                    "restored owner link");
            if(interrupt)h.assertTrue(family[winner].pupForMeal()==family[child],"own pup eligible again");
            for(int i=0;i<4;i++) {
                var data=savedMeal(family[i]);
                float now=data.getFloatOr("Fed",-1);
                h.assertTrue(Math.abs(now-before[i])<.001F,"no credit on capture, transfer or rejoin "+i);
                h.assertTrue(data.getLongOr("CrayfishFreeAt",-1)==(i==winner&&!interrupt
                        ?level.getGameTime()+RiverOtter.CRAYFISH_REST:0),"only a successful donor rests before swallow");
                before[i]=now; // rejoining costs one tick of normal hunger
            }
            var eat=fishing(family[owner]);
            h.assertTrue(eat.canUse(),"actual holder resumes");
            eat.start();
            for(int t=0;t<49;t++)eat.tick();
            jaws(h,family,owner);
            for(int i=0;i<4;i++)h.assertTrue(savedMeal(family[i]).getFloatOr("Fed",-1)==before[i],"no early credit");
            eat.tick();
            jaws(h,family,-1);
            eat.tick();
            eat.stop();
            long until=level.getGameTime()+RiverOtter.CRAYFISH_REST;
            for(int i=0;i<4;i++) {
                var data=savedMeal(family[i]);
                h.assertTrue(before[i]>=0&&Math.abs(data.getFloatOr("Fed",-1)-before[i]-(i==owner?.20F:0))<.00001F,
                        "incorrect food credit for "+i);
                h.assertTrue(data.getLongOr("CrayfishFreeAt",-1)==(i==winner||i==owner?until:0),"incorrect rest for "+i);
                h.assertFalse(fishing(family[i]).canUse(),"no catch left to eat or hunt");
            }
            jaws(h,family,-1);
            h.assertTrue(level.getEntity(prey.getUUID())==null,"removed prey stayed removed");
        } finally {
            for(var otter:family)if(!otter.isRemoved())otter.discard();
            if(!prey.isRemoved())prey.discard();
        }
        h.succeed();
    }

    @GameTest public void aFreshCatchChangesMouthsAndFeedsOnlyThePup(GameTestHelper helper) {
        var level=helper.getLevel();
        for(int x=1;x<=6;x++) for(int z=1;z<=6;z++) {
            helper.setBlock(x,1,z,Blocks.STONE);
            helper.setBlock(x,2,z,Blocks.WATER);
            helper.setBlock(x,3,z,Blocks.WATER);
        }
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3)));
        var parent=StreamLife.RIVER_OTTER.create(level,EntitySpawnReason.COMMAND);
        var mate=StreamLife.RIVER_OTTER.create(level,EntitySpawnReason.COMMAND);
        var pup=(RiverOtter)parent.getBreedOffspring(level,mate);
        var cod=EntityTypes.COD.create(level,EntitySpawnReason.NATURAL);
        try {
            pup.setBaby(true);
            parent.snapTo(at.add(0,.55,0));
            pup.snapTo(at.add(1.25,.72,0));
            cod.snapTo(at.add(-.55,.42,0));
            for(var mob:new net.minecraft.world.entity.Mob[]{parent,pup,cod}) {
                mob.setNoAi(true);
                mob.tick();
                mob.setNoAi(false);
                helper.assertTrue(level.addFreshEntity(mob),"fixture joined");
            }
            var data=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            parent.addAdditionalSaveData(data);
            parent.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data.buildResult()));
            helper.assertTrue(parent.pupForMeal()==pup,"remembered the bred pup");
            var hunt=fishing(parent);
            var eat=fishing(pup);
            helper.assertFalse(eat.canUse(),"dependent pup does not hunt");
            helper.assertTrue(hunt.canUse(),"adult can take the cod");
            hunt.start();
            hunt.tick();
            var fish=parent.getMainHandItem();
            helper.assertTrue(fish.is(Items.COD)&&cod.isRemoved(),"adult holds the catch");
            var saved=TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
            saved.child("leash").store("UUID",UUIDUtil.CODEC,mate.getUUID());
            for(var tied:new RiverOtter[]{parent,pup}) {
                tied.readLeashData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),saved.buildResult()));
                var pending=tied.getLeashData();
                helper.assertTrue(pending!=null&&!tied.isLeashed(),"waiting for the saved leash holder");
                var offer=new OtterProvision(fish,pup.getUUID(),pup.blockPosition());
                helper.assertTrue(offer.offer(parent,fish.copy(),true)==OtterProvision.Result.KEEP
                        &&parent.getMainHandItem()==fish&&pup.getMainHandItem().isEmpty()&&tied.getLeashData()==pending,
                        "a pending lead on either otter prevents the handoff");
                tied.setLeashData(null);
            }
            hunt.tick();
            helper.assertTrue(parent.getMainHandItem().isEmpty()&&pup.getMainHandItem()==fish,"only pup holds it");
            hunt.stop();
            helper.assertTrue(eat.canUse(),"the pup can eat");
            eat.start();
            for(int i=0;i<109;i++) eat.tick();
            helper.assertTrue(pup.doing()==Doing.BROWSE&&pup.getMainHandItem()==fish,"chewing the same catch");
            eat.tick();
            eat.stop();
            helper.assertTrue(pup.getMainHandItem().isEmpty()&&parent.pupForMeal()==null,"swallowed and full");
            var fedPup=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            pup.addAdditionalSaveData(fedPup);
            helper.assertTrue(Math.abs(fedPup.buildResult().getFloatOr("Fed",-1)-(.5F+OtterPrey.WORTH_COD))<.001F,
                    "pup received exactly one cod");
            var adult=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            parent.addAdditionalSaveData(adult);
            helper.assertTrue(Math.abs(adult.buildResult().getFloatOr("Fed",-1)-.5F)<.001F,"parent did not eat");
        } finally {
            parent.discard();mate.discard();pup.discard();cod.discard();
        }
        helper.succeed();
    }
}
