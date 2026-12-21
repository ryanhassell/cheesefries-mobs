package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.Fluids;

import java.util.EnumSet;

/** R296. The two things a sea otter does that no other animal here does, so they are its own and not shared goals:
 *  EATING ON ITS BACK with a stone for an anvil, and SLEEPING WRAPPED IN A FROND OF KELP. Everything else it does is a
 *  shared goal in {@code fabric.mob}. */
final class SeaOtterGoals {
    private SeaOtterGoals() {}

    /** ON ITS BACK AT THE SURFACE WITH SOMETHING TO EAT. A clam is laid on the chest with the stone under it -- the stone
     *  comes out of the pouch under its arm -- and struck against it, blow after blow, until it opens; then the meat is
     *  eaten and the empty shell let go. An urchin is turned in the paws and bitten through the spines; a crab is torn
     *  and eaten; a clam with no stone to crack it on is worked open with the teeth, slowly. The empty shell or urchin
     *  test goes to the floor under the raft ({@link SeaOtter#dropShell}), where the hermit crabs find them. */
    static final class Eat extends Goal {
        private final SeaOtter otter;
        private int timer,wanted,length;
        private boolean opened,fromHand;

        Eat(SeaOtter otter) {this.otter=otter;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}

        static boolean openSurface(LevelReader level,BlockPos feet,double y) {
            if(!level.hasChunkAt(feet)||y<feet.getY()+.43||!level.getBlockState(feet.above()).isAir())return false;
            var water=level.getBlockState(feet);
            return water.getFluidState().is(Fluids.WATER)&&water.getCollisionShape(level,feet).isEmpty();
        }
        @Override public boolean canUse() {
            if(otter.prey()==SeaOtter.Prey.NONE)return otter.handMealReady();
            return otter.isInWater()&&otter.getY()>=otter.surface()-1.4;
        }
        @Override public boolean canContinueToUse() {
            if(fromHand)return otter.work()==SeaOtter.Act.EAT&&otter.prey()==SeaOtter.Prey.URCHIN&&otter.handMealSafe();
            return otter.prey()!=SeaOtter.Prey.NONE&&otter.isInWater();
        }
        @Override public void start() {
            otter.getNavigation().stop();
            timer=0;opened=false;otter.resetBlows();
            fromHand=otter.prey()==SeaOtter.Prey.NONE;
            if(fromHand) {
                if(!otter.handMealReady())return;
                otter.setWork(SeaOtter.Act.EAT);
                otter.setPrey(SeaOtter.Prey.URCHIN);
                return;
            }
            var prey=otter.prey();
            if(prey==SeaOtter.Prey.CLAM&&otter.hasStone()) {
                wanted=SeaOtter.BLOWS_MIN+otter.getRandom().nextInt(SeaOtter.BLOWS_MAX-SeaOtter.BLOWS_MIN+1);
                otter.setWork(SeaOtter.Act.CRACK);
            } else {
                length=switch(prey) {
                    case URCHIN,STARFISH->SeaOtter.EAT_URCHIN;
                    case CRAB,OCTOPUS->SeaOtter.EAT_CRAB;
                    default->SeaOtter.EAT_BITTEN;
                };
                opened=true;
                otter.setWork(SeaOtter.Act.EAT);
            }
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void tick() {
            timer++;
            if(fromHand) {
                // One short paw-to-mouth bout. No second use, wild-catch sound or shell placement.
                if(!canContinueToUse()) {stop();return;}
                if(timer>=SeaOtter.EAT_OPENED) {
                    otter.fed();
                    otter.setWork(SeaOtter.Act.FLOAT);
                }
                return;
            }
            if(!opened) {
                if(timer%SeaOtter.BLOW_EVERY!=0) return;
                otter.blow();
                if(otter.blowsStruck()<wanted) return;
                // It gives. The stone goes back under the arm and the meat is eaten out of the shell.
                opened=true;timer=0;length=SeaOtter.EAT_OPENED;
                otter.setWork(SeaOtter.Act.EAT);
                return;
            }
            if(timer%24==0) otter.playSound(AtmosphereContent.voice("otter","squeak"),.25F,1.5F+otter.getRandom().nextFloat()*.2F);
            if(timer<length) return;
            var prey=otter.prey();
            if(prey==SeaOtter.Prey.CLAM||prey==SeaOtter.Prey.URCHIN) otter.dropShell();
            otter.fed();
            otter.setWork(SeaOtter.Act.FLOAT);
        }
        @Override public void stop() {
            // Disturbed with it half eaten, it lets it go: holding prey is a property of the eating states.
            if(otter.work()==SeaOtter.Act.CRACK||otter.work()==SeaOtter.Act.EAT) otter.setWork(SeaOtter.Act.FLOAT);
        }
    }

    /** AT NIGHT, WRAPPED IN KELP. It finds a stipe near the surface, paddles to it, rolls itself over twice to wind the
     *  frond round its body, and sleeps on its back moored there, so the current does not carry it off while it sleeps.
     *  With no kelp in reach it sleeps where it is and drifts -- which is the difference a player watching one overnight
     *  can see. A mother sleeps with her pup on her chest. */
    static final class KelpSleep extends Goal {
        private final SeaOtter otter;
        private BlockPos stipe;
        private int timer;
        private boolean going,winding;

        KelpSleep(SeaOtter otter) {this.otter=otter;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}

        @Override public boolean canUse() {
            if(otter.level().isBrightOutside()||!otter.isInWater()||otter.isPassenger()) return false;
            if(otter.prey()!=SeaOtter.Prey.NONE||otter.getRandom().nextInt(40)!=0) return false;
            return otter.getY()>=otter.surface()-1.2;
        }
        @Override public boolean canContinueToUse() {
            return !otter.level().isBrightOutside()&&otter.isInWater()&&!otter.isPassenger()&&timer<14000;
        }
        @Override public void start() {
            timer=0;
            stipe=otter.findKelp(SeaOtter.KELP_LOOK);
            going=stipe!=null;winding=false;
            if(!going) otter.setWork(SeaOtter.Act.SLEEP);
            otter.getNavigation().stop();
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void tick() {
            timer++;
            if(going) {
                double x=stipe.getX()+.5,z=stipe.getZ()+.5,dx=x-otter.getX(),dz=z-otter.getZ();
                otter.getMoveControl().setWantedPosition(x,otter.getY(),z,.8);
                if(dx*dx+dz*dz<1.4*1.4||timer>200) {going=false;winding=true;timer=0;otter.setWork(SeaOtter.Act.WRAP);}
                return;
            }
            if(winding) {
                otter.setDoingPhase(timer/(float)SeaOtter.WRAP_TICKS);
                if(timer<SeaOtter.WRAP_TICKS) return;
                winding=false;
                otter.moor(stipe);
                otter.setWork(SeaOtter.Act.SLEEP);
            }
        }
        @Override public void stop() {
            if(otter.moored()!=null) otter.moor(null);
            otter.setWrapped(false);
            if(otter.work()==SeaOtter.Act.SLEEP||otter.work()==SeaOtter.Act.WRAP) otter.setWork(SeaOtter.Act.FLOAT);
            otter.setDoingPhase(0);
            stipe=null;
        }
    }
}
