package org.realisticworldgen.fabric.fauna;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.storage.TagValueInput;

import java.util.EnumSet;

/** The test supplies a hungry family and stationary prey. Real goals drive the hunt. */
public final class LionProbe {
    private final Lion[] pride=new Lion[4];
    private final EnumSet<Lion.Work> seen=EnumSet.noneOf(Lion.Work.class);
    private final Wildebeest target;
    private final ServerLevel level;
    private final long began;
    public LionProbe(ServerLevel level,int x,int y,int z) {
        this.level=level;
        began=level.getGameTime();
        var group=new Lion.Pride(true);
        for(int i=0;i<4;i++) {
            var cat=LionContent.LION.create(level,EntitySpawnReason.NATURAL);
            cat.setPos(x-5.5,y,z+2*i-3.5);
            cat.finalizeSpawn(level,level.getCurrentDifficultyAt(cat.blockPosition()),EntitySpawnReason.NATURAL,group);
            cat.getRandom().setSeed(6220+i);
            if(cat.male()!=(i==0)||cat.isBaby()!=(i==2))throw new AssertionError("pride composition");
            CompoundTag data=new CompoundTag(),needs=new CompoundTag();
            needs.putFloat("Hunger",1);needs.putFloat("Thirst",0);needs.putFloat("Fatigue",0);
            data.put("Mind",needs);
            cat.mind().load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
            if(!level.addFreshEntity(cat))throw new AssertionError("lion spawn");
            pride[i]=cat;
        }
        target=WildebeestContent.WILDEBEEST.create(level,EntitySpawnReason.COMMAND);
        target.setPos(x+6.5,y,z+.5);
        target.setNoAi(true);target.setHealth(1);
        target.setCustomName(Component.literal("Protected"));
        if(LionHunt.prey(target))throw new AssertionError("named animal");
        target.setCustomName(null);
        if(!LionHunt.prey(target))throw new AssertionError("wild prey");
        if(!level.addFreshEntity(target))throw new AssertionError("quarry");
    }
    public boolean observe() {
        long elapsed=level.getGameTime()-began;
        int fed=0;
        for(var lion:pride) {
            seen.add(lion.work());
            if(lion.lastMeal()>=began)fed++;
            if((lion.male()||lion.isBaby())&&lion.work()==Lion.Work.STALK)throw new AssertionError("wrong hunter");
            if(lion.getTarget() instanceof net.minecraft.world.entity.player.Player)throw new AssertionError("player hunted");
        }
        if(elapsed>540)throw new AssertionError("hunt "+seen+" fed="+fed+" health="+target.getHealth()+" clock="+level.getDefaultClockTime()+" female="+pride[1].position()+" need="+pride[1].mind().hunger());
        if(fed<4||target.isAlive()||!seen.containsAll(EnumSet.of(Lion.Work.ROAR,Lion.Work.STALK,Lion.Work.POUNCE,Lion.Work.FEED)))return false;
        System.out.println("LIVE_PRIDE fed="+fed+" work="+seen+" ticks="+elapsed);
        for(var lion:pride)lion.discard();
        return true;
    }

    public static final class Guard {
        private final Lion[] family=new Lion[3];
        private final net.minecraft.server.level.ServerPlayer player;
        private final long began;
        private int strikes;
        private boolean warned;
        private float previous;

        public Guard(ServerLevel level,net.minecraft.server.level.ServerPlayer player,int x,int y,int z) {
            this.player=player;
            began=level.getGameTime();
            previous=player.getHealth();
            var group=new Lion.Pride(true);
            for(int i=0;i<3;i++) {
                var cat=LionContent.LION.create(level,EntitySpawnReason.NATURAL);
                cat.setPos(x+.5+(i==0?2:0),y,z+.5+(i==1?3:1.6));
                cat.finalizeSpawn(level,level.getCurrentDifficultyAt(cat.blockPosition()),EntitySpawnReason.NATURAL,group);
                cat.getRandom().setSeed(940+i);
                if(!level.addFreshEntity(cat))throw new AssertionError("spawn guard");
                family[i]=cat;
            }
        }
        public boolean observe() {
            long age=player.level().getGameTime()-began;
            int warnings=0;
            for(var cat:family) {
                if(cat.getTarget()==player)throw new AssertionError("chase");
                if(cat.work()==Lion.Work.GROWL_TELL)warnings++;
            }
            if(warnings>1)throw new AssertionError("multiple defenders");
            if(warnings==1)warned=true;
            if(player.getHealth()<previous) {
                if(!warned||age<19)throw new AssertionError("attack without warning");
                strikes++;
            }
            previous=player.getHealth();
            if(age<100)return false;
            if(!warned||strikes!=1)throw new AssertionError("lion warning="+warned+" strikes="+strikes);
            System.out.println("LIVE_LION_GUARD warning="+warned+" strikes="+strikes+" ticks="+age);
            for(var cat:family)cat.discard();
            return true;
        }
    }
}
