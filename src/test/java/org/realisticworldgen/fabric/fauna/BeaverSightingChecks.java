package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.Beaver;
import org.realisticworldgen.fabric.BeaverLodgeBlockEntity;
import org.realisticworldgen.fabric.StreamLife;
import org.realisticworldgen.fabric.mob.Lodging;

import java.util.UUID;

final class BeaverSightingChecks {
    private static final Identifier COMMON=Identifier.fromNamespaceAndPath("realistic_worldgen","wildlife/field_guide_v2");
    private static final Identifier RARE=Identifier.fromNamespaceAndPath("realistic_worldgen","wildlife/rare_sightings_v2");

    private static BeaverLodgeBlockEntity lodge(GameTestHelper helper) {
        var pos=helper.absolutePos(new BlockPos(2,4,3));
        helper.getLevel().setBlockAndUpdate(pos,StreamLife.BEAVER_LODGE_VENT.defaultBlockState());
        return (BeaverLodgeBlockEntity)helper.getLevel().getBlockEntity(pos);
    }

    private static Beaver resident(GameTestHelper helper,boolean rare) {
        var level=helper.getLevel();
        var mob=StreamLife.BEAVER.create(level,EntitySpawnReason.COMMAND);
        mob.setUUID(new UUID(mob.getUUID().getMostSignificantBits(),Long.MIN_VALUE+(rare?1000:1101)));
        mob.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1,3,3))));
        helper.assertTrue(level.addFreshEntity(mob),"resident entered test level");
        return mob;
    }

    static void staleEntry(GameTestHelper helper) {
        var house=lodge(helper);
        var mob=resident(helper,false);
        var saved=TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
        saved.child("leash").store("UUID",UUIDUtil.CODEC,new UUID(1,2));
        mob.readLeashData(TagValueInput.create(ProblemReporter.DISCARDING,helper.getLevel().registryAccess(),saved.buildResult()));
        var pending=mob.getLeashData();
        helper.assertTrue(pending!=null&&!mob.isLeashed(),"saved lead waiting for its holder");
        helper.assertTrue(!house.admits(mob),"a pending lead prevents the walk home");
        helper.assertTrue(!house.take(mob)&&mob.isAlive()&&house.count()==0&&mob.getLeashData()==pending,
                "lodge must leave the animal and its pending lead together");
        mob.setLeashData(null);
        helper.assertTrue(house.take(mob)&&mob.isRemoved(),"first entry");
        boolean repeated=house.take(mob);
        var released=house.flush(helper.getLevel());
        helper.assertTrue(!repeated&&released.size()==1&&house.count()==0,
                "duplicate accepted="+repeated+" bodies="+released.size());
        helper.succeed();
    }

    static void replaced(GameTestHelper helper) {
        var house=lodge(helper);
        var mob=resident(helper,true);
        helper.getLevel().setBlockAndUpdate(house.getBlockPos(),Blocks.STONE.defaultBlockState());
        boolean admitted=house.take(mob);
        helper.assertTrue(!admitted&&mob.isAlive()&&house.count()==0,
                "replaced lodge accepted="+admitted+" resident alive="+mob.isAlive());
        helper.succeed();
    }

    static void breed(GameTestHelper helper) {
        var level=helper.getLevel();
        var first=resident(helper,false);
        var second=resident(helper,true);
        first.spawnChildFromBreeding(level,second);
        var kits=level.getEntitiesOfClass(Beaver.class,first.getBoundingBox().inflate(1),Beaver::isBaby);
        helper.assertTrue(kits.size()==1,"one kit born");
        var kit=kits.getFirst();
        first.discard();
        second.discard();
        var watcher=helper.makeMockServerPlayerInLevel();
        var from=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2,2,1)));
        watcher.snapTo(from,0,0);
        watcher.setYHeadRot(0);
        kit.snapTo(from.add(0,watcher.getEyeHeight()-.1,2));
        var id=kit.getUUID();
        var form=WildlifeJournal.form("beaver",kit);
        var key=form.equals("shiny")?"beaver":"beaver."+form;
        var entry=level.getServer().getAdvancements().get(form.equals("shiny")?RARE:COMMON);
        WildlifeJournal.observe(level,watcher);
        var criterion=watcher.getAdvancements().getOrStartProgress(entry).getCriterion(key);
        var date=criterion.getObtained();
        helper.assertTrue(criterion.isDone(),"juvenile counts for its coat");
        kit.setAge(0);
        WildlifeJournal.observe(level,watcher);
        helper.assertTrue(!kit.isBaby()&&id.equals(kit.getUUID())&&form.equals(WildlifeJournal.form("beaver",kit))
                &&date.equals(criterion.getObtained()),"adult retains the kit's coat and original sighting");
        helper.assertTrue(level.getEntitiesOfClass(Beaver.class,kit.getBoundingBox().inflate(2)).size()==1,"one grown beaver");
        helper.succeed();
    }

    static void rescue(GameTestHelper helper,boolean rare) {
        // Exercise both directions, including the improbable fresh piebald roll for an ordinary resident.
        var opposite=new UUID(0x12344000L,Long.MIN_VALUE+(rare?1999:1000));
        var adjusted=RareCoat.forRelease(opposite,rare);
        helper.assertTrue(RareCoat.present(adjusted)==rare&&adjusted.version()==opposite.version()
                &&adjusted.variant()==opposite.variant()&&RareCoat.forRelease(adjusted,rare).equals(adjusted),
                "release retains UUID format and coat");
        var level=helper.getLevel();
        var house=lodge(helper);
        var mob=resident(helper,rare);
        var original=mob.getUUID();
        String originalForm=WildlifeJournal.form("beaver",mob);
        helper.assertTrue(house.take(mob)&&house.count()==1,"one resident inside");
        var saved=house.saveWithoutMetadata(level.registryAccess());
        house.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),saved));
        var stack=new ItemStack(StreamLife.BEAVER_LODGE_VENT);
        stack.set(Lodging.RESIDENTS,house.collectComponents().get(Lodging.RESIDENTS));
        helper.assertTrue(house.detach(0)!=null&&house.count()==0,"resident moved to item");
        house.applyComponentsFromItemStack(stack);
        house.placedFromItem();
        var out=house.flush(level);
        helper.assertTrue(out.size()==1&&house.flush(level).isEmpty(),"one release only");
        var returned=(Beaver)out.getFirst();
        helper.assertTrue(!returned.getUUID().equals(original),"fresh release identity");
        var player=helper.makeMockServerPlayerInLevel();
        var pos=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2,2,1)));
        player.snapTo(pos,0,0);
        player.setYHeadRot(0);
        returned.snapTo(pos.add(0,player.getEyeHeight()-.2,2));
        for(int i=0;i<8;i++) WildlifeJournal.observe(level,player);
        String form=WildlifeJournal.form("beaver",returned);
        helper.assertTrue(originalForm.equals(form),"lodge changed "+originalForm+" to "+form);
        var missing=WildlifeChecklist.missing(player,COMMON);
        boolean ordinary=WildlifeMorphs.forms().get("beaver").stream()
                .anyMatch(f->!f.equals("shiny")&&!missing.contains("beaver."+f));
        boolean piebald=!WildlifeChecklist.missing(player,RARE).contains("beaver");
        helper.assertTrue(ordinary!=rare&&piebald==rare&&RareCoat.present(returned.getUUID())==rare,
                "expected piebald="+rare+" received "+WildlifeJournal.form("beaver",returned)+" ordinary="+ordinary+" rare="+piebald);
        reconnect(helper,player,rare,pos,form);
        helper.assertTrue(house.count()==0&&level.getEntitiesOfClass(Beaver.class,returned.getBoundingBox().inflate(2)).size()==1,
                "repeated sightings never spawn copies");
        helper.succeed();
    }

    private static void reconnect(GameTestHelper helper,ServerPlayer player,boolean rare,Vec3 pos,String form) {
        var level=helper.getLevel();
        var server=level.getServer();
        var entry=server.getAdvancements().get(rare?RARE:COMMON);
        var key=rare?"beaver":"beaver."+form;
        var progress=player.getAdvancements();
        var date=progress.getOrStartProgress(entry).getCriterion(key).getObtained();
        var profile=player.getGameProfile();
        server.getPlayerList().remove(player);
        var login=CommonListenerCookie.createInitial(profile,false);
        var again=new ServerPlayer(server,level,profile,login.clientInformation());
        var connection=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        var channel=new io.netty.channel.embedded.EmbeddedChannel(connection);
        try {
            server.getPlayerList().placeNewPlayer(connection,again,login);
            try {
                var later=again.getAdvancements();
                helper.assertTrue(later!=progress&&later.getOrStartProgress(entry).getCriterion(key).isDone(),
                        "new connection restored its own progress");
                var restoredDate=later.getOrStartProgress(entry).getCriterion(key).getObtained();
                again.snapTo(pos,0,0);
                again.setYHeadRot(0);
                WildlifeJournal.observe(level,again);
                helper.assertTrue(date.getEpochSecond()==restoredDate.getEpochSecond()
                        &&restoredDate.equals(later.getOrStartProgress(entry).getCriterion(key).getObtained()),
                        "sighting date survives reconnection and another encounter");
            } finally {server.getPlayerList().remove(again);}
        } finally {channel.finishAndReleaseAll();}
    }
}
