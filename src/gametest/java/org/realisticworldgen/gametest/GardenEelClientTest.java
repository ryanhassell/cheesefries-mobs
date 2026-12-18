package org.realisticworldgen.gametest;

import java.util.ArrayList;
import java.util.Arrays;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.GardenEelRenderer;
import org.realisticworldgen.fabric.fauna.GardenEel;
import org.realisticworldgen.fabric.fauna.GardenEelContent;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock;

/** A swimmer approaches three burrows in a line, holds still, then leaves the water. */
public final class GardenEelClientTest implements FabricClientGameTest {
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
            server.runCommand("fill "+(x-5)+" "+(y-2)+" "+(z-5)+" "+(x+7)+" "+(y-2)+" "+(z+5)+" minecraft:stone");
            server.runCommand("fill "+(x-5)+" "+(y-1)+" "+(z-5)+" "+(x+7)+" "+(y-1)+" "+(z+5)+" minecraft:sand");
            server.runCommand("fill "+(x-5)+" "+y+" "+(z-5)+" "+(x+7)+" "+(y+6)+" "+(z+5)+" minecraft:water");
            server.runCommand("tp @a "+x+" "+(y+8)+" "+z);
            var patch=server.computeOnServer(s->{
                var level=s.overworld();
                var row=SmallFaunaStock.byId("spotted_garden_eel");
                if(row==null||row.type()!=GardenEelContent.TYPE||!row.accepts.accepts(level,pos))
                    throw new AssertionError("Missing stock or sand");
                var cells=SmallFaunaStock.choose(row,6,level.getRandom(),()->pos,p->row.accepts.accepts(level,p));
                if(cells.size()<4||cells.size()!=cells.stream().distinct().count()
                        ||!SmallFaunaStock.choose(row,6,level.getRandom(),()->pos,pos::equals).isEmpty())
                    throw new AssertionError("Shared burrows");
                var group=new ArrayList<GardenEel>();
                for(int i=0;i<3;i++) {
                    var eel=GardenEelContent.TYPE.create(level,EntitySpawnReason.COMMAND);
                    if(eel==null)throw new AssertionError("Missing eel");
                    eel.snapTo(x+.5+2*i,y,z+.5,0,0);
                    if(!level.addFreshEntity(eel))throw new AssertionError("No eel");
                    group.add(eel);
                }
                if(row.accepts.accepts(level,pos))throw new AssertionError("Occupied burrow");
                return group;
            });
            context.waitTicks(14);
            server.runCommand("tp @a "+(x-1.5)+" "+(y+.3)+" "+(z+.5));
            int[] first={-1,-1,-1};
            for(int i=0;i<45;i++) {
                context.waitTicks(1);
                boolean[] buried=server.computeOnServer(s->new boolean[]{
                        patch.get(0).hidden(),patch.get(1).hidden(),patch.get(2).hidden()});
                for(int j=0;j<3;j++)if(buried[j]&&first[j]<0)first[j]=i;
            }
            System.out.println("EEL_WAVE "+Arrays.toString(first));
            if(first[0]<0||first[0]>=first[1]||first[1]>=first[2])throw new AssertionError("Missing wave");
            context.runOnClient(client->{
                int hidden=0;
                for(var e:client.level.entitiesForRendering())if(e instanceof GardenEel eel) {
                    var renderer=(GardenEelRenderer)client.getEntityRenderDispatcher().getRenderer(eel);
                    var state=renderer.createRenderState(eel,.5F);
                    if(state.extension==0&&eel.getBbHeight()<.1F&&!eel.isPickable()&&renderer.getTextureLocation(state).getPath()
                            .endsWith("spotted_garden_eel.png"))hidden++;
                }
                if(hidden!=3)throw new AssertionError("Hidden on client "+hidden);
            });
            server.runCommand("setblock "+x+" "+(y-1)+" "+z+" minecraft:stone");
            context.waitTicks(8);
            if(!server.computeOnServer(s->!patch.getFirst().hidden()&&patch.get(1).hidden()))
                throw new AssertionError("Sand removed");
            server.runCommand("tp @a "+(x+12)+" "+(y+8)+" "+z);
            context.waitTicks(115);
            server.runOnServer(s->{
                var observer=world.getConnection().getServerPlayer();
                System.out.println("EEL_RETURN observer="+observer.position()+" swimming="+observer.isInWater());
                for(var eel:patch)System.out.println("EEL_CHECK "+eel.position()+" alive="+eel.isAlive()+
                        " open="+eel.extension(1)+" pick="+eel.isPickable());
            });
            if(!server.computeOnServer(s->patch.stream().allMatch(e->e.isAlive()&&e.isPickable()&&e.getBbHeight()>.7F&&e.extension(1)==1)))
                throw new AssertionError("Never emerged");
            System.out.println("EEL_PATCH skin=true unburied=true open=3");
        }
        System.out.println("EEL_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
