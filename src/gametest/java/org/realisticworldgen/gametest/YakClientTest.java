package org.realisticworldgen.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.EquipmentSlot;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.fauna.SnowLeopardHunt;
import org.realisticworldgen.client.YakRenderer;
import org.realisticworldgen.fabric.fauna.Yak;
import org.realisticworldgen.fabric.fauna.YakContent;
/** Pack, shear and reload a yak, then check its client state. */
public final class YakClientTest implements FabricClientGameTest {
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
            var actor=server.computeOnServer(s->world.getConnection().getServerPlayer());
            server.runCommand("tp @a "+(x+.5)+" "+y+" "+(z+.5));
            var yak=server.computeOnServer(s->{
                var level=s.overworld();
                var bull=YakContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                var herd=bull.finalizeSpawn(level,level.getCurrentDifficultyAt(pos),EntitySpawnReason.NATURAL,null);
                if(!bull.bull()||bull.getBbWidth()>=1.4F||bull.getBbWidth()<1.37F||bull.canFreeze()
                        ||!bull.typeHolder().is(net.minecraft.tags.EntityTypeTags.POWDER_SNOW_WALKABLE_MOBS))
                    throw new AssertionError("Plateau bull "+bull.getBbWidth()+" "+bull.canFreeze());
                var cow=YakContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                cow.finalizeSpawn(level,level.getCurrentDifficultyAt(pos),EntitySpawnReason.NATURAL,herd);
                cow.setAge(0);
                cow.snapTo(x+.5,y,z+3.5,180,0);
                cow.addTag(LandStock.TAG);
                level.addFreshEntity(cow);
                if(cow.bull()||SnowLeopardHunt.fair(cow))throw new AssertionError("Adult");
                var calf=YakContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                calf.setBaby(true);
                if(!SnowLeopardHunt.fair(calf)||Math.abs(calf.getBbWidth()-.585F)>.001)
                    throw new AssertionError("Wild calf "+calf.getBbWidth());
                calf.setTamed(true);
                if(SnowLeopardHunt.fair(calf)||calf.readyForShearing())throw new AssertionError("Owned calf");
                var hand=InteractionHand.MAIN_HAND;
                actor.setItemInHand(hand,new ItemStack(Items.CHEST));
                cow.mobInteract(actor,hand);
                if(cow.hasChest())throw new AssertionError("Wild pack");
                actor.setItemInHand(hand,new ItemStack(Items.WHEAT,64));
                for(int i=0;i<64&&!cow.isTamed();i++)cow.mobInteract(actor,hand);
                if(!cow.isTamed()||!cow.isPersistenceRequired()||LandStock.stocked(cow)
                        ||cow.canUseSlot(EquipmentSlot.SADDLE)||actor.startRiding(cow))
                    throw new AssertionError("Taming");
                actor.setItemInHand(hand,new ItemStack(Items.CHEST));
                cow.mobInteract(actor,hand);
                if(!cow.hasChest()||cow.getInventorySize()!=15
                        ||!cow.getSlot(514).set(new ItemStack(Items.RAW_COPPER,37)))
                    throw new AssertionError("Chest "+cow.getInventorySize());
                actor.setItemInHand(hand,new ItemStack(Items.SHEARS));
                cow.mobInteract(actor,hand);
                int wool=level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        cow.getBoundingBox().inflate(3),it->it.getItem().is(Items.WOOL.brown())).stream()
                        .mapToInt(it->it.getItem().getCount()).sum();
                if(!cow.shorn()||cow.readyForShearing()||wool<1||wool>3)throw new AssertionError("Wool "+wool);
                var reporter=net.minecraft.util.ProblemReporter.DISCARDING;
                var out=net.minecraft.world.level.storage.TagValueOutput.createWithContext(reporter,cow.registryAccess());
                cow.save(out);
                var reloaded=YakContent.TYPE.create(level,EntitySpawnReason.LOAD);
                reloaded.load(net.minecraft.world.level.storage.TagValueInput.create(reporter,cow.registryAccess(),out.buildResult()));
                if(!reloaded.isTamed()||!reloaded.isPersistenceRequired()||!reloaded.shorn()||!reloaded.hasChest()
                        ||reloaded.getSlot(514).get().getCount()!=37||!reloaded.getSlot(514).get().is(Items.RAW_COPPER))
                    throw new AssertionError("Pack reload");
                actor.setItemInHand(hand,ItemStack.EMPTY);
                return cow;
            });
            context.waitTicks(30);
            if(!context.computeOnClient(c->{
                var animal=(Yak)c.level.getEntity(yak.getId());
                if(animal==null)return false;
                var renderer=(YakRenderer)c.getEntityRenderDispatcher().getRenderer(animal);
                var state=renderer.createRenderState(animal,.5F);
                return state.packed&&state.shorn&&state.golden==animal.golden();
            }))throw new AssertionError("Pack render");
            server.runCommand("gamemode survival @a");
            server.runOnServer(s->{
                actor.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.BUCKET));
                yak.mobInteract(actor,InteractionHand.MAIN_HAND);
                if(!actor.getMainHandItem().is(Items.MILK_BUCKET))throw new AssertionError("Milk");
                actor.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            });
            server.runCommand("gamemode creative @a");
            System.out.println("PACKYAK_TRIP snow=true herd=true calf=true pack=15 reload=true shear=true milk=true");
        }
        System.out.println("PACKYAK_OK");
        System.out.println("RELEASE_CLIENT_OK");
    }
}
