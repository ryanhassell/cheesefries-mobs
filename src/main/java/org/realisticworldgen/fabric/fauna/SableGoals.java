package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.Squirrel;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.StalkGoal;
import org.realisticworldgen.fabric.mob.Trees;
import org.realisticworldgen.fabric.mob.WildPrey;
import org.realisticworldgen.fabric.season.Seasons;
import org.realisticworldgen.fabric.wood.Hollows;

import java.util.EnumSet;

/** SMALL FAUNA 2.20 (SF-20). The sable's own goals. Every one that looks about does it at most every 20 ticks
 *  ({@link MobBehaviour#SEARCH_EVERY}) and inside a box of its reach, and sleeps between looks; none scans in a tick it does
 *  not own. */
public final class SableGoals {
    private SableGoals() {}

    // ---------------------------------------------------------------- trunks and dens (read-only block tests)

    private static BlockGetter chunk(BlockGetter level,int x,int z) {
        if(level instanceof ServerLevel server)return server.getChunkSource().getChunkNow(x,z);
        return level instanceof LevelReader reader&&!reader.hasChunk(x,z)?null:level;
    }
    private static boolean ready(BlockGetter level,BlockPos p) {
        return chunk(level,p.getX()>>4,p.getZ()>>4)!=null;
    }

    /** Snapshot only the ready chunks for this search. Keep the original column order and ties. */
    private interface Columns {BlockGetter at(int x,int z);}
    private static Columns columns(BlockGetter level,BlockPos from,int radius) {
        if(!(level instanceof LevelReader))return (x,z)->level;
        // The two goals need at most 3 x 3 chunks. Keep larger external queries bounded.
        if(radius<0||radius>16)return (x,z)->chunk(level,x>>4,z>>4);
        int x0=(from.getX()-radius)>>4,z0=(from.getZ()-radius)>>4;
        int width=((from.getX()+radius)>>4)-x0+1,depth=((from.getZ()+radius)>>4)-z0+1;
        var chunks=new BlockGetter[width*depth];
        for(int x=0;x<width;x++)for(int z=0;z<depth;z++)
            chunks[x*depth+z]=chunk(level,x0+x,z0+z);
        return (x,z)->chunks[((x>>4)-x0)*depth+((z>>4)-z0)];
    }

    /** The nearest STANDING trunk (a log not lying on its side) within {@code radius} columns and {@code band} blocks of height,
     *  as the nearest ring of columns outward finds it; null in a meadow. */
    public static BlockPos trunkNear(BlockGetter level,BlockPos from,int radius,int band) {
        var cursor=new BlockPos.MutableBlockPos();
        var area=columns(level,from,radius);
        for(int r=0;r<=radius;r++) for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
            if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
            var blocks=area.at(from.getX()+dx,from.getZ()+dz);
            if(blocks==null)continue;
            for(int dy=band;dy>=-band;dy--) {
                cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                if(Hollows.trunk(blocks.getBlockState(cursor))) return cursor.immutable();
            }
        }
        return null;
    }
    /** The lowest log of the standing trunk this position is in. */
    public static BlockPos footOf(BlockGetter level,BlockPos onTrunk) {
        var cursor=onTrunk.mutable();
        for(int i=0;i<40&&Hollows.trunk(level.getBlockState(cursor.below()));i++) cursor.move(0,-1,0);
        return cursor.immutable();
    }
    /** A fallen log: a log lying on its side, on solid ground, with room above it. */
    public static boolean fallenLog(BlockGetter level,BlockPos pos) {
        BlockState state=level.getBlockState(pos);
        if(state.getBlock() instanceof HollowLogBlock) return mouth(level,pos,state)!=null;
        if(!state.is(BlockTags.LOGS)) return false;
        if(state.hasProperty(RotatedPillarBlock.AXIS)&&state.getValue(RotatedPillarBlock.AXIS)==Direction.Axis.Y) return false;
        return level.getBlockState(pos.below()).isSolid()&&!level.getBlockState(pos.above()).isSolid();
    }
    /** A dry, open end with a place for the sleeping animal. Interior segments have no entrance. */
    static BlockPos mouth(BlockGetter level,BlockPos pos,BlockState state) {
        var axis=state.getValue(RotatedPillarBlock.AXIS);
        if(axis==Direction.Axis.Y||!level.getBlockState(pos.below()).isSolid()) return null;
        for(var dir:Direction.Plane.HORIZONTAL) {
            if(dir.getAxis()!=axis) continue;
            var front=pos.relative(dir);
            if(!ready(level,front))continue;
            var space=level.getBlockState(front);
            if(!space.getFluidState().isEmpty()) continue;
            // Seasonal snow can build up while a sable sleeps. Allow a shallow drift under its paws.
            boolean snow=space.hasProperty(SnowLayerBlock.LAYERS);
            if(snow?space.getValue(SnowLayerBlock.LAYERS)>5:!space.getCollisionShape(level,front).isEmpty()) continue;
            if(level.getBlockState(front.below()).isFaceSturdy(level,front.below(),Direction.UP)) return front;
        }
        return null;
    }
    /** The root base of a big trunk: the lowest log of a standing trunk at least {@code 3} logs tall, over solid, non-log ground. */
    public static boolean rootBase(BlockGetter level,BlockPos pos) {
        if(level.getBlockState(pos).getBlock() instanceof HollowLogBlock||!Hollows.trunk(level.getBlockState(pos))) return false;
        var under=level.getBlockState(pos.below());
        if(!under.isSolid()||under.is(BlockTags.LOGS)) return false;
        return Trees.topOfTrunk(level,pos,12).getY()-pos.getY()>=2;
    }
    public static boolean denAt(BlockGetter level,BlockPos pos) {return fallenLog(level,pos)||rootBase(level,pos);}
    /** Prefer the closest open hollow, then compare ordinary fallen logs and root bases as before. */
    public static BlockPos findDen(BlockGetter level,BlockPos from,int radius,int band) {
        var cursor=new BlockPos.MutableBlockPos();
        BlockPos hollow=null,best=null;
        double nearest=Double.MAX_VALUE,bestScore=Double.MAX_VALUE;
        var area=columns(level,from,radius);
        for(int dx=-radius;dx<=radius;dx++) for(int dz=-radius;dz<=radius;dz++) {
            var blocks=area.at(from.getX()+dx,from.getZ()+dz);
            if(blocks==null)continue;
            for(int dy=-band;dy<=band;dy++) {
                cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                var state=blocks.getBlockState(cursor);
                if(state.getBlock() instanceof HollowLogBlock) {
                    double d=cursor.distSqr(from);
                    if(d<nearest&&mouth(level,cursor,state)!=null) {hollow=cursor.immutable();nearest=d;}
                    continue;
                }
                if(hollow!=null||!state.is(BlockTags.LOGS)) continue;
                boolean fallen=fallenLog(blocks,cursor);
                if(!fallen&&!rootBase(blocks,cursor)) continue;
                double score=Math.sqrt(cursor.distSqr(from))-(fallen?3:0);
                if(score<bestScore) {bestScore=score;best=cursor.immutable();}
            }
        }
        return hollow==null?best:hollow;
    }

    // ---------------------------------------------------------------- run up a tree

    /** ALARMED WITHIN 8 it runs to the nearest standing trunk and up it, WATCHES from 4 to 8 blocks up, and comes down head first
     *  when nothing it fears is within 16. No tree within {@link #RANGE}: the goal declines and the sable's plain avoid goal runs. */
    public static final class Tree extends Goal {
        public enum Stage {RUN,UP,WATCH,DOWN}
        /** Alarm distance; the distance a feared thing must be beyond for the sable to come down; how far it looks for a trunk. */
        public static final int ALARM=8,SAFE=16,RANGE=12,BAND=3;
        /** A look every this many ticks; the longest it spends getting onto the trunk; the longest it watches. */
        public static final int LOOK_EVERY=MobBehaviour.SEARCH_EVERY,PATIENCE=240,WATCH_MOST=1200;
        /** How high it watches from, above the foot of the trunk: 4 to 8. */
        public static final int WATCH_LOW=4,WATCH_HIGH=8;
        private final Sable sable;
        private Stage stage;
        private BlockPos foot,top;
        private int perch,spent,watched,calm,look,scans;
        private boolean done;

        public Tree(Sable sable) {this.sable=sable;setFlags(EnumSet.of(Flag.MOVE,Flag.JUMP));}
        public Stage stage() {return stage;}
        public int perch() {return perch;}
        /** How many surroundings scans the goal has made (for the rate test). */
        public int scans() {return scans;}

        /** The nearest thing it fears within its alarm distance, or null. */
        private Entity alarming() {
            scans++;
            Entity best=null;double closest=Double.MAX_VALUE;
            for(var e:sable.level().getEntities(sable,sable.getBoundingBox().inflate(ALARM),sable::afraidOf)) {
                double d=e.distanceTo(sable);
                if(d<=sable.alarmRadius(e)&&d<closest) {closest=d;best=e;}
            }
            return best;
        }
        private boolean feared(double within) {
            scans++;
            return !sable.level().getEntities(sable,sable.getBoundingBox().inflate(within),
                    e->sable.afraidOf(e)&&e.distanceTo(sable)<within).isEmpty();
        }

        @Override public boolean canUse() {
            if(sable.level().isClientSide()||WildCompanions.bonded(sable)) return false;
            if(--look>0) return false;
            look=LOOK_EVERY;
            if(alarming()==null) return false;
            var found=trunkNear(sable.level(),sable.blockPosition(),RANGE,BAND);
            if(found==null) {sable.setAlarm(true);return false;}
            foot=footOf(sable.level(),found);
            top=Trees.topOfTrunk(sable.level(),found,30);
            // A stump is not a tree: three logs is the least worth the climb.
            if(top.getY()-foot.getY()<2) return false;
            perch=Math.min(top.getY(),foot.getY()+WATCH_LOW+sable.getRandom().nextInt(WATCH_HIGH-WATCH_LOW+1));
            return true;
        }
        @Override public boolean canContinueToUse() {
            return !done&&foot!=null&&!WildCompanions.bonded(sable)&&!WildCompanions.eating(sable);
        }
        @Override public boolean isInterruptable() {return stage==Stage.RUN;}
        @Override public void start() {
            stage=Stage.RUN;spent=0;watched=0;calm=0;done=false;look=0;
            sable.setAlarm(true);
            sable.headDown(false);
            sable.setDoing(MobBehaviour.Doing.ALARM);
        }
        @Override public void stop() {
            sable.climbing(false);sable.headDown(false);
            sable.setDoing(MobBehaviour.Doing.IDLE);sable.setDoingPhase(0);
            sable.getNavigation().stop();
            stage=null;foot=null;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}

        private boolean againstBark() {
            var at=sable.blockPosition();
            for(var way:Direction.Plane.HORIZONTAL) {
                var side=at.relative(way);
                if(ready(sable.level(),side)&&(Trees.barkAt(sable.level(),side)||Trees.barkAt(sable.level(),side.above())))return true;
            }
            return false;
        }
        private void holdOn(double vertical) {
            var to=sable.getDeltaMovement();
            double intoX=(foot.getX()+.5-sable.getX())*.10,intoZ=(foot.getZ()+.5-sable.getZ())*.10;
            sable.setDeltaMovement(to.x*.6+intoX,vertical,to.z*.6+intoZ);
            sable.getLookControl().setLookAt(foot.getX()+.5,sable.getY()+2,foot.getZ()+.5);
        }
        @Override public void tick() {
            if(foot==null||WildCompanions.bonded(sable)||WildCompanions.eating(sable)) return;
            if(!ready(sable.level(),foot)) {done=true;return;}
            spent++;
            switch(stage) {
                case RUN->{
                    sable.setAlarm(true);
                    if(againstBark()) {stage=Stage.UP;return;}
                    sable.climbing(false);
                    if(sable.getNavigation().isDone()) sable.getNavigation().moveTo(foot.getX()+.5,foot.getY(),foot.getZ()+.5,1.6);
                    if(spent>PATIENCE) done=true;
                }
                case UP->{
                    sable.getNavigation().stop();
                    sable.climbing(true);sable.headDown(false);
                    sable.setDoing(MobBehaviour.Doing.CLIMB);
                    sable.setDoingPhase(Math.min(1F,(float)(sable.getY()-foot.getY())/Math.max(1,perch-foot.getY())));
                    if(!againstBark()||spent>PATIENCE+WATCH_MOST) {stage=Stage.DOWN;return;}
                    if(sable.getY()>=perch) {stage=Stage.WATCH;return;}
                    holdOn(.22);
                }
                case WATCH->{
                    sable.climbing(true);
                    sable.setDoing(MobBehaviour.Doing.CLIMB);sable.setDoingPhase(1F);
                    sable.setAlarm(true);
                    holdOn(0);
                    watched++;
                    // The look is taken every LOOK_EVERY ticks: nothing it fears within SAFE, twice running, and it comes down.
                    if(watched%LOOK_EVERY==0) {
                        calm=feared(SAFE)?0:calm+1;
                        if(calm>=2||watched>=WATCH_MOST) stage=Stage.DOWN;
                    }
                }
                case DOWN->{
                    sable.climbing(true);sable.headDown(true);
                    sable.setDoing(MobBehaviour.Doing.CLIMB);
                    sable.setDoingPhase(Math.max(0F,(float)(sable.getY()-foot.getY())/Math.max(1,perch-foot.getY())));
                    holdOn(-.2);
                    if(sable.onGround()||sable.getY()<=foot.getY()+.6||spent>PATIENCE+WATCH_MOST+400) done=true;
                }
            }
        }
    }

    // ---------------------------------------------------------------- the den

    /** OUT OF ITS HOURS it goes to its den (a log lying on the ground, or the root base of a big trunk), curls, tail over its nose,
     *  and stays until its hours begin or something comes within {@link #WAKE_PLAYER} (a player it does not trust) or
     *  {@link #WAKE_HUNTER} (a hunter of its kind). The den is kept (saved). */
    public static final class Den extends Goal {
        public static final int RADIUS=14,BAND=3,SEARCH_EVERY=100,GIVE_UP=600,WAKE_PLAYER=5,WAKE_HUNTER=10;
        public static final int DISTURBED_FOR=400;
        private final Sable sable;
        private int search,walking,look;
        private BlockPos den,entrance;
        private boolean woke;

        public Den(Sable sable) {this.sable=sable;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}

        @Override public boolean canUse() {
            if(sable.level().isClientSide()||WildCompanions.bonded(sable)||sable.active()||sable.denCool>0||sable.alarmed()||sable.isBaby()) return false;
            var level=sable.level();
            den=sable.kept();
            if(den!=null) {
                if(!ready(level,den))return false;
                if(!denAt(level,den)) {
                    // An unloaded entrance is not evidence that a remembered home was blocked.
                    var state=level.getBlockState(den);
                    if(state.getBlock() instanceof HollowLogBlock) {
                        var axis=state.getValue(RotatedPillarBlock.AXIS);
                        for(var dir:Direction.Plane.HORIZONTAL)
                            if(dir.getAxis()==axis&&!ready(level,den.relative(dir)))return false;
                    }
                    den=null;
                }
            }
            // Keep a valid home. Check for a better hollow when returning to an ordinary den.
            if((den==null||!(level.getBlockState(den).getBlock() instanceof HollowLogBlock))&&--search<=0) {
                search=SEARCH_EVERY;
                var candidate=findDen(level,sable.blockPosition(),RADIUS,BAND);
                if(den==null||candidate!=null&&level.getBlockState(candidate).getBlock() instanceof HollowLogBlock)
                    den=candidate;
                sable.keep(den);
            }
            if(den==null) return false;
            var state=level.getBlockState(den);
            entrance=state.getBlock() instanceof HollowLogBlock?mouth(level,den,state):null;
            return true;
        }
        @Override public boolean canContinueToUse() {
            return !woke&&den!=null&&!WildCompanions.bonded(sable)&&!sable.active()&&!sable.alarmed()&&sable.denCool<=0&&walking<GIVE_UP;
        }
        @Override public void start() {walking=0;look=0;woke=false;}
        @Override public void stop() {
            sable.curled(false);
            sable.setDoing(MobBehaviour.Doing.IDLE);
            sable.getNavigation().stop();
            if(walking>=GIVE_UP) {sable.keep(null);search=SEARCH_EVERY;}
            den=null;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}

        public boolean arrived() {
            if(entrance!=null) return den!=null&&Math.abs(sable.getY()-entrance.getY())<.8
                    &&Math.hypot(sable.getX()-entrance.getX()-.5,sable.getZ()-entrance.getZ()-.5)<.8;
            return den!=null&&Math.abs(sable.getY()-den.getY())<2.5
                    &&Math.hypot(sable.getX()-(den.getX()+.5),sable.getZ()-(den.getZ()+.5))<2.0;
        }
        @Override public void tick() {
            if(den==null) return;
            if(!ready(sable.level(),den)||entrance!=null&&!ready(sable.level(),entrance)) {
                woke=true;
                return;
            }
            if(entrance!=null&&sable.tickCount%MobBehaviour.SEARCH_EVERY==0) {
                var state=sable.level().getBlockState(den);
                if(!(state.getBlock() instanceof HollowLogBlock)||!entrance.equals(mouth(sable.level(),den,state))) {
                    woke=true;
                    sable.keep(null);
                    search=0;
                    return;
                }
            }
            if(!arrived()) {
                walking++;
                sable.curled(false);
                var nav=sable.getNavigation();
                if(nav.isDone()) {
                    // The default one-block tolerance stops outside a hollow's doorway.
                    if(entrance!=null) nav.moveTo(nav.createPath(entrance,0),1.0);
                    else nav.moveTo(den.getX()+.5,den.getY(),den.getZ()+.5,1.0);
                }
                return;
            }
            sable.getNavigation().stop();
            sable.curled(true);
            sable.setDoing(MobBehaviour.Doing.SLEEP);
            // Asleep, it looks about at most every 20 ticks, inside a small box.
            if(--look>0) return;
            look=MobBehaviour.SEARCH_EVERY;
            for(var e:sable.level().getEntities(sable,sable.getBoundingBox().inflate(WAKE_HUNTER),
                    other->other instanceof LivingEntity&&sable.afraidOf(other))) {
                double reach=e instanceof Player?WAKE_PLAYER:WAKE_HUNTER;
                if(e.distanceTo(sable)<=reach) {
                    woke=true;
                    sable.denCool=DISTURBED_FOR;
                    sable.setAlarm(true);
                    return;
                }
            }
        }
    }

    // ---------------------------------------------------------------- the hunt

    /** HUNTS a squirrel at most once per {@link #EVERY} ticks: the shared {@link StalkGoal} does the stalk, the rush and the bite;
     *  this adds the day's limit, the follow up the bark (a squirrel that climbs is followed half the time; the other half it is
     *  let go) and the meal, eaten at the foot of the tree (the squirrel discarded, 3 ITEM particles). */
    public static final class Hunt extends Goal {
        public static final long EVERY=24000;
        public static final int REACH=14,FOLLOW_TICKS=100;
        private final Sable sable;
        private final StalkGoal stalk;
        int roll;
        private int following;
        private boolean eaten;

        public Hunt(Sable sable) {
            this.sable=sable;
            this.stalk=new StalkGoal(sable,sable.mind(),Hunt::prey,REACH,.9,1.45);
            setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
        }
        private static boolean prey(LivingEntity e) {
            return e instanceof Squirrel&&WildPrey.ok(e)&&!FoodWeb.kept(e);
        }
        public StalkGoal stalk() {return stalk;}
        /** Whether the day's hunt is still unused. */
        public boolean hungerDay(long now) {return now-sable.lastHunt>=EVERY;}

        @Override public boolean canUse() {
            if(sable.level().isClientSide()||WildCompanions.bonded(sable)||sable.isBaby()||!sable.active()||sable.alarmed()) return false;
            if(!hungerDay(sable.level().getGameTime())) return false;
            return stalk.canUse();
        }
        @Override public boolean canContinueToUse() {
            return roll!=2&&!WildCompanions.bonded(sable)&&stalk.canContinueToUse();
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            sable.lastHunt=sable.level().getGameTime();
            roll=0;following=0;eaten=false;
            stalk.start();
            sable.setDoing(MobBehaviour.Doing.CHASE);
        }
        @Override public void stop() {
            stalk.stop();
            sable.climbing(false);sable.headDown(false);
            sable.setDoing(MobBehaviour.Doing.IDLE);
        }
        @Override public void tick() {
            if(WildCompanions.bonded(sable)||WildCompanions.eating(sable)) return;
            var quarry=stalk.quarry();
            // THE SQUIRREL GOES UP A TRUNK: half the time the sable follows up the bark, the other half it gives the hunt up.
            if(quarry!=null&&quarry.isAlive()&&stalk.stage()==StalkGoal.Stage.RUSH&&quarry.getY()-sable.getY()>=2.5) {
                if(!stalk.canContinueToUse())return;
                if(roll==0) roll=sable.getRandom().nextBoolean()?1:2;
                if(roll==2) return;
                if(following<FOLLOW_TICKS) {climbAfter(quarry);return;}
            } else if(following>0) {
                sable.climbing(false);
            }
            stalk.tick();
            if(stalk.stage()==StalkGoal.Stage.EAT) eat();
        }
        private void climbAfter(LivingEntity quarry) {
            following++;
            sable.setDoing(MobBehaviour.Doing.CLIMB);
            sable.getLookControl().setLookAt(quarry,30,30);
            var at=sable.blockPosition();
            boolean bark=false;
            for(var way:Direction.Plane.HORIZONTAL) if(Trees.barkAt(sable.level(),at.relative(way))) bark=true;
            sable.climbing(bark);
            if(bark) {
                var to=sable.getDeltaMovement();
                sable.setDeltaMovement(to.x*.6,.22,to.z*.6);
            } else if(sable.getNavigation().isDone()) sable.getNavigation().moveTo(quarry,1.45);
            if(sable.distanceTo(quarry)<=1.8&&following%12==0&&sable.level() instanceof ServerLevel level) {
                sable.doHurtTarget(level,quarry);
                if(!quarry.isAlive()) {sable.climbing(false);eat(quarry);}
            }
        }
        /** The kill is eaten where it fell (at the foot of the tree for a ground kill): the body goes, three ITEM particles. */
        private void eat() {
            var quarry=stalk.quarry();
            if(quarry!=null&&!quarry.isAlive()) eat(quarry);
        }
        void eat(LivingEntity quarry) {
            if(eaten) return;
            eaten=true;
            if(sable.level() instanceof ServerLevel level) {
                level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM,ItemStackTemplate.fromNonEmptyStack(new ItemStack(Items.RABBIT))),
                        quarry.getX(),quarry.getY()+.2,quarry.getZ(),3,.12,.1,.12,.03);
            }
            quarry.discard();
        }
    }

    // ---------------------------------------------------------------- stand up and look

    /** Every 400 to 1200 ticks while roaming it sits up on its hind legs for 40 to 80 ticks, head turning; the first stand after a
     *  rest is announced with the chuckle. Not while resting, climbing, alarmed or out of its hours. */
    public static final class Stand extends Goal {
        public static final int EVERY_LOW=400,EVERY_HIGH=1200,FOR_LOW=40,FOR_HIGH=80,TURN_EVERY=15;
        private final Sable sable;
        private int wait,spent,lasts;
        private float turn;
        private SableLarder larder;

        public Stand(Sable sable) {
            this.sable=sable;
            this.wait=EVERY_LOW+sable.getRandom().nextInt(EVERY_HIGH-EVERY_LOW+1);
            setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
        }
        public int lasts() {return lasts;}
        public int waiting() {return wait;}
        @Override public boolean canUse() {
            if(sable.level().isClientSide()||sable.isBaby()||sable.alarmed()||sable.climbingNow()||sable.curledNow()||!sable.active()) return false;
            return --wait<=0;
        }
        @Override public boolean canContinueToUse() {return spent<lasts&&!sable.alarmed();}
        @Override public void start() {
            spent=0;
            lasts=FOR_LOW+sable.getRandom().nextInt(FOR_HIGH-FOR_LOW+1);
            sable.standing(true);
            sable.getNavigation().stop();
            sable.setDoing(MobBehaviour.Doing.SNIFF);
            larder=SableLarder.find(sable,Seasons.localPhase(sable.level(),sable.blockPosition()));
            if(!sable.chuckled) {
                sable.chuckled=true;
                sable.playSound(sable.chuckleSound(),.7F,.95F+sable.getRandom().nextFloat()*.2F);
            }
        }
        @Override public void stop() {
            larder=null;
            sable.scenting(false);
            sable.standing(false);
            sable.setDoing(MobBehaviour.Doing.IDLE);sable.setDoingPhase(0);
            wait=EVERY_LOW+sable.getRandom().nextInt(EVERY_HIGH-EVERY_LOW+1);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void tick() {
            spent++;
            sable.getNavigation().stop();
            sable.setDoingPhase(spent/(float)Math.max(1,lasts));
            if(spent%TURN_EVERY==1) turn=(sable.getRandom().nextFloat()-.5F)*140F;
            if(larder!=null) {
                if(larder.point(sable,spent)) {
                    sable.scenting(true);
                    return;
                }
                sable.scenting(false);
                larder=null;
            }
            double yaw=Math.toRadians(sable.getYRot()+turn);
            sable.getLookControl().setLookAt(sable.getX()-Math.sin(yaw)*6,sable.getEyeY()+.4,sable.getZ()+Math.cos(yaw)*6);
        }
    }

    // ---------------------------------------------------------------- following a player it trusts

    /** Follow a recent friend. Greet empty hands on arrival or take a scent from offered berries. */
    public static final class FollowTrusted extends Goal {
        public static final int NEAR=3,FAR=16;
        private static final int GREET_TICKS=30,GREET_GAP=100,POINT_TICKS=50;
        private final Sable sable;
        private Player player;
        private int look,repath;
        private long greetingUntil,nextGreeting,nextSearch;
        private SableLarder berries;

        private final boolean ownerCue;
        public FollowTrusted(Sable sable) {this(sable,false);}
        FollowTrusted(Sable sable,boolean ownerCue) {
            this.sable=sable;
            this.ownerCue=ownerCue;
            setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
        }
        private boolean available(Player p) {
            return p!=null&&p.isAlive()&&!p.isSpectator()&&p.isShiftKeyDown()&&p.onGround()&&!p.isPassenger()
                    &&p.getDeltaMovement().horizontalDistanceSqr()<=.0004&&sable.distanceToSqr(p)<=NEAR*NEAR
                    &&!WildCompanions.staying(sable)&&!WildCompanions.eating(sable)
                    &&!WildlifeCourtship.seeking(sable,sable.level().getGameTime())&&SableLarder.ready(sable);
        }
        private boolean current(Player p) {
            return p!=null&&p.isAlive()&&p.level()==sable.level()&&!p.isSpectator()
                    &&p.getUUID().equals(sable.followed)&&sable.trustOf(p)>=Sable.TRUST_FULL;
        }
        private boolean offersBerries(Player p) {
            return p.isShiftKeyDown()&&p.onGround()&&!p.isPassenger()&&!p.isUsingItem()
                    &&p.getDeltaMovement().horizontalDistanceSqr()<=.0004
                    &&(p.getMainHandItem().is(Items.SWEET_BERRIES)||p.getOffhandItem().is(Items.SWEET_BERRIES))
                    &&SableLarder.ready(sable)&&sable.hasLineOfSight(p);
        }
        @Override public boolean canUse() {
            if(ownerCue) {
                if(!WildCompanions.bonded(sable)||--look>0) return false;
                look=10;
                long now=sable.level().getGameTime();
                if(now<nextGreeting||now<nextSearch) return false;
                var p=WildCompanions.owner(sable);
                if(!available(p)) return false;
                if(p.getMainHandItem().isEmpty()&&p.getOffhandItem().isEmpty()) {
                    if(!sable.hasLineOfSight(p)) return false;
                } else {
                    if(!offersBerries(p)) return false;
                    nextSearch=now+GREET_GAP;
                    berries=SableLarder.findBerries(sable);
                    if(berries==null) return false;
                }
                player=p;
                return true;
            }
            if(sable.level().isClientSide()||sable.isBaby()||sable.alarmed()||sable.followed==null) return false;
            long now=sable.level().getGameTime();
            if(now>=sable.followUntil) return false;
            if(--look>0) return false;
            look=MobBehaviour.SEARCH_EVERY;
            player=null;
            for(var p:sable.level().players()) {
                if(!current(p))continue;
                double distance=sable.distanceToSqr(p);
                if(distance>FAR*FAR) continue;
                if(distance<=NEAR*NEAR) {
                    if(now<nextGreeting||now<nextSearch||!offersBerries(p)) return false;
                    nextSearch=now+GREET_GAP;
                    berries=SableLarder.findBerries(sable);
                    if(berries==null) return false;
                }
                player=p;
                return true;
            }
            return false;
        }
        @Override public boolean canContinueToUse() {
            long now=sable.level().getGameTime();
            if(ownerCue) {
                if(!available(player)||player!=WildCompanions.owner(sable)) return false;
            } else if(!current(player)||!sable.isAlive()||sable.isBaby()||sable.alarmed()||now>=sable.followUntil) return false;
            double distance=sable.distanceToSqr(player);
            if(berries!=null) return distance<=NEAR*NEAR&&now<greetingUntil&&offersBerries(player);
            if(distance>NEAR*NEAR) return distance<(FAR+8)*(FAR+8);
            return (greetingUntil==0?now>=nextGreeting:now<greetingUntil)
                    &&sable.onGround()&&!sable.isInWater()&&!sable.climbingNow()&&!sable.curledNow()
                    &&!sable.isPassenger()&&!sable.isInLove()&&sable.hurtTime==0
                    &&player.isShiftKeyDown()&&player.onGround()&&!player.isPassenger()
                    &&player.getMainHandItem().isEmpty()&&player.getOffhandItem().isEmpty()
                    &&player.getDeltaMovement().horizontalDistanceSqr()<=.0004&&sable.hasLineOfSight(player);
        }
        @Override public void start() {
            repath=0;
            if(berries!=null) {
                greetingUntil=sable.level().getGameTime()+POINT_TICKS;
                nextGreeting=greetingUntil+GREET_GAP;
                sable.getNavigation().stop();
                sable.standing(true);
                sable.scenting(true);
                sable.setDoing(MobBehaviour.Doing.SNIFF);
            }
        }
        private void finishGreeting() {
            if(greetingUntil==0) return;
            if(berries!=null) {
                berries=null;
                sable.scenting(false);
                sable.setDoing(MobBehaviour.Doing.IDLE);
                sable.setDoingPhase(0);
            }
            greetingUntil=0;
            sable.standing(false);
            repath=0;
        }
        @Override public void stop() {finishGreeting();player=null;sable.getNavigation().stop();}
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            if(berries!=null) {
                int age=POINT_TICKS-(int)(greetingUntil-sable.level().getGameTime());
                if(!berries.point(sable,age)) {stop();return;}
                sable.setDoingPhase(age/(float)POINT_TICKS);
                return;
            }
            sable.getLookControl().setLookAt(player,30,30);
            if(sable.distanceToSqr(player)<=NEAR*NEAR) {
                if(greetingUntil==0) {
                    greetingUntil=sable.level().getGameTime()+GREET_TICKS;
                    nextGreeting=greetingUntil+GREET_GAP;
                    sable.getNavigation().stop();
                    sable.standing(true);
                }
                return;
            }
            finishGreeting();
            if(--repath>0) return;
            repath=10;
            sable.getNavigation().moveTo(player,sable.distanceToSqr(player)>8*8?1.4:1.0);
        }
    }
}
