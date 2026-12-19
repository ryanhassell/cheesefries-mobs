package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.VultureRenderer;
import org.realisticworldgen.fabric.fauna.Vulture;
import org.realisticworldgen.fabric.fauna.VultureContent;
/** Check the encounter and its client animation among the rocks. */
public final class VultureClientTest implements FabricClientGameTest {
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
            server.runCommand("setblock "+x+" "+(y-1)+" "+z+" minecraft:stone");
            server.runCommand("setblock "+(x-1)+" "+(y-1)+" "+z+" minecraft:iron_ore");
            server.runCommand("setblock "+(x-2)+" "+(y-1)+" "+z+" minecraft:water");
            var bird=server.computeOnServer(s->{
                var level=s.overworld();
                var a=VultureContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                a.snapTo(x+.5,y,z+.5,0,0);
                a.setPersistenceRequired();
                a.setHealth(10);
                a.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
                if(!level.addFreshEntity(a))throw new AssertionError("Vulture");
                return a;
            });
            context.waitTicks(17);
            if(!context.computeOnClient(c->{
                var v=(Vulture)c.level.getEntity(bird.getId());
                if(v==null)return false;
                var renderer=(VultureRenderer)c.getEntityRenderDispatcher().getRenderer(v);
                return renderer.getTextureLocation(renderer.createRenderState(v,.5F)).getPath().endsWith("vulture_ochre.png");
            }))throw new AssertionError("Bath "+bird.stained()+" "+bird.position()+" "+bird.onGround());
            server.runCommand("setblock "+(x-1)+" "+(y-1)+" "+z+" minecraft:red_sandstone");
            context.waitTicks(62);
            if(server.computeOnServer(s->bird.stained()))throw new AssertionError("Stale");
            var stack=server.computeOnServer(s->{
                var item=new net.minecraft.world.entity.item.ItemEntity(s.overworld(),x+.5,y+.1,z+.5,
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BONE,2));
                item.setDeltaMovement(0,0,0);
                if(!s.overworld().addFreshEntity(item))throw new AssertionError("Bone");
                return item;
            });
            int seen=0;
            for(int i=0;i<216;i++) {
                context.waitTicks(1);
                seen|=server.computeOnServer(s->{
                    int bits=bird.getMainHandItem().is(net.minecraft.world.item.Items.BONE)?1:0;
                    if(bird.getY()>y+9)bits|=2;
                    if(bird.action()==Vulture.OPEN&&bird.getMainHandItem().isEmpty())bits|=4;
                    if(bird.getHealth()==13&&bird.onGround())bits|=8;
                    return bits;
                });
                if((seen&16)==0&&(seen&1)!=0&&context.computeOnClient(c->{
                    var v=(Vulture)c.level.getEntity(bird.getId());
                    if(v==null)return false;
                    var r=(VultureRenderer)c.getEntityRenderDispatcher().getRenderer(v);
                    return !v.getMainHandItem().isEmpty()&&r.createRenderState(v,.5F).lift>.79;
                }))seen|=16;
                if(seen==31)break;
            }
            if(seen!=31||!server.computeOnServer(s->pos.below().equals(bird.stone())&&stack.getItem().getCount()==1
                    &&s.overworld().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(pos).inflate(2),i->i.getItem().is(net.minecraft.world.item.Items.BONE_MEAL)
                    &&i.getItem().getCount()==3).size()==1))
                throw new AssertionError("Drop "+seen+" "+bird.position()+" "+bird.stone()+" "+stack.getItem());
            System.out.println("VULTURE_DROP stain=true clear=true carry=1 cracked=3 landed=true");
        }
        System.out.println("VULTURE_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
