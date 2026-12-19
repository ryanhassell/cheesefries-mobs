package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.MountainGoatRenderer;
import org.realisticworldgen.fabric.fauna.MountainGoat;
import org.realisticworldgen.fabric.fauna.MountainGoatContent;
/** Check the encounter and its client animation among the rocks. */
public final class MountainGoatClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+(x-1)+" "+(y-1)+" "+(z+1)+" "+(x+9)+" "+(y-1)+" "+(z+4)+" minecraft:air");
            server.runCommand("fill "+(x+2)+" "+y+" "+(z-3)+" "+(x+8)+" "+y+" "+z+" minecraft:stone");
            server.runCommand("fill "+(x+5)+" "+(y+1)+" "+(z-3)+" "+(x+8)+" "+(y+1)+" "+z+" minecraft:stone");
            var goats=server.computeOnServer(s->{
                var level=s.overworld();
                MountainGoat[] family=new MountainGoat[2];
                for(int i=0;i<2;i++) {
                    var a=MountainGoatContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                    a.snapTo(x+.5-i,y,z+.5,0,0);
                    a.setBaby(i==1);
                    a.setPersistenceRequired();
                    if(!level.addFreshEntity(a))throw new AssertionError("Family");
                    family[i]=a;
                }
                return family;
            });
            int seen=0;
            for(int i=0;i<160;i++) {
                context.waitTicks(1);
                seen|=server.computeOnServer(s->{
                    var a=goats[0];
                    var k=goats[1];
                    if(Math.min(a.getY(),k.getY())<y-.2)throw new AssertionError("Fall");
                    return (a.edging()!=0?1:0)|(k.edging()!=0?2:0)
                            |(a.getY()>y+1.9&&a.onGround()?4:0)|(k.getY()>y+1.9&&k.onGround()?8:0);
                });
                if((seen&16)==0&&i>8&&context.computeOnClient(c->{
                    var kid=(MountainGoat)c.level.getEntity(goats[1].getId());
                    if(kid==null)return false;
                    var renderer=(MountainGoatRenderer)c.getEntityRenderDispatcher().getRenderer(kid);
                    var state=renderer.createRenderState(kid,.5F);
                    return renderer.getTextureLocation(state).getPath().endsWith("mountain_goat_kid.png")
                            &&state.isBaby&&Math.abs(state.lean)>.46;
                }))seen|=16;
                if(seen==31)break;
            }
            if(seen!=31)throw new AssertionError("Climb "+seen+" "+goats[0].position()+" "+goats[1].position());
            System.out.println("GOAT_LEDGE climbed=2 kid=true lean=true");
        }
        System.out.println("GOAT_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
