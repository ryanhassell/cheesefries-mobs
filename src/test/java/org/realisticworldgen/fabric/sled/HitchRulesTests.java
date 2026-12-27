package org.realisticworldgen.fabric.sled;

import com.google.gson.internal.UnsafeAllocator;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HitchRulesTests {
    private static final UUID DRIVER=new UUID(1,2);
    private static final UUID OTHER=new UUID(3,4);

    // Constructor-free doubles for the level-dependent reads only. Mob owns the lead
    // and vanilla performs the transfer, removal and tag round trip.
    private static class Driver extends Player {
        Driver(){super(null,null);}
        UUID id;
        boolean spectator;
        @Override public UUID getUUID(){return id;}
        @Override public GameType gameMode(){return spectator?GameType.SPECTATOR:GameType.SURVIVAL;}
        @Override public boolean isAlive(){return true;}
    }

    private static class Dog extends Wolf {
        Dog(){super(EntityTypes.WOLF,null);}
        EntityReference<LivingEntity> keeper;
        double rangeSq;
        boolean wild,seated,carrying,riding,dead,otherType;
        int age;
        @Override public EntityType<?> getType(){return otherType?EntityTypes.FOX:EntityTypes.WOLF;}
        @Override public EntityReference<LivingEntity> getOwnerReference(){return keeper;}
        @Override public boolean isTame(){return !wild;}
        @Override public boolean isInSittingPose(){return seated;}
        @Override public boolean isVehicle(){return carrying;}
        @Override public boolean isPassenger(){return riding;}
        @Override public int getAge(){return age;}
        @Override public float getHealth(){return dead?0:10;}
        @Override public double distanceToSqr(Entity entity){return rangeSq;}
    }

    private Dog dog;
    private Driver driver;

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static Driver driver(UUID id) throws Exception {
        var player=UnsafeAllocator.INSTANCE.newInstance(Driver.class);
        player.id=id;
        return player;
    }

    @BeforeEach void setup() throws Exception {
        driver=driver(DRIVER);
        dog=UnsafeAllocator.INSTANCE.newInstance(Dog.class);
        dog.keeper=EntityReference.of(DRIVER);
        dog.setLeashedTo(driver,false);
    }

    private CompoundTag saveLead() {
        var out=TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
        dog.writeLeashData(out,dog.getLeashData());
        return out.buildResult();
    }

    @Test void liveLeadAndSavedOwnershipAreSeparate() throws Exception {
        dog.rangeSq=100;
        assertTrue(HitchRules.eligible(dog,driver,false));
        assertFalse(HitchRules.eligible(dog,driver(DRIVER),false));
        assertFalse(HitchRules.valid(dog,DRIVER,true));
        dog.rangeSq=Math.nextUp(100.0);
        assertFalse(HitchRules.eligible(dog,driver,false));
        assertTrue(HitchRules.valid(dog,new UUID(1,2),false));
        dog.rangeSq=0;
        driver.spectator=true;
        assertFalse(HitchRules.eligible(dog,driver,false));
        assertSame(driver,dog.getLeashData().leashHolder);
    }

    @Test void transferDoesNotConferOwnershipAndRemovalClearsTheTag() throws Exception {
        var first=saveLead();
        var other=driver(OTHER);
        dog.setLeashedTo(other,false);
        var transferred=saveLead();
        assertNotEquals(first,transferred);
        assertFalse(HitchRules.eligible(dog,driver,false));
        assertFalse(HitchRules.eligible(dog,other,false));
        assertEquals(transferred,saveLead());
        dog.removeLeash();
        assertFalse(saveLead().contains("leash"));
        assertFalse(HitchRules.eligible(dog,driver,false));
        assertTrue(HitchRules.valid(dog,DRIVER,false));
        assertFalse(HitchRules.valid(dog,OTHER,false));
        dog.keeper=EntityReference.of(OTHER);
        assertFalse(HitchRules.valid(dog,DRIVER,false));
        assertTrue(HitchRules.valid(dog,OTHER,false));
    }

    @Test void pendingSavedDriverIsNotALiveLead() {
        var tag=saveLead();
        dog.removeLeash();
        dog.readLeashData(TagValueInput.create(ProblemReporter.DISCARDING,
                RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY),tag));
        assertTrue(dog.mayBeLeashed());
        assertFalse(dog.isLeashed());
        assertEquals(DRIVER,dog.getLeashData().delayedLeashInfo.left().orElseThrow());
        assertFalse(HitchRules.eligible(dog,driver,false));
        assertEquals(tag,saveLead());
        dog.setLeashedTo(driver,false);
        assertTrue(HitchRules.eligible(dog,driver,false));
        assertNull(dog.getLeashData().delayedLeashInfo);
    }

    @Test void aSavedKnotOrUnresolvedClientIdMustStayUntouched() {
        var out=TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
        out.store("leash",BlockPos.CODEC,new BlockPos(-12,70,14));
        var knot=out.buildResult();
        dog.removeLeash();
        dog.readLeashData(TagValueInput.create(ProblemReporter.DISCARDING,
                RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY),knot));
        assertFalse(HitchRules.eligible(dog,driver,false));
        assertEquals(knot,saveLead());
        dog.setDelayedLeashHolderId(31);
        var pending=dog.getLeashData();
        assertFalse(HitchRules.eligible(dog,driver,false));
        assertSame(pending,dog.getLeashData());
        assertNull(pending.leashHolder);
    }

    @Test void bothSittingStatesAndChangesAfterHitchingMatter() {
        dog.otherType=true;
        assertFalse(HitchRules.valid(dog,DRIVER,false));
        dog.otherType=false;
        dog.setOrderedToSit(true);
        assertFalse(HitchRules.valid(dog,DRIVER,false));
        dog.setOrderedToSit(false);
        dog.seated=true;
        assertFalse(HitchRules.valid(dog,DRIVER,false));
        dog.seated=false;
        dog.age=-1;
        assertFalse(HitchRules.valid(dog,DRIVER,false));
        dog.age=1;
        assertTrue(HitchRules.valid(dog,DRIVER,false));
        dog.riding=true;
        assertFalse(HitchRules.valid(dog,DRIVER,false));
        dog.riding=false;
        dog.carrying=true;
        assertFalse(HitchRules.valid(dog,DRIVER,false));
        dog.carrying=false;
        dog.dead=true;
        assertFalse(HitchRules.valid(dog,DRIVER,false));
        dog.dead=false;
        dog.wild=true;
        assertFalse(HitchRules.valid(dog,DRIVER,false));
        dog.wild=false;
        dog.keeper=null;
        assertFalse(HitchRules.valid(dog,DRIVER,false));
    }
}
