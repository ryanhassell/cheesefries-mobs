package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.TheEndBiomeSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;

/** Exercise the actual generator, placement, entity admission and recount in the disposable test server. */
public class OuterSpawnGameTests {
    @GameTest
    public void everyFoodGoalHasAnAttractionRange(GameTestHelper helper) {
        var checked=new java.util.TreeSet<String>();
        for(String id:WildlifeDiet.species()) {
            var type=BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.fromNamespaceAndPath("realistic_worldgen",id)).orElseThrow();
            if(!(type.create(helper.getLevel(),EntitySpawnReason.COMMAND) instanceof Mob mob))continue;
            for(var wrapper:mob.getGoalSelector().getAvailableGoals()) {
                if(!(wrapper.getGoal() instanceof TemptGoal))continue;
                helper.assertTrue(mob.getAttribute(Attributes.TEMPT_RANGE)!=null
                        &&mob.getAttributeValue(Attributes.TEMPT_RANGE)>0,"missing food range for "+id);
                checked.add(id);
            }
        }
        helper.assertTrue(checked.contains("cave_cricket")&&checked.contains("furnace_maw"),"food goals skipped");
        System.out.println("Validated temptation range on "+checked.size()+" species");
        helper.succeed();
    }

    @GameTest(maxTicks=60)
    public void allNewSpeciesKeepTicking(GameTestHelper helper) {
        var residents=new java.util.ArrayList<Mob>();
        for(int x=0;x<6;x++)for(int z=0;z<6;z++)helper.setBlock(new BlockPos(x,1,z),Blocks.STONE);
        for(var species:OuterFaunaContent.Species.values()) {
            int i=species.ordinal();
            residents.add(helper.spawn(species.type(),new BlockPos(1+i%4,2,1+i/4)));
        }
        residents.add(helper.spawn(CaveCricketContent.TYPE,new BlockPos(4,2,4)));
        for(var mob:residents)mob.setPersistenceRequired();
        helper.runAfterDelay(24,()->{
            try {
                for(var mob:residents)helper.assertTrue(mob.isAlive()&&mob.tickCount>=20&&!mob.isNoAi(),
                        "expected live AI ticks for "+mob.getType()+" at "+mob.tickCount);
                System.out.println("Live AI tick check passed on "+residents.size()+" residents");
            } finally {
                residents.forEach(Mob::discard);
            }
            helper.succeed();
        });
    }

    @GameTest
    public void outerResidentsCanRunTheirFoodGoals(GameTestHelper helper) {
        var level=helper.getLevel();
        var player=(ServerPlayer)helper.makeMockServerPlayer(GameType.SURVIVAL);
        var origin=new BlockPos(1,2,2);
        for(int dx=0;dx<=3;dx++)helper.setBlock(origin.east(dx).below(),Blocks.STONE);
        var start=helper.absolutePos(origin);
        var near=helper.absolutePos(origin.east(3));
        for(var species:OuterFaunaContent.Species.values()) {
            var mob=species.type().create(level,EntitySpawnReason.COMMAND);
            mob.snapTo(start,0,0);
            mob.setOnGround(true);
            var goal=mob.getGoalSelector().getAvailableGoals().stream().map(w->w.getGoal())
                    .filter(TemptGoal.class::isInstance).map(TemptGoal.class::cast).findFirst().orElse(null);
            if(species.flying) {
                helper.assertTrue(goal==null,"flyer retains custom steering "+species);
                continue;
            }
            helper.assertTrue(goal!=null,"ground goal registered "+species);
            helper.assertTrue(level.addFreshEntity(mob),"ground resident added "+species);
            try {
                player.snapTo(near,0,0);
                player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                level.players().add(player);
                helper.assertFalse(goal.canUse(),"empty hand ignored "+species);
                player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(WildlifeDiet.foods(species.path).getFirst()));
                player.snapTo(start.east(11),0,0);
                helper.assertFalse(goal.canUse(),"food beyond ten blocks ignored "+species);
                player.snapTo(near,0,0);
                mob.getGoalSelector().tick();
                helper.assertTrue(goal.isRunning(),"nearby food starts the registered goal "+species);
                player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                mob.getGoalSelector().tick();
                helper.assertFalse(goal.isRunning(),"food removed ends the goal "+species);
            } finally {
                level.players().remove(player);
                mob.discard();
            }
        }
        helper.succeed();
    }

    @GameTest
    public void riftboundChecksTheWholeBlinkAfterReload(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = new BlockPos(2, 2, 2);
        helper.setBlock(origin.below(), Blocks.END_STONE);
        helper.setBlock(origin.east().below(), Blocks.END_STONE);
        var start = Vec3.atBottomCenterOf(helper.absolutePos(origin));
        var goal = helper.absolutePos(origin.east());
        var type = OuterFaunaContent.Species.RIFT_BOUND.type();
        var led = type.create(level, EntitySpawnReason.NATURAL);
        led.snapTo(start);
        var holder = type.create(level, EntitySpawnReason.NATURAL);
        led.setLeashedTo(holder, false);
        var pending = reload(helper, led, false);
        helper.assertTrue(pending.mayBeLeashed() && !pending.isLeashed(), "saved lead pending");
        for (int i = 0; i < 4; i++) {
            var mob = i == 0 ? pending : type.create(level, EntitySpawnReason.NATURAL);
            mob.snapTo(start);
            mob.setOnGround(true);
            // A one-step route computed while the tile was clear. Revalidate at the actual blink.
            var node = new net.minecraft.world.level.pathfinder.Node(goal.getX(), goal.getY(), goal.getZ());
            var path = new net.minecraft.world.level.pathfinder.Path(List.of(node), goal, true);
            helper.assertTrue(mob.getNavigation().moveTo(path, 1), "active route");
            if (i == 1) helper.setBlock(origin.east(), Blocks.WATER);
            if (i == 2) helper.setBlock(origin.east().above(), Blocks.CHORUS_PLANT);
            try {
                mob.customServerAiStep(level);
                helper.assertTrue(mob.position().equals(i == 3 ? Vec3.atBottomCenterOf(goal) : start),
                        "pending lead, flood, low arch and clear step respectively, case " + i);
            } finally {
                helper.setBlock(origin.east(), Blocks.AIR);
                helper.setBlock(origin.east().above(), Blocks.AIR);
            }
        }
        helper.succeed();
    }

    @GameTest
    public void riftboundFollowsFruitPastAnEmptyHandedObserver(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = new BlockPos(1, 2, 2);
        for (int x = 0; x <= 4; x++) helper.setBlock(origin.east(x).below(), Blocks.END_STONE);
        var mob = OuterFaunaContent.Species.RIFT_BOUND.type().create(level, EntitySpawnReason.NATURAL);
        // A real blink broadcasts particles to both players. Use the embedded test connections.
        var watcher = helper.makeMockServerPlayerInLevel();
        var holder = helper.makeMockServerPlayerInLevel();
        watcher.setGameMode(GameType.SURVIVAL);
        holder.setGameMode(GameType.SURVIVAL);
        var start = Vec3.atBottomCenterOf(helper.absolutePos(origin));
        watcher.setPos(Vec3.atBottomCenterOf(helper.absolutePos(origin.south(2))));
        holder.setPos(Vec3.atBottomCenterOf(helper.absolutePos(origin.east(4))));
        holder.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.CHORUS_FRUIT));
        mob.snapTo(start);
        mob.setOnGround(true);
        mob.setDeltaMovement(0, -.0784, 0);
        mob.tickCount = 30 - Math.floorMod(mob.getId(), 15) - 1;
        try {
            // Start on the 15-tick grip sample. The native selector may take two ticks to start.
            for (int i = 1; i <= 12; i++) {
                mob.tickCount++;
                mob.aiStep();
                if (i == 2) helper.assertTrue(mob.distanceToSqr(start) > .55, "blink on the real fruit route");
            }
            helper.assertTrue(mob.charge(1) == 1 && holder.getMainHandItem().getCount() == 1,
                    "grips raised for the visible fruit without consuming it");
            holder.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            for (int i = 0; i < 22; i++) {
                mob.tickCount++;
                mob.aiStep();
            }
            helper.assertTrue(mob.charge(1) == 0, "grips lowered after fruit withdrawn");
        } finally {
            level.getServer().getPlayerList().remove(holder);
            level.getServer().getPlayerList().remove(watcher);
        }
        helper.succeed();
    }

    @GameTest
    public void outerOffersUseTheNearestVisibleHolder(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = new BlockPos(1, 2, 1);
        var start = Vec3.atBottomCenterOf(helper.absolutePos(origin));
        var near = (ServerPlayer)helper.makeMockServerPlayer(GameType.SURVIVAL);
        var far = (ServerPlayer)helper.makeMockServerPlayer(GameType.SURVIVAL);
        near.setPos(Vec3.atBottomCenterOf(helper.absolutePos(origin.south(2))));
        level.players().add(near);
        level.players().add(far);
        try {
            for (var species : List.of(OuterFaunaContent.Species.BASALT_SENTINEL, OuterFaunaContent.Species.RIFT_BOUND,
                    OuterFaunaContent.Species.PYRE_WISP, OuterFaunaContent.Species.SOUL_LANTERN,
                    OuterFaunaContent.Species.ASTRAL_BELL, OuterFaunaContent.Species.VEILWING,
                    OuterFaunaContent.Species.STAR_WEAVER)) {
                var mob = species.type().create(level, EntitySpawnReason.NATURAL);
                mob.snapTo(start);
                var food = WildlifeDiet.foods(species.path).getFirst();
                near.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                far.setPos(Vec3.atBottomCenterOf(helper.absolutePos(origin.east(4))));
                far.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(food));
                helper.assertTrue(mob.lure(level, 5) == far, species + " sees a distant offhand past an observer");
                near.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(food));
                helper.assertTrue(mob.lure(level, 5) == near, species + " prefers the closer offer");
                for (int y = 0; y < 3; y++) helper.setBlock(origin.south().above(y), Blocks.STONE);
                mob.getSensing().tick();
                helper.assertTrue(mob.lure(level, 5) == far, species + " skips the nearer hidden offer");
                far.setPos(start.add(5, 0, 0));
                helper.assertTrue(mob.lure(level, 5) == null, species + " keeps the strict wake radius");
                if (species.flying) {
                    helper.assertTrue(mob.lure(level, 8) == far, species + " still steers from farther out");
                    far.setPos(start.add(8, 0, 0));
                    helper.assertTrue(mob.lure(level, 8) == null, species + " keeps the strict flight radius");
                }
                for (int y = 0; y < 3; y++) helper.setBlock(origin.south().above(y), Blocks.AIR);
            }
        } finally {
            level.players().remove(far);
            level.players().remove(near);
        }
        helper.succeed();
    }

    private static OuterFauna reload(GameTestHelper helper, OuterFauna mob, boolean legacy) {
        var level = helper.getLevel();
        var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        helper.assertTrue(mob.save(out), "resident saved");
        var tag = out.buildResult();
        if (legacy) tag.remove("OuterBodyChecked");
        var in = TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag);
        return (OuterFauna) EntityType.loadEntityRecursive(in, level, EntitySpawnReason.LOAD, EntityProcessor.NOP);
    }

    @GameTest
    public void savedOuterLeadsProtectResidentsBeforeTheHolderLoads(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 3)));
        for (var species : OuterFaunaContent.Species.values()) {
            var original = species.type().create(level, EntitySpawnReason.NATURAL);
            var holder = species.type().create(level, EntitySpawnReason.NATURAL);
            original.snapTo(at);
            holder.snapTo(at.add(2, 0, 0));
            helper.assertFalse(original.requiresCustomPersistence() || original.isPersistenceRequired(),
                    species + " starts wild");
            original.setLeashedTo(holder, false);
            helper.assertTrue(original.isLeashed() && original.requiresCustomPersistence(), species + " live lead");

            // Re-save a legacy resident before it ticks. The holder is deliberately absent.
            var loaded = reload(helper, reload(helper, original, true), false);
            helper.assertTrue(loaded.getUUID().equals(original.getUUID()) && loaded.mayBeLeashed()
                    && !loaded.isLeashed() && loaded.getLeashData().delayedLeashInfo.left().orElseThrow().equals(holder.getUUID()),
                    species + " still awaiting its holder");
            helper.assertTrue(loaded.requiresCustomPersistence() && !loaded.isPersistenceRequired(),
                    species + " protected before first tick without permanent persistence");
            loaded.setLeashData(null);
            helper.assertFalse(loaded.requiresCustomPersistence() || loaded.isPersistenceRequired(),
                    species + " returns to normal despawn and cap rules without the lead");
        }
        helper.succeed();
    }

    @GameTest
    public void oldOuterResidentsClearTheirLedgeBeforeSuffocationOnce(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = new BlockPos(3, 2, 3);
        var feet = Vec3.atBottomCenterOf(helper.absolutePos(at));
        for (var species : EnumSet.of(OuterFaunaContent.Species.VEILWING, OuterFaunaContent.Species.BASALT_SENTINEL)) {
            var stone = species.nether ? Blocks.BASALT : Blocks.END_STONE;
            for (var cell : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 3, 1)))
                helper.setBlock(cell, cell.getY() < at.getY() || cell.getX() < at.getX() || cell.getZ() > at.getZ()
                        ? stone : Blocks.AIR);
            var original = species.type().create(level, EntitySpawnReason.COMMAND);
            original.snapTo(feet);
            original.setCustomName(Component.literal("Ledge"));
            original.setPersistenceRequired();
            var old = species.nether ? EntityDimensions.scalable(.51F, .77F) : EntityDimensions.scalable(.98F, .32F);
            helper.assertTrue(level.noCollision(original, old.makeBoundingBox(feet)), "small body fit the corner");
            // A chunk can save again while still outside ticking range.
            var loaded = reload(helper, reload(helper, original, true), false);
            float hp = loaded.getHealth();
            helper.assertTrue(loaded.position().equals(feet) && loaded.isInWall(), "enlarged eyes start in rock");
            loaded.baseTick();
            helper.assertTrue(loaded.getHealth() == hp && !loaded.isInWall() && level.noCollision(loaded)
                    && loaded.blockPosition().equals(helper.absolutePos(at)) && loaded.getY() == feet.y,
                    species + " should clear both faces before damage without leaving the ledge");
            helper.assertTrue(loaded.level() == level && loaded.getUUID().equals(original.getUUID())
                    && loaded.isPersistenceRequired() && original.getCustomName().equals(loaded.getCustomName()),
                    "preserve identity and name");
            var safe = reload(helper, loaded, true);
            safe.baseTick();
            helper.assertTrue(safe.position().equals(loaded.position()), "clear legacy position stays exact");
            loaded.snapTo(feet);
            var current = reload(helper, loaded, false);
            current.baseTick();
            helper.assertTrue(current.position().equals(feet) && current.getHealth() < hp,
                    "ordinary obstruction on a subsequent load gets vanilla behavior");
        }
        helper.succeed();
    }

    @GameTest
    public void legacyEndResidentsCanExitLowRockOnlyAlongAnOpenPath(GameTestHelper helper) {
        var level = helper.getLevel();
        var cell = helper.absolutePos(new BlockPos(3, 2, 3));
        var feet = Vec3.atBottomCenterOf(cell);
        var ledge = feet.add(1, 0, 0);
        for (var pos : BlockPos.betweenClosed(cell.offset(-1, -1, -1), cell.offset(1, 2, 1)))
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(cell.below(), Blocks.END_STONE.defaultBlockState());
        level.setBlockAndUpdate(cell.above(), Blocks.END_STONE.defaultBlockState());
        for (var species : EnumSet.of(OuterFaunaContent.Species.RIFT_BOUND, OuterFaunaContent.Species.ASTRAL_BELL)) {
            var resident = species.type().create(level, EntitySpawnReason.COMMAND);
            resident.snapTo(feet);
            level.setBlockAndUpdate(cell.east().below(), Blocks.END_STONE.defaultBlockState());
            var old = species.flying ? EntityDimensions.scalable(.49F, .66F) : EntityDimensions.scalable(.51F, .75F);
            var inward = feet.subtract(ledge);
            helper.assertTrue(Entity.collideBoundingBox(resident, inward,
                    old.makeBoundingBox(ledge), level, List.of()).equals(inward), "old body could enter");
            var saved = reload(helper, resident, true);
            float hp = saved.getHealth();
            helper.assertTrue(saved.isInWall(), "enlarged eyes under the lip");
            saved.baseTick();
            helper.assertTrue(saved.position().equals(ledge) && saved.getHealth() == hp && level.noCollision(saved),
                    "same-height supported exit before damage");
            var again = reload(helper, saved, false);
            again.baseTick();
            helper.assertTrue(again.position().equals(ledge) && again.getHealth() == hp, "stable on another load");

            level.setBlockAndUpdate(cell, Blocks.IRON_TRAPDOOR.defaultBlockState()
                    .setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.FACING, Direction.WEST));
            var small = old.makeBoundingBox(feet);
            helper.assertTrue(level.noBlockCollision(resident, small) && level.noBlockCollision(again, again.getBoundingBox())
                    && !level.noBlockCollision(resident, small.expandTowards(ledge.subtract(feet))),
                    "clear endpoints separated by a thin trapdoor");
            var blocked = reload(helper, resident, true);
            blocked.baseTick();
            helper.assertTrue(blocked.position().equals(feet), "never pass through a wall");
            level.setBlockAndUpdate(cell, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(cell.east().below(), Blocks.AIR.defaultBlockState());
            var unsupported = reload(helper, resident, true);
            unsupported.baseTick();
            helper.assertTrue(unsupported.position().equals(feet), "no step into void");
        }
        helper.succeed();
    }

    @GameTest
    public void legacyOuterFitLeavesRidersAttached(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = new BlockPos(3, 2, 3);
        for (var cell : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 3, 1)))
            helper.setBlock(cell, cell.getY() < at.getY() || cell.getX() < at.getX() ? Blocks.END_STONE : Blocks.AIR);
        var mob = OuterFaunaContent.Species.VEILWING.type().create(level, EntitySpawnReason.COMMAND);
        mob.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(at)));
        var rider = OuterFaunaContent.Species.VEILWING.type().create(level, EntitySpawnReason.COMMAND);
        rider.snapTo(mob.position());
        var mount = reload(helper, mob, true);
        var passenger = reload(helper, rider, true);
        helper.assertTrue(passenger.startRiding(mount, true, true), "attached before first tick");
        var restored = reload(helper, mount, false);
        var seated = restored.getFirstPassenger();
        helper.assertTrue(seated != null && seated.getUUID().equals(passenger.getUUID()), "saved passenger restored");
        var seat = seated.position();
        restored.baseTick();
        seated.baseTick();
        helper.assertTrue(restored.position().equals(mob.position()) && seated.position().equals(seat)
                && seated.getVehicle() == restored && restored.isVehicle(), "leave both ends of a ride alone");
        helper.succeed();
    }

    @GameTest
    public void fantasyBodiesUseTheirRegisteredSizeAndClearance(GameTestHelper helper) {
        var level = helper.getLevel();
        var feet = new BlockPos(3, 2, 3);
        for (var cell : BlockPos.betweenClosed(feet.offset(-1, -1, -1), feet.offset(1, 3, 1)))
            helper.setBlock(cell, cell.getY() < feet.getY() ? Blocks.STONE : Blocks.AIR);
        for (var species : OuterFaunaContent.Species.values()) {
            var mob = species.type().create(level, EntitySpawnReason.COMMAND);
            mob.snapTo(helper.absolutePos(feet), 0, 0);
            var box = mob.getBoundingBox();
            helper.assertTrue(Math.abs(box.getXsize() - species.type().getWidth()) < .001
                    && Math.abs(box.getYsize() - species.type().getHeight()) < .001
                    && mob.getEyeHeight() > 0 && mob.getEyeHeight() < mob.getBbHeight(),
                    "registered dimensions do not match live body " + species);
            int needed = switch (species) {
                case BASALT_SENTINEL -> 3;
                case SOUL_LANTERN, ASTRAL_BELL, CHORUS_ORACLE, RIFT_BOUND -> 2;
                default -> 1;
            };
            helper.setBlock(feet.above(needed), Blocks.STONE);
            helper.assertTrue(level.noCollision(mob, box), "cannot fit in " + needed + " blocks " + species);
            helper.setBlock(feet.above(needed - 1), Blocks.STONE);
            helper.assertFalse(level.noCollision(mob, box), "passes through a low ceiling " + species);
            helper.setBlock(feet.above(needed - 1), Blocks.AIR);
            helper.setBlock(feet.above(needed), Blocks.AIR);
        }
        helper.succeed();
    }

    @GameTest
    public void tallerEndWalkersCheckTheCeilingAlongTheExit(GameTestHelper helper) {
        var level = helper.getLevel();
        var feet = new BlockPos(3, 2, 3);
        for (var cell : BlockPos.betweenClosed(feet.offset(-1, -1, -1), feet.offset(1, 3, 1)))
            helper.setBlock(cell, cell.getY() < feet.getY() || cell.getY() == feet.getY() + 1
                    && (cell.getX() != feet.getX() || cell.getZ() != feet.getZ()) ? Blocks.END_STONE : Blocks.AIR);
        for (var species : java.util.List.of(OuterFaunaContent.Species.CHORUS_ORACLE, OuterFaunaContent.Species.RIFT_BOUND)) {
            var mob = species.type().create(level, EntitySpawnReason.NATURAL);
            mob.snapTo(helper.absolutePos(feet), 0, 0);
            helper.assertFalse(mob.checkSpawnRules(level, EntitySpawnReason.NATURAL), "one-block gap " + species);
            helper.setBlock(feet.east().above(), Blocks.AIR);
            helper.assertTrue(mob.checkSpawnRules(level, EntitySpawnReason.NATURAL), "two-block doorway " + species);
            helper.setBlock(feet.east(), Blocks.END_STONE);
            helper.setBlock(feet.above(2), Blocks.END_STONE);
            helper.assertFalse(mob.checkSpawnRules(level, EntitySpawnReason.NATURAL), "head would hit on step " + species);
            helper.setBlock(feet.above(2), Blocks.AIR);
            helper.assertTrue(mob.checkSpawnRules(level, EntitySpawnReason.NATURAL), "clear step " + species);
            helper.setBlock(feet.east(), Blocks.AIR);
            helper.setBlock(feet.east().above(), Blocks.END_STONE);
        }
        helper.succeed();
    }

    @GameTest
    public void netherFlyersUseThePassageUnderTheRoof(GameTestHelper h) {
        var nether = h.getLevel().getServer().getLevel(Level.NETHER);
        var feet = new BlockPos(40, 164, 40);
        var start = Vec3.atBottomCenterOf(feet);
        var saved = new HashMap<BlockPos, BlockState>();
        int flags = Block.UPDATE_SKIP_ALL_SIDEEFFECTS;
        try {
            // Only the east lane has support. The normal search starts inside
            // the roof and all three of its upward samples are solid.
            for (var p : List.of(feet, feet.east())) {
                for (int dy = -1; dy <= 6; dy++) {
                    var cell = p.above(dy);
                    var state = nether.getBlockState(cell);
                    h.assertTrue(state.isAir(), "unused high Nether test lane");
                    saved.put(cell, state);
                    if (dy < 0 || dy >= 2) nether.setBlock(cell, Blocks.BASALT.defaultBlockState(), flags);
                }
            }
            for (var species : List.of(OuterFaunaContent.Species.PYRE_WISP, OuterFaunaContent.Species.SOUL_LANTERN)) {
                for (var tile : List.of(Blocks.LAVA, Blocks.AIR)) {
                    nether.setBlock(feet.east(), tile.defaultBlockState(), flags);
                    var flyer = species.type().create(nether, EntitySpawnReason.NATURAL);
                    flyer.snapTo(start);
                    for (int i = 0; i < 20; i++) {
                        flyer.tickCount++;
                        flyer.tick();
                        h.assertTrue(!flyer.isInLava() && nether.noCollision(flyer), species + " stays clear");
                    }
                    if (tile == Blocks.LAVA)
                        h.assertTrue(flyer.position().equals(start), species + " refuses the flooded exit");
                    else
                        h.assertTrue(flyer.distanceToSqr(Vec3.atCenterOf(feet.east())) < .04, species + " flies below the roof");
                }
            }
        } finally {
            saved.forEach((p, state) -> nether.setBlock(p, state, flags));
        }
        h.succeed();
    }

    @GameTest
    public void submergedNetherFlyersCanLeaveLava(GameTestHelper h) {
        var nether = h.getLevel().getServer().getLevel(Level.NETHER);
        var at = new BlockPos(40, 225, 40);
        var lower = nether.getBlockState(at);
        var upper = nether.getBlockState(at.above());
        h.assertTrue(lower.isAir() && upper.isAir(), "unused high Nether test column");
        int flags = Block.UPDATE_SKIP_ALL_SIDEEFFECTS;
        try {
            nether.setBlock(at, Blocks.LAVA.defaultBlockState(), flags);
            nether.setBlock(at.above(), Blocks.LAVA.defaultBlockState(), flags);
            for (var species : List.of(OuterFaunaContent.Species.PYRE_WISP, OuterFaunaContent.Species.SOUL_LANTERN)) {
                var flyer = species.type().create(nether, EntitySpawnReason.NATURAL);
                flyer.snapTo(Vec3.atBottomCenterOf(at));
                for (int i = 0; i < 64; i++) {
                    flyer.tickCount++;
                    flyer.tick();
                    if (i == 0) h.assertTrue(flyer.isInLava(), species + " starts submerged");
                }
                h.assertTrue(!flyer.isInLava() && flyer.getY() > at.getY() + 1.85
                        && flyer.getHealth() == flyer.getMaxHealth(), species + " surfaces without losing fire immunity");
            }
        } finally {
            nether.setBlock(at.above(), upper, flags);
            nether.setBlock(at, lower, flags);
        }
        h.succeed();
    }

    @GameTest
    public void soulLanternHooksAndLeavesAnExposedFossil(GameTestHelper h) {
        var level = h.getLevel().getServer().getLevel(Level.NETHER);
        var rib = new BlockPos(40, 211, 40);
        var wall = rib.below(2).east();
        var hook = Vec3.atBottomCenterOf(rib).add(0, -1.375, 0);
        var start = hook.add(.25, -.72, 0);
        var type = OuterFaunaContent.Species.SOUL_LANTERN.type();
        var saved = level.getBlockState(rib);
        var side = level.getBlockState(wall);
        h.assertTrue(saved.isAir() && side.isAir(), "clear Nether test space");
        int flags = Block.UPDATE_SKIP_ALL_SIDEEFFECTS;
        try {
            level.setBlock(rib, Blocks.BONE_BLOCK.defaultBlockState(), flags);
            level.setBlock(wall, Blocks.BASALT.defaultBlockState(), flags);
            var blocked = type.create(level, EntitySpawnReason.NATURAL);
            blocked.snapTo(start);
            blocked.tickCount++;
            blocked.aiStep();
            h.assertTrue(blocked.heat(1) == 0, "leave space for the swinging frame");
            level.setBlock(wall, side, flags);
            var lamp = type.create(level, EntitySpawnReason.NATURAL);
            lamp.snapTo(start);
            for (int i = 1; i <= 64; i++) {
                lamp.tickCount++;
                lamp.aiStep();
                if (i == 1) h.assertTrue(lamp.getY() > start.y && lamp.distanceToSqr(start) < .01, "gentle rise");
                if (i == 30 || i == 54)
                    h.assertTrue(lamp.heat(1) == 1 && lamp.distanceToSqr(hook) < .001, "held under the rib");
            }
            h.assertTrue(lamp.heat(1) == 0 && lamp.getY() < hook.y - .3
                    && level.getBlockState(rib).is(Blocks.BONE_BLOCK), "drop free and leave the fossil intact");
            var bumped = type.create(level, EntitySpawnReason.NATURAL);
            bumped.snapTo(start);
            for (int i = 0; i < 30; i++) {
                bumped.tickCount++;
                bumped.aiStep();
            }
            h.assertTrue(bumped.heat(1) == 1, "latched before interruption");
            bumped.hurtTime = 8;
            bumped.getRandom().setSeed(12); // nextAir samples the rib on either look-goal tick phase
            for (int i = 0; i < 10; i++) {
                bumped.tickCount++;
                bumped.aiStep();
                h.assertTrue(bumped.getY() <= hook.y + .001, "release without lifting the hoop into the rib");
            }
            h.assertTrue(bumped.heat(1) == 0, "normal posture after interruption");
            var disturbed = type.create(level, EntitySpawnReason.NATURAL);
            disturbed.snapTo(start);
            for (int i = 0; i < 12; i++) {
                disturbed.tickCount++;
                disturbed.aiStep();
            }
            h.assertTrue(disturbed.heat(1) == 1, "second lamp caught");
            level.setBlock(rib, saved, flags);
            disturbed.tickCount++;
            disturbed.aiStep();
            h.assertTrue(disturbed.heat(1) < 1, "release on removal");
        } finally {
            level.setBlock(wall, side, flags);
            level.setBlock(rib, saved, flags);
        }
        h.succeed();
    }

    @GameTest
    public void pyreWispRidesOnlyAnOpenNetherFire(GameTestHelper h) {
        var nether = h.getLevel().getServer().getLevel(Level.NETHER);
        var fire = new BlockPos(40, 197, 40);
        var roof = fire.above(3);
        var type = OuterFaunaContent.Species.PYRE_WISP.type();
        var visitor = type.create(nether, EntitySpawnReason.NATURAL);
        var blocked = type.create(nether, EntitySpawnReason.NATURAL);
        var interrupted = type.create(nether, EntitySpawnReason.NATURAL);
        var start = Vec3.atBottomCenterOf(fire.above()).add(.2, .125, 0);
        var saved = new HashMap<BlockPos, BlockState>();
        for (var p : BlockPos.betweenClosed(fire.offset(-1, -1, -1), roof.offset(1, 0, 1))) {
            var state = nether.getBlockState(p);
            h.assertTrue(state.isAir(), "empty Nether test column");
            saved.put(p.immutable(), state);
        }
        try {
            int flags = Block.UPDATE_SKIP_ALL_SIDEEFFECTS;
            nether.setBlock(fire.below(), Blocks.NETHERRACK.defaultBlockState(), flags);
            nether.setBlock(fire, Blocks.FIRE.defaultBlockState(), flags);
            nether.setBlock(roof, Blocks.BASALT.defaultBlockState(), flags);
            blocked.snapTo(start);
            for (int i = 0; i < 20; i++) {
                blocked.tickCount++;
                blocked.aiStep();
                h.assertTrue(blocked.heat(1) == 0, "no thermal lift under a low ceiling");
            }
            nether.setBlock(roof, saved.get(roof), flags);
            visitor.snapTo(start);
            for (int i = 1; i <= 28; i++) {
                visitor.tickCount++;
                visitor.aiStep();
                if (i == 18)
                    h.assertTrue(visitor.heat(1) == 1 && visitor.getY() > start.y + 1,
                            "rise at normal flight speed with the sparks swept up");
            }
            h.assertTrue(visitor.heat(1) == 0 && nether.getBlockState(fire).is(Blocks.FIRE),
                    "one flare then ordinary flight, leaving the fire intact");
            interrupted.snapTo(start);
            for (int i = 0; i < 10; i++) {
                interrupted.tickCount++;
                interrupted.aiStep();
            }
            h.assertTrue(interrupted.heat(1) == 1, "caught the updraft");
            nether.setBlock(fire, saved.get(fire), flags);
            for (int i = 0; i < 10; i++) {
                interrupted.tickCount++;
                interrupted.aiStep();
            }
            h.assertTrue(interrupted.heat(1) == 0, "extinguishing the flame interrupts the rise");
        } finally {
            visitor.discard();
            blocked.discard();
            interrupted.discard();
            nether.setBlock(roof, saved.get(roof), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            nether.setBlock(fire, saved.get(fire), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            nether.setBlock(fire.below(), saved.get(fire.below()), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
        }
        h.succeed();
    }

    @GameTest
    public void furnaceMawWalksToAFlushMagmaPatch(GameTestHelper h) {
        var nether = h.getLevel().getServer().getLevel(Level.NETHER);
        var floor = new BlockPos(40, 180, 40);
        var top = Vec3.atBottomCenterOf(floor.above());
        var type = OuterFaunaContent.Species.FURNACE_MAW.type();
        var visitor = type.create(nether, EntitySpawnReason.COMMAND);
        var blocked = type.create(nether, EntitySpawnReason.COMMAND);
        var saved = new HashMap<BlockPos, BlockState>();
        for (var p : BlockPos.betweenClosed(floor.offset(-1, 0, -3), floor.offset(1, 2, 1))) {
            var state = nether.getBlockState(p);
            h.assertTrue(state.isAir(), "empty high Nether test shelf");
            saved.put(p.immutable(), state);
        }
        try {
            for (var p : saved.keySet()) if (p.getY() == floor.getY())
                nether.setBlock(p, (p.equals(floor) ? Blocks.MAGMA_BLOCK : Blocks.NETHERRACK).defaultBlockState(),
                        Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            // Fits the .88 collision body, but not the open lid.
            var roof = floor.above(2);
            nether.setBlock(roof, Blocks.BLACKSTONE.defaultBlockState(), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            for (var mob : List.of(blocked, visitor)) {
                if (mob == visitor) nether.setBlock(roof, saved.get(roof), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
                mob.snapTo(top.add(0, 0, -2));
                mob.setOnGround(false);
                mob.setYRot(0);
                mob.getRandom().setSeed(42);
                mob.tickCount = 60;
                for (int t = 0; t < 55; t++) {
                    mob.tickCount++;
                    mob.aiStep();
                    if (mob.heat(1) > 0)
                        h.assertTrue(mob == visitor && mob.distanceToSqr(top) <= .16, "must first reach exposed magma");
                }
                h.assertTrue(mob.heat(1) == (mob == visitor ? 1 : 0), "only clear shelf permits basking");
                h.assertTrue(mob.getHealth() == mob.getMaxHealth(), "ordinary heat immunity");
            }
            h.assertTrue(nether.getBlockState(floor).is(Blocks.MAGMA_BLOCK), "magma intact");
            nether.setBlock(floor, Blocks.NETHERRACK.defaultBlockState(), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            for (int i = 0; i < 11; i++) {
                visitor.tickCount++;
                visitor.aiStep();
            }
            h.assertTrue(visitor.heat(1) == 0, "losing warmth releases the pose");
        } finally {
            blocked.discard();
            visitor.discard();
            saved.forEach((p, state) -> nether.setBlock(p, state, Block.UPDATE_SKIP_ALL_SIDEEFFECTS));
        }
        h.succeed();
    }

    @GameTest
    public void endFlyersRefuseSubmergedOffersAndSurfaceAfterFlooding(GameTestHelper h) {
        var end = h.getLevel().getServer().getLevel(Level.END);
        var at = new BlockPos(40, 222, 40);
        var base = Vec3.atBottomCenterOf(at);
        var lower = end.getBlockState(at);
        var upper = end.getBlockState(at.above());
        h.assertTrue(lower.isAir() && upper.isAir(), "unused high End test column");
        var keeper = (ServerPlayer) h.makeMockServerPlayer(GameType.SURVIVAL);
        keeper.setServerLevel(end);
        keeper.snapTo(base.add(0, 0, -.83), 0, 55);
        // LivingEntity.getViewVector(1) uses head yaw, which snapTo leaves unchanged.
        keeper.setYHeadRot(0);
        var aim = keeper.getEyePosition().add(keeper.getViewVector(1).scale(1.45));
        h.assertTrue(BlockPos.containing(aim).equals(at), "offer points into the lower cell");
        int flags = Block.UPDATE_SKIP_ALL_SIDEEFFECTS;
        end.players().add(keeper);
        try {
            for (var species : List.of(OuterFaunaContent.Species.VEILWING, OuterFaunaContent.Species.ASTRAL_BELL,
                    OuterFaunaContent.Species.STAR_WEAVER)) {
                keeper.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(WildlifeDiet.foods(species.path).getFirst()));
                var flyer = species.type().create(end, EntitySpawnReason.NATURAL);
                flyer.snapTo(base.add(0, 3, 0));
                for (int i = 0; i < 80; i++) {
                    flyer.tickCount++;
                    flyer.tick();
                }
                h.assertTrue(flyer.distanceToSqr(aim) < .04, species + " follows the dry offer");
                end.setBlock(at, Blocks.WATER.defaultBlockState(), flags);
                end.setBlock(at.above(), Blocks.WATER.defaultBlockState(), flags);
                var arriving = species.type().create(end, EntitySpawnReason.NATURAL);
                arriving.snapTo(base.add(0, 3, 0));
                boolean surfaced = false;
                int wetAfterExit = 0;
                for (int i = 0; i < 80; i++) {
                    flyer.tickCount++;
                    flyer.tick();
                    arriving.tickCount++;
                    arriving.tick();
                    if (i == 0) h.assertTrue(flyer.isInWater(), species + " flooded in place");
                    h.assertTrue(!arriving.isInWater(), species + " avoids diving after food");
                    h.assertTrue(flyer.getHealth() == flyer.getMaxHealth(), species + " stays healthy");
                    // A Weaver can descend beside the column once it reaches clear air.
                    if (!flyer.isInWater() && flyer.getY() > at.getY() + 1.85) surfaced = true;
                    if (surfaced && flyer.isInWater()) wetAfterExit++;
                }
                h.assertTrue(surfaced, species + " surfaces under its own power");
                // Allow one tick of bobbing at the waterline, as seen in Veilwings.
                h.assertTrue(wetAfterExit <= 1 && !flyer.isInWater(), species + " stays clear of the water");
                end.setBlock(at.above(), upper, flags);
                end.setBlock(at, lower, flags);
            }
        } finally {
            end.players().remove(keeper);
            end.setBlock(at.above(), upper, flags);
            end.setBlock(at, lower, flags);
        }
        h.succeed();
    }

    @GameTest
    public void starWeaverBowsOnlyAboveAnOpenChorusFlower(GameTestHelper h) {
        var end = h.getLevel().getServer().getLevel(Level.END);
        var tip = new BlockPos(40, 203, 40);
        var side = tip.east().above();
        var type = OuterFaunaContent.Species.STAR_WEAVER.type();
        var blocked = type.create(end, EntitySpawnReason.COMMAND);
        var hovering = type.create(end, EntitySpawnReason.COMMAND);
        var interrupted = type.create(end, EntitySpawnReason.COMMAND);
        var stranded = type.create(end, EntitySpawnReason.COMMAND);
        var start = Vec3.atCenterOf(tip.above()).add(-1, .5, 0);
        var ground = end.getBlockState(tip.below(2));
        var stem = end.getBlockState(tip.below());
        var air = end.getBlockState(tip);
        var wing = end.getBlockState(side);
        h.assertTrue(ground.isAir() && stem.isAir() && air.isAir() && wing.isAir(), "unused high End test column");
        var flower = Blocks.CHORUS_FLOWER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.ChorusFlowerBlock.AGE, 5);
        try {
            end.setBlock(tip.below(2), Blocks.END_STONE.defaultBlockState(), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            end.setBlock(tip.below(), Blocks.CHORUS_PLANT.defaultBlockState(), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            end.setBlock(tip, flower, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            end.setBlock(side, Blocks.END_STONE.defaultBlockState(), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            blocked.snapTo(start);
            for (int i = 0; i < 30; i++) {
                blocked.tickCount++;
                blocked.aiStep();
                h.assertTrue(blocked.charge(1) == 0, "the body fits but a wing would strike the wall");
            }
            end.setBlock(side, wing, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            // Start level with the stem, two blocks away, as on an island floor.
            hovering.snapTo(Vec3.atBottomCenterOf(tip.west(2).below()));
            int bow = 0;
            for (int i = 0; i < 120; i++) {
                hovering.tickCount++;
                hovering.aiStep();
                if (i == 20)
                    h.assertTrue(hovering.getY() > tip.getY() + 1 && hovering.charge(1) == 0, "climb clear before turning");
                if (hovering.charge(1) > 0) bow++;
                else if (bow > 0) {
                    h.assertTrue(hovering.getY() > tip.getY() + 1.5, "lift clear as the wings open");
                    break;
                }
                if (hovering.charge(1) == 1)
                    h.assertTrue(hovering.distanceToSqr(Vec3.atBottomCenterOf(tip.above())) < .05,
                            "bow at the crown, never en route");
            }
            h.assertTrue(bow == 51 && end.getBlockState(tip) == flower, "40 ticks plus fade, flower intact");
            interrupted.snapTo(start);
            for (int i = 0; i < 34; i++) {
                interrupted.tickCount++;
                interrupted.aiStep();
            }
            h.assertTrue(interrupted.charge(1) == 1, "second visitor reached the mature flower");
            end.setBlock(tip, air, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            for (int i = 0; i < 12; i++) {
                interrupted.tickCount++;
                interrupted.aiStep();
            }
            h.assertTrue(interrupted.charge(1) == 0, "a bare stalk releases the pose immediately into its fade");

            // After a tall plant is cut, the island can be well below the usual flight search.
            end.setBlock(tip.below(), stem, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            stranded.snapTo(Vec3.atCenterOf(tip.above(10)));
            for (int i = 0; i < 55; i++) {
                stranded.tickCount++;
                stranded.aiStep();
            }
            h.assertTrue(stranded.getY() < tip.getY() + 7 && stranded.charge(1) == 0,
                    "descend over exposed End Stone instead of hovering at a missing crown");
        } finally {
            blocked.discard();
            hovering.discard();
            interrupted.discard();
            stranded.discard();
            end.setBlock(side, wing, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            end.setBlock(tip, air, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            end.setBlock(tip.below(), stem, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            end.setBlock(tip.below(2), ground, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
        }
        h.succeed();
    }

    @GameTest
    public void veilwingSettlesOnlyOnOpenObsidian(GameTestHelper h) {
        var end = h.getLevel().getServer().getLevel(Level.END);
        var floor = new BlockPos(40, 184, 40);
        var tip = floor.east(2).above();
        var roof = floor.above(3);
        var type = OuterFaunaContent.Species.VEILWING.type();
        var ray = type.create(end, EntitySpawnReason.COMMAND);
        var blocked = type.create(end, EntitySpawnReason.COMMAND);
        var low = type.create(end, EntitySpawnReason.COMMAND);
        var departing = type.create(end, EntitySpawnReason.COMMAND);
        var start = Vec3.atBottomCenterOf(floor.above()).add(0, 1, 0);
        var floorState = end.getBlockState(floor);
        var tipState = end.getBlockState(tip);
        var roofState = end.getBlockState(roof);
        h.assertTrue(end.isEmptyBlock(floor) && end.isEmptyBlock(tip) && end.isEmptyBlock(roof), "empty high test platform");
        try {
            end.setBlock(floor, Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            end.setBlock(tip, Blocks.END_STONE.defaultBlockState(), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            blocked.snapTo(start);
            for (int i = 0; i < 40; i++) {
                blocked.tickCount++;
                blocked.aiStep();
                h.assertTrue(blocked.charge(1) == 0, "no folding into a wing obstruction");
            }
            end.setBlock(tip, tipState, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            end.setBlock(roof, Blocks.END_STONE.defaultBlockState(), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            low.snapTo(start.add(0, -.8, 0));
            for (int i = 0; i < 24; i++) {
                low.tickCount++;
                low.aiStep();
                h.assertTrue(low.charge(1) == 0, "no roost beneath a two-high ceiling that clips the hoop");
            }
            end.setBlock(roof, roofState, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            departing.snapTo(start);
            int resting = 0;
            for (int i = 0; i < 100; i++) {
                departing.tickCount++;
                departing.aiStep();
                if (departing.charge(1) == 0) {
                    if (resting > 0) break;
                } else {
                    resting++;
                }
            }
            var rise = departing.position().subtract(start);
            h.assertTrue(resting == 71 && rise.y >= 0 && rise.y < .5 && rise.horizontalDistanceSqr() < .01,
                    "60 ticks plus the 11 fading frames lift clear before steering");
            ray.snapTo(start);
            for (int i = 0; i < 40; i++) {
                ray.tickCount++;
                ray.aiStep();
            }
            h.assertTrue(ray.charge(1) == 1 && ray.distanceToSqr(start.add(0,-.875,0)) < .02,
                    "the mantle opens only after descending onto the obsidian");
            h.assertTrue(end.getBlockState(floor).is(Blocks.OBSIDIAN), "stone intact");
            end.setBlock(floor, floorState, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            for (int i = 0; i < 12; i++) {
                ray.tickCount++;
                ray.aiStep();
            }
            h.assertTrue(ray.charge(1) == 0, "losing support releases the wings");
        } finally {
            departing.discard();
            low.discard();
            end.setBlock(roof, roofState, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            ray.discard();
            blocked.discard();
            end.setBlock(floor, floorState, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            end.setBlock(tip, tipState, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
        }
        h.succeed();
    }

    @GameTest
    public void oracleOpensTowardTheFirstVisibleLandingAndLosesItBehindStone(GameTestHelper h) {
        var end = h.getLevel().getServer().getLevel(Level.END);
        var feet = new BlockPos(55, 211, 55);
        var wall = feet.east(3);
        var landing = Vec3.atBottomCenterOf(feet.east(6));
        var oracle = OuterFaunaContent.Species.CHORUS_ORACLE.type().create(end, EntitySpawnReason.NATURAL);
        var floor = end.getBlockState(feet.below());
        var air = end.getBlockState(wall);
        h.assertTrue(floor.isAir() && air.isAir(), "unused high End lane");
        int flags = Block.UPDATE_SKIP_ALL_SIDEEFFECTS;
        try {
            end.setBlock(feet.below(), Blocks.END_STONE.defaultBlockState(), flags);
            end.setBlock(wall, Blocks.END_STONE.defaultBlockState(), flags);
            oracle.snapTo(Vec3.atBottomCenterOf(feet), 0, 0);
            oracle.setOnGround(true);
            oracle.setDeltaMovement(0, -.0784, 0);
            oracle.noticeChorusLanding(landing.add(0, 0, .75));
            end.setBlock(wall, air, flags);
            oracle.noticeChorusLanding(landing);
            oracle.noticeChorusLanding(Vec3.atBottomCenterOf(feet.west(6)));
            for (int t = 1; t <= 20; t++) {
                oracle.tickCount++;
                oracle.aiStep();
                if (t <= 6) h.assertTrue(oracle.charge(1) == 0, "turn before opening");
            }
            h.assertTrue(oracle.charge(1) == 1 && Math.abs(net.minecraft.util.Mth.wrapDegrees(oracle.yHeadRot + 90)) < 1
                    && oracle.blockPosition().equals(feet), "open toward the first visible landing without walking");
            end.setBlock(wall, Blocks.END_STONE.defaultBlockState(), flags);
            for (int t = 0; t < 14; t++) {
                oracle.tickCount++;
                oracle.aiStep();
            }
            h.assertTrue(oracle.charge(1) == 0, "a new wall ends the gesture");
        } finally {
            end.setBlock(wall, air, flags);
            end.setBlock(feet.below(), floor, flags);
        }
        h.succeed();
    }

    @GameTest
    public void quartzOreRaisesTheAmberSpireWithoutChangingItsCoat(GameTestHelper h) {
        var nether = h.getLevel().getServer().getLevel(Level.NETHER);
        var floor = new BlockPos(48, 197, 48);
        var saved = nether.getBlockState(floor);
        int flags = Block.UPDATE_SKIP_ALL_SIDEEFFECTS;
        var mimic = OuterFaunaContent.Species.GEODE_MIMIC.type().create(nether, EntitySpawnReason.NATURAL);
        mimic.setUUID(new java.util.UUID(0, 87)); // Ordinary pale slot on the original UUID roll.
        try {
            for (var block : List.of(Blocks.NETHERRACK, Blocks.NETHER_QUARTZ_ORE, Blocks.NETHERRACK)) {
                nether.setBlock(floor, block.defaultBlockState(), flags);
                // Hold the position constant so only the block underfoot changes.
                for (int tick = 0; tick < 30; tick++) {
                    mimic.snapTo(Vec3.atBottomCenterOf(floor.above()));
                    mimic.setDeltaMovement(Vec3.ZERO);
                    mimic.tickCount++;
                    mimic.aiStep();
                }
                boolean open = block == Blocks.NETHER_QUARTZ_ORE;
                h.assertTrue(mimic.charge(1) == (open ? 1 : 0), "crystal display follows quartz ore");
                h.assertTrue("pale".equals(WildlifeJournal.form("geode_mimic", mimic))
                        && !RareCoat.present(mimic), "display does not change Amber vein");
            }
        } finally {
            nether.setBlock(floor, saved, flags);
            mimic.discard();
        }
        h.succeed();
    }

    @GameTest
    public void geodeMimicFoldsForPickaxesButTrustsQuartz(GameTestHelper helper) {
        var world=helper.getLevel();
        var nether=world.getServer().getLevel(Level.NETHER);
        var end=world.getServer().getLevel(Level.END);
        var player=helper.makeMockServerPlayer(GameType.SURVIVAL);
        var type=OuterFaunaContent.Species.GEODE_MIMIC.type();
        var mimic=type.create(nether,EntitySpawnReason.COMMAND);
        var pick=new ItemStack(Items.IRON_PICKAXE);
        var quartz=new ItemStack(Items.QUARTZ,3);
        player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND,pick);
        helper.assertTrue(mimic.reactsToVisiblePlayer(player),"stowed pick should not scare it");
        player.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.AMETHYST_SHARD));
        player.setItemInHand(InteractionHand.MAIN_HAND,pick);
        helper.assertFalse(mimic.reactsToVisiblePlayer(player),"a different crystal cannot reassure it");
        for(var other:java.util.List.of(world,end))
            helper.assertTrue(type.create(other,EntitySpawnReason.COMMAND).reactsToVisiblePlayer(player),
                    "mining response outside the Nether");
        helper.assertTrue(OuterFaunaContent.Species.FURNACE_MAW.type().create(nether,EntitySpawnReason.COMMAND)
                .reactsToVisiblePlayer(player),"another resident still opens on approach");
        player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        helper.assertTrue(mimic.reactsToVisiblePlayer(player),"putting away the pick releases concealment");
        player.setItemInHand(InteractionHand.MAIN_HAND,pick);
        helper.assertFalse(mimic.reactsToVisiblePlayer(player),"the same pick can conceal it again");
        player.setItemInHand(InteractionHand.OFF_HAND,quartz);
        helper.assertTrue(mimic.reactsToVisiblePlayer(player),"offhand quartz reopens the shards");
        helper.assertTrue(quartz.getCount()==3&&pick.getDamageValue()==0,"display only");
        player.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.NETHERITE_PICKAXE));
        helper.assertFalse(mimic.reactsToVisiblePlayer(player),"removing quartz should close it again");
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_AXE));
        helper.assertTrue(mimic.reactsToVisiblePlayer(player),"an axe is not a mining pick");
        helper.succeed();
    }

    @GameTest
    public void endWalkersNeedAWayOffTheirSpawnColumn(GameTestHelper helper) {
        var end = helper.getLevel().getServer().getLevel(Level.END);
        var registries = end.registryAccess();
        var generator = new NoiseBasedChunkGenerator(TheEndBiomeSource.create(registries.lookupOrThrow(Registries.BIOME)),
                registries.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.END));
        var random = RandomState.createForGenerator(registries.lookupOrThrow(Registries.NOISE), 42L, generator, end);
        var biomes = generator.getBiomeSource().createResolver(random.createClimateSampler(SamplerContext.EMPTY_UNCACHED));
        // Read seed 42 directly, independent of the test world's seed. Solid End noise is End stone.
        var columns = new HashMap<BlockPos, NoiseColumn>();
        var step = new BlockPos(88, 22, 14);
        var ledge = new BlockPos(97, 45, 10);
        var hollow = new BlockPos(2192, 46, 144);
        var view = (ServerLevelAccessor) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getLevel" -> end;
                    case "getWorldBorder" -> end.getWorldBorder();
                    case "hasChunkAt" -> true;
                    case "getBiome" -> {
                        var at = (BlockPos) args[0];
                        yield biomes.getNoiseBiome(at.getX() >> 2, at.getY() >> 2, at.getZ() >> 2);
                    }
                    case "getBlockState" -> {
                        var at = (BlockPos) args[0];
                        var column = columns.computeIfAbsent(new BlockPos(at.getX(), 0, at.getZ()),
                                key -> generator.getBaseColumn(key.getX(), key.getZ(), end, random));
                        yield (column.isSolid(at.getY()) ? Blocks.END_STONE : Blocks.AIR).defaultBlockState();
                    }
                    default -> throw new AssertionError("unexpected terrain read " + method.getName());
                });
        // On the ledge east is void, north drops nine blocks, west and south are walls.
        helper.assertTrue(view.getBlockState(ledge.below()).is(Blocks.END_STONE)
                && view.getBlockState(ledge.north().below(10)).is(Blocks.END_STONE)
                && view.getBlockState(ledge.east().below()).isAir(), "ledge geometry changed");
        for (var at : java.util.List.of(ledge, hollow, step)) {
            for (var species : OuterFaunaContent.Species.values()) {
                if (species.nether) continue;
                var type = species.type();
                var name = species.path + " at " + at;
                helper.assertTrue(SpawnPlacements.isSpawnPositionOk(type, view, at)
                        && SpawnPlacements.checkSpawnRules(type, view, EntitySpawnReason.NATURAL, at, end.getRandom()),
                        "expected natural End stone and headroom for " + name);
                var mob = type.create(end, EntitySpawnReason.NATURAL);
                mob.snapTo(at, 0, 0);
                boolean allowed = species.flying || at.equals(step);
                helper.assertTrue(mob.checkSpawnRules(view, EntitySpawnReason.NATURAL) == allowed,
                        "island escape rule for " + name);
                helper.assertTrue(mob.checkSpawnRules(view, EntitySpawnReason.CHUNK_GENERATION) == allowed,
                        "initial spawn escape rule for " + name);
                helper.assertTrue(mob.checkSpawnRules(view, EntitySpawnReason.COMMAND), "command blocked for " + name);
                helper.assertTrue(mob.checkSpawnRules(view, EntitySpawnReason.SPAWN_ITEM_USE), "egg blocked for " + name);
            }
        }
        helper.succeed();
    }

    @GameTest(maxTicks=240)
    public void outerResidentsSpawnInLiveDimensions(GameTestHelper helper) {
        hold(helper,helper.getLevel().getServer().getLevel(Level.NETHER));
    }

    private static void hold(GameTestHelper helper,ServerLevel level) {
        var at=new BlockPos(40,Math.min(144,level.getMaxY()-3),40);
        boolean added=level.setChunkForced(2,2,true);
        // GameTest ticks run uncapped. Vanilla promotes this ticket to entity ticking
        // only after the radius-two FULL neighborhood finishes loading.
        try {
            ChunkPos.rangeClosed(ChunkPos.containing(at), 2).forEach(p -> level.getChunk(p.x(), p.z()));
        } catch (RuntimeException | Error failure) {
            if (added) level.setChunkForced(2,2,false);
            throw failure;
        }
        awaitChunk(helper,level,at,added,90);
    }

    private static void awaitChunk(GameTestHelper helper,ServerLevel level,BlockPos at,boolean added,int left) {
        if(left>0&&!level.isPositionEntityTicking(at)) {
            helper.runAfterDelay(1,()->awaitChunk(helper,level,at,added,left-1));
            return;
        }
        try {
            helper.assertTrue(level.isPositionEntityTicking(at),"chunk never ticked in "+level.dimension());
            probe(helper,level,at);
            if (level.dimension() == Level.NETHER) checkCrowdedThermal(helper, level);
        } finally {
            if(added)level.setChunkForced(2,2,false);
        }
        if(level.dimension()==Level.NETHER)hold(helper,level.getServer().getLevel(Level.END));
        else helper.succeed();
    }

    @GameTest
    public void caveCricketCanCheckForMushrooms(GameTestHelper helper) {
        var level=helper.getLevel();
        var player=(ServerPlayer)helper.makeMockServerPlayer(GameType.SURVIVAL);
        var cricket=helper.spawn(CaveCricketContent.TYPE,new BlockPos(1,2,2));
        try {
            player.snapTo(helper.absolutePos(new BlockPos(4,2,2)),0,0);
            level.players().add(player);
            var goal=cricket.getGoalSelector().getAvailableGoals().stream().map(w->w.getGoal())
                    .filter(net.minecraft.world.entity.ai.goal.TemptGoal.class::isInstance).findFirst().orElseThrow();
            helper.assertFalse(goal.canUse(),"empty hands do not attract a cricket");
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                    net.minecraft.world.item.Items.BROWN_MUSHROOM.getDefaultInstance());
            helper.assertTrue(goal.canUse(),"a nearby brown mushroom attracts the cricket");
        } finally {
            level.players().remove(player);
            cricket.discard();
        }
        helper.succeed();
    }

    // Run inside the existing ticket so that the other visitor is visible to entity queries.
    private static void checkCrowdedThermal(GameTestHelper h, ServerLevel nether) {
        var fire = new BlockPos(40, 197, 40);
        var old = nether.getBlockState(fire);
        var floor = nether.getBlockState(fire.below());
        h.assertTrue(old.isAir() && floor.isAir(), "empty thermal test site");
        var type = OuterFaunaContent.Species.PYRE_WISP.type();
        var peer = type.create(nether, EntitySpawnReason.NATURAL);
        var passing = type.create(nether, EntitySpawnReason.NATURAL);
        var alone = type.create(nether, EntitySpawnReason.NATURAL);
        var start = Vec3.atBottomCenterOf(fire.above()).add(.43, .16, 0);
        int flags = Block.UPDATE_SKIP_ALL_SIDEEFFECTS;
        try {
            nether.setBlock(fire.below(), Blocks.NETHERRACK.defaultBlockState(), flags);
            nether.setBlock(fire, Blocks.FIRE.defaultBlockState(), flags);
            peer.snapTo(start.add(-.86, 0, 0));
            passing.snapTo(start);
            h.assertTrue(!peer.getBoundingBox().intersects(passing.getBoundingBox()), "separate visitors");
            h.assertTrue(nether.addFreshEntity(peer), "second visitor loaded");
            passing.tickCount++;
            passing.aiStep();
            h.assertTrue(passing.heat(1) == 0, "do not draw both visitors into the same column");
            peer.discard();
            alone.snapTo(start);
            alone.tickCount++;
            alone.aiStep();
            h.assertTrue(alone.heat(1) > 0, "same crossing catches the empty column");
        } finally {
            if (!peer.isRemoved()) peer.discard();
            passing.discard();
            alone.discard();
            nether.setBlock(fire, old, flags);
            nether.setBlock(fire.below(), floor, flags);
        }
    }

    private static int ambientCount(ServerLevel level,BlockPos at) {
        var chunks=level.getChunkSource();
        var state=NaturalSpawner.createState(17*17,level,(key,accept)->{
            if(key==ChunkPos.pack(at))accept.accept(level.getChunk(2,2));
        },new LocalMobCapCalculator(chunks.chunkMap));
        return state.getMobCategoryCounts().getInt(MobCategory.AMBIENT);
    }

    private static void probe(GameTestHelper helper,ServerLevel level,BlockPos at) {
        boolean nether=level.dimension()==Level.NETHER;
        var floor=(nether?Blocks.NETHERRACK:Blocks.END_STONE).defaultBlockState();
        var original=new LinkedHashMap<BlockPos,BlockState>();
        var bounds=new AABB(at).inflate(6,0,6);
        var player=(ServerPlayer)helper.makeMockServerPlayer(GameType.SURVIVAL);
        // A distance witness only. Connecting a client would request a full player view of terrain.
        player.setServerLevel(level);
        player.snapTo(at.offset(120,0,0),0,0);
        var seen=EnumSet.noneOf(OuterFaunaContent.Species.class);
        helper.assertTrue(level.getEntitiesOfClass(OuterFauna.class,bounds).isEmpty(),"occupied test platform");
        try {
            // Vanilla offsets each first candidate by up to five blocks. These packs are all singles.
            for(var cell:BlockPos.betweenClosed(at.offset(-5,-1,-5),at.offset(5,1,5))) {
                var pos=cell.immutable();
                var state=pos.getY()<at.getY()?floor:Blocks.AIR.defaultBlockState();
                var before=level.getBlockState(pos);
                if(before==state)continue;
                original.put(pos,before);
                level.setBlock(pos,state,Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
            }
            var rows=level.getChunkSource().getGenerator().getMobsAt(level,level.structureManager(),MobCategory.AMBIENT,at);
            var biome=level.getBiome(at).unwrapKey().orElseThrow().identifier();
            for(var species:OuterFaunaContent.Species.values())
                helper.assertTrue(VanillaWildlife.contains(rows,species.type())==(species.nether==nether),
                        "live ambient list in "+biome+" for "+species.path);

            int baseline=ambientCount(level,at);
            level.players().add(player);
            // Check the full roster above deterministically. Report which animals the live random
            // rolls actually chose, without requiring any particular distribution or order.
            for(int i=0;i<48&&seen.size()<5;i++) {
                NaturalSpawner.spawnCategoryForPosition(MobCategory.AMBIENT,level,at);
                var live=level.getEntitiesOfClass(OuterFauna.class,bounds);
                if(live.isEmpty())continue;
                if(seen.isEmpty())helper.assertTrue(ambientCount(level,at)==baseline+live.size(),
                        "ambient recount missed natural residents in "+biome);
                for(var mob:live) {
                    helper.assertTrue(mob.species.nether==nether&&mob.isAlive()
                            &&level.getBlockState(mob.blockPosition().below())==floor,"bad natural placement "+mob.species);
                    seen.add(mob.species);
                    mob.discard();
                }
            }
            helper.assertTrue(!seen.isEmpty(),"no natural ambient spawns in "+biome);
            System.out.println("Live natural spawns in "+biome+" "+seen);
        } finally {
            level.players().remove(player);
            for(var mob:level.getEntitiesOfClass(OuterFauna.class,bounds))mob.discard();
            original.forEach((pos,state)->level.setBlock(pos,state,Block.UPDATE_SKIP_ALL_SIDEEFFECTS));
        }
    }
}
