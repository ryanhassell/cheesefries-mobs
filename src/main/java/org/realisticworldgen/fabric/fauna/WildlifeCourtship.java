package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.BrownBear;
import org.realisticworldgen.fabric.SugarGlider;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** A player-fed pair can raise young even when its wild AI has no mating goal.
 * Only recently fed animals look for a mate. Nothing here alters ambient spawn weights. */
public final class WildlifeCourtship {
    private WildlifeCourtship() {}
    static final int LOVE=600, REST=6000, GROW=24000;
    private static final String GROWING="cf_growing_", RESTING="cf_resting_";
    private static final Identifier YOUNG=Identifier.fromNamespaceAndPath("cheesefries_mobs","juvenile");
    private record Timer(long until,String tag,UUID feeder) {
        Timer(long until,String tag) {this(until,tag,null);}

        // A feeding belongs to the owner who offered it. Rest and growth timers survive transfers.
        boolean validFor(Entity animal) {
            if(feeder==null)return !tag.isEmpty()||WildCompanions.ownerId(animal)==null;
            return feeder.equals(WildCompanions.ownerId(animal))||animal instanceof TamableAnimal pet&&pet.isTame()
                    &&pet.getOwnerReference()!=null&&feeder.equals(pet.getOwnerReference().getUUID());
        }
    }
    private static final Map<Entity,Timer> active=new WeakHashMap<>();

    public static void install() {
        UseEntityCallback.EVENT.register((player,level,hand,entity,hit)->offer(player,hand,entity));
        UseBlockCallback.EVENT.register((player,level,hand,hit)->{
            if(hit.getDirection()!=Direction.UP||!player.isShiftKeyDown()||player.isSpectator()
                    ||!player.isAlive()||!player.mayBuild()||!player.getItemInHand(hand).is(Items.WHEAT_SEEDS))
                return InteractionResult.PASS;
            BlockPos soil=hit.getBlockPos();
            if(!AntTrail.bareGround(level.getBlockState(soil))||!level.getBlockState(soil.above()).isAir())
                return InteractionResult.PASS;
            // A trail represents a colony, so offer seeds at a second suitable clearing.
            var trails=level.getEntitiesOfClass(AntTrail.class,new AABB(soil).inflate(8));
            if(trails.isEmpty()) return InteractionResult.PASS;
            if(level instanceof ServerLevel server) {
                for(var parent:trails) {
                    if(active.containsKey(parent)) continue;
                    var trail=new AntTrail(AntContent.TRAIL,server);
                    if(!trail.placeAt(server,soil.above())||!server.addFreshEntity(trail)) continue;
                    snack(server,player,hand,parent);
                    mark(server,parent,RESTING,REST);
                    mark(server,trail,GROWING,GROW);
                    hearts(server,trail);
                    break;
                }
            }
            return InteractionResult.SUCCESS;
        });
        ServerEntityEvents.ENTITY_LOAD.register((e,level)->resume(level,e));
        ServerEntityEvents.ENTITY_UNLOAD.register((e,level)->active.remove(e));
        ServerTickEvents.END_LEVEL_TICK.register(WildlifeCourtship::tick);
    }

    static String species(Entity e) {
        var id=BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        return id.getNamespace().equals("realistic_worldgen")?id.getPath():"";
    }

    static InteractionResult offer(Player player,InteractionHand hand,Entity animal) {
        if(animal instanceof BrownBear||animal instanceof AntTrail||carried(animal)||player.isSpectator()||!player.isAlive()
                ||!animal.isAlive()||animal.isPassenger()||animal.isVehicle()||player.level()!=animal.level())
            return InteractionResult.PASS;
        // Tamed yaks already track breeding in Animal. A second timer on sneak-feed
        // charges twice and leaves mixed pairs unable to mate. Respect the yak's lead check too.
        if(animal instanceof Yak yak&&(yak.isTamed()||!yak.leadAllows(player)))
            return InteractionResult.PASS;
        UUID friend=WildCompanions.ownerId(animal);
        if(friend!=null&&(!friend.equals(player.getUUID())||!player.isSecondaryUseActive()
                ||WildCompanions.staying((Mob)animal)||WildCompanions.eating((Mob)animal)))return InteractionResult.PASS;
        var stack=player.getItemInHand(hand);
        if(stack.isEmpty()) return InteractionResult.PASS;
        String id=species(animal);
        if(!WildlifeDiet.supports(id)) return InteractionResult.PASS;
        boolean nativeFood=animal instanceof Animal a&&a.isFood(stack);
        if(!nativeFood&&!WildlifeDiet.accepts(id,stack)) return InteractionResult.PASS;
        if(animal instanceof TamableAnimal pet && (!pet.isTame()||!pet.isOwnedBy(player)||pet.isOrderedToSit()))
            return InteractionResult.PASS;
        // Reserve ordinary clicks for trust, taming and species-specific food interactions.
        if(!player.isSecondaryUseActive() && (nativeFood||animal instanceof TamableAnimal
                ||id.equals("sable")||id.equals("red_panda")&&stack.is(Items.BAMBOO)
                ||id.equals("lynx")&&stack.is(Items.RABBIT))) return InteractionResult.PASS;
        if(!(animal.level() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        var previous=active.get(animal);
        if((previous!=null&&previous.validFor(animal))||animal instanceof Animal a&&a.isInLove()) return InteractionResult.SUCCESS;
        if(animal instanceof AgeableMob ageable&&ageable.getAge()!=0) {
            if(ageable.getAge()<0&&ageable.canAgeUp()) {
                ageable.ageUp(Math.max(1,-ageable.getAge()/200));
                snack(level,player,hand,animal);
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER,animal.getX(),animal.getEyeY(),animal.getZ(),5,.2,.1,.2,0);
            }
            return InteractionResult.SUCCESS;
        }
        if(animal instanceof Mob mob&&(mob.isBaby()||mob.getTarget()!=null)) return InteractionResult.PASS;
        if(animal instanceof BirdFlock flock) {
            if(flock.count()>=flock.memberLimit()) return InteractionResult.SUCCESS;
            flock.fledge(1);
            mark(level,animal,RESTING,REST);
        } else if(animal instanceof SwarmEntity swarm) {
            if(swarm.count()>=swarm.maxCount()) return InteractionResult.SUCCESS;
            swarm.setCount(swarm.count()+1);
            mark(level,animal,RESTING,REST);
        } else active.put(animal,new Timer(level.getGameTime()+LOVE,"",friend!=null||animal instanceof TamableAnimal?player.getUUID():null));
        // Keep the adults a player has fed, even once their pairing timer expires.
        if(animal instanceof PerchBird bird)bird.setWildAmbient(false);
        snack(level,player,hand,animal);
        hearts(level,animal);
        return InteractionResult.SUCCESS;
    }

    private static void snack(ServerLevel level,Player player,InteractionHand hand,Entity e) {
        ItemStack stack=player.getItemInHand(hand);
        // The crumbs match the food, even when a player offers their last item.
        var mouth=e.getEyePosition().add(e.getLookAngle().scale(Math.min(.7,e.getBbWidth()*.45)));
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM,stack.getItem()),
                mouth.x,mouth.y-.04,mouth.z,5,.07,.06,.07,.025);
        boolean honey=stack.is(Items.HONEY_BOTTLE);
        stack.consume(1,player);
        if(honey&&!player.isCreative()) {
            var bottle=new ItemStack(Items.GLASS_BOTTLE);
            if(stack.isEmpty()) player.setItemInHand(hand,bottle);
            else if(!player.getInventory().add(bottle)) level.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(level,player.getX(),player.getY(),player.getZ(),bottle));
        }
        if(e instanceof Mob mob) {
            mob.getLookControl().setLookAt(player,30,25);
            if(mob instanceof Mind.Holder holder) holder.mind().fedBy(mob,player);
        }
        e.playSound(SoundEvents.GENERIC_EAT.value(),.28F,1.1F);
    }

    private static void hearts(ServerLevel level,Entity e) {
        level.sendParticles(ParticleTypes.HEART,e.getX(),e.getEyeY()+.18,e.getZ(),5,.23,.12,.23,.012);
    }

    private static void mark(ServerLevel level,Entity e,String prefix,int ticks) {
        long until=level.getGameTime()+ticks;
        String tag=prefix+until;
        e.addTag(tag);
        active.put(e,new Timer(until,tag));
        if(prefix.equals(GROWING)) scale(e,true);
    }

    private static void scale(Entity e,boolean small) {
        if(!(e instanceof LivingEntity living)) return;
        var scale=living.getAttribute(Attributes.SCALE);
        if(scale==null) return;
        if(small) scale.addOrUpdateTransientModifier(new AttributeModifier(YOUNG,-.43,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        else scale.removeModifier(YOUNG);
        e.refreshDimensions();
    }

    static void resume(ServerLevel level,Entity e) {
        if(e.entityTags().isEmpty()||!WildlifeDiet.supports(species(e))) return;
        for(String tag:e.entityTags()) {
            boolean growing=tag.startsWith(GROWING);
            if(!growing&&!tag.startsWith(RESTING)) continue;
            try {
                long until=Long.parseLong(tag.substring((growing?GROWING:RESTING).length()));
                active.put(e,new Timer(until,tag));
                if(growing) scale(e,true);
                return;
            } catch(NumberFormatException ignored) {
                // An unrelated scoreboard tag with this prefix.
            }
        }
    }

    static boolean seeking(Entity e,long now) {
        Timer timer=active.get(e);
        return timer!=null&&timer.tag().isEmpty()&&timer.until()>now&&e.isAlive()&&timer.validFor(e)
                &&!e.isPassenger()&&!e.isVehicle()&&!carried(e)
                &&(!(e instanceof AgeableMob a)||a.getAge()==0)
                &&(!(e instanceof Mob mob)||mob.getTarget()==null&&!mob.isBaby())
                &&(!(e instanceof Animal animal)||!animal.isInLove())
                &&(!(e instanceof Mob m)||!WildCompanions.staying(m))
                &&(!(e instanceof TamableAnimal pet)||!pet.isOrderedToSit());
    }

    private static boolean carried(Entity animal) {
        return animal instanceof Mob pet&&CompanionShoulder.riding(pet)
                ||animal instanceof Hedgehog hog&&hog.onShoulder()
                ||animal instanceof SugarGlider glider&&glider.onShoulder();
    }

    private static boolean sameOwner(Entity a,Entity b) {
        // Owner references compare UUIDs even while both players are offline.
        if(!java.util.Objects.equals(WildCompanions.ownerId(a),WildCompanions.ownerId(b)))return false;
        return !(a instanceof TamableAnimal pet)||b instanceof TamableAnimal mate
                &&pet.getOwnerReference()!=null&&pet.getOwnerReference().equals(mate.getOwnerReference());
    }

    static void tick(ServerLevel level) {
        long now=level.getGameTime();
        if(active.isEmpty()||now%10!=0) return;
        for(Entity e:new ArrayList<>(active.keySet())) {
            if(e==null||e.level()!=level) continue;
            var state=active.get(e);
            if(state==null) continue;
            if(!e.isAlive()||now>=state.until()||!state.validFor(e)) {
                active.remove(e);
                if(!state.tag().isEmpty()) e.removeTag(state.tag());
                if(state.tag().startsWith(GROWING)) scale(e,false);
                continue;
            }
            if(!seeking(e,now)) continue;
            if((state.until()-now)%100<10) hearts(level,e);
            Entity mate=null;
            double best=100;
            for(Entity other:level.getEntities(e,e.getBoundingBox().inflate(10),
                    o->o.getType()==e.getType()&&seeking(o,now))) {
                if(!sameOwner(e,other)) continue;
                double distance=e.distanceToSqr(other);
                if(distance<best) {mate=other;best=distance;}
            }
            if(mate==null) continue;
            if(e instanceof Mob mob) {
                if((e instanceof Canary||e instanceof Ostrich)&&!Canary.courtshipLoaded(e.getEyePosition(),mate.getEyePosition(),level::hasChunkAt)) continue;
                if(!mob.hasLineOfSight(mate)) continue;
                mob.getLookControl().setLookAt(mate,25,25);
                if(best>4&&mob instanceof PathfinderMob) mob.getNavigation().moveTo(mate,1);
            }
            double range=2.25+(e.getBbWidth()+mate.getBbWidth())*.5;
            if(best>range*range||state.until()-now>LOVE-40||active.get(mate).until()-now>LOVE-40) continue;
            birth(level,e,mate);
        }
    }

    static boolean birth(ServerLevel level,Entity a,Entity b) {
        if(a==b||a.getType()!=b.getType()||a.level()!=level||b.level()!=level||!sameOwner(a,b)
                ||!seeking(a,level.getGameTime())||!seeking(b,level.getGameTime())) return false;
        Entity child=null;
        if(a instanceof AgeableMob mother&&b instanceof AgeableMob father) child=mother.getBreedOffspring(level,father);
        if(child==null) child=a.getType().create(level,EntitySpawnReason.BREEDING);
        if(child==null||child.getType()!=a.getType()) return false;
        // Hedgehogs use the generic factory. Preserve any species-specific taming already done.
        if(child instanceof TamableAnimal baby&&a instanceof TamableAnimal parent&&!baby.isTame()) {
            baby.setOwnerReference(parent.getOwnerReference());
            baby.setTame(true,true);
        }
        UUID friend=WildCompanions.ownerId(a);
        if(friend!=null&&child instanceof Mob baby)WildCompanions.adopt(baby,friend);
        child.snapTo(a.position(),a.getYRot(),0);
        if(child instanceof AgeableMob ageable) {
            ageable.setAge(-GROW);
            if(!ageable.isBaby()) return false;
        } else mark(level,child,GROWING,GROW);
        if(child instanceof org.realisticworldgen.fabric.mob.RideParentGoal.Young young&&young.parent()==null)
            young.setParent(a.getUUID());
        if(child instanceof Manatee calf) calf.setMother(a.getUUID());
        if(child instanceof Mob mob) {
            mob.removeTag(LandStock.TAG);
            if(mob instanceof SmallFauna small) small.setStocked(false);
            mob.setPersistenceRequired();
        }
        if(child instanceof FlatSprite sprite&&a instanceof FlatSprite parent) sprite.setFace(parent.face());
        if(!level.noCollision(child,child.getBoundingBox())) {
            active.remove(child);
            return false;
        }
        if(child instanceof Canary chick&&a instanceof Canary first&&b instanceof Canary second)
            chick.tryScrape(level,first,second);
        Ostrich sitter=child instanceof Ostrich chick&&a instanceof Ostrich first&&b instanceof Ostrich second
                ?chick.placeBetween(level,first,second):null;
        if(!level.addFreshEntity(child)) {
            active.remove(child);
            return false;
        }
        if(sitter!=null) sitter.tend(child.getUUID());
        for(Entity parent:new Entity[]{a,b}) {
            active.remove(parent);
            if(parent instanceof AgeableMob ageable) ageable.setAge(REST);
            else mark(level,parent,RESTING,REST);
            hearts(level,parent);
        }
        hearts(level,child);
        return true;
    }
}
