package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.SpringbokRenderer;
import org.realisticworldgen.fabric.fauna.Springbok;
import org.realisticworldgen.fabric.fauna.SpringbokContent;

/** One observer triggers three staggered leaps. The fourth animal has too little headroom. */
public final class SpringbokClientTest implements FabricClientGameTest {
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
            server.runCommand("tp @a "+(x-10.5)+" "+y+" "+(z+.5));
            server.runCommand("fill "+(x-3)+" "+(y+2)+" "+(z+4)+" "+(x-1)+" "+(y+2)+" "+(z+6)+" minecraft:stone");
            var herd=server.computeOnServer(s->{
                var level=s.overworld();
                var group=new Springbok[4];
                for(int i=0;i<4;i++) {
                    var animal=SpringbokContent.TYPE.create(level,EntitySpawnReason.COMMAND);
                    if(animal==null)throw new AssertionError("No springbok");
                    animal.snapTo(i==3?x-1.5:x-6.5+i*5,y,i==3?z+5.5:z+.5,90,0);
                    animal.setUUID(new java.util.UUID(1081+i,Long.MIN_VALUE+1000+i));
                    if(i==0) {
                        animal.addTag(org.realisticworldgen.fabric.mob.LandStock.TAG);
                        if(animal.shouldBeSaved())throw new AssertionError("Unclaimed animal");
                        animal.setCustomName(net.minecraft.network.chat.Component.literal("Juniper"));
                        if(!animal.shouldBeSaved())throw new AssertionError("Named animal");
                    }
                    // Keep the control beneath the 3x3 roof until the alarm reaches it.
                    // Pronk sets its own vertical impulse, independent of walking speed.
                    if(i==3)animal.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
                    animal.setPersistenceRequired();
                    if(!level.addFreshEntity(animal))throw new AssertionError("Group");
                    group[i]=animal;
                }
                return group;
            });
            context.waitTicks(4);
            server.runCommand("gamemode survival @a");
            int[] start={-1,-1,-1,-1};
            boolean[] watched=new boolean[2];
            double[] height=new double[4];
            boolean raised=false;
            for(int i=0;i<52;i++) {
                context.waitTicks(1);
                server.runOnServer(s->{
                    for(int j=0;j<4;j++) {
                        var animal=herd[j];
                        if((j==1||j==2)&&start[j]<0&&animal.onGround()&&!animal.pronking()) {
                            var gaze=animal.getLookControl().getWantedPosition();
                            var leader=herd[j-1];
                            if(leader.pronking()&&gaze.y()>animal.getEyeY()+.2
                                    &&Math.abs(gaze.x()-leader.getX())<.25&&Math.abs(gaze.z()-leader.getZ())<.25)
                                watched[j-1]=true;
                        }
                        height[j]=Math.max(height[j],animal.getY()-y);
                        if(animal.pronking()&&start[j]<0)start[j]=s.getTickCount();
                    }
                });
                if(!raised&&height[0]>1) {
                    raised=context.computeOnClient(c->{
                        var first=(Springbok)c.level.getEntity(herd[0].getId());
                        var second=(Springbok)c.level.getEntity(herd[1].getId());
                        var renderer=(SpringbokRenderer)c.getEntityRenderDispatcher().getRenderer(first);
                        var state=renderer.createRenderState(first,.5F);
                        if(!renderer.getTextureLocation(state).getPath().endsWith("/springbok_black.png")
                                ||!renderer.getTextureLocation(renderer.createRenderState(second,.5F)).getPath().endsWith("/springbok.png"))
                            throw new AssertionError("Coats");
                        return state.flare>.65F;
                    });
                }
            }
            String result=" starts="+java.util.Arrays.toString(start)+" heights="+java.util.Arrays.toString(height);
            if(!watched[0]||!watched[1])
                throw new AssertionError("Grounded followers missed the signal "+java.util.Arrays.toString(watched)+result);
            if(!raised||start[0]<0||start[1]<=start[0]||start[2]<=start[1]||start[3]>=0||height[3]>.05)
                throw new AssertionError("Wave "+raised+result);
            for(int i=0;i<3;i++)if(height[i]<1.45||height[i]>2.55)throw new AssertionError("Height "+result);
            if(!server.computeOnServer(s->java.util.Arrays.stream(herd).allMatch(a->!a.pronking()&&a.onGround()
                    &&a.getHealth()==a.getMaxHealth())))throw new AssertionError("Landing");
            System.out.println("SPRINGBOK_WAVE landed=true roof=true coats=2"+result);
        }
        System.out.println("SPRINGBOK_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
