package org.realisticworldgen.fabric.sled;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.HerdContent;

/** Stock 8x8x8 template. Only the riders are mocks. The vehicle and animal tick in the level. */
public class SledRouteGameTests {
    private static final Input DRIVE=new Input(true,false,false,false,false,false,false);
    private static final Input RIGHT=new Input(true,false,false,true,false,false,false);
    private static final Input BRAKE=new Input(false,false,false,false,true,false,false);

    @GameTest(maxTicks=80)
    public void dogSledPullsTurnsAndStopsOnSnow(GameTestHelper h) {
        route(h,false);
    }

    @GameTest(maxTicks=80)
    public void reindeerSleighPullsTurnsAndStopsOnPackedIce(GameTestHelper h) {
        route(h,true);
    }

    private static void input(ServerPlayer p,Input keys) {
        p.connection.handlePlayerInput(new ServerboundPlayerInputPacket(keys));
    }

    @SuppressWarnings("removal") // This 26.4.1 mock has a connection and is registered in the level.
    private static ServerPlayer rider(GameTestHelper h,Vec3 pos) {
        ServerPlayer p=h.makeMockServerPlayerInLevel();
        p.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        p.snapTo(pos,0,0);
        p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        input(p,Input.EMPTY);
        return p;
    }

    private static void release(ServerPlayer p) {
        var list=p.level().getServer().getPlayerList();
        if(list.getPlayer(p.getUUID())!=p)return;
        p.stopRiding();
        list.remove(p);
    }

    private static void route(GameTestHelper h,boolean deer) {
        for(int x=0;x<8;x++)for(int z=0;z<8;z++)
            h.setBlock(new BlockPos(x,1,z),deer?Blocks.PACKED_ICE:Blocks.SNOW_BLOCK);
        Vec3 start=Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2,2,1)));
        Sled sled=h.spawn(deer?SledContent.REINDEER_SLEIGH:SledContent.DOG_SLED,new BlockPos(2,2,1));
        sled.snapTo(start,0,0);
        var driver=rider(h,start.add(1.5,0,0));
        var guest=rider(h,start.add(1.5,0,1));
        try {
            exercise(h,deer,start,sled,driver,guest);
        } catch(RuntimeException|Error ex) {
            release(guest);
            release(driver);
            throw ex;
        }
    }

    private static void exercise(GameTestHelper h,boolean deer,Vec3 start,Sled sled,ServerPlayer driver,ServerPlayer guest) {
        var hitch=new BlockPos(2,2,4);
        Mob animal=deer?h.spawn(HerdContent.REINDEER,hitch):h.spawn(EntityTypes.WOLF,hitch);
        animal.setBaby(false);
        if(animal instanceof Wolf dog) {
            dog.tame(driver);
            dog.setOrderedToSit(false);
            dog.setInSittingPose(false);
        }
        animal.setLeashedTo(driver,true);
        driver.interactOn(sled,InteractionHand.MAIN_HAND,Vec3.ZERO);
        h.assertTrue(animal.getLeashHolder()==sled&&sled.towPoint(animal)!=null&&!driver.isPassenger(),
                "first empty hand must transfer the lead without mounting");
        driver.interactOn(sled,InteractionHand.MAIN_HAND,Vec3.ZERO);
        h.assertTrue(driver.getVehicle()==sled&&guest.startRiding(sled),"need driver and second seat");
        var awards=h.getLevel().getServer().getAdvancements();
        var dogs=awards.get(Identifier.fromNamespaceAndPath("realistic_worldgen","mushing/dog_sled"));
        var herd=awards.get(Identifier.fromNamespaceAndPath("realistic_worldgen","mushing/reindeer_sleigh"));
        h.assertTrue(dogs!=null&&herd!=null,"both team advancements must load");
        var tripAward=deer?herd:dogs;
        var earned=driver.getAdvancements().getOrStartProgress(tripAward);
        var other=driver.getAdvancements().getOrStartProgress(deer?dogs:herd);
        var passenger=guest.getAdvancements().getOrStartProgress(tripAward);
        // The second player's brake must never win. Hold each input until the next change.
        input(guest,BRAKE);
        class Trip {
            Vec3 origin,puller,braking,stopped,parked;

            void tick(int t) {
                h.assertTrue(sled.isAlive()&&animal.isAlive()&&animal.getLeashHolder()==sled
                        &&driver.getVehicle()==sled&&guest.getVehicle()==sled&&sled.getControllingPassenger()==null,
                        "lost server-controlled team at "+t);
                Vec3 slot=sled.towPoint(animal);
                h.assertTrue(slot!=null&&Math.abs(sled.getY()-start.y)<.1&&Math.abs(animal.getY()-start.y)<.1,
                        "lost slot or floor at "+t);
                if(t>=12&&t<=51)h.assertTrue(slot.subtract(animal.position()).horizontalDistance()<1,
                        "puller separated at "+t+" from "+slot+" to "+animal.position());
                if(t>38&&t<=51)h.assertTrue(sled.position().distanceTo(stopped)<.03,"parked vehicle drifted");
                if(t>51)h.assertTrue(animal.getX()>start.x+3&&sled.position().distanceTo(stopped)<.1
                        &&Math.abs(sled.travelSpeed())<1e-5,"strained team dragged through or kept driving at "+t);
                switch(t) {
                    case 12 -> {
                        h.assertTrue(!earned.isDone()&&!passenger.isDone(),"boarding alone earned a departure");
                        origin=sled.position();
                        puller=animal.position();
                        h.assertTrue(origin.distanceTo(start)<.1&&puller.subtract(slot).horizontalDistance()<.45,
                                "team failed to settle on its hitch before driving");
                        input(driver,DRIVE);
                    }
                    case 16 -> input(driver,RIGHT);
                    case 21 -> input(driver,DRIVE);
                    case 32 -> {
                        Vec3 run=sled.position().subtract(origin),tow=animal.position().subtract(puller);
                        float yaw=Mth.wrapDegrees(sled.getYRot());
                        h.assertTrue(run.z>1&&tow.z>.8&&Math.abs(run.z-tow.z)<.65,
                                "both must advance together, vehicle="+run+" animal="+tow);
                        // After 20 drive ticks one dog on snow and one deer on ice are both
                        // near .12. Swapping their surfaces yields .097 and .157 respectively.
                        h.assertTrue(sled.travelSpeed()>.108&&sled.travelSpeed()<.14,"traction "+sled.travelSpeed());
                        h.assertTrue(yaw>6&&yaw<25&&run.x<-.08&&tow.x<-.15,"right turn "+yaw+" "+run+" "+tow);
                        h.assertTrue(earned.isDone()&&!other.isDone()&&!passenger.isDone(),
                                "only the driver earns the matching departure");
                        braking=sled.position();
                        input(driver,BRAKE);
                    }
                    case 38 -> {
                        stopped=sled.position();
                        h.assertTrue(Math.abs(sled.travelSpeed())<1e-5&&stopped.distanceTo(braking)<.35,
                                "firm brake failed at "+stopped);
                        input(driver,Input.EMPTY);
                    }
                    case 46 -> parked=animal.position();
                    case 51 -> {
                        h.assertTrue(parked.distanceTo(animal.position())<.1,"parked animal drifted");
                        h.assertTrue(driver.getAdvancements().revoke(tripAward,"witnessed"),"reset departure for strain test");
                        // Start a separate strain fixture after measuring the free route and stop.
                        // Displace just the puller across a wall, leaving the runner lane open.
                        for(int z=0;z<8;z++)for(int y=2;y<=4;y++)h.setBlock(new BlockPos(5,y,z),Blocks.STONE);
                        animal.snapTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(6,2,4))),0,0);
                        h.assertTrue(slot.subtract(animal.position()).horizontalDistance()>3,"need a displaced hitch");
                        input(driver,DRIVE);
                    }
                    case 65 -> {
                        h.assertTrue(!earned.isDone()&&!passenger.isDone(),"a stranded team cannot earn a departure");
                        h.assertTrue(driver.getLastClientInput().forward(),"strain control lost throttle");
                        input(driver,Input.EMPTY);
                        release(guest);
                        release(driver);
                        h.succeed();
                    }
                }
            }
        }
        var trip=new Trip();
        for(int tick=1;tick<=65;tick++) {
            int at=tick;
            h.runAtTickTime(at,()->{
                try {trip.tick(at);}
                catch(RuntimeException|Error ex) {
                    release(guest);
                    release(driver);
                    throw ex;
                }
            });
        }
    }
}
