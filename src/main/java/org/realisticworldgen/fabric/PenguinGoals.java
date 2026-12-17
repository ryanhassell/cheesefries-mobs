package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobBehaviour;

import java.util.EnumSet;

/** R435, pkg/penguin2. What a penguin colony does between the thefts: bolts for the sea together when something comes,
 *  goes to feed in single file, calls -- and what its CHICKS do. Each goal asks the bird's own wants
 *  ({@link Penguin#hunger}, {@link Penguin#fear}) rather than a timer of its own, which is the shape R433's shared needs
 *  will take them over in. Every goal keeps to the bird's OWN SPECIES: an Adelie does not fall in behind an emperor. */
final class PenguinGoals {
    private PenguinGoals() {}

    /** THE ALARM: a frightened penguin's neighbours are frightened too, a little less. A colony goes as one. */
    static void alarm(Penguin from,int ticks) {
        for(var e:from.level().getEntitiesOfClass(Penguin.class,from.getBoundingBox().inflate(8),p->p!=from&&p.isAlive()))
            e.frighten(ticks*3/4);
    }
    /** What a penguin runs from on land: a predator's shape near it, or a person walking straight up to it. A person
     *  crouching, or standing still some way off, is watched and not fled -- a penguin is famously unbothered by people
     *  who sit down. */
    static boolean threat(Penguin penguin,Entity e) {
        if(e instanceof Penguin||!(e instanceof LivingEntity living)||!living.isAlive()) return false;
        if(e instanceof Player player) {
            if(player.isSpectator()||player.isCreative()||player.isShiftKeyDown()) return false;
            return player.distanceToSqr(penguin)<9||player.isSprinting()&&player.distanceToSqr(penguin)<36;
        }
        return e instanceof Orca||e instanceof BrownBear||e instanceof net.minecraft.world.entity.animal.wolf.Wolf
                ||e instanceof net.minecraft.world.entity.animal.fox.Fox||e instanceof net.minecraft.world.entity.animal.polarbear.PolarBear;
    }
    /** Another of this bird's own species and not a chick. */
    static boolean kin(Penguin penguin,Penguin other) {
        return other!=penguin&&other.isAlive()&&other.getType()==penguin.getType()&&!other.isBaby();
    }

    /** BOLTING FOR THE WATER, together: whatever frightened one frightens its neighbours ({@link #alarm}), and every grown
     *  one makes for the sea at a hurry. Not a bird with an egg or a small chick on its feet, which stands its ground --
     *  and not a chick, which runs to its parent instead ({@link Chick}). */
    static final class Bolt extends Goal {
        private final Penguin penguin;
        private BlockPos water;
        private int look,repath;
        Bolt(Penguin penguin) {this.penguin=penguin;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean canUse() {
            if(penguin.swimming()||penguin.sitting()) return false;
            // BN-12: a nestling pinned on its scrape does not bolt (it crouches, Brood.NestlingGoal).
            if(penguin.pinPoint()!=null) return false;
            if(--look<=0) {
                look=10;
                var seen=penguin.level().getEntities(penguin,penguin.getBoundingBox().inflate(6),e->threat(penguin,e));
                if(!seen.isEmpty()) {penguin.frighten(120);alarm(penguin,120);}
            }
            if(penguin.isBaby()||penguin.tethered()||penguin.fear()<.5F) return false;
            water=penguin.findSea();
            return water!=null;
        }
        @Override public boolean canContinueToUse() {
            return !penguin.swimming()&&penguin.fear()>.12F&&water!=null&&penguin.getNavigation().isInProgress();
        }
        @Override public void start() {
            penguin.headForSea(true);repath=0;
            penguin.getNavigation().moveTo(water.getX()+.5,water.getY(),water.getZ()+.5,1.45);
        }
        @Override public void tick() {
            if(++repath%30==0&&!penguin.getNavigation().isInProgress())
                penguin.getNavigation().moveTo(water.getX()+.5,water.getY(),water.getZ()+.5,1.45);
        }
        @Override public void stop() {penguin.headForSea(false);}
    }

    /** TO SEA TO FEED: a hungry bird walks to the water -- and whoever is idle near it falls in behind ({@link
     *  SingleFile}), so the colony's trips to the sea are the lines of birds R362 asks for. A bird carrying on its feet
     *  does not go: an emperor with the egg fasts the winter through. */
    static final class ToSea extends Goal {
        private final Penguin penguin;
        private BlockPos water;
        private int wait,ticks;
        ToSea(Penguin penguin) {this.penguin=penguin;setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(--wait>0) return false;
            wait=40+penguin.getRandom().nextInt(40);
            if(penguin.isBaby()||penguin.tethered()) return false;
            if(penguin.swimming()||penguin.sitting()||penguin.carryingMaterial()||penguin.hunger()<Penguin.HUNGRY) return false;
            // Just out of a long swim, it rests first -- unless it is starving.
            if(penguin.fatigue()>0&&penguin.hunger()<.95F) return false;
            water=penguin.findSea();
            return water!=null;
        }
        @Override public boolean canContinueToUse() {
            return !penguin.swimming()&&ticks<1200&&penguin.getNavigation().isInProgress();
        }
        @Override public void start() {
            ticks=0;penguin.headForSea(true);
            penguin.getNavigation().moveTo(water.getX()+.5,water.getY(),water.getZ()+.5,1.0);
        }
        @Override public void tick() {ticks++;}
        @Override public void stop() {penguin.headForSea(false);}
    }

    /** SINGLE FILE: an idle bird that sees a neighbour of its own kind setting off for the sea falls in a body length
     *  behind it -- and the next falls in behind that one -- so the colony goes to the water in a line. Never behind a
     *  bird that is following it, or two of them walk in a circle for ever. */
    static final class SingleFile extends Goal {
        private final Penguin penguin;
        private Penguin leader;
        private int look,ticks;
        SingleFile(Penguin penguin) {this.penguin=penguin;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        Penguin leader() {return leader;}
        @Override public boolean canUse() {
            if(--look>0) return false;
            look=MobBehaviour.SEARCH_EVERY;
            if(penguin.swimming()||!penguin.idle()||penguin.hunger()<.30F) return false;
            Penguin best=null;double closest=144;
            for(var other:penguin.level().getEntitiesOfClass(Penguin.class,penguin.getBoundingBox().inflate(12),
                    p->kin(penguin,p)&&p.seaBound()&&p.travelling())) {
                if(other.follows()==penguin) continue;
                double d=other.distanceToSqr(penguin);
                if(d<closest) {closest=d;best=other;}
            }
            leader=best;
            return best!=null;
        }
        @Override public boolean canContinueToUse() {
            return leader!=null&&leader.isAlive()&&!penguin.swimming()&&ticks<1200
                    &&(leader.seaBound()||leader.swimming())&&leader.distanceToSqr(penguin)<400;
        }
        @Override public void start() {ticks=0;penguin.headForSea(true);penguin.following(leader);}
        @Override public void tick() {
            ticks++;
            penguin.getLookControl().setLookAt(leader,10,penguin.getMaxHeadXRot());
            if(leader.distanceToSqr(penguin)<2.6) {penguin.getNavigation().stop();return;}
            if(ticks%8==1) penguin.getNavigation().moveTo(leader,1.05);
        }
        @Override public void stop() {penguin.headForSea(false);penguin.following(null);leader=null;}
    }

    /** THE ECSTATIC DISPLAY: the head thrown up to the sky, the chest out, the flippers beating slowly, and the bray.
     *  At its nest a bird displays three times as often, and a pair display to each other; and it is CATCHING -- a bird
     *  that hears a neighbour start is very likely to start too, so a colony goes up in waves of calling. */
    static final class Display extends Goal {
        static final int LENGTH=56,REST=400;
        private final Penguin penguin;
        private int ticks,rest;
        private Penguin partner;
        Display(Penguin penguin) {this.penguin=penguin;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {
            if(rest>0) {rest--;return false;}
            if(!penguin.idle()||!penguin.onGround()||penguin.huddled()) return false;
            var random=penguin.getRandom();
            int odds=600;
            if(penguin.nest()!=null&&penguin.nest().distToCenterSqr(penguin.position())<9) odds/=3;
            if(penguin.tickCount%10==0) {
                for(var other:penguin.level().getEntitiesOfClass(Penguin.class,penguin.getBoundingBox().inflate(8),
                        p->kin(penguin,p)&&p.working()==Penguin.Work.CALL)) {odds=30;break;}
            }
            return random.nextInt(odds)==0;
        }
        @Override public boolean canContinueToUse() {
            return ticks<LENGTH&&penguin.fear()<.3F&&!penguin.swimming();
        }
        @Override public void start() {
            ticks=0;penguin.getNavigation().stop();
            partner=null;double closest=6.25;
            for(var other:penguin.level().getEntitiesOfClass(Penguin.class,penguin.getBoundingBox().inflate(2.5),p->kin(penguin,p))) {
                double d=other.distanceToSqr(penguin);
                if(d<closest) {closest=d;partner=other;}
            }
            penguin.setWork(Penguin.Work.CALL);
        }
        @Override public void tick() {
            ticks++;
            penguin.setPhase(ticks,LENGTH);
            if(partner!=null&&partner.isAlive()) penguin.getLookControl().setLookAt(partner,30,30);
            if(ticks==12||ticks==30) penguin.playSound(AtmosphereContent.voice("penguin","bray"),.9F,penguin.getVoicePitch());
        }
        @Override public void stop() {
            if(penguin.working()==Penguin.Work.CALL) penguin.setWork(Penguin.Work.STAND);
            rest=REST+penguin.getRandom().nextInt(REST);partner=null;
        }
    }

    /** POTTERING, for a grown bird with nothing on its feet: the vanilla stroll, never into the water for its own sake. */
    static final class Stroll extends WaterAvoidingRandomStrollGoal {
        private final Penguin penguin;
        Stroll(Penguin penguin) {super(penguin,.8,.003F);this.penguin=penguin;}
        @Override public boolean canUse() {return !penguin.isBaby()&&!penguin.tethered()&&super.canUse();}
        @Override public boolean canContinueToUse() {return !penguin.tethered()&&super.canContinueToUse();}
    }

    /** A CHICK'S LIFE, in one goal, because it is one piece of behaviour with an order to it:
     *  <ol>
     *  <li>FED FIRST. A parent back from the sea with food in it, within a few blocks: the chick runs to it and BEGS --
     *      the head up at the parent's bill, the stubs of flippers going -- and after a second or two of that it is fed,
     *      which grows it ({@link Penguin#feed}).</li>
     *  <li>SHELTERED while it is small ({@link Penguin#SMALL}): pressed against its parent, and ON ITS FEET if the parent
     *      is an emperor (the chick is put on the parent's feet, in front of its legs, under the fold of its belly) or
     *      UNDER IT if the parent is an Adelie sitting its nest. Its parent is told, so it keeps its pose and stays.</li>
     *  <li>A CRECHE once it is older ({@link Penguin#CRECHE}) and its parents are away: the chicks of a colony stand
     *      pressed together in a knot, which is what keeps them warm and what the skuas cannot break into.</li>
     *  <li>Otherwise it KEEPS NEAR its parent, a few blocks off, and goes where it goes.</li>
     *  </ol>
     *  A frightened chick does not bolt for the sea it cannot swim in: it runs to its parent, or into the creche. A chick
     *  whose parents are gone is adopted by the nearest grown bird of its kind, which is kinder than it is accurate. */
    static final class Chick extends Goal {
        static final int THINK=10,BEG_FOR=24,FOLLOW=3,SHELTER_REACH=12;
        /** How close a begging chick has to be to its parent's bill, squared blocks. */
        static final double AT_THE_BILL=3.2;
        /** How near its shelter a chick steps onto it rather than walking the rest. */
        static final double STEP_IN=2.6;
        private final Penguin chick;
        private Penguin parent;
        private int think,begged;
        private Mode mode=Mode.FOLLOW;
        enum Mode {FOLLOW,BEG,SHELTER,CRECHE}
        Chick(Penguin chick) {this.chick=chick;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}

        @Override public boolean canUse() {return chick.isBaby()&&!chick.swimming();}
        @Override public boolean canContinueToUse() {return canUse();}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void stop() {
            if(chick.working()==Penguin.Work.BEG||chick.working()==Penguin.Work.SHELTER||chick.working()==Penguin.Work.HUDDLE)
                chick.setWork(Penguin.Work.STAND);
        }

        @Override public void tick() {
            if(--think<=0) {think=THINK;decide();}
            switch(mode) {
                case BEG->beg();
                case SHELTER->shelter();
                case CRECHE->creche();
                default->follow();
            }
        }
        /** Which of the four, read every half second. */
        private void decide() {
            parent=findParent();
            float grown=chick.growth();
            if(parent!=null&&parent.carryingFood()&&parent.distanceToSqr(chick)<64&&!parent.swimming()) {mode=Mode.BEG;return;}
            if(begged>0) begged=0;
            // An emperor's chick rides the feet wherever they shuffle; an Adelie's shelters by a parent that has stopped.
            if(parent!=null&&grown<Penguin.SMALL&&!parent.swimming()&&parent.distanceToSqr(chick)<SHELTER_REACH*SHELTER_REACH
                    &&(parent.emperor()||parent.getNavigation().isDone())) {mode=Mode.SHELTER;return;}
            boolean alone=parent==null||parent.distanceToSqr(chick)>36||parent.swimming();
            if(grown>=Penguin.CRECHE&&alone||chick.fear()>.4F&&parent==null) {mode=Mode.CRECHE;return;}
            mode=Mode.FOLLOW;
        }
        /** Its parent: the one it is with, unless the OTHER of the pair has come back from the sea with food, which is the
         *  hand-over an emperor pair makes over their chick. A chick whose parents are both gone is taken on by the
         *  nearest grown bird of its kind. */
        private Penguin findParent() {
            Penguin nearest=null,fed=null,own=null;double best=Double.MAX_VALUE;
            for(var p:chick.level().getEntitiesOfClass(Penguin.class,chick.getBoundingBox().inflate(24),
                    p->p.getType()==chick.getType()&&!p.isBaby()&&p.isAlive())) {
                if(p.parentOf(chick)) {
                    if(p==parent) own=p;
                    else if(own==null) own=p;
                    if(p.carryingFood()&&p.distanceToSqr(chick)<64) fed=p;
                }
                double d=p.distanceToSqr(chick);
                if(d<best) {best=d;nearest=p;}
            }
            if(fed!=null&&(own==null||!own.carryingFood())) return fed;
            if(own!=null) return own;
            if(nearest!=null&&(chick.parent()==null||!(chick.level() instanceof ServerLevel s)||s.getEntity(chick.parent())==null)) {
                chick.adopt(nearest);
                return nearest;
            }
            return null;
        }
        private void beg() {
            if(parent==null||!parent.isAlive()) {mode=Mode.FOLLOW;return;}
            chick.getLookControl().setLookAt(parent.getX(),parent.getEyeY(),parent.getZ(),30,40);
            if(parent.distanceToSqr(chick)>AT_THE_BILL) {
                walkTo(parent.blockPosition(),1.25);
                // Seen coming, it is waited for.
                if(parent.distanceToSqr(chick)<25) parent.begged(chick);
                return;
            }
            chick.getNavigation().stop();
            parent.begged(chick);
            chick.setWork(Penguin.Work.BEG);
            chick.setPhase(begged,BEG_FOR);
            if(begged%12==0) chick.playSound(AtmosphereContent.voice("penguin","bray"),.35F,1.8F+chick.getRandom().nextFloat()*.3F);
            if(++begged>=BEG_FOR) {
                parent.feed(chick);
                begged=0;mode=Mode.FOLLOW;think=THINK;
            }
        }
        /** ON THE FEET, or UNDER THE BELLY: where it goes is its parent's, and it goes there every tick it is sheltering,
         *  because a chick on an emperor's feet goes wherever the feet shuffle. */
        private void shelter() {
            if(parent==null||!parent.isAlive()) {mode=Mode.FOLLOW;return;}
            var at=shelterPoint(parent);
            double away=chick.position().distanceToSqr(at);
            // Near enough, it steps in: a huddle's birds are not shoved aside, so a chick walking at its parent's feet
            // through them would only press against them.
            if(away>STEP_IN*STEP_IN) {
                walkTo(BlockPos.containing(at),1.2);
                return;
            }
            chick.getNavigation().stop();
            chick.setDeltaMovement(Vec3.ZERO);
            // ONLY WHERE IT FITS: the point in front of the feet can be inside the ice at the edge of a floe, and a chick
            // put there suffocated in the first colony smoke that had one. The parent's own place always has room.
            var box=chick.getBoundingBox().move(at.x-chick.getX(),parent.getY()-chick.getY(),at.z-chick.getZ());
            if(!chick.level().noCollision(chick,box)) at=parent.position();
            chick.setPos(at.x,parent.getY(),at.z);
            chick.setYRot(parent.getYRot());chick.yBodyRot=parent.yBodyRot;chick.yHeadRot=parent.yHeadRot;
            chick.setWork(Penguin.Work.SHELTER);
            parent.sheltering();
        }
        /** Where a chick shelters on this parent: an emperor's feet, in front of its legs; under a sitting Adelie; and
         *  otherwise pressed against its flank. */
        static Vec3 shelterPoint(Penguin parent) {
            var ahead=Vec3.directionFromRotation(0,parent.yBodyRot);
            if(parent.emperor()) return parent.position().add(ahead.scale(.30));
            if(parent.sitting()) return parent.position().add(ahead.scale(.10));
            var side=new Vec3(-ahead.z,0,ahead.x);
            return parent.position().add(side.scale(.42)).add(ahead.scale(.12));
        }
        /** THE CRECHE: in toward the middle of the other chicks of its kind, and pressed there. */
        private void creche() {
            double x=0,z=0;int n=0;
            for(var other:chick.level().getEntitiesOfClass(Penguin.class,chick.getBoundingBox().inflate(16),
                    p->p!=chick&&p.isBaby()&&p.getType()==chick.getType()&&p.isAlive()&&!p.swimming())) {
                x+=other.getX();z+=other.getZ();n++;
            }
            if(n==0) {
                // A creche of one is a chick standing alone: it keeps near whoever it can.
                if(parent!=null) follow(); else chick.setWork(Penguin.Work.STAND);
                return;
            }
            x=(x+chick.getX())/(n+1);z=(z+chick.getZ())/(n+1);
            double away=Math.hypot(chick.getX()-x,chick.getZ()-z);
            double packed=.8*Math.sqrt(n+1)*.55;
            if(away>packed) {
                walkTo(BlockPos.containing(x,chick.getY(),z),chick.fear()>.4F?1.3:.9);
            } else {
                chick.getNavigation().stop();
                chick.setWork(Penguin.Work.HUDDLE);
                chick.getLookControl().setLookAt(x,chick.getEyeY(),z,10,20);
            }
        }
        /** WALKING SOMEWHERE, but only where a path gets to: a chick on the far side of a lead in the ice from its parent
         *  stands and waits at the edge rather than walking into the water's edge for a minute. A path is asked for every
         *  half second. And it slips between the grown birds on the way, as a chick does, rather than being shoved back
         *  off the edge of a huddle it is trying to reach its parent through. */
        private void walkTo(BlockPos to,double speed) {
            var nav=chick.getNavigation();
            chick.squeezing(12);
            if(chick.tickCount%10==0||nav.isDone()) {
                var path=nav.createPath(to,1);
                if(path!=null&&path.canReach()) nav.moveTo(path,speed);
                else {nav.stop();chick.setWork(Penguin.Work.STAND);return;}
            }
            chick.setWork(nav.isInProgress()?Penguin.Work.WALK:Penguin.Work.STAND);
        }
        /** Keeping near: a few blocks off its parent, and after it when it goes. */
        private void follow() {
            if(parent==null) {
                if(chick.working()==Penguin.Work.BEG||chick.working()==Penguin.Work.SHELTER||chick.working()==Penguin.Work.HUDDLE)
                    chick.setWork(Penguin.Work.STAND);
                return;
            }
            chick.getLookControl().setLookAt(parent,10,chick.getMaxHeadXRot());
            // A parent in a huddle is waited for at its edge: the birds round it are not shoved aside.
            double reach=parent.working()==Penguin.Work.HUDDLE?FOLLOW+2:FOLLOW;
            if(parent.distanceToSqr(chick)>reach*reach&&!parent.swimming()) {
                walkTo(parent.blockPosition(),chick.fear()>.4F?1.3:1.0);
            } else {
                chick.getNavigation().stop();
                if(chick.working()!=Penguin.Work.WALK||chick.getNavigation().isDone()) chick.setWork(Penguin.Work.STAND);
            }
        }
    }
}
