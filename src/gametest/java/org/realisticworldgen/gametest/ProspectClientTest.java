package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import org.realisticworldgen.client.BowerbirdRenderer;
import org.realisticworldgen.fabric.fauna.Bowerbird;
import org.realisticworldgen.fabric.fauna.BowerbirdContent;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import org.realisticworldgen.fabric.fauna.AntContent;
import org.realisticworldgen.fabric.fauna.AntTrail;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.item.ItemEntity;

/** Exercise the display and a powered escape in the same world. */
public final class ProspectClientTest implements FabricClientGameTest {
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
            server.runCommand("setblock "+(x+1)+" "+(y-1)+" "+z+" minecraft:copper_ore");
            var bird=server.computeOnServer(s->{
                var level=s.overworld();
                var male=BowerbirdContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                male.setUUID(new java.util.UUID(3107,224));
                male.snapTo(x+.5,y,z+.5,0,0);
                if(!level.addFreshEntity(male))throw new AssertionError("Male");
                return male;
            });
            var blue=server.computeOnServer(s->{
                var level=s.overworld();
                var item=new ItemEntity(level,x+1.35,y,z-.4,new ItemStack(Items.CORNFLOWER,3));
                item.setDeltaMovement(0,0,0);
                if(!level.addFreshEntity(item))throw new AssertionError("Flower");
                return item;
            });
            context.waitTicks(81);
            int count=server.computeOnServer(s->bird.twigs());
            if(count<3||count>9)throw new AssertionError("Construction "+count);
            // The hen seeks out completed avenues. Introduce her after the twelfth twig
            // so she cannot randomly walk away before the display starts.
            for(int i=0;i<75&&server.computeOnServer(s->bird.twigs()<12);i++)context.waitTicks(2);
            if(!server.computeOnServer(s->bird.twigs()==12))throw new AssertionError("Unfinished avenue");
            server.runOnServer(s->{
                var level=s.overworld();
                var hen=BowerbirdContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                hen.setUUID(new java.util.UUID(3107,225));
                hen.snapTo(x+.5,y,z+2.5,0,0);
                if(!level.addFreshEntity(hen))throw new AssertionError("Hen");
            });
            // The male alternates between arranging the token, displaying and resting.
            boolean danced=false;
            for(int i=0;i<90;i++) {
                context.waitTicks(2);
                if(server.computeOnServer(s->bird.courting()&&Math.hypot(blue.getX()-x-1.35,blue.getZ()-z+.4)>.37)
                        &&context.computeOnClient(c->{
                            var male=(Bowerbird)c.level.getEntity(bird.getId());
                            return male!=null&&male.dance>.85;
                        })) {
                    danced=true;
                    break;
                }
            }
            if(!danced)throw new AssertionError("No display after arranging flowers");

            double shift=server.computeOnServer(s->{
                if(bird.twigs()!=12||bird.stone()!=2||!bird.courting())throw new AssertionError("Bower "
                        +bird.twigs()+" "+bird.stone()+" "+bird.courting());
                if(bird.getZ()>z+.05||Math.abs(bird.getX()-x-.5)>.44)throw new AssertionError("Missed entrance "+bird.position());
                if(!blue.isAlive()||blue.getItem().getCount()!=3)throw new AssertionError("Lost flowers");
                return Math.hypot(blue.getX()-x-1.35,blue.getZ()-z+.4);
            });
            if(shift<.37)throw new AssertionError("Token "+shift);
            context.runOnClient(c->{
                var male=(Bowerbird)c.level.getEntity(bird.getId());
                var r=(BowerbirdRenderer)c.getEntityRenderDispatcher().getRenderer(male);
                var state=r.createRenderState(male,.5F);
                if(state.show<.72F||state.twigs!=12||!state.male||state.base==null)
                    throw new AssertionError("Dance "+state.show);
            });
            System.out.println("BOWER_SITE twigs=12 stone=2 dance=true stack=3 moved="+shift);
            server.runCommand("gamemode survival @a");
            server.runCommand("tp @a "+(x+1.5)+" "+y+" "+(z+.5));
            context.waitTicks(11);
            context.runOnClient(c->{
                var w=(Bowerbird)c.level.getEntity(bird.getId());
                var r=(BowerbirdRenderer)c.getEntityRenderDispatcher().getRenderer(w);
                var state=r.createRenderState(w,.5F);
                System.out.println("Bowerbird_FLIGHT height="+(w.getY()-y)+" spread="+state.fly);
                if(state.fly<.72F||!w.flyingAway()||w.getY()<y+1)throw new AssertionError("Flight");
            });
            context.waitTicks(60);
            server.runOnServer(s->{
                if(!bird.onGround()||bird.flyingAway()||bird.getHealth()<bird.getMaxHealth())
                    throw new AssertionError("Landing "+bird.position());
            });
            server.runCommand("gamemode creative @a");
            server.runCommand("gamerule minecraft:mob_griefing false");
            context.waitTicks(26);
            server.runOnServer(s->{
                if(bird.site()!=null||bird.stone()!=0)throw new AssertionError("Avenue survived mobGriefing false");
            });
            server.runCommand("gamerule minecraft:mob_griefing true");
            server.runCommand("time set noon");
            server.runCommand("weather clear");
            int seen=0;
            for(int[] site:new int[][]{{3920,-2192},{1232,-368},{-3920,2512},{-6624,2176}}) {
                server.runCommand("tp @a "+site[0]+" 208 "+site[1]);
                context.waitTicks(100);
                seen+=server.computeOnServer(s->{
                    var level=s.overworld();
                    int moundCount=0,loaded=0;
                    for(int i=-4;i<=4;i++)for(int j=-4;j<=4;j++) {
                        int cx=(site[0]>>4)+i,cz=(site[1]>>4)+j;
                        var chunk=level.getChunkSource().getChunkNow(cx,cz);
                        if(chunk==null)continue;
                        loaded++;
                        for(int ai=0;ai<16;ai++)for(int aj=0;aj<16;aj++) {
                            int h=org.realisticworldgen.fabric.Heights.top(chunk,net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,ai,aj);
                            var top=new BlockPos(cx*16+ai,h,cz*16+aj);
                            if(level.getBlockState(top).is(AntContent.MOUND)) {
                                System.out.println("ANT_SITE "+top+" "+level.getBiome(top).unwrapKey().orElseThrow().identifier());
                                moundCount++;
                            }
                        }
                    }
                    System.out.println("ANT_FIELD "+site[0]+" "+loaded+" "+moundCount);
                    return moundCount;
                });
                if(seen>0)break;
            }
            server.runCommand("tp @a "+(x+.5)+" "+y+" "+(z+.5));
            context.waitTicks(90);
            var hill=server.computeOnServer(s->{
                var level=s.overworld();
                var planet=org.realisticworldgen.fabric.mob.MobSpawns.planet(level);
                BlockPos nearest=null;
                for(int i=-4;i<=4;i++)for(int j=-4;j<=4;j++) {
                    int cx=(x>>4)+i,cz=(z>>4)+j;
                    if(!level.hasChunk(cx,cz))continue;
                    var site=org.realisticworldgen.fabric.fauna.AntHills.candidate(planet.seed,cx*16,cz*16);
                    if(site==null)continue;
                    var at=new BlockPos(site.x(),y,site.z());
                    if(nearest==null||at.distSqr(pos)<nearest.distSqr(pos))nearest=at;
                }
                System.out.println("ANT_TEST_CLEARING "+nearest);
                if(nearest==null)throw new AssertionError("No candidate");
                for(int i=-3;i<=3;i++)for(int j=-3;j<=3;j++)
                    level.setBlockAndUpdate(nearest.offset(i,-1,j),(i*i+j*j<=5?Blocks.COARSE_DIRT:Blocks.GRASS_BLOCK).defaultBlockState());
                level.setBlockAndUpdate(nearest,AntContent.MOUND.defaultBlockState().setValue(org.realisticworldgen.fabric.fauna.AntMoundBlock.GARNETS,3));
                return nearest;
            });
            server.runCommand("tp @a "+(hill.getX()+2.5)+" "+(hill.getY()+1)+" "+(hill.getZ()+.5));
            var area=new AABB(hill).inflate(3);
            context.waitTicks(121);
            int id=server.computeOnServer(s->{
                var ants=s.overworld().getEntitiesOfClass(AntTrail.class,area);
                if(ants.size()!=1)throw new AssertionError("Trails "+ants.size()+" "+hill);
                return ants.getFirst().getId();
            });
            context.runOnClient(c->{
                var ants=(AntTrail)c.level.getEntity(id);
                if(ants==null||!(c.getEntityRenderDispatcher().getRenderer(ants) instanceof org.realisticworldgen.client.FlatSpriteRenderer))
                    throw new AssertionError("Ant renderer");
            });
            server.runCommand("time set midnight");
            context.waitTicks(47);
            server.runOnServer(s->{
                var level=s.overworld();
                if(!level.getEntitiesOfClass(AntTrail.class,area).isEmpty())throw new AssertionError("Ants after dark");
                level.destroyBlock(hill,true);
                int garnets=0,seeds=0;
                for(var item:level.getEntitiesOfClass(ItemEntity.class,area)) {
                    var key=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item.getItem().getItem()).toString();
                    if(key.equals("realistic_worldgen:garnet"))garnets+=item.getItem().getCount();
                    if(key.equals("minecraft:wheat_seeds"))seeds+=item.getItem().getCount();
                }
                if(garnets!=3||seeds!=1)throw new AssertionError("Loot "+garnets+" "+seeds);
            });
            if(seen==0)throw new AssertionError("No natural mound in survey");
            System.out.println("ANT_TRAIL_OK renderer=true day=1 night=0 garnets=3 seeds=1");
        }
        System.out.println("BOWER_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
