package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.bird.BirdBehaviour;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;

/** Open-country owls. Between visits to perches, cross a stretch of open ground. */
public final class HuntingOwl extends PerchBird implements SmallFauna {
    private final boolean snowy;
    private boolean stocked;
    private int patrol;

    public HuntingOwl(EntityType<? extends HuntingOwl> type,Level level,boolean snowy) {
        // BirdFlight multiplies these speed and lift coefficients by 11.5 and 9 respectively.
        super(type,level,snowy?4:2.5,snowy?.061:.049,snowy?.050:.041);
        this.snowy=snowy;
        patrol=60+random.nextInt(100);
    }

    public boolean snowy() {return snowy;}
    @Override protected Mind.Profile profile() {return Minds.BURROWING_OWL;}
    @Override protected EnumSet<PerchFinder.Kind> perchKinds() {
        return snowy?EnumSet.of(PerchFinder.Kind.ROCK_TOP,PerchFinder.Kind.LOG_TOP,PerchFinder.Kind.POST)
                :EnumSet.of(PerchFinder.Kind.BRANCH,PerchFinder.Kind.LOG_TOP,PerchFinder.Kind.POST);
    }
    @Override protected double perchWeight(PerchFinder.Perch perch) {
        return perch.kind()==(snowy?PerchFinder.Kind.ROCK_TOP:PerchFinder.Kind.POST)?3:0;
    }
    @Override protected int dwellTicks() {
        return !snowy&&!level().isDarkOutside()?420+random.nextInt(220):100+random.nextInt(120);
    }
    @Override protected int actWeight(Act act) {
        return switch(act) {
            case BOB -> snowy?2:5;
            case STRETCH -> snowy?3:1;
            case PREEN -> 3;
            default -> 0;
        };
    }

    @Override protected void routineTick() {
        if(isBaby()||!onGround()||--patrol>0||!(level() instanceof ServerLevel world))return;
        patrol=40+random.nextInt(60);
        if(!snowy&&!world.isDarkOutside()&&random.nextInt(5)!=0)return;
        if(perchAct()!=Act.NONE||!getNavigation().isDone())return;
        // A bare meadow or snowfield may have no elevated perches. Pick a dry landing
        // with sky overhead and let BirdFlight solve the climb, approach and touchdown.
        for(int i=0;i<5;i++) {
            double bearing=random.nextDouble()*Math.PI*2;
            int range=(snowy?18:11)+random.nextInt(9);
            var column=blockPosition().offset((int)(Math.cos(bearing)*range),0,(int)(Math.sin(bearing)*range));
            if(!world.hasChunkAt(column))continue;
            var target=world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,column);
            if(Math.abs(getY()-target.getY())>6||!world.canSeeSky(target)
                    ||!world.getFluidState(target.below()).isEmpty()||!world.getFluidState(target).isEmpty()
                    ||!world.noCollision(this,getBoundingBox().move(net.minecraft.world.phys.Vec3.atBottomCenterOf(target).subtract(position()))))continue;
            goTo(target);
            patrol=(snowy?165:105)+random.nextInt(160);
            break;
        }
    }

    // These stock birds have no clutch block or breeding goal. Never write another bird's eggs.
    @Override protected boolean buildsNest() {return false;}
    @Override public BirdBehaviour.Kind kind() {return BurrowingOwl.NESTING;}
    @Override public AgeableMob chick() {return (AgeableMob)getType().create(level(),EntitySpawnReason.BREEDING);}
    @Override public SoundEvent callSound() {return voice("burrowing_owl","coo",null);}
    @Override protected void flushed() {
        cry("burrowing_owl",snowy?"coo":"chatter",null,.22F,snowy?.72F:1.12F);
    }
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean value) {
        stocked=value;
        if(value)addTag(LandStock.TAG);
    }
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    @Override public void checkDespawn() {
        if(stocked&&level() instanceof ServerLevel server&&!SmallFaunaStock.persistent(this)
                &&server.getNearestPlayer(this,80)==null)discard();
        else super.checkDespawn();
    }
}
