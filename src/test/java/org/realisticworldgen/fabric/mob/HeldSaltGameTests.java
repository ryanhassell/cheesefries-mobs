package org.realisticworldgen.fabric.mob;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.HerdContent;
import org.realisticworldgen.fabric.fauna.Bison;
import org.realisticworldgen.fabric.fauna.BisonContent;
import org.realisticworldgen.fabric.fauna.MooseContent;
import org.realisticworldgen.fabric.fauna.MooseGuardGoal;
import org.realisticworldgen.fabric.fauna.WildBoarContent;
import org.realisticworldgen.fabric.fauna.WildBoarGuardGoal;
import org.realisticworldgen.fabric.fauna.RedDeerContent;
import org.realisticworldgen.fabric.fauna.VicunaContent;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

public class HeldSaltGameTests {
    private static HeldSaltGoal goal(Animal animal) {
        return animal.getGoalSelector().getAvailableGoals().stream().map(w->w.getGoal())
                .filter(HeldSaltGoal.class::isInstance).map(HeldSaltGoal.class::cast).findFirst().orElse(null);
    }

    @GameTest public void bighornRechecksSaltBeforeWorkingTheFace(GameTestHelper h) {
        checkLedge(h.getLevel(),h.absolutePos(new BlockPos(2,2,2)));
        h.succeed();
    }

    // Keep the clock and exposed set local. Exercise the real band reservation, arrival,
    // interruption and release without requiring a Worldgen block or changing daylight.
    static void checkLedge(net.minecraft.server.level.ServerLevel level,BlockPos face) {
        var ram=org.realisticworldgen.fabric.fauna.BighornContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        var top=Vec3.atBottomCenterOf(face.above());
        var faces=List.of(face,face.east(3),face.east(4),face.south(3),face.south(4),face.east(3).south(3));
        var visible=new HashSet<>(faces);
        var claims=Spots.Claims.of(level);
        for(int trial=0;trial<3;trial++) {
            visible.addAll(faces);
            ram.snapTo(top.add(0,1,.2));
            ram.setOnGround(true);
            var goal=new LickGoal(ram,1,34,30,6,active->{},true) {
                @Override MineralLicks.Site findShelf() {return new MineralLicks.Site(faces,false);}
                @Override boolean exposed(BlockPos p) {return visible.contains(p);}
            };
            try {
                if(!goal.visitShelf(100)||!face.equals(goal.lick()))throw new AssertionError("no reservation");
                goal.start();
                goal.tick();
                if(goal.atLick()||!goal.canContinueToUse())throw new AssertionError("did not finish the step");
                ram.snapTo(top);
                ram.setOnGround(true);
                // Running-only ticks do not ask canContinueToUse again before tick.
                if(trial==0)visible.remove(face);
                if(trial==1)visible.remove(face.east(3));
                goal.tick();
                if(trial==2) {
                    if(!goal.atLick())throw new AssertionError("six faces must work");
                    visible.remove(face);
                    goal.tick();
                }
                if(goal.atLick()||goal.lick()!=null||claims.held(face,LooseSpots.LICK,level.getGameTime()))
                    throw new AssertionError("stale cue or claim in case "+trial);
            } finally {goal.stop();}
        }
    }


    @GameTest public void sameSideArrivalsReserveSeparateLoadedCells(GameTestHelper h) {
        var claims=new Spots.Claims();
        var centre=new BlockPos(15,64,15);
        var from=centre.west(9);
        Function<Set<BlockPos>,BlockPos> nearest=sites->sites.stream()
                .min(Comparator.comparingDouble(from::distSqr)).orElseThrow();
        var cells=new HashSet<BlockPos>();
        for(int i=0;i<8;i++) {
            var id=new UUID(1,i);
            var at=HeldSaltGoal.reserve(claims,id,centre,10,p->true,nearest);
            h.assertTrue(at!=null&&cells.add(at)&&at.distSqr(centre)>=8,"distinct standoff "+i);
            h.assertTrue(at.equals(HeldSaltGoal.reserve(claims,id,centre,20,p->true,nearest)),"stable claim");
        }
        var last=new UUID(2,0);
        h.assertTrue(HeldSaltGoal.reserve(claims,last,centre,20,p->true,nearest)==null,"full ring");
        claims.releaseAll(new UUID(1,0));
        h.assertTrue(HeldSaltGoal.reserve(claims,last,centre,21,p->false,nearest)==null,"unloaded");
        h.assertTrue(centre.west(3).equals(HeldSaltGoal.reserve(claims,last,centre,21,p->true,nearest)),"slot reused");
        for(int dy:new int[]{-1,1}) {
            var slope=centre.offset(-2,dy,2);
            var at=HeldSaltGoal.reserve(new Spots.Claims(),last,centre,22,slope::equals,nearest);
            h.assertTrue(slope.equals(at),"skip blocked nearest and stand one step up or down");
        }
        h.succeed();
    }

    @GameTest public void onlyTheCalmHolderCanLeadAdults(GameTestHelper h) {
        var level=h.getLevel();
        var deer=RedDeerContent.RED_DEER.create(level,EntitySpawnReason.COMMAND);
        var vicuna=VicunaContent.VICUNA.create(level,EntitySpawnReason.COMMAND);
        var reindeer=HerdContent.REINDEER.create(level,EntitySpawnReason.COMMAND);
        var salt=BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("realistic_worldgen","salt"));
        boolean present=salt!=null&&salt!=Items.AIR;
        boolean paired=net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("cheesefries_worldgen");
        h.assertTrue(!paired||present,"paired Worldgen must register the salt item");
        var start=new BlockPos(1,3,3);
        for(int i=0;i<=5;i++) h.setBlock(start.east(i).below(),Blocks.GRASS_BLOCK);
        for(Animal adult:List.of(deer,vicuna,reindeer)) {
            adult.snapTo(Vec3.atBottomCenterOf(h.absolutePos(start)));
            adult.setOnGround(true);
            h.assertTrue((goal(adult)!=null)==present,"goal follows registry availability");
        }
        // In-level GameTest mocks always report Creative. Use two independent Survival connections.
        try(var left=new Visitor(h,"SaltLeft");var right=new Visitor(h,"SaltRight")) {
            var first=left.player;
            var second=right.player;
            h.assertTrue(first.gameMode()==GameType.SURVIVAL&&second.gameMode()==GameType.SURVIVAL,
                    "both handlers are in Survival");
            first.snapTo(Vec3.atBottomCenterOf(h.absolutePos(start.east(5))));
            first.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.SUGAR));
            h.assertTrue(deer.mind().threatening(deer,first)&&vicuna.mind().threatening(vicuna,first)
                    &&!HeldSaltGoal.offered(reindeer,first),"ordinary Survival threat");
            if(!present) {
                first.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
                h.assertFalse(HeldSaltGoal.offered(deer,first),"empty hands are never salt");
                h.succeed();
                return;
            }
            second.snapTo(Vec3.atBottomCenterOf(h.absolutePos(start.offset(5,0,3))));
            var stack=new ItemStack(salt,3);
            h.assertTrue(!deer.isFood(stack)&&!vicuna.isFood(stack)&&!reindeer.isFood(stack),"salt is not breeding food");
            first.setItemInHand(InteractionHand.OFF_HAND,stack);
            h.assertTrue(!deer.mind().threatening(deer,first)&&!vicuna.mind().threatening(vicuna,first)
                    &&deer.mind().threatening(deer,second),"only the handler is exempt");
            second.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(salt));
            var walk=goal(deer);
            h.assertTrue(walk.canUse(),"offhand offer");
            // The nearest west slot is loaded but unsafe. Leave a dry way around it to the diagonal.
            for(int x=0;x<=3;x++) for(int z=1;z<=2;z++)
                h.setBlock(start.offset(x,-1,z),Blocks.GRASS_BLOCK);
            var pit=start.east(2);
            h.setBlock(pit,Blocks.LAVA);
            try {
                walk.start();
                walk.tick();
                h.assertTrue(walk.canContinueToUse()&&!deer.getNavigation().isDone(),"approach starts");
                var route=deer.getNavigation().getPath();
                h.assertTrue(route!=null&&route.canReach()&&h.absolutePos(start.offset(3,0,2)).equals(route.getTarget()),
                        "skip loaded lava and reach the dry diagonal");
            } finally {h.setBlock(pit,Blocks.AIR);}
            second.snapTo(Vec3.atBottomCenterOf(h.absolutePos(start.south(2))));
            h.assertTrue(walk.canContinueToUse(),"a closer handler does not interrupt");
            first.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            walk.tick();
            h.assertTrue(!walk.canContinueToUse()&&deer.getNavigation().isDone(),"switch releases the original path");
            h.assertTrue(stack.getCount()==3&&!deer.isInLove(),"no feeding");
            first.setItemInHand(InteractionHand.OFF_HAND,stack);
            var snow=goal(reindeer);
            h.assertTrue(snow.canUse(),"main hand");
            snow.start();
            second.setSprinting(true);
            h.assertTrue(!snow.canContinueToUse()&&vicuna.mind().threatening(vicuna,second),"sprinting");
            snow.stop();
            second.setSprinting(false);
            second.setShiftKeyDown(true);
            second.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.SHEARS));
            h.assertTrue(vicuna.mind().threatening(vicuna,second),"preserve the shearing cue");
            deer.mind().faces.grudge(second.getUUID(),level.getGameTime()+200);
            h.assertTrue(deer.mind().threatening(deer,second),"an attacker cannot buy trust");
            second.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            second.setShiftKeyDown(false);
            var young=RedDeerContent.RED_DEER.create(level,EntitySpawnReason.COMMAND);
            young.snapTo(deer.position());
            young.setBaby(true);
            h.assertFalse(goal(young).canUse(),"calf stays with its mother");
            var alarmed=HerdContent.REINDEER.create(level,EntitySpawnReason.COMMAND);
            alarmed.snapTo(deer.position());
            alarmed.setAlarm(true);
            h.assertFalse(goal(alarmed).canUse(),"alarm takes priority");
        }
        h.succeed();
    }

    @GameTest public void neighboringSaltHandlersCannotShareHoofSpace(GameTestHelper h) {
        // Two handlers walking abreast. Each animal approaches its own handler from the west.
        var a=new BlockPos(22,64,15);
        var b=a.south();
        var west=a.west(7);
        var next=b.west(7);
        var cow=MooseContent.MOOSE.create(h.getLevel(),EntitySpawnReason.COMMAND);
        var bull=BisonContent.BISON.create(h.getLevel(),EntitySpawnReason.COMMAND);
        bull.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE).setBaseValue(Bison.BULL_SCALE);
        var left=cow.getBoundingBox().move(Vec3.atBottomCenterOf(west).add(.5,0,.5).subtract(cow.position()));
        var right=bull.getBoundingBox().move(Vec3.atBottomCenterOf(next).add(.5,0,.5).subtract(bull.position()));
        h.assertTrue(left.intersects(right),"adjacent anchors overlap at adult size");

        var claims=new Spots.Claims();
        var first=cow.getUUID();
        var second=bull.getUUID();
        var inner=new UUID(9,3);
        Function<Set<BlockPos>,BlockPos> pick=sites->sites.iterator().next();
        h.assertTrue(west.equals(HeldSaltGoal.reserve(claims,first,a,10,west::equals,pick,true)),"first stand");
        h.assertTrue(HeldSaltGoal.reserve(claims,second,b,10,next::equals,pick,true)==null,
                "adjacent handlers share two hoof cells while both animals are en route");
        var edge=west.east().south();
        h.assertTrue(HeldSaltGoal.reserve(claims,inner,edge.east(3),10,edge::equals,pick)==null,
                "a small grazer cannot reserve the far hoof");
        var apart=b.offset(-5,0,4);
        h.assertTrue(apart.equals(HeldSaltGoal.reserve(claims,second,b,11,
                p->p.equals(next)||p.equals(apart),pick,true)),"offer an unoccupied alternative");
        h.assertTrue(next.equals(HeldSaltGoal.reserve(claims,first,b,12,next::equals,pick,true)),
                "the original owner may shift its own stand");
        claims.releaseAll(first);
        h.assertTrue(edge.equals(HeldSaltGoal.reserve(claims,inner,edge.east(3),13,edge::equals,pick)),
                "released ground is reusable");
        h.assertTrue(HeldSaltGoal.reserve(claims,first,a,13,west::equals,pick,true)==null,
                "check occupied small stands in the opposite order too");
        h.assertTrue(west.equals(HeldSaltGoal.reserve(claims,first,a,14+Spots.CLAIM_TTL,west::equals,pick,true)),
                "expiry restores the whole footprint");
        h.succeed();
    }

    @GameTest public void interruptedGroupingRespondsToAKnownWolfAfterAlarm(GameTestHelper h) {
        var level=h.getLevel();
        var adult=BisonContent.BISON.create(level,EntitySpawnReason.COMMAND);
        var calf=BisonContent.BISON.create(level,EntitySpawnReason.COMMAND);
        var wolf=net.minecraft.world.entity.EntityTypes.WOLF.create(level,EntitySpawnReason.COMMAND);
        adult.snapTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2,3,2))));
        calf.setBaby(true);
        calf.snapTo(adult.position().add(3,0,0));
        wolf.snapTo(adult.position().add(13,0,0));
        var goals=adult.getGoalSelector().getAvailableGoals();
        var ring=goals.stream().map(g->g.getGoal()).filter(HerdRingGoal.class::isInstance)
                .map(HerdRingGoal.class::cast).findFirst().orElseThrow();
        var wary=goals.stream().map(g->g.getGoal()).filter(WaryGoal.class::isInstance)
                .map(WaryGoal.class::cast).findFirst().orElseThrow();
        h.assertTrue(level.addFreshEntity(calf),"tracked calf");
        try {
            h.assertTrue(ring.canUse(),"grouping before interruption");
            ring.start();
            h.assertFalse(adult.displaying(),"no defense without a wolf");
            ring.stop();
            h.assertFalse(ring.canUse(),"ordinary interruption keeps the search delay");
            var mind=adult.mind();
            mind.told(wolf,wolf.position());
            h.assertTrue(wary.canUse(),"alarm has priority");
            // State after 12 quiet sense pulses with no fresh sighting. The warning lasts four more.
            mind.fear=.28F;
            h.assertFalse(wary.canUse(),"alarm subsided");
            h.assertTrue(adult.calm()&&mind.noticed(adult,Bison.FRIGHTENED,Bison::wolfAfraid)==wolf,
                    "the bison remembers a wolf despite the low fear");
            h.assertTrue(ring.canUse(),"do not spend the whole warning waiting for the old grouping timer");
            ring.start();
            h.assertTrue(adult.displaying(),"hold the defensive ring");
        } finally {
            ring.stop();
            adult.getNavigation().stop();
            calf.discard();
        }
        h.succeed();
    }

    @GameTest public void largeGrazersKeepClearOfBothRings(GameTestHelper h) {
        var claims=new Spots.Claims();
        var centre=new BlockPos(15,64,15);
        var from=centre.west(11);
        Function<Set<BlockPos>,BlockPos> nearest=sites->sites.stream()
                .min(Comparator.comparingDouble(from::distSqr)).orElseThrow();
        var points=new HashSet<Vec3>();
        for(boolean wide:new boolean[]{false,true}) {
            for(int i=0;i<8;i++) {
                var id=new UUID(wide?2:1,i);
                var at=HeldSaltGoal.reserve(claims,id,centre,10,p->true,nearest,wide);
                h.assertTrue(at!=null,"each animal has a place");
                var point=Vec3.atBottomCenterOf(at);
                if(wide) {
                    point=point.add(.5,0,.5);
                    for(var other:points) h.assertTrue(point.distanceToSqr(other)>=Bison.PERSONAL*Bison.PERSONAL,
                            "large bodies clear the inner herd and each other");
                    h.assertTrue(point.distanceToSqr(Vec3.atBottomCenterOf(centre))>=36,"wide standoff");
                }
                h.assertTrue(points.add(point),"separate centres");
            }
        }
        h.assertTrue(HeldSaltGoal.reserve(claims,new UUID(3,0),centre,20,p->true,nearest,true)==null,"no crowding");
        for(int dy:new int[]{-1,1}) {
            var ledge=centre.offset(-5,dy,-5);
            h.assertTrue(ledge.equals(HeldSaltGoal.reserve(new Spots.Claims(),new UUID(4,0),centre,10,
                    ledge::equals,nearest,true)),"wide positions still follow the slope");
        }
        h.succeed();
    }

    @GameTest public void saltCannotBreakAMooseGuardOrBisonRing(GameTestHelper h) {
        var level=h.getLevel();
        var cow=MooseContent.MOOSE.create(level,EntitySpawnReason.COMMAND);
        var bison=BisonContent.BISON.create(level,EntitySpawnReason.COMMAND);
        var salt=BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("realistic_worldgen","salt"));
        boolean present=salt!=null&&salt!=Items.AIR;
        var handler=new BlockPos(6,3,6);
        var corner=handler.offset(-5,0,-5);
        var anchor=h.absolutePos(corner);
        for(int x=0;x<2;x++) for(int z=0;z<2;z++) h.setBlock(corner.offset(x,-1,z),Blocks.GRASS_BLOCK);
        h.setBlock(handler.below(),Blocks.GRASS_BLOCK);
        bison.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE).setBaseValue(Bison.BULL_SCALE);
        try(var visitor=new Visitor(h,"SaltRange")) {
            var player=visitor.player;
            player.snapTo(Vec3.atBottomCenterOf(h.absolutePos(handler)));
            for(Animal animal:List.of(cow,bison)) {
                animal.snapTo(Vec3.atBottomCenterOf(anchor).add(.5,0,.5));
                animal.setOnGround(true);
                h.assertTrue((goal(animal)!=null)==present,"optional registry lookup");
                h.assertTrue(Mind.of(animal).threatening(animal,player),"ordinary visitor stays a threat");
            }
            if(!present) {
                h.assertFalse(HeldSaltGoal.offered(cow,player)||HeldSaltGoal.offered(bison,player),"no Wildlife substitute");
                h.succeed();
                return;
            }
            var stack=new ItemStack(salt,2);
            player.setItemInHand(InteractionHand.MAIN_HAND,stack);
            for(Animal animal:List.of(cow,bison)) {
                var lead=goal(animal);
                h.assertFalse(Mind.of(animal).threatening(animal,player),"calm handler");
                h.assertTrue(lead.safe(anchor),"flat two by two");
                var edge=corner.offset(1,-1,1);
                try {
                    h.setBlock(edge,Blocks.LAVA);
                    h.assertFalse(lead.safe(anchor),"lava below the far hoof");
                    h.setBlock(edge,Blocks.AIR);
                    h.assertFalse(lead.safe(anchor),"missing corner support");
                } finally {h.setBlock(edge,Blocks.GRASS_BLOCK);}
                h.assertTrue(lead.canUse(),"calm adult accepts salt");
                lead.start();
                lead.tick();
                h.assertTrue(lead.canContinueToUse()&&animal.getNavigation().isDone(),"already at the wide diagonal");
                if(animal==cow) {
                    var tell=new Tell(Tell.STANDARD);
                    tell.begin();
                    cow.setTell(tell);
                    h.assertFalse(lead.canContinueToUse(),"warning interrupts");
                    cow.setTell(null);
                    cow.setCharging(true);
                    h.assertFalse(lead.canContinueToUse(),"charge interrupts");
                    cow.setCharging(false);
                } else {
                    bison.setDisplaying(true);
                    h.assertFalse(lead.canContinueToUse(),"defensive ring interrupts");
                    bison.setDisplaying(false);
                    h.assertTrue(lead.canContinueToUse(),"calm between checks");
                    var wolf=net.minecraft.world.entity.EntityTypes.WOLF.create(level,EntitySpawnReason.COMMAND);
                    wolf.snapTo(bison.position().add(4,0,0));
                    bison.mind().told(wolf,wolf.position());
                    h.assertTrue(MobBehaviour.feared(bison,Bison.FRIGHTENED,Bison::wolfAfraid)==wolf
                            &&!lead.canContinueToUse(),"yield to a known wolf before the ring is visible");
                }
                lead.stop();
                h.assertFalse(animal.isFood(stack)||animal.isInLove(),"salt does not breed either species");
            }
            var calf=MooseContent.MOOSE.create(level,EntitySpawnReason.COMMAND);
            calf.setBaby(true);
            calf.snapTo(player.position().add(-1,0,0));
            h.assertTrue(level.addFreshEntity(calf),"calf beside the handler");
            try {
                h.assertTrue(cow.guards()&&cow.mind().threatening(cow,player),"salt cannot lure a guarding cow");
                h.assertFalse(goal(calf).canUse(),"moose calf stays out");
            } finally {calf.discard();}
            var young=BisonContent.BISON.create(level,EntitySpawnReason.COMMAND);
            young.snapTo(bison.position());
            young.setBaby(true);
            h.assertFalse(goal(young).canUse(),"bison calf stays out");
            h.assertTrue(stack.getCount()==2,"neither animal consumed salt");
        }
        h.succeed();
    }

    private enum Cover {OPEN,STONE,WALL,WATER,GRASS,LOW_SLAB,HIGH_SLAB}

    @GameTest public void cowCannotHitThroughNewStone(GameTestHelper h) {guardStrike(h,true,Cover.STONE);}
    @GameTest public void sowCannotHitThroughNewWall(GameTestHelper h) {guardStrike(h,false,Cover.WALL);}
    @GameTest public void cowStrikesAfterAnOpenWarning(GameTestHelper h) {guardStrike(h,true,Cover.OPEN);}
    @GameTest public void sowStrikesAfterAnOpenWarning(GameTestHelper h) {guardStrike(h,false,Cover.OPEN);}
    @GameTest public void sowStrikesAcrossWater(GameTestHelper h) {guardStrike(h,false,Cover.WATER);}
    @GameTest public void sowStrikesThroughGrass(GameTestHelper h) {guardStrike(h,false,Cover.GRASS);}
    @GameTest public void cowSeesOverLowerSlab(GameTestHelper h) {guardStrike(h,true,Cover.LOW_SLAB);}
    @GameTest public void cowCannotHitThroughUpperSlab(GameTestHelper h) {guardStrike(h,true,Cover.HIGH_SLAB);}

    // Use a real Survival connection. GameTestHelper's in-level mock reports Creative.
    private static void guardStrike(GameTestHelper h,boolean moose,Cover cover) {
        boolean blocked=cover==Cover.STONE||cover==Cover.WALL||cover==Cover.HIGH_SLAB;
        var level=h.getLevel();
        var wall=new BlockPos(3,3,3);
        var at=h.absolutePos(wall);
        var cow=MooseContent.MOOSE.create(level,EntitySpawnReason.COMMAND);
        var sow=WildBoarContent.WILD_BOAR.create(level,EntitySpawnReason.COMMAND);
        Animal adult=moose?cow:sow;
        Animal young=moose?MooseContent.MOOSE.create(level,EntitySpawnReason.COMMAND)
                :WildBoarContent.WILD_BOAR.create(level,EntitySpawnReason.COMMAND);
        var guard=adult.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(g->g instanceof MooseGuardGoal||g instanceof WildBoarGuardGoal).findFirst().orElseThrow();
        for(int x=-2;x<=2;x++)for(int z=-1;z<=2;z++) h.setBlock(wall.offset(x,-1,z),Blocks.STONE);
        try(var visitor=new Visitor(h,(moose?"Cow":"Sow")+cover.name())) {
            var player=visitor.player;
            player.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
            // A full cube fits the cow's reach. Use a masonry wall for the sow's shorter reach.
            var middle=Vec3.atBottomCenterOf(at);
            adult.snapTo(middle.add(moose?-1.25:-.75,0,0));
            player.snapTo(middle.add(moose?.85:.75,0,0));
            adult.setOnGround(true);
            young.setBaby(true);
            young.snapTo(player.position().add(0,0,1));
            h.assertTrue(level.addFreshEntity(young),"tracked young");
            try {
                h.assertTrue(!player.isCreative()&&!player.isSpectator()&&adult.hasLineOfSight(player),"open Survival approach");
                boolean found=false;
                for(int i=0;i<10&&!found;i++)found=guard.canUse();
                h.assertTrue(found,"guard notices the player beside the young");
                float before=player.getHealth();
                guard.start();
                for(int i=0;i<Tell.STANDARD;i++) {
                    h.assertTrue((moose?cow.tellSync():sow.tellSync())==i+1,"warning tick "+i);
                    guard.tick();
                    h.assertTrue(player.getHealth()==before,"no early strike");
                }
                switch(cover) {
                    case STONE,WALL -> {
                        var block=moose?Blocks.STONE:Blocks.COBBLESTONE_WALL;
                        h.setBlock(wall,block);
                        h.setBlock(wall.above(),block);
                    }
                    case LOW_SLAB,HIGH_SLAB -> {
                        // Both eyes are above y+1.5. Only the top half crosses the ray.
                        var half=cover==Cover.HIGH_SLAB?SlabType.TOP:SlabType.BOTTOM;
                        h.setBlock(wall,Blocks.STONE);
                        h.setBlock(wall.above(),Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE,half));
                    }
                    case WATER -> {
                        h.setBlock(wall,Blocks.WATER);
                        h.assertTrue(level.getBlockState(at).is(Blocks.WATER),"water in the strike line");
                    }
                    case GRASS -> {
                        h.setBlock(wall.below(),Blocks.DIRT);
                        h.setBlock(wall,Blocks.SHORT_GRASS);
                        h.assertTrue(level.getBlockState(at).is(Blocks.SHORT_GRASS),"passable vegetation present");
                    }
                    case OPEN -> {}
                }
                h.assertTrue(adult.hasLineOfSight(player)!=blocked,"cover changed only after the tell");
                h.assertTrue(level.noCollision(adult,adult.getBoundingBox())&&level.noCollision(player,player.getBoundingBox()),
                        "neither actor intersects the barrier");
                guard.tick();
                h.assertTrue(blocked?player.getHealth()==before:player.getHealth()<before,"damage requires clear sight at impact");
                h.assertTrue(!guard.canContinueToUse()&&adult.getNavigation().isDone(),"one rush, no pursuit");
                h.assertTrue((moose?cow.tellSync():sow.tellSync())==0,"tell cleared");
                guard.stop();
                h.assertFalse(guard.canUse(),"cooldown also applies after a blocked hit");
            } finally {young.discard();}
        }
        h.succeed();
    }

    private static final class Visitor implements AutoCloseable {
        final net.minecraft.server.level.ServerPlayer player;
        final io.netty.channel.embedded.EmbeddedChannel channel;
        final net.minecraft.server.MinecraftServer server;
        Visitor(GameTestHelper h,String name) {
            server=h.getLevel().getServer();
            var profile=new com.mojang.authlib.GameProfile(UUID.randomUUID(),name);
            var login=net.minecraft.server.network.CommonListenerCookie.createInitial(profile,false);
            player=new net.minecraft.server.level.ServerPlayer(server,h.getLevel(),profile,login.clientInformation());
            var connection=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
            channel=new io.netty.channel.embedded.EmbeddedChannel(connection);
            try {
                server.getPlayerList().placeNewPlayer(connection,player,login);
                player.setGameMode(GameType.SURVIVAL);
            } catch(RuntimeException|Error ex) {
                close();
                throw ex;
            }
        }
        @Override public void close() {
            try {
                if(server.getPlayerList().getPlayer(player.getUUID())==player) server.getPlayerList().remove(player);
            } finally {channel.finishAndReleaseAll();}
        }
    }
}
