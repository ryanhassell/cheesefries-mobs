package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import org.realisticworldgen.fabric.mob.Tell;

import java.util.ArrayList;
import java.util.UUID;

/** Controlled calls in the live sound listener's range. The server ticks the animals normally. */
public final class SavannaProbe {
    private final ArrayList<Mob> animals=new ArrayList<>();

    private <T extends Mob> T place(ServerLevel level,T mob,BlockPos pos,int phase) {
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.setPos(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5);
        // With the first tick at 1, a hash of -5 schedules the first contact call on tick 5.
        mob.setUUID(new UUID(0,Integer.toUnsignedLong(phase)));
        if(!level.addFreshEntity(mob)) throw new AssertionError("Spawn "+mob);
        animals.add(mob);
        return mob;
    }

    public SavannaProbe(ServerLevel level,BlockPos pos) {
        place(level,RhinoContent.WHITE_RHINOCEROS.create(level,EntitySpawnReason.COMMAND),pos.offset(-5,0,1),200);
        var calf=place(level,RhinoContent.WHITE_RHINOCEROS.create(level,EntitySpawnReason.COMMAND),pos.offset(-3,0,1),-9);
        calf.setAge(-24000);
        var bull=place(level,RhinoContent.WHITE_RHINOCEROS.create(level,EntitySpawnReason.COMMAND),pos.offset(0,0,1),201);
        var tell=new Tell(Tell.STANDARD);
        tell.begin();
        bull.setTell(tell);
        var wallow=place(level,RhinoContent.WHITE_RHINOCEROS.create(level,EntitySpawnReason.COMMAND),pos.offset(3,0,1),202);
        wallow.setWallowTick(1);
        var bird=place(level,OstrichContent.OSTRICH.create(level,EntitySpawnReason.COMMAND),pos.offset(6,0,1),203);
        bird.setSilent(true);
        bird.setAlarm(true);
        bird.setSilent(false);
        var adult=place(level,OstrichContent.OSTRICH.create(level,EntitySpawnReason.COMMAND),pos.offset(-6,0,4),204);
        adult.setAlarm(true);
        adult.setAlarm(true);
        var chick=place(level,OstrichContent.OSTRICH.create(level,EntitySpawnReason.COMMAND),pos.offset(-3,0,4),-13);
        chick.setAge(-24000);
        var giraffe=place(level,GiraffeContent.GIRAFFE.create(level,EntitySpawnReason.COMMAND),pos.offset(0,0,4),205);
        giraffe.voice();
        place(level,WildebeestContent.WILDEBEEST.create(level,EntitySpawnReason.COMMAND),pos.offset(3,0,4),-5);
        place(level,WildebeestContent.WILDEBEEST.create(level,EntitySpawnReason.COMMAND),pos.offset(6,0,4),206);
    }

    public void close() {animals.forEach(Mob::discard);}
}
