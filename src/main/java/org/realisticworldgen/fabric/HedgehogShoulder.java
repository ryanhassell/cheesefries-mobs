package org.realisticworldgen.fabric;

import com.google.common.collect.MapMaker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.realisticworldgen.fabric.fauna.CompanionShoulder;
import org.realisticworldgen.fabric.fauna.WildCompanions;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.Hedgehog;
import org.realisticworldgen.fabric.mob.WildlifeGround;

import java.lang.ref.WeakReference;
import java.util.Map;

/** A hedgehog rides on the right, a cub on the left, and a glider has one preferred side. */
public final class HedgehogShoulder {
    private HedgehogShoulder() {}
    public static final int RANGE=8;

    public static boolean inRange(double squaredDistance) {return squaredDistance<=RANGE*RANGE;}

    // A player can leave an old rider's range, board another pet and return before the old rider ticks.
    // Weak keys compare player objects by identity. Neither side retains the player or any pet.
    private static final Map<Player,WeakReference<Player>> LEFT=new MapMaker().weakKeys().makeMap();
    private static final Map<Player,WeakReference<Player>> RIGHT=new MapMaker().weakKeys().makeMap();

    /** Only successful boarding replaces the previous rider's permission to follow on this side. */
    public static WeakReference<Player> claim(Player player,boolean left) {
        var carrier=new WeakReference<>(player);
        var previous=(left?LEFT:RIGHT).put(player,carrier);
        if(previous!=null) previous.clear();
        return carrier;
    }

    /** Check once on boarding. A previous pet may still be at the wearer's last position. */
    public static boolean occupied(Player player,boolean left) {
        return !player.level().getEntitiesOfClass(Mob.class,player.getBoundingBox().inflate(RANGE),
                pet->pet.isAlive()&&inRange(pet.distanceToSqr(player))
                        &&(CompanionShoulder.occupies(pet,player,left)
                        ||pet instanceof TamableAnimal tame&&tame.isOwnedBy(player)
                        &&(pet instanceof SugarGlider g&&g.onShoulder()&&g.leftShoulder()==left
                        ||left&&pet instanceof BrownBear b&&b.onShoulder()
                        ||!left&&pet instanceof Hedgehog h&&h.onShoulder()))).isEmpty();
    }

    public static Vec3 position(Player player,float partialTicks) {
        float yaw=Mth.rotLerp(partialTicks,player.yBodyRotO,player.yBodyRot);
        return player.getPosition(partialTicks).add(offset(yaw,player.getScale(),player.isCrouching()));
    }

    public static Vec3 offset(float yaw,float scale,boolean crouching) {
        return new Vec3(-.40,crouching?1.06:1.36,0).scale(scale).yRot(-yaw*Mth.DEG_TO_RAD);
    }

    public enum Pickup {
        READY(null), UNAVAILABLE(null),
        LEASHED("Remove the lead before picking up your hedgehog."),
        RIDING("Dismount before picking up your hedgehog."),
        PASSENGER("Set down your passenger before picking up your hedgehog."),
        OCCUPIED("Free your right shoulder for your hedgehog."),
        CROUCHING("Stand up to pick up your hedgehog. Crouch to put it down."),
        FLYING("Land before picking up your hedgehog."),
        WET("Move to dry ground before picking up your hedgehog."),
        FOOD("Your hedgehog is healthy. Put away the offhand food to pick it up.");

        private final String fallback;
        Pickup(String fallback) {this.fallback=fallback;}
        public Component hint() {
            return fallback==null?null:Component.translatableWithFallback(
                    "message.realistic_worldgen.hedgehog.pickup."+name().toLowerCase(java.util.Locale.ROOT),fallback);
        }
    }

    public static boolean canCarry(Hedgehog pet,Player player) {
        return carryStatus(pet,player)==Pickup.READY;
    }

    /** A saved lead can still be waiting for its player or fence knot to load. */
    public static boolean restoringLead(TamableAnimal pet) {
        return pet.mayBeLeashed()&&pet.getLeashHolder()==null;
    }

    public static Pickup carryStatus(Hedgehog pet,Player player) {
        if(!pet.isTame()||!pet.isOwnedBy(player)||!pet.isAlive()||player.level()!=pet.level()
                ||!player.isAlive()||player.isRemoved()||player.isSpectator()||player.isSleeping()
                ||pet.isPassenger()||pet.isVehicle()) return Pickup.UNAVAILABLE;
        if(pet.mayBeLeashed()) return Pickup.LEASHED;
        if(player.isPassenger()) return Pickup.RIDING;
        if(player.isVehicle()) return Pickup.PASSENGER;
        if(player.getShoulderParrotRight().isPresent()) return Pickup.OCCUPIED;
        if(player.isShiftKeyDown()) return Pickup.CROUCHING;
        if(player.isFallFlying()||player.getAbilities().flying) return Pickup.FLYING;
        if(player.isInWater()||player.isInLava()||player.isInPowderSnow) return Pickup.WET;
        return Pickup.READY;
    }

    public static Vec3 landing(Hedgehog pet) {return landing((TamableAnimal)pet);}
    static Vec3 landing(TamableAnimal pet) {return landingSite(pet).feet();}

    /** Only an unshared, dry dismount beside the owner can accept a new stay order. */
    public record Landing(Vec3 feet,boolean separateFloor) {}

    /** Search only loaded, nearby terrain. Never follow an owner across a portal or a long teleport. */
    public static Landing landingSite(TamableAnimal pet) {
        return landingSite(pet,pet.getOwner());
    }

    public static Landing landingSite(Mob pet,LivingEntity owner) {
        var anchor=owner!=null&&owner.level()==pet.level()&&pet.distanceToSqr(owner)<16?owner:pet;
        var level=pet.level();
        var origin=anchor.blockPosition();
        // A hedgehog or sugar glider keeps its tame flag even when its carrier is offline.
        boolean companion=WildCompanions.bonded(pet)
                ||pet instanceof Hedgehog hog&&hog.isTame()
                ||pet instanceof SugarGlider glider&&glider.isTame();
        var size=pet.getDimensions(pet.getPose());
        Vec3 underOwner=null,shared=null,enclosed=null;
        for(int dy:landingHeights(anchor==pet)) {
            for(var cell:BlockPos.spiralAround(origin.above(dy),2,Direction.EAST,Direction.SOUTH)) {
                if(!level.isInWorldBounds(cell)||!level.isLoaded(cell)||!level.getFluidState(cell).isEmpty()) continue;
                var feet=DismountHelper.findSafeDismountLocation(pet.getType(),level,cell,true);
                if(feet==null||!openDescent(pet,cell,dy)) continue;
                if(companion&&WildCompanions.unsafeSupport(pet,cell,level.getBlockState(cell.below()))) continue;
                var box=size.makeBoundingBox(feet);
                // A released pet can use a Nether portal immediately. Its empty collision shape passes vanilla dismount checks.
                if(!fits(pet,box,companion)||level.getBlockStates(box.deflate(1.0E-6)).anyMatch(state->
                        !state.getFluidState().isEmpty()||state.is(BlockTags.INVALID_SPAWN_INSIDE)||state.is(BlockTags.PORTALS)
                                ||pet.getType().isBlockDangerous(state)
                                // The floor under a trap can pass dismount checks with the body inside it.
                                ||companion&&(state.getBlock() instanceof QuicksandBlock||WildlifeGround.freezingPowder(state)))) continue;
                if(otherPetAt(pet,box)) {
                    if(shared==null) shared=feet;
                    continue;
                }
                // A rider can fit inside a sealed cavity even when the search starts at the carrier's feet.
                if(companion&&enclosedCell(level,cell,pet.getBbWidth())) {
                    if(enclosed==null) enclosed=feet;
                    continue;
                }
                if(anchor!=pet&&box.intersects(anchor.getBoundingBox())) {
                    if(underOwner==null) underOwner=feet;
                    continue;
                }
                return new Landing(feet,anchor!=pet);
            }
        }
        if(underOwner!=null) return new Landing(underOwner,false);
        if(enclosed!=null) return new Landing(enclosed,false);
        if(shared!=null) return new Landing(shared,false);
        return new Landing(fallback(pet,origin,companion),false);
    }

    private static boolean enclosedCell(Level level,BlockPos cell,double width) {
        for(var side:Direction.values()) {
            var wall=cell.relative(side);
            if(!level.isInWorldBounds(wall)||!level.isLoaded(wall)
                    ||!blocksExit(level,wall,side,width)) return false;
        }
        return true;
    }

    private static boolean blocksExit(Level level,BlockPos wall,Direction side,double width) {
        var state=level.getBlockState(wall);
        if(state.isCollisionShapeFullBlock(level,wall)) return true;
        // A thin trapdoor can seal the near face as a lid, floor or upright shutter.
        if(state.getBlock() instanceof TrapDoorBlock)
            return Block.isFaceFull(state.getCollisionShape(level,wall),side.getOpposite());
        var axis=side.getAxis();
        // A slab can close the floor or ceiling even when its far half contains water.
        if(axis==Direction.Axis.Y) return state.getBlock() instanceof SlabBlock
                &&Block.isFaceFull(state.getCollisionShape(level,wall),side.getOpposite());
        if(!(state.getBlock() instanceof FenceBlock)) return false;
        // Only a continuous rail too close for the pet to clear the recess blocks the exit.
        var across=axis==Direction.Axis.X?Direction.Axis.Z:Direction.Axis.X;
        for(var rail:state.getCollisionShape(level,wall).toAabbs()) {
            if(rail.minY>0||rail.maxY<1||rail.min(across)>0||rail.max(across)<1) continue;
            double gap=side==Direction.EAST||side==Direction.SOUTH?rail.min(axis):1-rail.max(axis);
            if(gap<width) return true;
        }
        return false;
    }

    private static Vec3 fallback(Mob pet,BlockPos origin,boolean companion) {
        var level=pet.level();
        var size=pet.getDimensions(pet.getPose());
        // Collision alone also accepts lava. Prefer the surface of nearby water to unsupported air.
        Vec3 open=null,submerged=null,lower=null,sharedSurface=null;
        for(var cell:BlockPos.spiralAround(origin,2,Direction.EAST,Direction.SOUTH)) {
            if(!level.isInWorldBounds(cell)||!level.isLoaded(cell)) continue;
            var state=level.getBlockState(cell);
            var below=level.getBlockState(cell.below());
            if(!fallbackSpace(state,below)||pet.getType().isBlockDangerous(state)
                    ||pet.getType().isBlockDangerous(below)) continue;
            // The owner's feet can already be underwater when the shoulder releases.
            // Look up through water only, never through ice or a low ceiling.
            if(landingWater(state)) {
                for(int up=1;up<=2;up++) {
                    var above=cell.above(up);
                    if(!level.isInWorldBounds(above)) break;
                    var next=level.getBlockState(above);
                    if(landingWater(next)) continue;
                    var surface=Vec3.atBottomCenterOf(above);
                    var box=size.makeBoundingBox(surface);
                    if(next.isAir()&&fallbackClear(pet,box,companion)) {
                        if(!otherPetAt(pet,box)) return surface;
                        if(sharedSurface==null) sharedSurface=surface;
                    }
                    break;
                }
            }
            var spot=Vec3.atBottomCenterOf(cell);
            if(!fallbackClear(pet,size.makeBoundingBox(spot),companion)) continue;
            if(landingWater(state)) {
                if(submerged==null) submerged=spot;
                continue;
            }
            if(landingWater(below)) {
                if(!otherPetAt(pet,size.makeBoundingBox(spot))) return spot;
                if(sharedSurface==null) sharedSurface=spot;
                continue;
            }
            // After logout the search starts at shoulder height. A single air gap can hide
            // a safe water surface beside a lava drop. Descend through clear air only.
            for(int down=1;down<=2&&lower==null&&below.isAir();down++) {
                var feet=cell.below(down);
                if(!level.isInWorldBounds(feet.below())) break;
                below=level.getBlockState(feet.below());
                if(!landingWater(below)) continue;
                var surface=Vec3.atBottomCenterOf(feet);
                var box=size.makeBoundingBox(surface);
                if(!fallbackClear(pet,box,companion)) break;
                if(!otherPetAt(pet,box)) lower=surface;
                else if(sharedSurface==null) sharedSurface=surface;
            }
            if(open==null) open=spot;
        }
        if(lower!=null) return lower;
        if(sharedSurface!=null) return sharedSurface;
        // In a fully enclosed hazard stay where the pet was, never snap it into the owner's lava cell.
        if(submerged!=null) return submerged;
        return open!=null?open:pet.position();
    }

    // After logout or a level change the origin is the shoulder, one block above the wearer's feet.
    static int[] landingHeights(boolean fromShoulder) {
        return fromShoulder?new int[]{0,-1,1,-2,-3}:new int[]{0,-1,1,-2};
    }

    // A low pocket beneath the portal frame can have a safe floor but no way down to it.
    static boolean openDescent(LivingEntity pet,BlockPos cell,int dy) {
        var level=pet.level();
        for(int i=1;i< -dy;i++) {
            var at=cell.above(i);
            var state=level.getBlockState(at);
            if(!state.getCollisionShape(level,at).isEmpty()||!state.getFluidState().isEmpty()
                    ||state.is(BlockTags.PORTALS)||pet.getType().isBlockDangerous(state)) return false;
        }
        return true;
    }

    // Vanilla dismount checks cover blocks and the border. Prefer a free spot for the second pet.
    static boolean otherPetAt(LivingEntity pet,AABB box) {
        return !pet.level().getEntitiesOfClass(Mob.class,box,
                other->other!=pet&&other.isAlive()&&!other.noPhysics
                        &&(other instanceof TamableAnimal tame&&tame.isTame()||WildCompanions.bonded(other))).isEmpty();
    }

    // Vanilla dismount checks see blocks and the border, but a boat can occupy the water surface.
    private static boolean fits(Mob pet,AABB box,boolean companion) {
        var level=pet.level();
        return DismountHelper.canDismountTo(level,pet,box)&&(!companion||level.noEntityCollision(pet,box));
    }

    private static boolean fallbackClear(Mob pet,AABB box,boolean companion) {
        return fits(pet,box,companion)
                &&pet.level().getBlockStates(box.deflate(1.0E-6)).noneMatch(state->
                        state.is(BlockTags.PORTALS)||pet.getType().isBlockDangerous(state));
    }

    // Seagrass and kelp occupy source water without blocking the pet. A fluid check
    // alone would also admit solid waterlogged blocks and bubble columns.
    static boolean landingWater(BlockState state) {
        return state.is(Blocks.WATER)||state.is(Blocks.SEAGRASS)||state.is(Blocks.TALL_SEAGRASS)
                ||state.is(Blocks.KELP)||state.is(Blocks.KELP_PLANT);
    }

    static boolean fallbackSpace(BlockState state,BlockState below) {
        return (state.isAir()||landingWater(state))&&!below.is(BlockTags.PORTALS)&&!below.is(Blocks.LAVA)
                &&!below.is(Blocks.MAGMA_BLOCK)&&!below.is(Blocks.POWDER_SNOW);
    }
}
