package org.realisticworldgen.fabric.fauna;

import com.mojang.serialization.Codec;
import java.lang.ref.WeakReference;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.HedgehogShoulder;
import org.realisticworldgen.fabric.Squirrel;

/** The pet stays an entity. Save only the occupied side, never a live claim on a player. */
public final class CompanionShoulder {
    private CompanionShoulder() {}

    private static final class Ride {
        final boolean left;
        WeakReference<Player> carrier;
        boolean stood;
        Ride(boolean left) {this.left=left;}
        boolean left() {return left;}
    }

    private static AttachmentType<Ride> shoulder;

    static void install() {
        shoulder=AttachmentRegistry.create(Identifier.parse("cheesefries_mobs:companion_shoulder"),b->b
                .persistent(Codec.BOOL.xmap(Ride::new,Ride::left))
                .syncWith(ByteBufCodecs.BOOL.map(Ride::new,Ride::left),CompanionShoulder::shareWith));
        // Only the side survives a save. Restore the perch's collision flag before
        // baseTick checks for suffocation. The first aiStep clears it and lands locally.
        ServerEntityEvents.ENTITY_LOAD.register((entity,level)->{
            if(entity instanceof Mob pet&&riding(pet)&&supports(WildlifeCourtship.species(pet))) pet.noPhysics=true;
        });
    }

    public static boolean supports(String species) {
        return switch(species) {
            case "barn_owl","snowy_owl","sable","stoat","squirrel","american_pika","lesser_egyptian_jerboa" -> true;
            default -> false;
        };
    }

    private static Ride ride(Mob pet) {
        return shoulder==null?null:((AttachmentTarget)pet).getAttached(shoulder);
    }

    public static boolean riding(Mob pet) {return ride(pet)!=null;}

    // A reloaded side schedules a local landing. It gives no claim on a returning player.
    private static Player carrier(Ride r,Level level) {
        Player player=r.carrier==null?null:r.carrier.get();
        return player!=null&&player.level()==level&&player.isAlive()&&!player.isRemoved()?player:null;
    }

    private static boolean shareWith(AttachmentTarget target,Player viewer) {
        Ride r=target.getAttached(shoulder);
        // Always forward removals to clients that saw a live ride.
        return r==null||carrier(r,viewer.level())!=null;
    }

    public static boolean occupies(Mob pet,Player player,boolean left) {
        Ride r=ride(pet);
        return r!=null&&r.left==left&&player.getUUID().equals(WildCompanions.ownerId(pet))
                &&(pet.level().isClientSide()||carrier(r,pet.level())==player);
    }

    private static boolean parrot(Player player,boolean left) {
        return (left?player.getShoulderParrotLeft():player.getShoulderParrotRight()).isPresent();
    }

    private static boolean available(Player player,boolean left) {
        return !parrot(player,left)&&!HedgehogShoulder.occupied(player,left);
    }

    private static boolean upright(Player player) {
        return player.isAlive()&&!player.isRemoved()&&!player.isSpectator()&&!player.isSleeping()
                &&!player.isPassenger()&&!player.isVehicle()&&!player.isFallFlying()&&!player.getAbilities().flying
                &&!player.isInWater()&&!player.isInLava()&&!player.isInPowderSnow;
    }

    private static InteractionResult hint(Player player,String key,String message) {
        player.sendOverlayMessage(Component.translatableWithFallback("message.realistic_worldgen.shoulder."+key,message));
        return InteractionResult.SUCCESS;
    }

    // WildCompanions already checked ownership, hand, species and passengers.
    static InteractionResult board(Mob pet,Player player) {
        if(pet.level().isClientSide()) return InteractionResult.SUCCESS;
        if(pet.mayBeLeashed()) return hint(player,"lead","Remove the lead first.");
        if(!upright(player)) return hint(player,"land","Dismount and move to dry ground first.");
        if(WildCompanions.eating(pet)||WildlifeCourtship.seeking(pet,pet.level().getGameTime())
                ||pet instanceof HuntingOwl owl&&(owl.pinPoint()!=null||owl.nestBusy())
                ||pet instanceof Squirrel s&&switch(s.working()) {
                    case DEN,CLIMB,CLING,LEAP -> true;
                    default -> false;
                }) return hint(player,"busy","Your companion is busy. Try again in a moment.");
        boolean left=available(player,true);
        if(!left&&!available(player,false)) return hint(player,"full","Both shoulders are occupied.");
        if(pet instanceof HuntingOwl owl&&owl.flying()) owl.flight().stop();
        pet.getNavigation().stop();
        pet.setTarget(null);
        Ride r=new Ride(left);
        r.carrier=HedgehogShoulder.claim(player,left);
        ((AttachmentTarget)pet).setAttached(shoulder,r);
        perch(pet,player,r.left);
        return InteractionResult.SUCCESS;
    }

    public static Vec3 position(Mob pet,Player player,float partial) {
        Ride r=ride(pet);
        return position(pet,player,r!=null&&r.left,partial);
    }

    private static Vec3 position(Mob pet,Player player,boolean left,float partial) {
        float yaw=Mth.rotLerp(partial,player.yBodyRotO,player.yBodyRot);
        double side=pet instanceof HuntingOwl?.435:.407;
        return player.getPosition(partial).add(new Vec3(left?side:-side,player.isCrouching()?1.09:1.39,0)
                .scale(player.getScale()).yRot(-yaw*Mth.DEG_TO_RAD));
    }

    private static void perch(Mob pet,Player player,boolean left) {
        pet.noPhysics=true;
        pet.setDeltaMovement(Vec3.ZERO);
        pet.resetFallDistance();
        pet.setPos(position(pet,player,left,1));
        pet.setYRot(player.yBodyRot);
        pet.yBodyRot=pet.yHeadRot=player.yBodyRot;
    }

    /** Stand once to arm release so the original crouch never puts the pet straight back down. */
    public static boolean tick(Mob pet) {
        Ride r=ride(pet);
        if(pet.level().isClientSide()) {
            pet.noPhysics=r!=null;
            return r!=null;
        }
        if(r==null) return false;
        Player player=r.carrier==null?null:r.carrier.get();
        if(player!=null&&player.level()==pet.level()&&player.getUUID().equals(WildCompanions.ownerId(pet))
                &&HedgehogShoulder.inRange(pet.distanceToSqr(player))&&upright(player)&&!parrot(player,r.left)
                &&pet.isAlive()&&!pet.isPassenger()&&!pet.isVehicle()&&!pet.mayBeLeashed()
                &&!(r.stood&&player.isShiftKeyDown())) {
            if(!player.isShiftKeyDown()) r.stood=true;
            perch(pet,player,r.left);
            return true;
        }

        // A reload, owner logout or replaced claim releases locally, without changing the stay order.
        ((AttachmentTarget)pet).removeAttached(shoulder);
        pet.noPhysics=false;
        if(!pet.isPassenger()&&pet.isAlive()) {
            pet.snapTo(HedgehogShoulder.landingSite(pet,player).feet());
            pet.setDeltaMovement(Vec3.ZERO);
            pet.resetFallDistance();
        }
        return true;
    }
}
