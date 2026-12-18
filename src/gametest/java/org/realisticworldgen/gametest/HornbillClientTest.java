package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.HornbillRenderer;
import org.realisticworldgen.fabric.fauna.Hornbill;
import org.realisticworldgen.fabric.fauna.HornbillContent;
/** Check the encounter and its client animation in a small forest clearing. */
public final class HornbillClientTest implements FabricClientGameTest {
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
            server.runCommand("difficulty normal");
            server.runCommand("time set noon");
            server.runCommand("weather clear");
            server.runCommand("tp @a "+(x-8.5)+" "+y+" "+(z+.5));
            var log=pos.offset(3,0,0);
            var fruit=pos.offset(-4,5,0);
            server.runCommand("fill "+(x+3)+" "+y+" "+z+" "+(x+3)+" "+(y+6)+" "+z+" minecraft:oak_log");
            server.runCommand("setblock "+(x-4)+" "+(y+5)+" "+z+" minecraft:cherry_leaves[persistent=true]");
            var bird=server.computeOnServer(s->{
                var level=s.overworld();
                var a=HornbillContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                a.snapTo(x+.5,y,z+.5,90,0);
                // The leaf scan spans several goal ticks. Hold the starting point until the
                // bird picks a nest so a random ground stroll cannot move the scan window.
                a.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
                if(!level.addFreshEntity(a))throw new AssertionError("Add");
                return a;
            });
            boolean launched=false;
            int seen=0;
            for(int t=0;t<350;t+=2) {
                context.waitTicks(2);
                if(!launched)launched=server.computeOnServer(s->{
                    if(bird.nest()==null)return false;
                    bird.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(.23);
                    return true;
                });
                seen|=context.computeOnClient(c->{
                    var a=(Hornbill)c.level.getEntity(bird.getId());
                    if(a==null)return 0;
                    var renderer=(HornbillRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                    var state=renderer.createRenderState(a,.75F);
                    if(state.tree==null||state.fly<.87F)return 0;
                    if(state.tree.getX()!=log.getX()||state.tree.getZ()!=log.getZ())throw new AssertionError("Tree");
                    return switch(state.action) {
                        case Hornbill.PICK -> a.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(fruit))<4?1:0;
                        case Hornbill.BACK -> state.carrying?2:0;
                        case Hornbill.PASS -> state.offer>.73F&&state.carrying?4:0;
                        case Hornbill.EMPTY -> !state.carrying?8:0;
                        default -> 0;
                    };
                });
                if(seen==15&&server.computeOnServer(s->bird.nest()==null&&bird.onGround()))break;
            }
            int count=server.computeOnServer(s->bird.deliveries());
            if(!launched||count!=1||seen!=15||!server.computeOnServer(s->bird.nest()==null&&bird.onGround()&&
                    s.overworld().getBlockState(log.above(3)).is(net.minecraft.world.level.block.Blocks.OAK_LOG)&&
                    s.overworld().getBlockState(fruit).is(net.minecraft.world.level.block.Blocks.CHERRY_LEAVES)))
                throw new AssertionError("Delivery "+count+" stages="+seen+" launched="+launched+" at="+bird.position());
            System.out.println("HORNBILL_NEST fed=1 cherry=true seal=true intact=true");
        }
        System.out.println("HORNBILL_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
