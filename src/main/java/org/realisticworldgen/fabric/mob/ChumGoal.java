package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.ReefShark;

import java.util.UUID;

/** MORE FAUNA MF-B13 (design/more-fauna/reef_shark.md 5). CHUM: A REEF SHARK COMES TO RAW FISH DROPPED IN THE WATER.
 *
 *  Uses the shared dropped-item search and bite, skipping whale falls. A shark approaches an offset,
 *  faces the food for ten uninterrupted ticks and closes the last gap in six. */
public class ChumGoal extends GatherGoal {
    /** Sharks at one stack. */
    public static final int SHARKS_PER_ITEM=LooseSpots.PATROL_CAPACITY;
    public static final byte CLAIM=LooseSpots.PATROL;
    /** The box the base goal looks in: wide, flat (24 x 12 x 24 is the design's; half the reach vertically). */
    public static final int REACH_BLOCKS=12;

    protected final ReefShark shark;
    private final ChumStrike strike=new ChumStrike();
    private final double speed;
    private ItemEntity food;
    private int next,until;
    private double range;
    private Vec3 offset;
    private BlockPos claimed;
    /** Mouthfuls taken, for the tests and a report. */
    private int taken;

    public ChumGoal(ReefShark shark,double speed) {
        super(shark,speed,REACH_BLOCKS);
        this.shark=shark;this.speed=speed;
    }

    // ---------------------------------------------------------------- pure rules

    /** Whether an item is chum: raw cod, raw salmon or a tropical fish; lying in water; the pick-up delay past. */
    public static boolean chum(Item item,boolean inWater,boolean delayed) {
        return inWater&&!delayed&&(item==Items.COD||item==Items.SALMON||item==Items.TROPICAL_FISH);
    }
    /** A point 1 to 2 blocks off {@code at}, on the ring, from two draws. */
    public static BlockPos offset(BlockPos at,RandomSource random) {
        double angle=random.nextDouble()*Math.PI*2;
        int r=1+random.nextInt(2);
        return at.offset((int)Math.round(Math.cos(angle)*r),0,(int)Math.round(Math.sin(angle)*r));
    }

    /** Whether a stack on {@code cell} still has room for this shark: fewer than {@link #SHARKS_PER_ITEM} OTHER sharks hold it. */
    public static boolean open(Spots.Claims claims,BlockPos cell,UUID who,long now) {
        return claims.holders(cell,CLAIM,who,now)<SHARKS_PER_ITEM;
    }
    /** Takes a place at the stack on {@code cell}; false when {@link #SHARKS_PER_ITEM} others already work it. */
    public static boolean take(Spots.Claims claims,BlockPos cell,UUID who,long now) {
        return claims.claim(cell,CLAIM,who,SHARKS_PER_ITEM,now);
    }

    // ---------------------------------------------------------------- hooks the tests replace

    protected Spots.Claims claims() {return Spots.Claims.of(shark.level());}
    protected UUID who() {return shark.getUUID();}
    protected long clock() {return shark.level().getGameTime();}
    protected boolean cannot() {
        return !shark.isAlive()||!ChumStrike.eligible(shark.isBaby(),shark.sated(),shark.isInWater(),
                shark.hurtTime>0||shark.getLastHurtByMob()!=null&&shark.tickCount-shark.getLastHurtByMobTimestamp()<=40);
    }
    protected RandomSource dice() {return shark.getRandom();}

    public Tell tell() {return strike.tell;}
    public int taken() {return taken;}

    private boolean offered(ItemEntity item) {
        return item!=null&&item.isAlive()&&item.level()==shark.level()
                &&ChumStrike.offered(item.getItem(),item.isInWater(),item.hasPickUpDelay());
    }
    @Override protected boolean wants(ItemEntity item) {
        return offered(item)&&open(claims(),item.blockPosition(),who(),clock());
    }
    @Override public boolean canUse() {
        if(shark.tickCount<next||cannot())return false;
        next=shark.tickCount+MobBehaviour.SEARCH_EVERY;
        food=nearestBait(REACH_BLOCKS*.5);
        return food!=null;
    }
    @Override public boolean canContinueToUse() {
        return shark.tickCount<until&&!cannot()&&offered(food)&&shark.distanceToSqr(food)<=REACH_BLOCKS*REACH_BLOCKS;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean gathering() {return food!=null&&strike.tell.winding();}
    @Override public void start() {
        strike.reset();
        until=shark.tickCount+260;
        shark.getNavigation().stop();
        var step=offset(BlockPos.ZERO,dice());
        offset=Vec3.atLowerCornerOf(step).normalize().scale(1.35);
        range=1.42+.36*dice().nextDouble();
    }

    private boolean holdPlace() {
        BlockPos cell=food.blockPosition();
        if(cell.equals(claimed))return claims().refresh(cell,CLAIM,who(),clock());
        if(claimed!=null)claims().release(claimed,CLAIM,who());
        claimed=null;
        if(!take(claims(),cell,who(),clock()))return false;
        claimed=cell;
        return true;
    }
    private void finish() {
        strike.reset();
        next=Math.max(next,shark.tickCount+MobBehaviour.SEARCH_EVERY);
        if(food!=null)shark.getMoveControl().setWantedPosition(shark.getX(),shark.getY(),shark.getZ(),0);
        food=null;
        if(claimed!=null) {claims().release(claimed,CLAIM,who());claimed=null;}
        shark.strikeState(0,false);
    }

    @Override public void tick() {
        if(!canContinueToUse()||shark.horizontalCollision||!holdPlace()) {finish();return;}
        Vec3 centre=shark.getBoundingBox().getCenter();
        Vec3 aim=ChumStrike.aim(food.position());
        Vec3 delta=aim.subtract(centre);
        float yaw=(float)(Mth.atan2(delta.z,delta.x)*Mth.RAD_TO_DEG)-90;
        boolean aligned=Math.abs(Mth.wrapDegrees(yaw-shark.getYRot()))<28;
        var step=strike.step(shark.level(),centre,aim,range,aligned);
        if(step==ChumStrike.Step.MISS) {finish();return;}
        if(step==ChumStrike.Step.APPROACH) {
            // Avoid a path search for moving food. SwimControl turns and Minecraft resolves collisions.
            Vec3 to=delta.lengthSqr()<1?aim.add(offset):aim;
            var at=BlockPos.containing(to);
            if(!shark.level().hasChunkAt(at)||!shark.level().getFluidState(at).is(Fluids.WATER)) {
                finish();return;
            }
            shark.getMoveControl().setWantedPosition(to.x,to.y-shark.getBbHeight()*.5,to.z,speed);
            return;
        }
        shark.getMoveControl().setWantedPosition(shark.getX(),shark.getY(),shark.getZ(),0);
        shark.setYRot(Mth.approachDegrees(shark.getYRot(),yaw,21));
        shark.setYBodyRot(shark.getYRot());
        shark.getLookControl().setLookAt(food);
        boolean lunge=step==ChumStrike.Step.LUNGE;
        shark.strikeState(strike.tell.sync(),lunge);
        shark.setDeltaMovement(lunge?strike.push(delta):shark.getDeltaMovement().scale(.35));
        if(step==ChumStrike.Step.BITE) {
            if(offered(food)&&ChumStrike.contact(centre,food.position()))consumeBait(food);
            finish();
        }
    }
    @Override protected void fed() {
        taken++;
        shark.strikeState(0,false);
        shark.sate(ReefStrikeGoal.satiety(dice(),ReefStrikeGoal.duskOrNight(shark.level().getDefaultClockTime())));
        shark.tookFish(null);
        if(shark.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.BUBBLE,food.getX(),food.getY(),food.getZ(),4,.1,.1,.1,.02);
        }
    }
    @Override public void stop() {
        finish();
        super.stop();
    }
}
