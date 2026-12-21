package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.BrownBearContent;
import org.realisticworldgen.fabric.GliderContent;
import org.realisticworldgen.fabric.SugarGlider;
import org.realisticworldgen.fabric.mob.GliderFlight;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.NectarGoal;
import org.realisticworldgen.fabric.mob.RideShoulderGoal;

import java.util.List;

final class PetTransportChecks {
    private static Vec3 floor(GameTestHelper helper) {
        for(int x=1;x<=5;x++) for(int z=1;z<=5;z++) helper.setBlock(new BlockPos(x,1,z),Blocks.STONE);
        return Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,2,3)));
    }
    private static ServerPlayer owner(GameTestHelper helper) {
        var player=helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.snapTo(floor(helper),0,0);
        player.setOnGround(true);
        return player;
    }
    private static void add(GameTestHelper helper,TamableAnimal pet,ServerPlayer player) {
        pet.snapTo(player.position().add(1,0,0));
        pet.tame(player);
        helper.assertTrue(helper.getLevel().addFreshEntity(pet),"pet added");
    }
    private static List<TamableAnimal> passengers(GameTestHelper helper,ServerPlayer player,boolean glider) {
        var level=helper.getLevel();
        if(glider) return List.of(board(helper,player,true));
        var cub=BrownBearContent.BROWN_BEAR.create(level,EntitySpawnReason.COMMAND);
        cub.setBaby(true);
        var hog=FaunaTwoContent.HEDGEHOG.create(level,EntitySpawnReason.COMMAND);
        var pets=List.<TamableAnimal>of(cub,hog);
        for(var pet:pets) {
            add(helper,pet,player);
            player.interactOn(pet,InteractionHand.MAIN_HAND,Vec3.ZERO);
            pet.aiStep();
            helper.assertTrue(pet.noPhysics&&!pet.canUsePortal(true)&&pet.shouldBeSaved(),"shoulder "+pet.getType());
        }
        return pets;
    }
    private static void landed(GameTestHelper helper,TamableAnimal pet) {
        var level=helper.getLevel();
        pet.aiStep();
        helper.assertTrue(!pet.noPhysics&&!pet.isPassenger()&&pet.isAlive()&&level.noCollision(pet)
                &&level.getEntity(pet.getUUID())==pet&&pet.shouldBeSaved(),"one solid pet "+pet.getType());
        for(var other:level.getServer().getAllLevels()) if(other!=level)
            helper.assertTrue(other.getEntity(pet.getUUID())==null,"no copy across dimensions");
    }
    private static void recognize(GameTestHelper helper,List<TamableAnimal> pets,ServerPlayer player) {
        player.snapTo(floor(helper),0,0);
        player.setGameMode(GameType.SURVIVAL);
        for(var pet:pets) {
            helper.assertTrue(pet.isOwnedBy(player)&&pet.getOwnerReference().matches(player),"recognized new owner entity "+pet.getType());
            player.interactOn(pet,InteractionHand.MAIN_HAND,Vec3.ZERO);
            if(pet instanceof SugarGlider) helper.assertTrue(pet.isOrderedToSit(),"owner can order stay");
            else helper.assertTrue(pet.noPhysics,"owner can carry again "+pet.getType());
        }
    }
    private static SugarGlider board(GameTestHelper helper,ServerPlayer player,boolean allowed) {
        var glider=GliderContent.SUGAR_GLIDER.create(helper.getLevel(),EntitySpawnReason.COMMAND);
        add(helper,glider,player);
        var ride=glider.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(RideShoulderGoal.class::isInstance).findFirst().orElseThrow();
        helper.assertTrue(ride.canUse(),"owner in reach");
        ride.start();
        ride.tick();
        helper.assertTrue(glider.onShoulder()==allowed&&glider.noPhysics==allowed&&ride.canContinueToUse()==allowed
                &&!glider.isPassenger()&&glider.shouldBeSaved(),"independent perch allowed="+allowed);
        return glider;
    }
    private static void lateClicks(GameTestHelper helper,ServerPlayer player,SugarGlider glider) {
        player.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.APPLE,2));
        helper.assertTrue(!player.interactOn(glider,InteractionHand.OFF_HAND,Vec3.ZERO).consumesAction()
                &&player.getOffhandItem().getCount()==2,"late click keeps both apples");
        player.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        helper.assertTrue(!player.interactOn(glider,InteractionHand.MAIN_HAND,Vec3.ZERO).consumesAction()
                &&!glider.isOrderedToSit(),"late click cannot order stay");
    }
    static void ride(GameTestHelper helper) {
        var player=owner(helper);
        var glider=board(helper,player,true);
        lateClicks(helper,player,glider);
        var brush=new ItemStack(Items.BRUSH);
        var pollen=player.blockPosition();
        glider.carryPollen(pollen);
        for(int i=0;i<59;i++) glider.aiStep();
        helper.assertTrue(!glider.asleepNow(),"glider waits for a quiet shoulder");
        glider.aiStep();
        helper.assertTrue(glider.asleepNow()==!glider.awake()&&glider.onShoulder()&&glider.noPhysics,
                "the shoulder nap follows the same hours as the den");
        player.setItemInHand(InteractionHand.OFF_HAND,brush);
        glider.aiStep();
        helper.assertTrue(!glider.asleepNow()&&glider.onShoulder(),"brush wakes the rider before grooming");
        for(int i=1;i<16;i++) glider.aiStep();
        helper.assertTrue(glider.onShoulder()&&glider.doing()==MobBehaviour.Doing.GROOM&&glider.phase()>0,
                "a still owner holding a brush cues a face wash");
        helper.assertTrue(player.getOffhandItem().is(Items.BRUSH)&&player.getOffhandItem().getCount()==1
                &&player.getOffhandItem().getDamageValue()==0
                &&pollen.equals(glider.pollenFrom()),"brush and pollen intact");
        player.yBodyRot=90;
        player.snapTo(player.position().add(0,0,1));
        glider.aiStep();
        helper.assertTrue(glider.doing()==MobBehaviour.Doing.IDLE&&glider.phase()==0,"movement ends grooming");
        player.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        helper.assertTrue(glider.position().distanceTo(glider.shoulderOf(player,1))<.001&&!glider.canUsePortal(true),
                "perched glider follows and cannot independently portal");
        pollinate(helper,glider,player);
        player.setShiftKeyDown(true);
        glider.aiStep();
        landed(helper,glider);
        player.setShiftKeyDown(false);
        // Exercise the controller between launch and the next AI step without relying on a random tree scan.
        var flight=new GliderFlight(glider,SugarGlider.GLIDE_RATIO,SugarGlider.GLIDE_SPEED,SugarGlider.GLIDE_SHOVE);
        var start=glider.position();
        var target=glider.blockPosition().offset(8,-7,0);
        helper.assertTrue(flight.wouldReach(start,target),"reachable glide");
        flight.launch(target);
        helper.assertTrue(player.interactOn(glider,InteractionHand.MAIN_HAND,Vec3.ZERO).consumesAction()
                &&glider.isOrderedToSit(),"owner orders stay after launch");
        flight.tick();
        helper.assertTrue(!flight.gliding()&&!flight.arrived()&&flight.target()==null
                &&glider.position().equals(start),"stay cancels steering before the next push");
        helper.succeed();
    }
    private static void pollinate(GameTestHelper helper,SugarGlider glider,ServerPlayer player) {
        var level=helper.getLevel();
        long clock=level.getDefaultClockTime();
        var rule=net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING;
        boolean griefing=level.getGameRules().get(rule);
        var at=player.blockPosition().south();
        var age=net.minecraft.world.level.block.SweetBerryBushBlock.AGE;
        var original=level.getBlockState(at);
        var below=level.getBlockState(at.below());
        try {
            helper.setTime(18000);
            level.getGameRules().set(rule,true,level.getServer());
            level.setBlockAndUpdate(at.below(),Blocks.DIRT.defaultBlockState());
            level.setBlockAndUpdate(at,Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(age,1));
            player.snapTo(player.position(),0,50);
            // Player.pick reads head yaw, which can differ from the body angle after snapTo.
            player.setYHeadRot(0);
            helper.assertTrue(player.pick(2.5,1,false) instanceof net.minecraft.world.phys.BlockHitResult hit
                    &&hit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK&&hit.getBlockPos().equals(at),
                    "owner must be looking at the berry bush");
            player.setOnGround(true);
            player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.POPPY));
            for(int i=0;i<39;i++)glider.aiStep();
            level.getGameRules().set(rule,false,level.getServer());
            glider.aiStep();
            helper.assertTrue(glider.carryingPollen()&&level.getBlockState(at).getValue(age)==1,"last tick denial keeps pollen");
            level.getGameRules().set(rule,true,level.getServer());
            for(int i=0;i<82;i++)glider.aiStep();
            helper.assertTrue(!glider.carryingPollen()&&glider.pollinations()==1&&level.getBlockState(at).getValue(age)==2
                    &&player.getMainHandItem().is(Items.POPPY),"one delivery, one stage, flower kept");
            gather(helper,glider,player,at);
        } finally {
            player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            level.setBlockAndUpdate(at.below(),below);
            level.setBlockAndUpdate(at,original);
            level.getGameRules().set(rule,griefing,level.getServer());
            helper.setTime(clock);
        }
    }

    private static void gather(GameTestHelper helper,SugarGlider glider,ServerPlayer player,BlockPos bush) {
        var level=helper.getLevel();
        var flower=player.blockPosition().east().above();
        var old=level.getBlockState(flower);
        var soil=level.getBlockState(flower.below());
        var rule=net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING;
        try {
            level.setBlockAndUpdate(flower.below(),Blocks.DIRT.defaultBlockState());
            level.setBlockAndUpdate(flower,Blocks.DANDELION.defaultBlockState());
            player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.POPPY,2));
            aimAt(player,flower);
            for(int i=1;i<NectarGoal.FEED_FOR;i++) glider.aiStep();
            helper.assertTrue(glider.doing()==MobBehaviour.Doing.BROWSE&&!glider.carryingPollen(),"finish before gathering");
            level.getGameRules().set(rule,false,level.getServer());
            glider.aiStep();
            helper.assertTrue(!glider.carryingPollen()&&glider.phase()==0,"last tick denial cancels collection");
            level.getGameRules().set(rule,true,level.getServer());
            for(int i=0;i<NectarGoal.FEED_FOR;i++) glider.aiStep();
            helper.assertTrue(flower.equals(glider.pollenFrom())&&glider.pollinations()==1,"fresh pollen from this blossom");
            aimAt(player,bush);
            for(int i=0;i<40;i++) glider.aiStep();
            helper.assertTrue(!glider.carryingPollen()&&glider.pollinations()==2
                    &&level.getBlockState(bush).getValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE)==3,
                    "second delivery ripens the bush");
            aimAt(player,flower);
            for(int i=0;i<NectarGoal.FEED_FOR;i++) glider.aiStep();
            helper.assertTrue(glider.onShoulder()&&!glider.carryingPollen()&&level.getBlockState(flower).is(Blocks.DANDELION)
                    &&player.getOffhandItem().is(Items.POPPY)&&player.getOffhandItem().getCount()==2,
                    "cooldown preserves both flowers and the shoulder ride");
        } finally {
            player.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            level.setBlockAndUpdate(flower.below(),soil);
            level.setBlockAndUpdate(flower,old);
        }
    }

    // Aim at the actual offset flower rather than the center of its block.
    private static void aimAt(ServerPlayer player,BlockPos at) {
        var level=player.level();
        var aim=level.getBlockState(at).getShape(level,at).bounds().move(at).getCenter().subtract(player.getEyePosition());
        float yaw=(float)Math.toDegrees(Math.atan2(aim.z,aim.x))-90;
        player.snapTo(player.position(),yaw,(float)-Math.toDegrees(Math.atan2(aim.y,aim.horizontalDistance())));
        player.yBodyRot=yaw;
        player.setYHeadRot(yaw);
        player.setOnGround(true);
    }
    static void reload(GameTestHelper helper) {
        var player=owner(helper);
        var level=helper.getLevel();
        var glider=GliderContent.SUGAR_GLIDER.create(level,EntitySpawnReason.COMMAND);
        add(helper,glider,player);
        var pollen=player.blockPosition();
        glider.carryPollen(pollen);
        for(int i=0;i<12&&!glider.onShoulder();i++) {
            glider.tickCount++;
            glider.tick();
        }
        helper.assertTrue(glider.onShoulder()&&glider.noPhysics&&glider.shouldBeSaved(),"automatic climb");
        var fresh=(SugarGlider)FormLifecycleGameTests.reload(helper,glider);
        glider.discard();
        helper.assertTrue(!fresh.onShoulder()&&!fresh.noPhysics&&fresh.isOwnedBy(player)
                &&pollen.equals(fresh.pollenFrom())&&level.addFreshEntity(fresh),"only the pet and its cargo persist");
        lateClicks(helper,player,fresh);
        fresh.tick();
        helper.assertTrue(!fresh.onShoulder()&&Math.abs(fresh.getY()-player.getY())<.01
                &&level.getEntity(glider.getUUID())==fresh,"reload lands once at ground level, carried="+fresh.onShoulder()
                +" height="+(fresh.getY()-player.getY())+" indexed="+(level.getEntity(glider.getUUID())==fresh));
        helper.assertTrue(player.interactOn(fresh,InteractionHand.MAIN_HAND,Vec3.ZERO).consumesAction()
                &&fresh.isOrderedToSit(),"ordinary stay works immediately after landing");
        helper.succeed();
    }
    static void boat(GameTestHelper helper) {
        var player=owner(helper);
        var level=helper.getLevel();
        var glider=GliderContent.SUGAR_GLIDER.create(level,EntitySpawnReason.COMMAND);
        add(helper,glider,player);
        var boat=EntityTypes.OAK_BOAT.create(level,EntitySpawnReason.COMMAND);
        boat.snapTo(glider.position());
        helper.assertTrue(level.addFreshEntity(boat)&&glider.startRiding(boat,true,false),"board boat");
        for(int i=0;i<5;i++) glider.getGoalSelector().tick();
        helper.assertTrue(glider.getVehicle()==boat&&!glider.onShoulder()&&!glider.noPhysics,"keep boat seat");
        helper.succeed();
    }
    static void occupied(GameTestHelper helper) {
        var player=owner(helper);
        var pets=passengers(helper,player,false);
        board(helper,player,false);
        helper.assertTrue(pets.stream().allMatch(p->p.noPhysics),"both original pets remain carried");
        // Move vertically within the same chunk. Both pairs are in range again before the first pair ticks.
        var start=player.position();
        player.snapTo(start.add(0,10,0),0,0);
        var newer=passengers(helper,player,false);
        player.snapTo(start.add(0,6,0),0,0);
        for(var pet:pets) landed(helper,pet);
        for(var pet:newer) {
            pet.aiStep();
            helper.assertTrue(pet.noPhysics&&pet.isOwnedBy(player),"new rider keeps its shoulder "+pet.getType());
            pet.discard();
        }
        player.snapTo(start,0,0);
        helper.succeed();
    }
    static void shared(GameTestHelper helper) {
        var player=owner(helper);
        var glider=board(helper,player,true);
        var neighbor=owner(helper);
        neighbor.snapTo(player.position().add(0,0,1));
        var level=helper.getLevel();
        var cub=BrownBearContent.BROWN_BEAR.create(level,EntitySpawnReason.COMMAND);
        cub.setBaby(true);
        var hog=FaunaTwoContent.HEDGEHOG.create(level,EntitySpawnReason.COMMAND);
        for(var pet:List.<TamableAnimal>of(cub,hog)) {
            add(helper,pet,player);
            neighbor.interactOn(pet,InteractionHand.MAIN_HAND,Vec3.ZERO);
            helper.assertTrue(!pet.noPhysics&&pet.isOwnedBy(player),"neighbor cannot take a pet");
            player.interactOn(pet,InteractionHand.MAIN_HAND,Vec3.ZERO);
        }
        helper.assertTrue(glider.onShoulder()&&cub.onShoulder()!=glider.leftShoulder()
                &&hog.onShoulder()==glider.leftShoulder(),"only the free side can accept another pet");
        passengers(helper,neighbor,false);
        helper.succeed();
    }
    static void transfer(GameTestHelper helper) {
        var nether=helper.getLevel().getServer().getLevel(Level.NETHER);
        // A real portal keeps the destination tracked. Plain DO_NOTHING leaves dormant entities unqueryable.
        var dest=new BlockPos(0,82,0);
        var chunk=net.minecraft.world.level.ChunkPos.containing(dest);
        nether.getChunkSource().addTicketWithRadius(net.minecraft.server.level.TicketType.PORTAL,chunk,3);
        nether.getChunk(dest);
        awaitPortal(helper,nether,chunk);
    }
    private static void awaitPortal(GameTestHelper helper,net.minecraft.server.level.ServerLevel nether,
                                    net.minecraft.world.level.ChunkPos chunk) {
        // Terrain and entity sections finish loading separately, especially on a cold Nether.
        if(!nether.areEntitiesActuallyLoadedAndTicking(chunk) && helper.getTick()<80) {
            helper.runAfterDelay(1,()->awaitPortal(helper,nether,chunk));
            return;
        }
        try {
            helper.assertTrue(nether.areEntitiesActuallyLoadedAndTicking(chunk),"portal destination ready for pets");
            roundTrip(helper);
        } finally {
            nether.getChunkSource().removeTicketWithRadius(net.minecraft.server.level.TicketType.PORTAL,chunk,3);
        }
    }
    private static void roundTrip(GameTestHelper helper) {
        var player=owner(helper);
        var level=helper.getLevel();
        var nether=level.getServer().getLevel(Level.NETHER);
        var start=player.position();
        var cub=BrownBearContent.BLACK_BEAR.create(level,EntitySpawnReason.COMMAND);
        cub.setBaby(true);
        for(var pet:List.<TamableAnimal>of(cub,FaunaTwoContent.HEDGEHOG.create(level,EntitySpawnReason.COMMAND),
                GliderContent.SUGAR_GLIDER.create(level,EntitySpawnReason.COMMAND))) {
            add(helper,pet,player);
            pet.setOrderedToSit(true);
            var id=pet.getUUID();
            var there=(TamableAnimal)pet.teleport(new TeleportTransition(nether,new Vec3(.5,82,.5),Vec3.ZERO,
                    0,0,TeleportTransition.DO_NOTHING));
            helper.assertTrue(there!=null&&nether.getEntity(id)==there&&level.getEntity(id)==null
                    &&there.isOrderedToSit()&&there.getOwnerReference().matches(player),"one transferred pet "+pet.getType()
                    +" src="+level.getEntity(id)+" dst="+nether.getEntity(id)+" result="+there
                    +(there==null?"":" uuid="+id.equals(there.getUUID())+" ordered="+there.isOrderedToSit()
                    +" owner="+(there.getOwnerReference()!=null&&there.getOwnerReference().matches(player))));
            var back=(TamableAnimal)there.teleport(new TeleportTransition(level,start,Vec3.ZERO,0,0,TeleportTransition.DO_NOTHING));
            helper.assertTrue(back!=null&&level.getEntity(id)==back&&nether.getEntity(id)==null&&back.isOwnedBy(player)
                    &&back.isOrderedToSit()&&back.isBaby()==pet.isBaby(),"round-trip age, commands and owner "+pet.getType());
            back.discard();
        }
        helper.succeed();
    }
    static void dimension(GameTestHelper helper,boolean glider) {
        var player=owner(helper);
        var pets=passengers(helper,player,glider);
        var level=helper.getLevel();
        var nether=level.getServer().getLevel(Level.NETHER);
        var start=player.position();
        helper.assertTrue(player.teleport(new TeleportTransition(nether,new Vec3(.5,82,.5),Vec3.ZERO,
                0,0,TeleportTransition.DO_NOTHING))!=null&&player.level()==nether,"owner changed dimensions");
        for(var pet:pets) landed(helper,pet);
        player.teleport(new TeleportTransition(level,start,Vec3.ZERO,0,0,TeleportTransition.DO_NOTHING));
        recognize(helper,pets,player);
        helper.succeed();
    }
    static void death(GameTestHelper helper,boolean glider) {
        var player=owner(helper);
        var pets=passengers(helper,player,glider);
        player.setHealth(0);
        player.die(helper.getLevel().damageSources().genericKill());
        helper.assertFalse(player.isAlive(),"player died");
        for(var pet:pets) landed(helper,pet);
        var fresh=helper.getLevel().getServer().getPlayerList().respawn(player,false,Entity.RemovalReason.KILLED);
        recognize(helper,pets,fresh);
        if(!glider) {
            // With immediate respawn neither shoulder pet necessarily ticks while its owner is dead.
            fresh.setHealth(0);
            fresh.die(helper.getLevel().damageSources().genericKill());
            var back=helper.getLevel().getServer().getPlayerList().respawn(fresh,false,Entity.RemovalReason.KILLED);
            back.snapTo(floor(helper),0,0);
            back.setGameMode(GameType.SURVIVAL);
            back.setOnGround(true);
            back.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.STRAW_BED));
            for(var pet:pets) {
                // A reused entity ID must not authorize a bed command for the previous ride.
                back.setShiftKeyDown(pet instanceof org.realisticworldgen.fabric.BrownBear);
                helper.assertTrue(pet.getOwner()==back,"replacement owner in reach "+pet.getType());
                landed(helper,pet);
                helper.assertFalse(pet.isOrderedToSit(),"no inherited stay order "+pet.getType());
            }
            back.setShiftKeyDown(false);
            back.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            recognize(helper,pets,back);
        }
        helper.succeed();
    }
    static void logout(GameTestHelper helper,boolean glider) {
        var player=owner(helper);
        var pets=passengers(helper,player,glider);
        var level=helper.getLevel();
        var server=level.getServer();
        var list=server.getPlayerList();
        var login=CommonListenerCookie.createInitial(player.getGameProfile(),false);
        list.remove(player);
        for(var pet:pets) landed(helper,pet);
        var again=new ServerPlayer(server,level,login.gameProfile(),login.clientInformation());
        var connection=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        var channel=new io.netty.channel.embedded.EmbeddedChannel(connection);
        try {
            list.placeNewPlayer(connection,again,login);
            try {recognize(helper,pets,again);}
            finally {list.remove(again);}
        } finally {channel.finishAndReleaseAll();}
        helper.succeed();
    }
}
