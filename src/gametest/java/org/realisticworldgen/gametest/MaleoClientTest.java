package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.fabric.fauna.*;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.mob.NaturalSite;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.phys.Vec3;

/** Follow two pairs at a naturally generated scrape with and without egg laying. */
public final class MaleoClientTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        context.runOnClient(c -> {
            c.options.renderDistance().set(4);
            c.options.simulationDistance().set(5);
        });
        try (var world = context.worldBuilder().adjustSettings(state -> {
            state.setSeed("847");
            state.setWorldType(state.getNormalPresetList().stream().filter(e -> e.preset() != null
                    && e.preset().unwrapKey().orElseThrow().identifier().toString().equals("realistic_worldgen:small"))
                    .findFirst().orElseThrow());
        }).create()) {
            var server = world.getServer();
            context.waitFor(c -> c.gui.screen() instanceof org.realisticworldgen.client.PlanetSpawnScreen);
            context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_R);
            context.waitFor(c -> c.gui.screen() == null);
            context.waitTicks(15);
            server.runCommand("difficulty normal");
            server.runCommand("gamemode creative @a");
            server.runCommand("time set noon");
            server.runCommand("weather clear");
            server.runCommand("tp @a 5394 100 -3280");
            context.waitTicks(35);
            var at=server.computeOnServer(s->{
                var level=s.overworld();
                int ground=0;
                for(int dx=-40;dx<=40;dx++)for(int dz=-40;dz<=40;dz++) {
                    int x=5394+dx,z=-3280+dz;
                    level.getChunk(x>>4,z>>4);
                    int y=level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,x,z);
                    var p=new BlockPos(x,y-1,z);
                    if(!level.getBlockState(p).is(MaleoContent.GROUND))continue;
                    ground++;
                    if(MaleoGround.habitat(level,p.above())&&NaturalSite.check(level,p,new NaturalSite.Quota("maleo_scrape",2,16)).ok()
                            &&level.isEmptyBlock(p.above().east())&&level.getBlockState(p.east()).isSolid())return p;
                }
                throw new AssertionError("No qualifying scrape among "+ground);
            });
            System.out.println("MALEO_FIELD "+at);
            server.runCommand("tp @a "+(at.getX()+8)+" "+(at.getY()+7)+" "+at.getZ());
            context.waitTicks(20);
            for(boolean allow:new boolean[]{false,true}) {
                server.runCommand("gamerule minecraft:mob_griefing "+allow);
                var pair=server.computeOnServer(s->{
                    var level=s.overworld();
                    if(NaturalSite.griefing(level)!=allow)throw new AssertionError("Game rule");
                    var birds=new Maleo[2];
                    for(int i=0;i<2;i++) {
                        var bird=MaleoContent.MALEO.create(level,EntitySpawnReason.NATURAL);
                        bird.snapTo(at.getX()+.5+i,at.getY()+1,at.getZ()+.5,0,0);
                        bird.finalizeSpawn(level,level.getCurrentDifficultyAt(at),EntitySpawnReason.NATURAL,null);
                        bird.setMale(i==1);
                        bird.setStocked(true);
                        if(bird.shouldBeSaved())throw new AssertionError("Transient stock persisted");
                        bird.setPersistenceRequired();
                        if(!bird.shouldBeSaved())throw new AssertionError("Named bird lost");
                        if(!level.addFreshEntity(bird))throw new AssertionError("No bird");
                        birds[i]=bird;
                    }
                    return birds;
                });
                boolean dug=false,covered=false;
                for(int t=0;t<40;t++) {
                    context.waitTicks(10);
                    var task=server.computeOnServer(s->pair[1].task()==Maleo.Task.WATCH?pair[0].task():Maleo.Task.FORAGE);
                    if(task==Maleo.Task.DIG)dug=true;
                    if(task==Maleo.Task.COVER)covered=true;
                    if(covered&&task==Maleo.Task.FORAGE)break;
                }
                System.out.println("MALEO_PAIR "+allow+" dig="+dug+" cover="+covered);
                context.runOnClient(c->{
                    var bird=(Maleo)c.level.getEntity(pair[0].getId());
                    if(bird==null||!(c.getEntityRenderDispatcher().getRenderer(bird) instanceof org.realisticworldgen.client.MaleoRenderer))
                        throw new AssertionError("No maleo renderer");
                });
                if(!dug||!covered)throw new AssertionError("Missed visit");
                server.runOnServer(s->{
                    var level=s.overworld();
                    for(var bird:pair)bird.discard();
                    var state=level.getBlockState(at);
                    if((state.getValue(MaleoNestBlock.STAGE)>0)!=allow)throw new AssertionError("Laying "+allow+" "+state);
                    if(!allow)return;
                    var player=world.getConnection().getServerPlayer();
                    var brush=new ItemStack(Items.BRUSH);
                    player.setItemInHand(InteractionHand.MAIN_HAND,brush);
                    state.useItemOn(brush,level,player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(at),Direction.UP,at,false));
                    var inventory=player.getInventory();
                    int eggs=0,eggSlot=-1;
                    for(int i=0;i<inventory.getContainerSize();i++) {
                        var stack=inventory.getItem(i);
                        if(BirdEggs.speciesOf(stack)==BirdEggs.Species.MALEO&&stack.has(DataComponents.FOOD)) {
                            eggs+=stack.getCount();
                            eggSlot=i;
                        }
                    }
                    if(eggs!=1||level.getBlockState(at).getValue(MaleoNestBlock.STAGE)!=0)throw new AssertionError("Brush "+eggs);
                    var empty=level.getBlockState(at);
                    var hit=new BlockHitResult(Vec3.atBottomCenterOf(at.above()),Direction.UP,at,false);
                    var slot=InteractionHand.OFF_HAND;
                    var egg=inventory.removeItem(eggSlot,1);
                    var wrong=BirdEggs.egg(BirdEggs.Species.HERON);
                    player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                    player.setItemInHand(slot,wrong);
                    var observer=player.position();
                    player.snapTo(Vec3.atBottomCenterOf(at.east().above()));
                    player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    try {
                        empty.useItemOn(wrong,level,player,slot,hit);
                        if(wrong.getCount()!=1||level.getBlockState(at)!=empty)throw new AssertionError("Foreign egg");
                        player.setItemInHand(slot,egg);
                        empty.useItemOn(egg.copy(),level,player,slot,hit);
                        if(level.getBlockState(at)!=empty)throw new AssertionError("Stale hand");
                        var result=player.gameMode.useItemOn(player,level,player.getItemInHand(slot),slot,hit);
                        if(!result.consumesAction()||!player.getItemInHand(slot).isEmpty()
                                ||level.getBlockState(at)!=empty.setValue(MaleoNestBlock.STAGE,1))
                            throw new AssertionError("Return the brushed egg and restart incubation");
                    } finally {
                        player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                        player.snapTo(observer);
                    }
                    System.out.println("MALEO_REBURIED");
                    for(int i=0;i<1000&&level.getBlockState(at).getValue(MaleoNestBlock.STAGE)>0;i++)
                        level.getBlockState(at).randomTick(level,at,level.getRandom());
                    var brood=level.getEntitiesOfClass(Maleo.class,new AABB(at).inflate(4),bird->bird.isBaby());
                    if(brood.size()!=1||level.getBlockState(at).getValue(MaleoNestBlock.STAGE)!=0)throw new AssertionError("Hatch "+brood.size());
                    System.out.println("MALEO_EGG brushed="+eggs+" hatched="+brood.size());
                });
                context.waitTicks(10);
            }
            server.runCommand("tp @a "+(at.getX()+1.5)+" "+(at.getY()+1)+" "+(at.getZ()+.5));
            boolean flew=false;
            for(int i=0;i<15&&!flew;i++) {
                context.waitTicks(2);
                flew=server.computeOnServer(s->!s.overworld().getEntitiesOfClass(Maleo.class,new AABB(at).inflate(12),
                        bird->bird.isBaby()&&bird.flight().flying()).isEmpty());
            }
            if(!flew)throw new AssertionError("Grounded chick");
            System.out.println("MALEO_CHICK_FLIGHT");
        }
        System.out.println("MALEO_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
