package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.FollowMotherGoal;
import org.realisticworldgen.fabric.mob.GrazeGoal;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Meat;
import org.realisticworldgen.fabric.mob.RideParentGoal;
import org.realisticworldgen.fabric.mob.ScavengeChecks;
import org.realisticworldgen.fabric.mob.Spots;

/** Scenarios invoked independently in a temporary GameTest world. */
public final class InterruptedWildlifeChecks {
    private InterruptedWildlifeChecks() {}

    private static Entity reload(GameTestHelper helper,Entity root) {
        var level=helper.getLevel();
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        helper.assertTrue(root.save(out),"carrier saved");
        var in=TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult());
        var loaded=EntityType.loadEntityRecursive(in,level,EntitySpawnReason.LOAD,EntityProcessor.NOP);
        helper.assertTrue(loaded!=null&&root.getUUID().equals(loaded.getUUID()),"carrier restored");
        return loaded;
    }

    public static void orphanIgnoresSelfLink(GameTestHelper helper) {boarding(helper,"self");}
    public static void orphanIgnoresDifferentSpecies(GameTestHelper helper) {boarding(helper,"rabbit");}
    public static void orphanFindsNewCarrier(GameTestHelper helper) {boarding(helper,"missing");}
    public static void pupWaitsForBusyParent(GameTestHelper helper) {boarding(helper,"busy");}
    public static void pupStopsForChangedParent(GameTestHelper helper) {boarding(helper,"changed");}
    public static void leashedPupKeepsLead(GameTestHelper helper) {boarding(helper,"leash");}
    public static void pupLeavesRemovedParent(GameTestHelper helper) {boarding(helper,"removed");}
    public static void pupWaitsForDistantParent(GameTestHelper helper) {boarding(helper,"distant");}
    public static void leashedPupSkipsBoarding(GameTestHelper helper) {boarding(helper,"tethered");}

    private static void boarding(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3)));
        var pup=OpossumContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var adult=OpossumContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var second=OpossumContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var rabbit=EntityTypes.RABBIT.create(level,EntitySpawnReason.COMMAND);
        var sibling=OpossumContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        pup.setAge(-500);
        sibling.setAge(-500);
        var goal=new RideParentGoal(pup,1.2,12);
        var entities=java.util.List.of(pup,adult,rabbit,second);
        try {
            for(var e:entities) {
                e.snapTo(at);
                helper.assertTrue(level.addFreshEntity(e),"animal added");
            }
            second.snapTo(at.add(3,0,0));
            pup.setParent(switch(change) {
                case "self"->pup.getUUID();
                case "rabbit"->rabbit.getUUID();
                case "missing"->java.util.UUID.randomUUID();
                default->adult.getUUID();
            });
            if(change.equals("distant")) {
                // Stay in the loaded test chunk so the goal sees a distant parent, not a missing one.
                adult.snapTo(at.add(0,14,0));
                helper.assertTrue(level.getEntity(adult.getUUID())==adult&&pup.distanceToSqr(adult)==196,
                        "parent is tracked and fourteen blocks away");
                helper.assertTrue(!goal.canUse()&&adult.getUUID().equals(pup.parent()),"wait for parent outside boarding range");
            } else if(change.equals("tethered")) {
                pup.setLeashedTo(helper.makeMockPlayer(GameType.SURVIVAL),false);
                helper.assertTrue(!goal.canUse()&&pup.isLeashed(),"lead prevents boarding");
            } else if(change.equals("busy")) {
                sibling.snapTo(at);
                helper.assertTrue(sibling.startRiding(adult),"other pup already aboard");
                helper.assertTrue(!goal.canUse()&&adult.getUUID().equals(pup.parent()),"temporary occupancy keeps family");
            } else {
                helper.assertTrue(goal.canUse(),"nearby adult available for adoption");
                goal.start();
                if(change.equals("changed"))pup.setParent(second.getUUID());
                if(change.equals("removed"))adult.discard();
                if(change.equals("leash"))pup.setLeashedTo(helper.makeMockPlayer(GameType.SURVIVAL),false);
                goal.tick();
                switch(change) {
                    case "changed","removed"->helper.assertTrue(!pup.isPassenger()&&!goal.canContinueToUse(),"old ride cancelled");
                    case "leash"->helper.assertTrue(pup.isLeashed()&&!pup.isPassenger()&&!goal.canContinueToUse(),"lead preserved");
                    default->helper.assertTrue(pup.getVehicle()==adult&&adult.getUUID().equals(pup.parent()),"orphan adopted");
                }
            }
        } finally {
            goal.stop();
            sibling.stopRiding();
            for(var e:entities)e.discard();
        }
        helper.succeed();
    }

    public static void opossumCarrierNavigates(GameTestHelper helper) {transfer(helper,OpossumContent.TYPE,false);}
    public static void gorillaCarrierNavigates(GameTestHelper helper) {transfer(helper,GorillaContent.TYPE,false);}
    public static void opossumTransferReloads(GameTestHelper helper) {transfer(helper,OpossumContent.TYPE,true);}
    public static void gorillaTransferReloads(GameTestHelper helper) {transfer(helper,GorillaContent.TYPE,true);}

    private static <T extends AgeableMob & RideParentGoal.Young & SmallFauna> void transfer(GameTestHelper helper,EntityType<T> type,boolean move) {
        var level=helper.getLevel();
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3)));
        var pup=type.create(level,EntitySpawnReason.COMMAND);
        var first=type.create(level,EntitySpawnReason.COMMAND);
        var next=type.create(level,EntitySpawnReason.COMMAND);
        for(var e:java.util.List.of(pup,first,next))e.snapTo(at);
        pup.setAge(-500);
        pup.setParent(first.getUUID());
        helper.assertTrue(pup.startRiding(first),"pup aboard");
        var goal=new RideParentGoal(pup,1.2,12);
        helper.assertTrue(goal.canUse(),"active parent ride");
        goal.start();
        if(move) {
            helper.assertTrue(pup.startRiding(next,true,false),"transferred to second adult");
            goal.tick();
            goal.stop();
            goal.stop();
            helper.assertTrue(pup.getVehicle()==next,"replacement ride intact");
            next.setStocked(true);
            helper.assertTrue(next.shouldBeSaved()&&!pup.shouldBeSaved(),"one save root for a non-stocked child");
            pup.setStocked(true);
            helper.assertFalse(next.shouldBeSaved()||pup.shouldBeSaved(),"ordinary stocked family stays temporary");
            pup.setCustomName(Component.literal("Juniper"));
            pup.setPersistenceRequired();
            helper.assertTrue(next.shouldBeSaved()&&!pup.shouldBeSaved(),"one save root for a named passenger");
            var restored=reload(helper,next);
            var rider=restored.getFirstPassenger();
            helper.assertTrue(rider instanceof RideParentGoal.Young y&&restored.getUUID().equals(y.parent()),
                    "reloaded child recognises current carrier");
            helper.assertTrue(restored.getPassengers().size()==1&&pup.getUUID().equals(rider.getUUID())
                    &&pup.getCustomName().equals(rider.getCustomName()),"named passenger restored exactly once");
            pup.stopRiding();
            helper.assertTrue(!next.shouldBeSaved()&&pup.shouldBeSaved(),"dismount leaves only the named child persistent");
        } else {
            goal.tick();
            helper.assertTrue(first.getControllingPassenger()==null&&pup.getNavigation()!=first.getNavigation(),
                    "passenger cannot take over the parent's path");
            goal.stop();
        }
        helper.succeed();
    }

    private static FollowMotherGoal followGoal(AgeableMob child) {
        return child.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(FollowMotherGoal.class::isInstance).map(FollowMotherGoal.class::cast).findFirst().orElseThrow();
    }

    // Keep both cats in one tracked chunk regardless of the GameTest origin. Hold just the mother's wait
    // constant. Tick the kitten itself so the selector, movement, collision and synced pose run together.
    static void kittenAmbush(GameTestHelper h,String change) {
        var level=h.getLevel();
        var base=h.absolutePos(new BlockPos(3,96,3));
        var centre=new BlockPos((base.getX()&~15)+7,base.getY(),(base.getZ()&~15)+8);
        var origin=Vec3.atBottomCenterOf(centre);
        boolean pass=change.equals("pass");
        var saved=new java.util.LinkedHashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
        var mother=LynxContent.LYNX.create(level,EntitySpawnReason.COMMAND);
        var kitten=LynxContent.LYNX.create(level,EntitySpawnReason.COMMAND);
        var players=level.getServer().getPlayerList();
        var walker=pass?(net.minecraft.server.level.ServerPlayer)h.makeMockServerPlayer(GameType.SURVIVAL):null;
        io.netty.channel.embedded.EmbeddedChannel channel=null;
        try {
            for(int x:pass?new int[]{-16,-1,0,1,2,3}:new int[]{-1,0,1,2,3}) {
                var low=centre.offset(x,-1,-5);
                var high=centre.offset(x,1,5);
                h.assertTrue(level.hasChunksAt(low,high),"loaded forest floor and passing lane");
                for(var p:BlockPos.betweenClosed(low,high)) {
                    h.assertTrue(level.getBlockState(p).isAir(),"isolated space above test");
                    if(p.getY()<centre.getY()) {
                        saved.put(p.immutable(),level.getBlockState(p));
                        level.setBlock(p,Blocks.PODZOL.defaultBlockState(),18);
                    }
                }
            }
            if(pass) {
                // makeMockServerPlayerInLevel always reports Creative, so register a Survival mock explicitly.
                var login=net.minecraft.server.network.CommonListenerCookie.createInitial(walker.getGameProfile(),false);
                var connection=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
                channel=new io.netty.channel.embedded.EmbeddedChannel(connection);
                players.placeNewPlayer(connection,walker,login);
                walker.setGameMode(GameType.SURVIVAL);
                walker.snapTo(origin.add(-16,0,-4),0,0);
                h.assertTrue(level.players().contains(walker)&&!walker.isCreative()&&!walker.isSpectator(),"survival observer");
            }
            mother.snapTo(origin,0,0);
            mother.crouch(true);
            kitten.setAge(-500);
            // Leave room for the first step before inserting a wall in the next block.
            kitten.snapTo(origin.add(change.equals("wall")?.05:.35,0,1),-90,0);
            var data=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            h.assertTrue(kitten.save(data),"kitten saved");
            var tag=data.buildResult();
            tag.putString("Mother",mother.getUUID().toString());
            kitten.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),tag));
            kitten.setOnGround(true);
            kitten.setDeltaMovement(0,-.08,0);
            h.assertTrue(level.addFreshEntity(mother)&&level.addFreshEntity(kitten)
                    &&level.getEntity(mother.getUUID())==mother,"tracked family");
            var follow=followGoal(kitten);
            var selector=kitten.getGoalSelector();
            var step=selector.getAvailableGoals().stream().filter(g->g.getPriority()==6&&g.getGoal()!=follow)
                    .findFirst().orElseThrow();
            // Keep senses and threat reactions, but exclude wandering after an unload and unrelated needs.
            selector.removeAllGoals(g->g!=follow&&g!=step.getGoal()&&!(g instanceof org.realisticworldgen.fabric.mob.Mind.Thinking)
                    &&!(g instanceof org.realisticworldgen.fabric.mob.WaryGoal));
            h.assertFalse(follow.canUse(),"no approach to a crouching mother");
            var start=kitten.position();
            for(int n=0;n<4&&!step.isRunning();n++) kitten.tick();
            h.assertTrue(step.isRunning()&&kitten.getX()>start.x&&kitten.distanceToSqr(mother)>1
                    &&kitten.position().distanceTo(start)<.2&&kitten.work()==Lynx.Work.IDLE,"first small step to the side");
            if(pass) {
                // A lateral crossing, outside the 14-block wary radius. Never reposition the kitten.
                for(int n=0;n<96;n++) {
                    walker.setOldPosAndRot();
                    walker.move(net.minecraft.world.entity.MoverType.SELF,new Vec3(0,0,1.0/12));
                    var before=kitten.position();
                    kitten.tick();
                    h.assertTrue(kitten.position().distanceTo(before)<.25&&kitten.distanceToSqr(mother)>.81,
                            "walks around mother without jumping or teleporting");
                    if(Math.abs(kitten.getZ()-origin.z)<.65)
                        h.assertTrue(kitten.getX()-origin.x>1.1,"outside strike lane before passing shoulder");
                    h.assertTrue(kitten.getTarget()==null&&mother.getTarget()==null,"no target on passerby");
                }
                h.assertTrue(walker.getZ()>origin.z+3.5,"player passed the family");
                h.assertTrue(kitten.getZ()<=origin.z-3&&kitten.work()==Lynx.Work.CROUCH&&!step.isRunning(),
                        "settled behind mother on the actual floor");
                mother.crouch(false);
                kitten.tick();
                h.assertFalse(kitten.work()==Lynx.Work.CROUCH,"stood up when mother did");
            } else {
                var before=kitten.position();
                if(change.equals("wall")) {
                    var wall=kitten.blockPosition().east();
                    h.assertTrue(kitten.getBoundingBox().maxX<wall.getX(),"obstacle ahead, clear of kitten");
                    saved.put(wall,level.getBlockState(wall));
                    level.setBlock(wall,Blocks.STONE.defaultBlockState(),18);
                } else if(change.equals("unload")) {
                    mother.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
                    h.assertTrue(level.getEntity(mother.getUUID())==null,"parent untracked");
                } else mother.crouch(false);
                for(int i=0;i<8;i++) {
                    kitten.tick();
                    h.assertTrue(kitten.position().distanceTo(before)<.2,"only residual motion on "+change);
                }
                h.assertTrue(!step.isRunning()&&!kitten.getMoveControl().hasWanted()
                        &&kitten.getNavigation().isDone(),"no stale move on "+change);
                h.assertTrue((kitten.work()==Lynx.Work.CROUCH)==change.equals("wall"),"wait only for a present crouching mother");
                if(change.equals("unload")) {
                    var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
                    h.assertTrue(kitten.save(out)&&out.buildResult().getStringOr("Mother","").equals(mother.getUUID().toString()),
                            "temporary loss preserves the family link");
                }
            }
        } finally {
            kitten.discard();
            if(!mother.isRemoved()) mother.discard();
            saved.forEach((pos,state)->level.setBlock(pos,state,18));
            if(channel!=null) {
                try {if(players.getPlayer(walker.getUUID())==walker) players.remove(walker);}
                finally {channel.finishAndReleaseAll();}
            }
        }
        h.succeed();
    }

    public static void kittenWaitsForUnloadedMother(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,96,3)));
        int side=((int)Math.floor(at.x)&15)<8?1:-1;
        var kitten=LynxContent.LYNX.create(level,EntitySpawnReason.COMMAND);
        var mother=LynxContent.LYNX.create(level,EntitySpawnReason.COMMAND);
        var other=LynxContent.LYNX.create(level,EntitySpawnReason.COMMAND);
        kitten.snapTo(at);
        kitten.setAge(-500);
        mother.snapTo(at.add(side,0,0));
        other.snapTo(at.add(8*side,0,0));
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        helper.assertTrue(kitten.save(out),"saved kitten");
        var data=out.buildResult();
        data.putString("Mother",mother.getUUID().toString());
        kitten.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
        var follow=followGoal(kitten);
        try {
            helper.assertTrue(level.addFreshEntity(kitten)&&level.addFreshEntity(other),"kitten and caregiver tracked");
            int start=kitten.tickCount;
            for(int i=0;i<40;i++) {
                kitten.tickCount=start+i;
                helper.assertFalse(follow.canUse(),"wait for the saved mother first");
            }
            // The goal polls every third call. Advance one tick per call as the interval expires.
            boolean following=false;
            for(int i=40;i<=42&&!following;i++) {
                kitten.tickCount=start+i;
                following=follow.canUse();
            }
            helper.assertTrue(following,"temporary care after waiting");
            follow.start();
            helper.assertTrue(follow.canContinueToUse(),"caregiver in range");
            var saved=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            helper.assertTrue(kitten.save(saved),"saved while following temporary caregiver");
            helper.assertTrue(mother.getUUID().toString().equals(saved.buildResult().getStringOr("Mother","")),
                    "caregiver must not replace saved parent");
            helper.assertTrue(level.addFreshEntity(mother),"mother returned");
            helper.assertFalse(follow.canContinueToUse(),"stop approaching caregiver after reunion");
            follow.stop();
            for(int i=0;i<4;i++) helper.assertFalse(follow.canUse(),"kitten already next to mother");
        } finally {
            kitten.discard();
            mother.discard();
            other.discard();
        }
        helper.succeed();
    }

    public static void kittenResolvesUpdatedMother(GameTestHelper helper) {kitten(helper,true);}
    public static void kittenIgnoresOwnId(GameTestHelper helper) {kitten(helper,false);}

    private static void kitten(GameTestHelper helper,boolean change) {
        var level=helper.getLevel();
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,4,3)));
        var young=LynxContent.LYNX.create(level,EntitySpawnReason.COMMAND);
        var adult=LynxContent.LYNX.create(level,EntitySpawnReason.COMMAND);
        var near=LynxContent.LYNX.create(level,EntitySpawnReason.COMMAND);
        young.snapTo(at);
        young.setAge(-500);
        // The GameTest origin is random. A fixed eastward offset can put the
        // adult beyond the tracked chunk on the very tick the kitten searches.
        int side=((int)Math.floor(at.x)&15)<8?1:-1;
        adult.snapTo(at.add(side*8,0,0));
        near.snapTo(at.add(side,0,0));
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        helper.assertTrue(young.save(out),"kitten saved");
        var data=out.buildResult();
        data.putString("Mother",(change?adult:young).getUUID().toString());
        young.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
        var follow=followGoal(young);
        try {
            helper.assertTrue(level.addFreshEntity(young)&&level.addFreshEntity(adult),"family in level");
            helper.assertTrue(level.getEntity(adult.getUUID())==adult&&young.distanceToSqr(adult)==64,
                    "distant adult is tracked at eight blocks");
            helper.assertTrue(follow.canUse(),"kitten found a grown lynx");
            if(change) {
                follow.start();
                follow.stop();
                helper.assertTrue(level.addFreshEntity(near),"new mother nearby");
                helper.assertTrue(level.getEntity(near.getUUID())==near&&young.distanceToSqr(near)==1,
                        "replacement mother is tracked at one block");
                data.putString("Mother",near.getUUID().toString());
                young.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
                for(int n=0;n<4;n++)helper.assertFalse(follow.canUse(),"kitten already with the newly loaded mother");
            }
        } finally {
            young.discard();
            adult.discard();
            near.discard();
        }
        helper.succeed();
    }

    public static void joeyFollowsAdultAfterReload(GameTestHelper helper) {joey(helper,"self");}
    public static void joeyFindsMotherAfterReload(GameTestHelper helper) {joey(helper,"male");}
    public static void orphanedJoeyFindsPouch(GameTestHelper helper) {joey(helper,"gone");}
    public static void joeyWaitsForOwnMother(GameTestHelper helper) {joey(helper,"busy");}
    public static void joeyBoardsDuringAlarm(GameTestHelper helper) {joey(helper,"normal");}

    private static void joey(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,32,3)));
        var baby=KangarooContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var adult=KangarooContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var old=KangarooContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var sibling=KangarooContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        for(var k:java.util.List.of(baby,adult,old,sibling))k.snapTo(at);
        baby.setAge(-500);
        sibling.setAge(-500);
        boolean follow=change.equals("self")||change.equals("male");
        old.setMale(follow);
        // Keep the family in the same tracked chunk for every test origin.
        adult.setMale(false);
        if(follow)adult.snapTo(at.add(((int)Math.floor(at.x)&15)<8?7:-7,0,0));
        baby.setParent(switch(change) {
            case "self"->baby.getUUID();
            case "normal"->adult.getUUID();
            default->old.getUUID();
        });
        var young=(Kangaroo)reload(helper,baby);
        try {
            helper.assertTrue(level.addFreshEntity(young)&&level.addFreshEntity(adult)&&level.addFreshEntity(old),"group loaded");
            if(follow) {
                young.tickCount=Math.floorMod(-young.getId(),20);
                helper.assertTrue(followGoal(young).canUse()&&adult.getUUID().equals(young.parent()),"follow adult female");
            } else {
                if(change.equals("gone"))old.discard();
                if(change.equals("busy"))helper.assertTrue(sibling.startRiding(old,true,false),"pouch occupied");
                var threat=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.COMMAND);
                threat.snapTo(at.add(2,0,0));
                helper.assertTrue(adult.hurtServer(level,level.damageSources().mobAttack(threat),1),"alarm raised");
                var ride=new RideParentGoal(young,1.35,14);
                if(change.equals("busy")) {
                    helper.assertTrue(!ride.canUse()&&old.getUUID().equals(young.parent()),"keep existing mother while busy");
                } else {
                    helper.assertTrue(ride.canUse(),"alert joey found a pouch");
                    ride.start();
                    ride.tick();
                    helper.assertTrue(young.getVehicle()==adult&&adult.getUUID().equals(young.parent()),"safe in pouch");
                    ride.stop();
                }
            }
        } finally {
            sibling.stopRiding();
            young.discard();
            old.discard();
            adult.discard();
        }
        helper.succeed();
    }

    public static void infantFindsCarrierWhenLinkedToSilverback(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,4,3)));
        var infant=GorillaContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var silverback=GorillaContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var mother=GorillaContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        infant.snapTo(at);
        silverback.snapTo(at);
        mother.snapTo(at);
        infant.setAge(-500);
        silverback.setSilverback(true);
        infant.setParent(silverback.getUUID());
        var goal=new RideParentGoal(infant,1.2,12);
        try {
            helper.assertTrue(level.addFreshEntity(mother)&&level.addFreshEntity(silverback),"troop loaded");
            helper.assertTrue(goal.canUse(),"adult carrier available");
            goal.start();
            goal.tick();
            helper.assertTrue(infant.getVehicle()==mother&&mother.getUUID().equals(infant.parent()),"mother carries infant");
        } finally {
            goal.stop();
            infant.stopRiding();
            mother.discard();
            silverback.discard();
        }
        helper.succeed();
    }

    public static void jacanaShelterReloads(GameTestHelper helper) {shelter(helper,"reload");}
    public static void jacanaKeepsSmallerSibling(GameTestHelper helper) {shelter(helper,"grown");}
    public static void jacanaStopsWhenLeashed(GameTestHelper helper) {shelter(helper,"lead");}
    public static void jacanaDoesNotTakeLeashedChick(GameTestHelper helper) {shelter(helper,"chick");}
    public static void jacanaCarriesAndReleasesBoth(GameTestHelper helper) {shelter(helper,"normal");}

    private static void shelter(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,4,3)));
        var adult=JacanaContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        adult.snapTo(at);
        adult.setOnGround(true);
        var visitor=helper.makeMockPlayer(GameType.SURVIVAL);
        visitor.snapTo(at.add(3,0,0));
        var first=JacanaContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var second=JacanaContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var collect=adult.getGoalSelector().getAvailableGoals().stream().filter(g->g.getPriority()==1)
                .findFirst().orElseThrow().getGoal();
        try {
            helper.assertTrue(level.addFreshEntity(visitor),"survival visitor in world");
            for(var chick:java.util.List.of(first,second)) {
                chick.setAge(-500);
                chick.snapTo(at);
                helper.assertTrue(level.addFreshEntity(chick),"chick in world");
            }
            helper.assertTrue(collect.canUse(),"visitor nearby");
            collect.start();
            if(change.equals("lead"))adult.setLeashedTo(visitor,false);
            if(change.equals("chick"))first.setLeashedTo(visitor,false);
            collect.tick();
            if(change.equals("lead")) {
                helper.assertFalse(adult.isVehicle(),"leashed parent cannot collect chicks");
            } else if(change.equals("chick")) {
                helper.assertTrue(first.isLeashed()&&!first.isPassenger()&&second.getVehicle()==adult,"leave tethered chick alone");
            } else {
                helper.assertTrue(adult.getPassengers().size()==2,"both chicks under wings");
                adult.setNoAi(true);
                if(change.equals("grown")) {
                    first.setAge(0);
                    adult.aiStep();
                    helper.assertTrue(!first.isPassenger()&&second.getVehicle()==adult,"growing up only releases that chick");
                } else if(change.equals("reload")) {
                    adult.addTag(LandStock.TAG);
                    first.addTag(LandStock.TAG);
                    second.addTag(LandStock.TAG);
                    helper.assertFalse(adult.shouldBeSaved(),"a temporary family stays temporary");
                    var named=adult.getPassengers().get(1);
                    named.setCustomName(Component.literal("Pip"));
                    helper.assertTrue(adult.shouldBeSaved()&&!named.shouldBeSaved()&&!LandStock.mayGo(adult),
                            "a named second chick needs its carrier as the only save root");
                    adult.tickCount+=40;
                    var copy=(Jacana)reload(helper,adult);
                    helper.assertTrue(copy.getPassengers().size()==2,"both chick passengers restored");
                    var restored=copy.getPassengers().stream().filter(p->p.getUUID().equals(named.getUUID())).findFirst().orElseThrow();
                    helper.assertTrue(restored.hasCustomName()&&copy.shouldBeSaved(),"second chick still protected after reload");
                    copy.aiStep();
                    helper.assertTrue(copy.getPassengers().size()==2,"shelter continues on first loaded tick");
                    copy.tickCount+=63;
                    copy.aiStep();
                    helper.assertTrue(copy.getPassengers().size()==2,"shelter keeps both chicks for the remaining time");
                    copy.tickCount+=2;
                    copy.aiStep();
                    helper.assertFalse(copy.isVehicle(),"remaining shelter time runs out without a new goal");
                    helper.assertTrue(!copy.shouldBeSaved()&&restored.shouldBeSaved(),"only the named chick is saved after release");
                    var lead=TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
                    lead.child("leash").store("UUID",net.minecraft.core.UUIDUtil.CODEC,visitor.getUUID());
                    copy.readLeashData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),lead.buildResult()));
                    helper.assertTrue(!copy.isLeashed()&&copy.shouldBeSaved()&&!LandStock.mayGo(copy),
                            "a second unload must keep a lead still waiting for its holder");
                } else {
                    collect.stop();
                    helper.assertFalse(first.isPassenger()||second.isPassenger(),"shelter ended");
                }
            }
        } finally {
            collect.stop();
            first.discard();
            second.discard();
            visitor.discard();
        }
        helper.succeed();
    }

    public static void lynxLeavesRabbitWithRuleOff(GameTestHelper helper) {kill(helper,false);}
    public static void lynxClaimsFreshRabbit(GameTestHelper helper) {kill(helper,true);}

    private static void kill(GameTestHelper helper,boolean allow) {
        var level=helper.getLevel();
        var rules=level.getGameRules();
        var previous=rules.get(GameRules.MOB_GRIEFING);
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,4,3)));
        var cat=LynxContent.LYNX.create(level,EntitySpawnReason.COMMAND);
        cat.snapTo(at);
        var rabbit=EntityTypes.RABBIT.create(level,EntitySpawnReason.COMMAND);
        rabbit.snapTo(at.add(.5,0,0));
        rabbit.setHealth(1);
        var area=rabbit.getBoundingBox().inflate(1);
        try {
            rules.set(GameRules.MOB_GRIEFING,allow,level.getServer());
            helper.assertTrue(level.addFreshEntity(rabbit)&&cat.doHurtTarget(level,rabbit)&&!rabbit.isAlive(),"rabbit killed");
            var drops=level.getEntitiesOfClass(ItemEntity.class,area,item->item.getItem().is(Items.RABBIT));
            helper.assertTrue(drops.size()==(allow?0:1),"raw rabbit pickup follows mob griefing");
        } finally {
            rules.set(GameRules.MOB_GRIEFING,previous,level.getServer());
            rabbit.discard();
            for(var item:level.getEntitiesOfClass(ItemEntity.class,area))item.discard();
        }
        helper.succeed();
    }

    public static void bowerbirdRespectsRule(GameTestHelper helper) {flower(helper,"rule");}
    public static void bowerbirdRespectsOwner(GameTestHelper helper) {flower(helper,"owner");}
    public static void bowerbirdRespectsDelay(GameTestHelper helper) {flower(helper,"delay");}
    public static void bowerbirdRespectsName(GameTestHelper helper) {flower(helper,"name");}
    public static void bowerbirdMovesLooseFlower(GameTestHelper helper) {flower(helper,"normal");}

    private static void flower(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var rules=level.getGameRules();
        var previous=rules.get(GameRules.MOB_GRIEFING);
        var home=helper.absolutePos(new BlockPos(3,4,3));
        var base=home.below();
        var old=level.getBlockState(base);
        var north=level.getBlockState(base.north());
        var bird=BowerbirdContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var id=bird.getUUID();
        bird.setUUID(new java.util.UUID(id.getMostSignificantBits(),id.getLeastSignificantBits()&~1L));
        var centre=Vec3.atBottomCenterOf(home);
        bird.snapTo(centre);
        bird.setOnGround(true);
        var display=bird.displayGoal();
        var flower=new ItemEntity(level,centre.x,centre.y,centre.z,new ItemStack(Items.CORNFLOWER));
        try {
            rules.set(GameRules.MOB_GRIEFING,true,level.getServer());
            level.setBlockAndUpdate(base,Blocks.DIRT.defaultBlockState());
            level.setBlockAndUpdate(base.north(),Blocks.DIRT.defaultBlockState());
            helper.assertTrue(display.canUse(),"avenue ready");
            display.start();
            bird.snapTo(centre.add(0,0,-.87));
            for(int i=0;i<167;i++)display.tick();
            helper.assertTrue(bird.twigs()==12,"avenue built");
            flower.setDeltaMovement(Vec3.ZERO);
            for(int i=0;i<22;i++)flower.tick();
            flower.snapTo(centre);
            flower.setOnGround(true);
            flower.setNoPickUpDelay();
            flower.setDeltaMovement(Vec3.ZERO);
            helper.assertTrue(level.addFreshEntity(flower),"loose flower");
            display.tick();
            helper.assertTrue(flower.getDeltaMovement().horizontalDistanceSqr()>0,"bird began moving flower");
            flower.setDeltaMovement(Vec3.ZERO);
            switch(change) {
                case "rule"->rules.set(GameRules.MOB_GRIEFING,false,level.getServer());
                case "owner"->{
                    var player=helper.makeMockPlayer(GameType.SURVIVAL);
                    player.snapTo(centre);
                    flower.setThrower(player);
                }
                case "name"->flower.getItem().set(DataComponents.CUSTOM_NAME,Component.literal("Keepsake"));
                case "delay"->flower.setNeverPickUp();
                case "normal"->{}
                default->throw new IllegalArgumentException(change);
            }
            display.tick();
            helper.assertTrue((flower.getDeltaMovement().horizontalDistanceSqr()>0)==change.equals("normal"),
                    "only unprotected flowers can be moved");
        } finally {
            rules.set(GameRules.MOB_GRIEFING,previous,level.getServer());
            display.stop();
            flower.discard();
            level.setBlockAndUpdate(base,old);
            level.setBlockAndUpdate(base.north(),north);
        }
        helper.succeed();
    }

    public static void hyraxBrowsesFynbos(GameTestHelper helper) {
        var level=helper.getLevel();
        var patch=helper.absolutePos(new BlockPos(3,12,3));
        var old=level.getBlockState(patch);
        var soil=level.getBlockState(patch.below());
        var animal=RockHyraxContent.ROCK_HYRAX.create(level,EntitySpawnReason.COMMAND);
        animal.snapTo(Vec3.atBottomCenterOf(patch.west()));
        animal.getRandom().setSeed(847);
        // Hold appetite open independent of weather and the test world's clock.
        int[] eaten={0};
        var goal=new GrazeGoal(animal,animal,.8,()->true,GrazeGoal::forage,worth->eaten[0]+=worth);
        try {
            for(var plant:java.util.List.of(org.realisticworldgen.fabric.FynbosContent.RESTIO,
                    org.realisticworldgen.fabric.FynbosContent.ERICA)) {
                for(boolean remove:new boolean[]{false,true}) {
                    var ground=(remove?Blocks.PODZOL:Blocks.COARSE_DIRT).defaultBlockState();
                    var shrub=plant.defaultBlockState();
                    level.setBlockAndUpdate(patch.below(),ground);
                    level.setBlockAndUpdate(patch,shrub);
                    eaten[0]=0;
                    int attempts=0;
                    while(!goal.canUse())helper.assertTrue(++attempts<80,"hyrax finds standing plant");
                    goal.start();
                    for(int i=0;i<GrazeGoal.BITE_TICKS-1;i++)goal.tick();
                    helper.assertTrue(eaten[0]==0&&animal.doing()==org.realisticworldgen.fabric.mob.MobBehaviour.Doing.GRAZE,
                            "browses before meal");
                    if(remove)level.setBlockAndUpdate(patch,Blocks.AIR.defaultBlockState());
                    goal.tick();
                    helper.assertTrue(eaten[0]==(remove?0:2),"only a complete plant bite feeds the hyrax");
                    helper.assertTrue(level.getBlockState(patch.below())==ground
                            &&(remove?level.getBlockState(patch).isAir():level.getBlockState(patch)==shrub),
                            "no change to shrub or soil");
                    goal.stop();
                }
            }
        } finally {
            goal.stop();
            level.setBlockAndUpdate(patch.below(),soil);
            level.setBlockAndUpdate(patch,old);
        }
        helper.succeed();
    }

    public static void kangarooCanFinishGrazing(GameTestHelper helper) {graze(helper,"kangaroo");}
    public static void grazerLosesPatch(GameTestHelper helper) {graze(helper,"empty");}
    public static void grazerCannotEatThroughStone(GameTestHelper helper) {graze(helper,"covered");}
    public static void grazerCannotEatFromAbove(GameTestHelper helper) {graze(helper,"high");}
    public static void grazerStopsOnBoarding(GameTestHelper helper) {graze(helper,"boat");}
    public static void grazerStopsWhenSated(GameTestHelper helper) {graze(helper,"full");}
    public static void grazerYieldsClaimedPatch(GameTestHelper helper) {graze(helper,"claim");}
    public static void grazerLeavesGrassIntact(GameTestHelper helper) {graze(helper,"ordinary");}

    private static void graze(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var patch=helper.absolutePos(new BlockPos(3,12,3));
        var before=level.getBlockState(patch);
        var oldBase=level.getBlockState(patch.below());
        var animal=KangarooContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var at=Vec3.atBottomCenterOf(patch);
        animal.snapTo(at);
        animal.getRandom().setSeed(42);
        boolean[] hungry={true};
        int[] eaten={0};
        boolean registered=change.equals("kangaroo");
        var goal=registered?animal.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(GrazeGoal.class::isInstance).map(GrazeGoal.class::cast).findFirst().orElseThrow()
                :new GrazeGoal(animal,animal,.48,()->hungry[0],GrazeGoal::forage,worth->eaten[0]+=worth);
        byte kind=103;
        var rival=java.util.UUID.randomUUID();
        var claims=Spots.Claims.of(level);
        if(!registered)goal.claim(kind,1);
        var rules=level.getGameRules();
        var previous=rules.get(GameRules.MOB_GRIEFING);
        try {
            rules.set(GameRules.MOB_GRIEFING,false,level.getServer());
            level.setBlockAndUpdate(patch.below(),Blocks.GRASS_BLOCK.defaultBlockState());
            int attempts=0;
            while(!goal.canUse())helper.assertTrue(++attempts<10000,"found grass block");
            if(!registered)helper.assertTrue(claims.held(patch,kind,level.getGameTime()),"patch held");
            goal.start();
            for(int i=0;i<GrazeGoal.BITE_TICKS-1;i++) {
                animal.tickCount++;
                if(i%2==0)helper.assertTrue(goal.canContinueToUse(),"can finish a bite after starting");
                goal.tick();
            }
            switch(change) {
                case "empty"->level.setBlockAndUpdate(patch.below(),Blocks.DIRT.defaultBlockState());
                case "covered"->level.setBlockAndUpdate(patch,Blocks.STONE.defaultBlockState());
                case "high"->animal.snapTo(at.add(0,5,0));
                case "full"->hungry[0]=false;
                case "claim"->{
                    claims.release(patch,kind,animal.getUUID());
                    helper.assertTrue(claims.claim(patch,kind,rival,1,level.getGameTime()),"patch acquired by rival");
                }
                case "boat"->{
                    var boat=EntityTypes.OAK_BOAT.create(level,EntitySpawnReason.COMMAND);
                    boat.snapTo(at);
                    helper.assertTrue(animal.startRiding(boat,true,false),"animal boarded");
                }
                case "kangaroo","ordinary"->{}
                default->throw new IllegalArgumentException(change);
            }
            goal.tick();
            if(registered)helper.assertFalse(goal.canContinueToUse(),"finished the only patch");
            else if(change.equals("ordinary"))helper.assertTrue(eaten[0]==1&&level.getBlockState(patch.below()).is(Blocks.GRASS_BLOCK),
                    "one bite leaves the turf intact with griefing off");
            else helper.assertTrue(eaten[0]==0,"interrupted bite gives no food");
            goal.stop();
            if(!registered)helper.assertTrue(claims.held(patch,kind,level.getGameTime())==change.equals("claim"),
                    "stopping releases only the grazer's own claim");
        } finally {
            rules.set(GameRules.MOB_GRIEFING,previous,level.getServer());
            goal.stop();
            claims.release(patch,kind,rival);
            animal.stopRiding();
            level.setBlockAndUpdate(patch,before);
            level.setBlockAndUpdate(patch.below(),oldBase);
        }
        helper.succeed();
    }

    public static void wolfStopsForRuleChange(GameTestHelper helper) {ScavengeChecks.interrupted(helper,"rule");}
    public static void wolfLeavesNamedMeat(GameTestHelper helper) {ScavengeChecks.interrupted(helper,"name");}
    public static void wolfRespectsReturningOwner(GameTestHelper helper) {ScavengeChecks.interrupted(helper,"owner");}
    public static void wolfRestartsOnNextItem(GameTestHelper helper) {ScavengeChecks.interrupted(helper,"next");}
    public static void wolfFinishesOnlyHeldBite(GameTestHelper helper) {ScavengeChecks.interrupted(helper,"eat");}
    public static void wolfEatsOrdinaryMeat(GameTestHelper helper) {ScavengeChecks.meal(helper,"ordinary");}

    public static void vultureLeavesProtectedBone(GameTestHelper helper) {bone(helper,"collect");}
    public static void vultureStopsCrackingProtectedBone(GameTestHelper helper) {bone(helper,"impact");}
    public static void vultureRespectsBoneOwner(GameTestHelper helper) {bone(helper,"owner");}
    public static void vultureCracksItsOwnBone(GameTestHelper helper) {bone(helper,"crack");}

    private static void bone(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var rules=level.getGameRules();
        var previous=rules.get(GameRules.MOB_GRIEFING);
        var stone=helper.absolutePos(new BlockPos(3,18,3));
        var old=level.getBlockState(stone);
        var at=Vec3.atBottomCenterOf(stone.above());
        var bird=VultureContent.TYPE.create(level,EntitySpawnReason.NATURAL);
        bird.snapTo(at);
        bird.setOnGround(true);
        bird.setHealth(5);
        var goal=bird.displayGoal();
        var bone=new ItemEntity(level,at.x,at.y,at.z,new ItemStack(Items.BONE));
        bone.setOnGround(true);
        try {
            rules.set(GameRules.MOB_GRIEFING,true,level.getServer());
            level.setBlockAndUpdate(stone,Blocks.STONE.defaultBlockState());
            helper.assertTrue(level.addFreshEntity(bone)&&goal.canUse(),"bird found bone and stone");
            goal.start();
            if(change.equals("collect"))rules.set(GameRules.MOB_GRIEFING,false,level.getServer());
            goal.tick();
            if(change.equals("collect")) {
                helper.assertTrue(bone.isAlive()&&bird.getMainHandItem().isEmpty(),"no bone taken after rule change");
            } else {
                helper.assertTrue(bird.action()==Vulture.LIFT&&bone.isRemoved(),"bone collected");
                bird.snapTo(Vec3.atBottomCenterOf(stone.above(11)));
                bird.setOnGround(false);
                goal.tick();
                bone=level.getEntitiesOfClass(ItemEntity.class,bird.getBoundingBox().inflate(2),
                        item->item.getItem().is(Items.BONE)).getFirst();
                bone.snapTo(at);
                bone.setOnGround(true);
                bone.setNoPickUpDelay();
                if(change.equals("impact"))rules.set(GameRules.MOB_GRIEFING,false,level.getServer());
                if(change.equals("owner")) {
                    var player=helper.makeMockPlayer(GameType.SURVIVAL);
                    player.snapTo(at);
                    bone.setThrower(player);
                }
                goal.tick();
                if(change.equals("crack"))helper.assertTrue(bone.getItem().is(Items.BONE_MEAL)&&bird.getHealth()==8,"normal impact");
                else helper.assertTrue(bone.getItem().is(Items.BONE)&&bird.getHealth()==5,"protected bone intact");
            }
        } finally {
            rules.set(GameRules.MOB_GRIEFING,previous,level.getServer());
            goal.stop();
            bone.discard();
            level.setBlockAndUpdate(stone,old);
        }
        helper.succeed();
    }

    public static void wolverineLeavesNewlyNamedFood(GameTestHelper helper) {
        var animal=WolverineContent.TYPE.create(helper.getLevel(),EntitySpawnReason.COMMAND);
        animal.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3))));
        var beef=new ItemStack(Items.BEEF);
        animal.setItemSlot(EquipmentSlot.MAINHAND,beef);
        var goal=animal.getGoalSelector().getAvailableGoals().stream().filter(g->g.getPriority()==2)
                .findFirst().orElseThrow().getGoal();
        helper.assertTrue(goal.canUse(),"carried beef recognised");
        goal.start();
        animal.getNavigation().stop();
        for(int i=0;i<100&&animal.activity()==Wolverine.Activity.CARRY;i++)goal.tick();
        helper.assertTrue(animal.activity()==Wolverine.Activity.TEAR,"tearing the meat");
        for(int i=1;i<Meat.EAT_TICKS;i++)goal.tick();
        beef.set(DataComponents.CUSTOM_NAME,Component.literal("Lunch"));
        goal.tick();
        goal.stop();
        helper.assertTrue(animal.getMainHandItem()==beef&&!goal.canUse(),"named food left alone");
        helper.succeed();
    }
}
