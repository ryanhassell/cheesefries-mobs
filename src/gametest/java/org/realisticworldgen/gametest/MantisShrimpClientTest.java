package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.MantisShrimpRenderer;
import org.realisticworldgen.fabric.fauna.MantisShrimp;
import org.realisticworldgen.fabric.fauna.MantisShrimpContent;
/** Check the encounter and its client animation on a submerged shelf. */
public final class MantisShrimpClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+(x-11)+" "+(y-2)+" "+(z-11)+" "+(x+11)+" "+(y+18)+" "+(z+11)+" minecraft:glass");
            server.runCommand("fill "+(x-10)+" "+(y-1)+" "+(z-10)+" "+(x+10)+" "+(y+18)+" "+(z+10)+" minecraft:water");
            server.runCommand("tp @a "+(x+.5)+" "+(y+6)+" "+(z-4.5));
            server.runCommand("time set noon");
            server.runCommand("weather clear");
            server.runCommand("fill "+(x-10)+" "+(y-1)+" "+(z-10)+" "+(x+10)+" "+(y-1)+" "+(z+10)+" minecraft:sand");
            server.runCommand("tp @a "+(x+.5)+" "+(y+2)+" "+(z-4.5));
            context.waitTicks(12);
            server.runCommand("gamerule minecraft:mob_griefing false");
            var site=pos.east();
            var shrimp=server.computeOnServer(s->{
                var level=s.overworld();
                if(org.realisticworldgen.fabric.fauna.ArcherfishTargets.griefing(level))throw new AssertionError("Game rule");
                var shells=org.realisticworldgen.fabric.SeaShellsBlock.laid(2,true,level.getRandom());
                level.setBlock(site,shells,3);
                for(int i=0;i<2;i++) {
                    var f=net.minecraft.world.entity.EntityTypes.COD.create(level,EntitySpawnReason.NATURAL);
                    f.snapTo(x+1.8,y+.52,z+(i==0?-1:2),0,0);
                    f.setNoAi(true);
                    f.setNoGravity(true);
                    level.addFreshEntity(f);
                }
                var a=MantisShrimpContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                a.snapTo(x+.5,y,z+.5,-90,0);
                a.setPersistenceRequired();
                if(!level.addFreshEntity(a))throw new AssertionError("Shrimp");
                return a;
            });
            context.waitTicks(28);
            if(!server.computeOnServer(s->shrimp.action()==0&&s.overworld().getBlockState(site)
                    .getValue(org.realisticworldgen.fabric.SeaShellsBlock.SHELLS)==2))throw new AssertionError("Protected pile");
            server.runCommand("gamerule minecraft:mob_griefing true");
            int seen=0;
            for(int i=0;i<180&&seen!=7;i++) {
                context.waitTicks(1);
                seen|=context.computeOnClient(c->{
                    var a=(MantisShrimp)c.level.getEntity(shrimp.getId());
                    if(a==null)return 0;
                    var state=((MantisShrimpRenderer)c.getEntityRenderDispatcher().getRenderer(a)).createRenderState(a,.5F);
                    return (Math.abs(state.right-state.left)>20?1:0)|(state.step>16&&state.step<26?2:0)
                            |(state.step>=28&&state.step<=33?4:0);
                });
            }
            if(seen!=7||!server.computeOnServer(s->s.overworld().getBlockState(site)
                    .getValue(org.realisticworldgen.fabric.SeaShellsBlock.SHELLS)==1&&s.overworld().getFluidState(site).isSource()))
                throw new AssertionError("Club "+seen+" "+shrimp.position()+" "+shrimp.action());
            System.out.println("CLUB_STRIKE independent=true protected=true shells=1 water=true");
        }
        System.out.println("CLUB_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
