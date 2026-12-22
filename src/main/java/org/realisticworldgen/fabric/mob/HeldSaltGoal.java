package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.Bison;
import org.realisticworldgen.fabric.fauna.Moose;
import org.realisticworldgen.fabric.fauna.MooseGuardGoal;
import org.realisticworldgen.fabric.fauna.Vicuna;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;

/** MU-18. A handler can lead calm adults at a walk. No feeding, face memory or lick payment. */
public final class HeldSaltGoal extends Goal {
    private static final Identifier SALT=Identifier.fromNamespaceAndPath("realistic_worldgen","salt");
    private static final byte STAND=-85,WIDE_STAND=-86;
    private static final int[][] RING={{3,0},{2,2},{0,3},{-2,2},{-3,0},{-2,-2},{0,-3},{2,-2}};
    // Vanilla centres a two-cell walking node at x+1,z+1. Mirror its anchors about the handler's centre.
    private static final int[][] WIDE_RING={{6,-1},{4,4},{0,6},{-5,4},{-7,0},{-5,-5},{-1,-7},{4,-5}};
    private final boolean wide;
    private final Animal animal;
    private final BooleanSupplier free;
    private Player leader;
    private BlockPos stand;
    private long nextLook,nextPath;

    private static Item salt() {
        var item=BuiltInRegistries.ITEM.getValue(SALT);
        return item==Items.AIR?null:item;
    }

    public static void install(GoalSelector goals,int priority,Animal animal,BooleanSupplier free) {
        if(salt()!=null) goals.addGoal(priority,new HeldSaltGoal(animal,free));
    }

    private HeldSaltGoal(Animal animal,BooleanSupplier free) {
        this.animal=animal;
        wide=animal instanceof Moose||animal instanceof Bison;
        this.free=free;
        setFlags(EnumSet.of(Flag.LOOK,Flag.MOVE));
    }

    // Calves can stay with their mothers without alarming the herd, but never get a target of their own.
    public static boolean offered(Mob mob,Player player) {
        return showingSalt(mob,player)&&!guardingCalf(mob);
    }

    // A cow with a calf keeps her normal assessment of the visitor. Check on selection and repath,
    // never scan for calves on every continuation tick. The live tell and charge interrupt immediately.
    private static boolean guardingCalf(Mob mob) {
        return mob instanceof Moose cow&&cow.guards()&&cow.calfNear(MooseGuardGoal.CALF_REACH)!=null;
    }

    private static boolean showingSalt(Mob mob,Player player) {
        if(player.level()!=mob.level()||!player.isAlive()||player.isRemoved()||player.isSpectator()
                ||player.isSprinting()||player.isUsingItem()||mob.getLastHurtByMob()==player) return false;
        Item salt=salt();
        if(salt==null||!player.isHolding(salt)) return false;
        if(mob instanceof Vicuna&&player.isShiftKeyDown()&&player.isHolding(Items.SHEARS)) return false;
        Mind mind=Mind.of(mob);
        return mind==null||!mind.faces.grudgeAgainst(player.getUUID(),mob.level().getGameTime());
    }

    private boolean ready() {
        return animal.isAlive()&&!animal.isBaby()&&!animal.isNoAi()&&animal.getLeashData()==null&&!animal.isPassenger()
                &&!animal.isVehicle()&&!animal.isInLove()&&animal.hurtTime==0&&animal.getTarget()==null
                &&!animal.isInWater()&&!animal.isInLava()&&!animal.isOnFire()&&free.getAsBoolean();
    }

    private boolean visible(Player player) {
        var a=animal.blockPosition();
        var b=player.blockPosition();
        return animal.level().hasChunksAt(BlockPos.min(a,b),BlockPos.max(a,b))&&animal.hasLineOfSight(player);
    }

    @Override public boolean canUse() {
        long now=animal.level().getGameTime();
        if(now<nextLook||animal.level().isClientSide()) return false;
        nextLook=now+10;
        if(!ready()) return false;
        leader=null;
        boolean checkedCalf=false;
        double best=12*12;
        for(var player:animal.level().players()) {
            double d=animal.distanceToSqr(player);
            if(d<best&&showingSalt(animal,player)) {
                // The same cow protects the same calf from every visitor in this selection pass.
                if(!checkedCalf&&guardingCalf(animal)) return false;
                checkedCalf=true;
                if(!visible(player)) continue;
                leader=player;
                best=d;
            }
        }
        return leader!=null;
    }

    @Override public boolean canContinueToUse() {
        return leader!=null&&ready()&&showingSalt(animal,leader)&&animal.distanceToSqr(leader)<16*16;
    }

    // One place per side, even on a slope. Only offer free places to the pathfinder.
    static BlockPos reserve(Spots.Claims claims,UUID who,BlockPos centre,long now,Predicate<BlockPos> safe,
                            Function<Set<BlockPos>,BlockPos> choose) {
        return reserve(claims,who,centre,now,safe,choose,false);
    }

    static BlockPos reserve(Spots.Claims claims,UUID who,BlockPos centre,long now,Predicate<BlockPos> safe,
                            Function<Set<BlockPos>,BlockPos> choose,boolean wide) {
        var sites=new HashSet<BlockPos>();
        for(int[] offset:wide?WIDE_RING:RING) {
            var at=centre.offset(offset[0],0,offset[1]);
            if(!safe.test(at)) {
                if(safe.test(at.above())) at=at.above();
                else if(safe.test(at.below())) at=at.below();
                else continue;
            }
            if(room(claims,at,who,now,wide)) sites.add(at);
        }
        var best=sites.isEmpty()?null:choose.apply(sites);
        return best!=null&&sites.contains(best)&&claims.claim(best,wide?WIDE_STAND:STAND,who,1,now)?best:null;
    }

    // Two handlers can have different anchors on the same patch of ground. A wide stand covers its
    // anchor through the southeast cell. Check just the anchors whose footprints intersect this one.
    private static boolean room(Spots.Claims claims,BlockPos at,UUID who,long now,boolean wide) {
        int end=wide?1:0;
        for(int x=-1;x<=end;x++) for(int z=-1;z<=end;z++) {
            var other=at.offset(x,0,z);
            if(!claims.free(other,WIDE_STAND,who,1,now)) return false;
            if(x>=0&&z>=0&&!claims.free(other,STAND,who,1,now)) return false;
        }
        return true;
    }

    private boolean support(BlockPos feet) {
        var level=animal.level();
        if(!level.getWorldBorder().isWithinBounds(feet)) return false;
        var below=feet.below();
        var floor=level.getBlockState(below);
        return floor.getFluidState().isEmpty()&&floor.isFaceSturdy(level,below,Direction.UP)
                &&!animal.getType().isBlockDangerous(floor)&&!animal.getType().isBlockDangerous(level.getBlockState(feet));
    }

    boolean safe(BlockPos feet) {
        if(!support(feet)) return false;
        if(wide&&(!support(feet.east())||!support(feet.south())||!support(feet.east().south()))) return false;
        var level=animal.level();
        var centre=Vec3.atBottomCenterOf(feet);
        if(wide) centre=centre.add(.5,0,.5);
        var box=animal.getBoundingBox().move(centre.subtract(animal.position()));
        return !level.containsAnyLiquid(box)&&level.noCollision(animal,box);
    }

    private BlockPos approach(Set<BlockPos> sites) {
        var nav=animal.getNavigation();
        double offset=wide?1:.5;
        for(var at:sites) if(animal.distanceToSqr(at.getX()+offset,at.getY(),at.getZ()+offset)<1) {
            nav.stop();
            return at;
        }
        if(stand!=null&&sites.contains(stand)&&!nav.isDone()&&nav.getPath().canReach()
                &&stand.equals(nav.getPath().getTarget())) return stand;
        // Search all sides together. A partial path to a nearer, sealed-off spot is not a stand.
        nav.stop();
        var route=nav.createPath(sites,0);
        return route!=null&&route.canReach()&&nav.moveTo(route,.95)?route.getTarget():null;
    }

    @Override public void start() {nextPath=0;}

    @Override public void tick() {
        if(!canContinueToUse()) {stop();return;}
        animal.getLookControl().setLookAt(leader,30,30);
        long now=animal.level().getGameTime();
        if(now<nextPath) return;
        nextPath=now+10;
        if(!visible(leader)||guardingCalf(animal)) {stop();return;}
        var claims=Spots.Claims.of(animal.level());
        var from=animal.blockPosition();
        // Set-based navigation pads max(16, FOLLOW_RANGE) by eight blocks. These animals use
        // 24 by default. This check also covers the ring, its supports and collision queries.
        int pad=8+Math.max(16,(int)Math.ceil(animal.getAttributeValue(Attributes.FOLLOW_RANGE)));
        if(!animal.level().hasChunksAt(from.offset(-pad,0,-pad),from.offset(pad,0,pad))) {stop();return;}
        var goal=reserve(claims,animal.getUUID(),leader.blockPosition(),now,this::safe,this::approach,wide);
        if(goal==null) {stop();return;}
        if(stand!=null&&!goal.equals(stand)) claims.release(stand,wide?WIDE_STAND:STAND,animal.getUUID());
        stand=goal;
    }

    @Override public void stop() {
        if(stand!=null) Spots.Claims.of(animal.level()).release(stand,wide?WIDE_STAND:STAND,animal.getUUID());
        stand=null;
        leader=null;
        animal.getNavigation().stop();
        nextLook=animal.level().getGameTime()+10;
    }
}
