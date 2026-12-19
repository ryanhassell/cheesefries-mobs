package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.FishingCatRenderer;
import org.realisticworldgen.fabric.fauna.FishingCat;
import org.realisticworldgen.fabric.fauna.FishingCatContent;
/** Check the encounter and its client animation in a shallow pool. */
public final class FishingCatClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+(x-1)+" "+(y-4)+" "+(z-5)+" "+(x+13)+" "+(y-2)+" "+(z+5)+" minecraft:dirt");
            server.runCommand("fill "+(x+1)+" "+(y-2)+" "+(z-4)+" "+(x+12)+" "+(y-1)+" "+(z+4)+" minecraft:water");
            var fish=server.computeOnServer(s->{
                var level=s.overworld();
                var all=new net.minecraft.world.entity.animal.fish.AbstractFish[3];
                for(int i=0;i<3;i++) {
                    var a=net.minecraft.world.entity.EntityTypes.COD.create(level,EntitySpawnReason.NATURAL);
                    a.snapTo(x+1.44,y-.38,z+.5+(i==1?1:i==2?-1:0),0,0);
                    a.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
                    if(i!=0)a.setNoGravity(true);
                    if(i==1)a.setFromBucket(true);
                    if(i==2)a.setCustomName(net.minecraft.network.chat.Component.literal("Sprat"));
                    if(!level.addFreshEntity(a))throw new AssertionError("Cod");
                    all[i]=a;
                }
                return all;
            });
            var cat=server.computeOnServer(s->{
                var a=FishingCatContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                a.snapTo(x+.5,y,z+.5,0,0);
                a.setPersistenceRequired();
                if(!s.overworld().addFreshEntity(a))throw new AssertionError("Cat");
                return a;
            });
            int seen=0;
            for(int i=0;i<110;i++) {
                context.waitTicks(1);
                seen|=context.computeOnClient(c->{
                    var a=(FishingCat)c.level.getEntity(cat.getId());
                    if(a==null)return 0;
                    var model=(FishingCatRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                    var state=model.createRenderState(a,.5F);
                    return state.tap>.61?1:state.hook>.71?2:0;
                });
                if((seen&2)>0&&(seen&1)==0)throw new AssertionError("Hook before tap");
                seen|=server.computeOnServer(s->fish[0].getX()<x+1&&fish[0].getY()>=y&&!fish[0].isInWater()?4:0);
                if(seen==7)break;
            }
            if(seen!=7||!server.computeOnServer(s->fish[1].isAlive()&&fish[1].isInWater()&&fish[2].isAlive()&&fish[2].isInWater()))
                throw new AssertionError("Fish "+seen+" "+cat.position()+" "+fish[0].position()+" "+fish[1].position()+" "+fish[2].position());
            System.out.println("HOOK_LAND rightTap=true leftHook=true dry=true named=true bucket=true");
        }
        System.out.println("HOOK_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
