package org.realisticworldgen.fabric.fauna;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.EnumSet;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.Squirrel;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.WildlifeGround;

/** Companionship for species with their own locomotion and growth hierarchies.
 * A meal and a change of posture each send one timestamp, never a packet per frame. */
public final class WildCompanions {
    private WildCompanions() {}
    static final int MEAL=48, FULL=3;
    private record Trust(UUID friend,int meals,boolean waitHere) {
        static final Codec<Trust> CODEC=RecordCodecBuilder.create(i->i.group(
                UUIDUtil.CODEC.fieldOf("friend").forGetter(Trust::friend),
                Codec.intRange(1,FULL).fieldOf("meals").forGetter(Trust::meals),
                Codec.BOOL.fieldOf("stay").forGetter(Trust::waitHere)).apply(i,Trust::new));
    }

    private static AttachmentType<Trust> trust;
    private static AttachmentType<Long> meal,changed;
    public static void install() {
        trust=AttachmentRegistry.create(Identifier.parse("cheesefries_mobs:companion"),b->b
                .persistent(Trust.CODEC).syncWith(StreamCodec.composite(
                        UUIDUtil.STREAM_CODEC,Trust::friend,ByteBufCodecs.VAR_INT,Trust::meals,
                        ByteBufCodecs.BOOL,Trust::waitHere,Trust::new),AttachmentSyncPredicate.all()));
        CompanionShoulder.install();
        meal=clock("last_treat");
        changed=clock("changed_posture");
        UseEntityCallback.EVENT.register((player,level,hand,e,hit)->offer(player,hand,e));
    }

    private static AttachmentType<Long> clock(String name) {
        return AttachmentRegistry.create(Identifier.fromNamespaceAndPath("cheesefries_mobs",name),
                b->b.syncWith(ByteBufCodecs.VAR_LONG,AttachmentSyncPredicate.all()));
    }

    private static Trust trust(Entity e) {
        return trust==null||!(e instanceof Mob)?null:((AttachmentTarget)e).getAttached(trust);
    }
    static UUID ownerId(Entity e) {
        Trust t=trust(e);
        return t!=null&&t.meals()==FULL?t.friend():null;
    }
    public static boolean bonded(Mob mob) {return ownerId(mob)!=null;}
    public static boolean staying(Mob mob) {
        Trust t=trust(mob);
        return t!=null&&t.meals()==FULL&&t.waitHere();
    }
    public static Player owner(Mob mob) {
        UUID id=ownerId(mob);
        return id==null?null:mob.level().getPlayerByUUID(id);
    }

    private static long since(Mob mob,AttachmentType<Long> key) {
        Long at=key==null?null:((AttachmentTarget)mob).getAttached(key);
        return at==null?Long.MAX_VALUE:Math.max(0,mob.level().getGameTime()-at);
    }
    public static boolean eating(Mob mob) {return since(mob,meal)<MEAL;}
    public static float treat(Mob mob,float partial) {
        long age=since(mob,meal);
        return age>=MEAL?0:Math.min(1,(age+partial)/MEAL);
    }
    public static float rest(Mob mob,float partial) {
        if(!bonded(mob)||mob.isInWater()||mob.isPassenger())return 0;
        float t=Math.min(1,(since(mob,changed)+partial)/10f);
        t=t*t*(3-2*t);
        return staying(mob)?t:1-t;
    }

    /** The journal and the interaction handler use the same allow-list. */
    public static java.util.List<net.minecraft.world.item.Item> treats(String species) {
        return switch(species) {
            case "sable" -> java.util.List.of(Items.SWEET_BERRIES,Items.RABBIT,Items.CHICKEN);
            case "stoat","barn_owl","snowy_owl","red_panda","squirrel",
                    "snowshoe_hare","american_pika","lesser_egyptian_jerboa" -> WildlifeDiet.foods(species);
            default -> java.util.List.of();
        };
    }

    public static boolean likes(Mob mob,ItemStack food) {
        return !food.isEmpty()&&treats(WildlifeCourtship.species(mob)).contains(food.getItem());
    }

    static InteractionResult offer(Player player,InteractionHand hand,Entity animal) {
        if(!(animal instanceof Mob mob)||player.isSpectator()||!player.isAlive()||!mob.isAlive()
                ||player.level()!=mob.level()||mob.isPassenger()||mob.isVehicle()
                ||treats(WildlifeCourtship.species(mob)).isEmpty())return InteractionResult.PASS;
        ItemStack food=player.getItemInHand(hand);
        UUID id=ownerId(mob);
        if(id!=null&&!id.equals(player.getUUID())) {
            // Don't let ordinary or sneak use fall through to native trust or breeding handlers.
            return likes(mob,food)||WildlifeDiet.accepts(WildlifeCourtship.species(mob),food)
                    ?InteractionResult.FAIL:InteractionResult.PASS;
        }
        if(CompanionShoulder.riding(mob))return InteractionResult.FAIL;
        if(id!=null&&player.isShiftKeyDown()&&hand==InteractionHand.MAIN_HAND&&food.isEmpty()
                &&player.getOffhandItem().isEmpty()&&CompanionShoulder.supports(WildlifeCourtship.species(mob)))
            return CompanionShoulder.board(mob,player);
        if(player.isSecondaryUseActive()) {
            // Reject blocked meals here too, before a vanilla Animal can enter a separate love timer.
            if(id!=null&&likes(mob,food)&&(staying(mob)||eating(mob)
                    ||!WildlifeDiet.accepts(WildlifeCourtship.species(mob),food)))return InteractionResult.FAIL;
            return InteractionResult.PASS;
        }
        if(food.isEmpty()&&id!=null&&hand==InteractionHand.MAIN_HAND&&!likes(mob,player.getOffhandItem())
                &&!player.getOffhandItem().is(Items.LEAD)&&!player.getOffhandItem().is(Items.NAME_TAG)) {
            if(mob.level() instanceof ServerLevel) {
                boolean stay=!staying(mob);
                var target=(AttachmentTarget)mob;
                target.setAttached(trust,new Trust(id,FULL,stay));
                target.setAttached(changed,mob.level().getGameTime());
                mob.getNavigation().stop();
                mob.setTarget(null);
            }
            return InteractionResult.SUCCESS;
        }
        if(!likes(mob,food))return InteractionResult.PASS;
        if(mob instanceof Squirrel s&&s.working()==Squirrel.Work.DEN
                ||mob instanceof RedPanda p&&p.activity()!=RedPanda.Activity.WALK&&id==null
                ||id==null&&!leadAllowsTrust(mob,player))return InteractionResult.FAIL;
        if(!(mob.level() instanceof ServerLevel level)||eating(mob))return InteractionResult.SUCCESS;
        var data=(AttachmentTarget)mob;
        Trust t=trust(mob);
        int meals=t!=null&&player.getUUID().equals(t.friend())?t.meals():0;
        if(id==null) {
            if(mob instanceof Sable s)meals=Math.max(meals,Math.min(FULL-1,s.trustOf(player)));
            if(++meals==FULL)bond(mob,player);
            else {
                keep(mob);
                data.setAttached(trust,new Trust(player.getUUID(),meals,false));
            }
        }
        data.setAttached(meal,level.getGameTime());
        if(mob instanceof Mind.Holder h)h.mind().fedBy(mob,player);
        mob.getLookControl().setLookAt(player,30,25);
        mob.heal(3);
        var mouth=mob.getEyePosition().add(mob.getLookAngle().scale(mob.getBbWidth()*.4));
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM,food.getItem()),mouth.x,mouth.y-.04,mouth.z,
                4,.05,.04,.05,.015);
        level.sendParticles(meals==FULL?ParticleTypes.HEART:ParticleTypes.HAPPY_VILLAGER,
                mob.getX(),mob.getEyeY()+.18,mob.getZ(),meals==FULL?5:meals,.15,.08,.15,.01);
        mob.playSound(SoundEvents.GENERIC_EAT.value(),.18F,1.14F);
        food.consume(1,player);
        return InteractionResult.SUCCESS;
    }

    // A saved lead can wait 100 ticks for its holder, long enough for all three meals.
    // A knot, like a live non-player holder, grants no player feeding rights.
    private static boolean leadAllowsTrust(Mob mob,Player player) {
        if(mob.isLeashed())return mob.getLeashHolder()==player;
        var lead=mob.getLeashData();
        return lead==null||lead.delayedLeashInfo==null
                ||lead.delayedLeashInfo.map(id->id.equals(player.getUUID()),knot->false);
    }

    static void bond(Mob mob,Player player) {
        if(bonded(mob)||treats(WildlifeCourtship.species(mob)).isEmpty())return;
        adopt(mob,player.getUUID());
        if(mob instanceof Sable sable)sable.trustOwner(player);
    }
    static void adopt(Mob mob,UUID id) {
        ((AttachmentTarget)mob).setAttached(trust,new Trust(id,FULL,false));
        keep(mob);
        mob.getNavigation().stop();
        mob.setTarget(null);
    }

    private static void keep(Mob mob) {
        mob.setPersistenceRequired();
        mob.removeTag(LandStock.TAG);
        if(mob instanceof SmallFauna small)small.setStocked(false);
        if(mob instanceof PerchBird bird)bird.setWildAmbient(false);
    }

    public static void register(Mob mob,GoalSelector goals) {
        goals.addGoal(-1,new Follow(mob));
    }

    private static final class Follow extends Goal {
        final Mob pet;
        int next;
        Follow(Mob pet) {
            this.pet=pet;
            setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP,Flag.TARGET));
        }
        @Override public boolean canUse() {return (bonded(pet)||eating(pet))&&!pet.isPassenger();}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {pet.setTarget(null);next=0;}
        @Override public void stop() {pet.getNavigation().stop();}
        @Override public void tick() {
            if(pet.isInWater()||pet.isInLava())pet.getJumpControl().jump();
            Player friend=owner(pet);
            if(staying(pet)||eating(pet)||friend==null||!friend.isAlive()||friend.isSpectator()||pet.mayBeLeashed()) {
                pet.getNavigation().stop();
                return;
            }
            if(WildlifeCourtship.seeking(pet,pet.level().getGameTime()))return;
            double distance=pet.distanceToSqr(friend);
            pet.getLookControl().setLookAt(friend,20,25);
            if(distance<4) {pet.getNavigation().stop();return;}
            if(--next>0)return;
            next=10;
            if(distance>=144&&catchUp(pet,friend))return;
            if(distance>9||!pet.getNavigation().isDone())pet.getNavigation().moveTo(friend,distance>36?1.32:1.05);
        }
    }

    /** A full drift can report a sturdy top without supporting this animal. Check a brittle
     * lid only over a real drop, and only for companions whose steps can crack it. */
    public static boolean unsafeSupport(Mob pet,BlockPos feet,BlockState floor) {
        if(WildlifeGround.freezingPowder(floor))return !PowderSnowBlock.canEntityWalkOnPowderSnow(pet);
        return pet.level() instanceof ServerLevel level&&WildlifeGround.brittleDrop(level,feet,floor)
                &&!pet.is(EntityTypeTags.DOES_NOT_BREAK_BRITTLE_ICE)&&level.getGameRules().get(GameRules.MOB_GRIEFING);
    }

    private static final int[] LANDING_Y={0,1,-1};

    /** Try a loaded, dry landing spot. Never take a pet across dimensions or out of a lead. */
    public static boolean catchUp(Mob mob,Player friend) {
        if(CompanionShoulder.riding(mob)||!(mob.level() instanceof ServerLevel level)||friend.level()!=level||!friend.isAlive()||friend.isSpectator()
                ||!friend.getUUID().equals(ownerId(mob))||staying(mob)||mob.mayBeLeashed()||mob.isPassenger()
                ||mob.isVehicle()||mob.distanceToSqr(friend)<144)return false;
        BlockPos origin=friend.blockPosition();
        int start=mob.getRandom().nextInt(16);
        for(int i=0;i<16;i++) {
            int n=(start+i)%16;
            int x=n<4?n-2:n<8?2:n<12?10-n:-2;
            int z=n<4?-2:n<8?n-6:n<12?2:14-n;
            for(int y:LANDING_Y) {
                BlockPos at=origin.offset(x,y,z);
                if(!level.hasChunkAt(at)||!level.isInWorldBounds(at)||!level.getWorldBorder().isWithinBounds(at)
                        ||!level.getBlockState(at.above()).isAir())continue;
                var surface=level.getBlockState(at);
                if(!surface.isAir()&&!surface.is(Blocks.SNOW)&&!surface.is(Blocks.SHORT_GRASS))continue;
                var ground=level.getBlockState(at.below());
                if(mob.getType().isBlockDangerous(ground)||ground.getBlock() instanceof org.realisticworldgen.fabric.QuicksandBlock
                        // A dry vent can start scalding between recall and the pet's next step.
                        ||ground.getBlock() instanceof org.realisticworldgen.fabric.GeyserVentBlock
                        ||ground.is(net.minecraft.tags.BlockTags.INVALID_SPAWN_INSIDE)||ground.is(Blocks.POWDER_SNOW)
                        ||!ground.isFaceSturdy(level,at.below(),Direction.UP)||ground.is(Blocks.MAGMA_BLOCK)
                        ||ground.is(Blocks.CAMPFIRE)||ground.is(Blocks.SOUL_CAMPFIRE)
                        ||ground.is(Blocks.CACTUS)||!ground.getFluidState().isEmpty()||unsafeSupport(mob,at,ground))continue;
                var shape=surface.getCollisionShape(level,at);
                Vec3 spot=Vec3.atBottomCenterOf(at).add(0,shape.isEmpty()?0:shape.max(Direction.Axis.Y),0);
                var box=mob.getBoundingBox().move(spot.subtract(mob.position()));
                if(!level.getWorldBorder().isWithinBounds(box)||!level.noCollision(mob,box)
                        ||!level.getEntities(mob,box).isEmpty())continue;
                mob.getNavigation().stop();
                mob.snapTo(spot,mob.getYRot(),0);
                mob.setDeltaMovement(Vec3.ZERO);
                mob.resetFallDistance();
                return true;
            }
        }
        return false;
    }
}
