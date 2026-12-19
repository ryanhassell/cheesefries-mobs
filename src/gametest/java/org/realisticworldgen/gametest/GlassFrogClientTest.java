package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.GlassFrogRenderer;
import org.realisticworldgen.fabric.fauna.GlassFrog;
import org.realisticworldgen.fabric.fauna.GlassFrogContent;
/** Check the encounter and its client animation in a shallow pool. */
public final class GlassFrogClientTest implements FabricClientGameTest {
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
            server.runCommand("setblock "+(x+3)+" "+(y+3)+" "+z+" minecraft:oak_leaves[persistent=true]");
            server.runCommand("setblock "+(x-10)+" "+(y+3)+" "+z+" minecraft:oak_leaves[persistent=true]");
            var adults=server.computeOnServer(s->{
                var level=s.overworld();
                GlassFrog[] frogs=new GlassFrog[2];
                for(int i=0;i<2;i++) {
                    var a=GlassFrogContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                    a.snapTo(x+(i==0?.5:-11.5),y,z+.5,0,0);
                    a.setPersistenceRequired();
                    if(!level.addFreshEntity(a))throw new AssertionError("Frog");
                    frogs[i]=a;
                }
                return frogs;
            });
            context.waitTicks(34);
            if(!context.computeOnClient(c->{
                var frog=(GlassFrog)c.level.getEntity(adults[0].getId());
                if(frog==null)return false;
                var model=(GlassFrogRenderer)c.getEntityRenderDispatcher().getRenderer(frog);
                return model.createRenderState(frog,.5F).guard>.8F;
            }))throw new AssertionError("Clutch not visible "+adults[0].position()+" "+adults[0].guarding());
            server.runCommand("setblock "+(x+3)+" "+(y+3)+" "+z+" minecraft:air");
            context.waitTicks(12);
            if(server.computeOnServer(s->adults[0].guarding()||adults[1].guarding()))throw new AssertionError("No branch");
            server.computeOnServer(s->{
                adults[0].discard();
                adults[0]=GlassFrogContent.TYPE.create(s.overworld(),EntitySpawnReason.NATURAL);
                adults[0].snapTo(x+.5,y,z+.5,0,0);
                adults[0].setPersistenceRequired();
                if(!s.overworld().addFreshEntity(adults[0]))throw new AssertionError("New guard");
                return true;
            });
            server.runCommand("setblock "+(x+3)+" "+(y+3)+" "+z+" minecraft:oak_leaves[persistent=true]");
            int seen=0;
            for(int i=0;i<340;i++) {
                context.waitTicks(1);
                seen|=server.computeOnServer(s->{
                    if(adults[1].guarding())throw new AssertionError("Dry clutch");
                    int state=adults[0].guarding()?1:0;
                    var young=s.overworld().getEntitiesOfClass(GlassFrog.class,new net.minecraft.world.phys.AABB(pos).inflate(20),a->a.isBaby());
                    if(young.size()==2) {
                        if(young.stream().allMatch(a->a.getY()>y+.25))state|=2;
                        if(young.stream().allMatch(a->a.isInWater()))state|=4;
                    }
                    return state;
                });
                if(seen==7)break;
            }
            if(seen!=7)throw new AssertionError("Hatch "+seen+" "+adults[0].position()+" "+adults[0].getAge());
            context.waitTicks(15);
            var child=server.computeOnServer(s->s.overworld().getEntitiesOfClass(GlassFrog.class,
                    new net.minecraft.world.phys.AABB(pos).inflate(20),a->a.isBaby()).getFirst());
            server.computeOnServer(s->{child.setAge(-4);return true;});
            context.waitTicks(12);
            if(!context.computeOnClient(c->{
                var frog=(GlassFrog)c.level.getEntity(child.getId());
                return frog!=null&&!frog.isBaby();
            }))throw new AssertionError("Metamorphosis");
            System.out.println("CLUTCH_DROP interrupted=true dry=false hatch=2 water=2 grew=true");
        }
        System.out.println("CLUTCH_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
