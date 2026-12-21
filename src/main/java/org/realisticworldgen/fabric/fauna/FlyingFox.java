package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Roosts empty in a wave. A departing bat shares a tree, never its precise landing spot. */
public final class FlyingFox extends CanopyMob {
    private static final double GRIP_SPEED=.04;
    private static final int MEAL_TICKS=90;
    private BlockPos destination,tip,roost;
    private int delay,index,travel,feeding,lead;
    private boolean awake,homeMealDue;
    public FlyingFox(EntityType<? extends FlyingFox> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return canopyAttributes(8,.23);}
    @Override protected SoundEvent getAmbientSound() {return posture()==HANG?null:BigFaunaCall.SPECTACLED_FLYING_FOX_CHATTER.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.SPECTACLED_FLYING_FOX_CRY.event();}
    @Override void releaseTree() {
        roost=destination=tip=null;
        travel=index=delay=feeding=lead=0;
        awake=homeMealDue=false;
    }
    private static boolean fruit(LevelReader level,BlockPos air) {
        var leaf=level.getBlockState(air.above());
        return leaf.is(Blocks.CHERRY_LEAVES)||leaf.is(Blocks.OAK_LEAVES)||leaf.is(Blocks.DARK_OAK_LEAVES);
    }
    private static Vec3 grip(BlockPos air) {return Vec3.atBottomCenterOf(air).add(0,.12,0);}
    static boolean feedingGrip(LevelReader level,BlockPos air,Vec3 feet) {
        return feet.distanceToSqr(grip(air))<=GRIP_SPEED*GRIP_SPEED&&level.hasChunkAt(air)&&fruit(level,air);
    }
    private boolean open(ServerLevel level,BlockPos air,boolean food) {
        if(!ceiling(level,air)||!room(air.below())||food&&!fruit(level,air))return false;
        return level.getEntitiesOfClass(FlyingFox.class,new net.minecraft.world.phys.AABB(air).inflate(23,11,23),
                b->b!=this&&(air.equals(b.roost)||air.equals(b.destination))).isEmpty()&&corridor(position(),grip(air));
    }
    private void launch(ServerLevel level,BlockPos target,boolean share) {
        destination=target;
        homeMealDue=false;
        travel=0;
        index=0;
        tip=null;
        roost=null;
        pose(FLY,Vec3.ZERO);
        playSound(BigFaunaCall.SPECTACLED_FLYING_FOX_BEATS.event(),.17F,.91F+random.nextFloat()*.15F);
        if(share)for(var neighbour:level.getEntitiesOfClass(FlyingFox.class,getBoundingBox().inflate(8,4,8),
                b->b!=this&&b.roost!=null&&b.tip==null&&b.feeding==0)) {
            neighbour.tip=target;
            neighbour.lead=4+random.nextInt(16);
        }
    }
    private void look(ServerLevel level,boolean food) {
        if(tip!=null) {
            if(--lead>0)return;
            for(var nearby:BlockPos.withinManhattan(tip,3)) {
                if(nearby.equals(tip)||!open(level,nearby,food))continue;
                launch(level,nearby.immutable(),false);
                return;
            }
            tip=null;
        }
        if(--delay>0)return;
        // One full pass through a 33 by 33 patch before resting the search.
        for(int col=0;col<10;col++) {
            int k=(index++*457)%1089;
            int dx=k%33-16,dz=k/33-16;
            if(food&&dx*dx+dz*dz<25)continue;
            var p=blockPosition().offset(dx,0,dz);
            if(!level.hasChunkAt(p))continue;
            for(int dy=food?-3:0;dy<=(food?3:9);dy++) {
                var spot=p.above(dy);
                if(!open(level,spot,food))continue;
                launch(level,spot,food);
                return;
            }
        }
        if(index>=1089) {
            index=0;
            delay=170+random.nextInt(80);
            // Give the colony and distant crowns the first chance. Only a bat that
            // spent the day here may eat at home, once after the first failed pass.
            if(food&&homeMealDue) {
                homeMealDue=false;
                if(feedingGrip(level,roost,position()))feeding=MEAL_TICKS;
            }
        }
    }
    @Override void moveThroughTrees(ServerLevel level) {
        if(destination!=null) {
            if(++travel>145||!ceiling(level,destination)||horizontalCollision||verticalCollision) {
                releaseTree();
                pose(FREE,Vec3.ZERO);
                return;
            }
            var goal=grip(destination);
            if(approach(goal,.285,distanceToSqr(goal)<1.25?LAND:FLY)) {
                roost=destination;
                destination=null;
                if(fruit(level,roost)&&!Lion.daylight(level.getDefaultClockTime())) {
                    feeding=MEAL_TICKS;
                    playSound(BigFaunaCall.SPECTACLED_FLYING_FOX_CHATTER.event(),.19F,1.12F);
                }
                delay=520+random.nextInt(420);
            }
            return;
        }
        if(roost==null||distanceToSqr(grip(roost))>1||!ceiling(level,roost)) {
            feeding=0;
            homeMealDue=false;
            var here=blockPosition();
            if(!ceiling(level,here)) {
                roost=null;
                pose(FREE,Vec3.ZERO);
                look(level,false);
                return;
            }
            roost=here;
        }
        boolean day=Lion.daylight(level.getDefaultClockTime());
        if(feeding>0&&(day||!feedingGrip(level,roost,position())))feeding=0;
        boolean settled=approach(grip(roost),GRIP_SPEED,feeding>0?FEED:HANG);
        if(day) {
            awake=false;
            homeMealDue=settled;
            tip=null;
            return;
        }
        if(!awake) {
            awake=true;
            delay=5+random.nextInt(44);
            index=0;
        }
        if(feeding>0) {
            if(--feeding==0)heal(1);
        } else look(level,true);
    }
}
