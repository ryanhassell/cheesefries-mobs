package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.PuffinRenderer;
import org.realisticworldgen.fabric.fauna.Puffin;
import org.realisticworldgen.fabric.fauna.PuffinContent;
/** Check the encounter and its client animation on the water. */
public final class PuffinClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+(x+3)+" "+(y-1)+" "+(z-5)+" "+(x+12)+" "+(y-1)+" "+(z+5)+" minecraft:air");
            server.runCommand("fill "+(x+3)+" "+(y-9)+" "+(z-5)+" "+(x+12)+" "+(y-6)+" "+(z+5)+" minecraft:stone");
            server.runCommand("fill "+(x+4)+" "+(y-8)+" "+(z-4)+" "+(x+11)+" "+(y-6)+" "+(z+4)+" minecraft:water");
            server.runCommand("fill "+(x-2)+" "+y+" "+(z-1)+" "+(x-1)+" "+(y+1)+" "+(z+1)+" minecraft:dirt");
            var fish=server.computeOnServer(s->{
                var level=s.overworld();
                var all=new net.minecraft.world.entity.animal.fish.AbstractFish[5];
                for(int i=0;i<5;i++) {
                    var a=net.minecraft.world.entity.EntityTypes.COD.create(level,EntitySpawnReason.NATURAL);
                    a.snapTo(x+7.5,y-6.25,z+.5+(i-2)*.98,0,0);
                    a.setNoAi(true);
                    a.setNoGravity(true);
                    if(i==0)a.setFromBucket(true);
                    if(i==4)a.setCustomName(net.minecraft.network.chat.Component.literal("Sprat"));
                    if(!level.addFreshEntity(a))throw new AssertionError("Fish");
                    all[i]=a;
                }
                level.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING,true,s);
                return all;
            });
            var bird=server.computeOnServer(s->{
                var level=s.overworld();
                var a=PuffinContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                a.setUUID(java.util.UUID.fromString("40183788-c313-441f-8000-0000000003e8"));
                a.snapTo(x+.5,y,z+.5,-90,0);
                a.setPersistenceRequired();
                if(!level.addFreshEntity(a))throw new AssertionError("Puffin");
                return a;
            });
            int seen=0;
            for(int i=0;i<237;i++) {
                context.waitTicks(1);
                seen|=context.computeOnClient(c->{
                    var a=(Puffin)c.level.getEntity(bird.getId());
                    if(a==null)return 0;
                    var renderer=(PuffinRenderer)c.getEntityRenderDispatcher().getRenderer(a);
                    var state=renderer.createRenderState(a,.5F);
                    if(!renderer.getTextureLocation(state).getPath().endsWith("puffin_brown.png"))
                        throw new AssertionError("Brown puffin");
                    return (state.fly>.7?1:0)|(state.plunge>.77?2:0)|(state.count==3?4:0)|(state.bow>.65?8:0);
                });
                if(seen==15&&server.computeOnServer(s->bird.stage()==Puffin.REST))break;
            }
            if(seen!=15||!server.computeOnServer(s->fish[0].isAlive()&&fish[4].isAlive()&&bird.fish()==0
                    &&!fish[1].isAlive()&&!fish[2].isAlive()&&!fish[3].isAlive()&&bird.blockPosition().equals(pos)
                    &&pos.west().equals(bird.nest())&&s.overworld().getBlockState(pos.west()).isAir()))
                throw new AssertionError("Fishing "+seen+" "+bird.position()+" "+bird.nest()+" "+bird.fish()+" "+bird.stage());
            System.out.println("PUFF_TRIP dive=true fish=3 returned=true burrow=true safe=2 brown=true");
        }
        System.out.println("PUFF_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
