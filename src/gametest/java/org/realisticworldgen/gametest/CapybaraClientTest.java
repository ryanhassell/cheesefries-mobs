package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.CapybaraRenderer;
import org.realisticworldgen.fabric.fauna.Capybara;
import org.realisticworldgen.fabric.fauna.CapybaraContent;
/** Check the encounter and its client animation in a two-block-deep channel. */
public final class CapybaraClientTest implements FabricClientGameTest {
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
            server.runCommand("time set 12000");
            server.runCommand("weather clear");
            server.runCommand("tp @a "+(x-8.5)+" "+y+" "+(z+.5));
            server.runCommand("fill "+(x-1)+" "+(y-4)+" "+(z-5)+" "+(x+13)+" "+(y-2)+" "+(z+5)+" minecraft:dirt");
            server.runCommand("fill "+(x+1)+" "+(y-2)+" "+(z-4)+" "+(x+6)+" "+(y-1)+" "+(z+4)+" minecraft:water");
            var animal=server.computeOnServer(s->{
                var a=CapybaraContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                a.snapTo(x-.5,y,z+.5,0,0);
                a.setPersistenceRequired();
                if(!s.overworld().addFreshEntity(a))throw new AssertionError("Capybara");
                return a;
            });
            int seen=0;
            for(int i=0;i<209;i++) {
                context.waitTicks(1);
                seen|=context.computeOnClient(c->{
                    var a=(Capybara)c.level.getEntity(animal.getId());
                    if(a==null)return 0;
                    var model=(CapybaraRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                    var state=model.createRenderState(a,.5F);
                    return state.wet>.82&&state.soak>.72?1:0;
                });
                seen|=server.computeOnServer(s->{
                    int value=0;
                    if(animal.stage()==2&&animal.isInWater()&&animal.getY()>y-.89&&animal.getY()<y-.41)value|=2;
                    if(animal.stage()==3)value|=4;
                    if(animal.stage()==0&&animal.onGround()&&!animal.isInWater()&&animal.getX()<x+1)value|=8;
                    return value;
                });
                if((seen&4)==0)seen&=7;
                if(i%18==0)System.out.println("BATHE_STEP "+i+" "+seen+" "+animal.stage()+" "+animal.position()+" "+pos);
                if(seen==15)break;
            }
            if(seen!=15||!server.computeOnServer(s->animal.getHealth()==animal.getMaxHealth()))
                throw new AssertionError("Capybara "+seen+" "+animal.position()+" "+pos);
            System.out.println("BATHE_TRIP float=true dusk=true return=true healthy=true landed=true");
        }
        System.out.println("BATHE_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
