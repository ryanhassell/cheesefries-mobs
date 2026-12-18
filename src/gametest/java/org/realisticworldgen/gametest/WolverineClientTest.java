package org.realisticworldgen.gametest;

import java.util.EnumSet;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.realisticworldgen.client.HeldMeat;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.WolverineRenderer;
import org.realisticworldgen.fabric.fauna.Wolverine;
import org.realisticworldgen.fabric.fauna.WolverineContent;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock;

/** Drop two pieces. A nearby owner retains them. Watch one mouthful travel once the player leaves. */
public final class WolverineClientTest implements FabricClientGameTest {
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
            var pos=server.computeOnServer(s->world.getConnection().getServerPlayer().blockPosition().above(44));
            int x=pos.getX(),y=pos.getY(),z=pos.getZ();
            server.runCommand("tp @a "+(x+.5)+" "+y+" "+(z+.5));
            server.runCommand("fill "+(x-15)+" "+(y-1)+" "+(z-15)+" "+(x+15)+" "+(y-1)+" "+(z+15)+" minecraft:grass_block");
            server.runCommand("tp @a "+(x+5)+" "+y+" "+z);
            var animal=server.computeOnServer(s->{
                var level=s.overworld();
                var row=SmallFaunaStock.byId("wolverine");
                if(row==null||row.type()!=WolverineContent.TYPE)throw new AssertionError("Registration");
                var scavenger=WolverineContent.TYPE.create(level,EntitySpawnReason.COMMAND);
                if(scavenger==null)throw new AssertionError("No wolverine");
                scavenger.setUUID(java.util.UUID.fromString("40183788-c313-441f-8000-0000000003e8"));
                scavenger.setPersistenceRequired();
                scavenger.snapTo(x-4.5,y,z+.5,0,0);
                scavenger.setHealth(scavenger.getMaxHealth()-5);
                if(!level.addFreshEntity(scavenger))throw new AssertionError("No scavenger");
                return scavenger;
            });
            var meat=server.computeOnServer(s->{
                var food=new ItemEntity(s.overworld(),x+.5,y+.2,z+.5,new ItemStack(Items.BEEF,2));
                food.setDeltaMovement(0,0,0);
                food.setThrower(world.getConnection().getServerPlayer());
                food.setNoPickUpDelay();
                if(!s.overworld().addFreshEntity(food))throw new AssertionError("Food");
                return food;
            });
            context.waitTicks(52);
            if(!server.computeOnServer(s->animal.activity()==Wolverine.Activity.WANDER
                    &&animal.getMainHandItem().isEmpty()&&meat.getItem().getCount()==2))
                throw new AssertionError("Owner");
            server.runCommand("tp @a "+(x+13)+" "+y+" "+z);
            var seen=EnumSet.noneOf(Wolverine.Activity.class);
            boolean held=false,ate=false;
            for(int tick=0;tick<460;tick+=2) {
                context.waitTicks(2);
                var phase=server.computeOnServer(s->animal.activity());
                if(seen.add(phase))System.out.println("WOLVERINE_STATE "+phase+" tick="+tick);
                if(phase==Wolverine.Activity.CARRY&&!held) {
                    context.waitTicks(5);
                    context.runOnClient(c->{
                        var entity=(Wolverine)c.level.getEntity(animal.getId());
                        var renderer=(WolverineRenderer)c.getEntityRenderDispatcher().getRenderer(entity);
                        var state=renderer.createRenderState(entity,.5F);
                        var piece=((net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState)state).getData(HeldMeat.KEY);
                        if(piece==null||piece.isEmpty()||!renderer.getTextureLocation(state).getPath().endsWith("wolverine_blond.png"))
                            throw new AssertionError("Mouth and coat");
                    });
                    held=true;
                }
                if(phase==Wolverine.Activity.TEAR&&server.computeOnServer(s->animal.distanceToSqr(meat)>6.25))ate=true;
                if(ate&&phase==Wolverine.Activity.WANDER)break;
            }
            context.waitTicks(55);
            if(!held||!ate||!seen.containsAll(EnumSet.allOf(Wolverine.Activity.class))
                    ||!server.computeOnServer(s->animal.getMainHandItem().isEmpty()
                    &&animal.getHealth()==animal.getMaxHealth()-1&&meat.isAlive()&&meat.getItem().getCount()==1))
                throw new AssertionError("Scavenging "+seen+" carried="+held+" away="+ate);
            System.out.println("WOLVERINE_MEAL owner=true blond=true carried=true left=1 healed=4");
        }
        System.out.println("WOLVERINE_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
