package org.realisticworldgen.fabric.mob;

import it.unimi.dsi.fastutil.objects.ReferenceLinkedOpenHashSet;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

/** R311. DROPPED MEAT, and the animals that come to it.
 *
 *  Asked for from play on 2026-09-23, after the carcass was built and seen: "eh lets scrap the carcass and just have
 *  things pick up meat drops. its too uncanny for minecraft." So a death drops what every death in this game has always
 *  dropped -- beef off a musk ox, mutton off an ibex, salmon off a bear's catch -- the meat lies on the ground as an
 *  ITEM and despawns on vanilla's own item clock, and everything that eats something dead goes to that item, PICKS IT
 *  UP, carries it in its mouth or its bill where a player can see it, and eats it. Nothing is written into the world:
 *  there is no body, no block, no entity and no stage.
 *
 *  <h2>What counts</h2>
 *  {@link #TAG}, {@code realistic_worldgen:meat}: vanilla's {@code #minecraft:meat} and {@code #minecraft:fishes} --
 *  which between them are the raw and cooked beef, mutton, porkchop, chicken, rabbit, cod and salmon -- and this mod's
 *  own meats. A tag, so a datapack or another mod can add to it.
 *
 *  <h2>Whose it is</h2>
 *  Ground pickup needs mob griefing enabled. Scavengers leave named food, delayed pickups and items a player
 *  just dropped nearby alone ({@link #OWNER_KEEP}).
 *
 *  <h2>Cheap</h2>
 *  Every meat item loaded on this mod's planet is kept in a small index per level, added when the item loads and dropped
 *  when it unloads, is picked up, merges or despawns ({@link ServerEntityEvents}). So the question every scavenger asks
 *  first -- is there any meat lying in this level at all -- is one map read ({@link #any}), and "the nearest piece
 *  within so many blocks" walks the pieces that exist, which is almost always none and rarely more than a dozen. No
 *  block is read and no box of the world is searched. Off the planet nothing is indexed, so vanilla's own wolves and
 *  foxes in another mod's world never go for a dropped porkchop.
 *
 *  <h2>The pecking order</h2>
 *  Written here once ({@link #rank}), because R302 says a meeting between two of this mod's animals is written once and
 *  both sides honour it. It is one comparison and no ceremony: a bear or a wolf walking up to a piece moves a fox off
 *  it, and that is all it is -- there are no phases, no turns and no waiting for a hide to be opened, because there is
 *  no hide. */
public final class Meat {
    private Meat() {}

    /** What a scavenger eats off the ground. */
    public static final TagKey<Item> TAG=TagKey.create(Registries.ITEM,Identifier.fromNamespaceAndPath("realistic_worldgen","meat"));
    /** Whether a stack is meat. */
    public static boolean is(ItemStack stack) {return !stack.isEmpty()&&stack.is(TAG);}
    /** A carried meal can be finished even if further ground pickups have been disabled. */
    public static boolean edible(ItemStack stack) {return is(stack)&&!stack.has(DataComponents.CUSTOM_NAME);}
    /** Whether an item on the ground is meat that is still there. */
    public static boolean lying(ItemEntity item) {return item!=null&&item.isAlive()&&is(item.getItem());}

    /** How close a player who dropped a piece has to be for it to still be theirs. */
    public static final double OWNER_KEEP=8;
    /** Whether an animal may take this piece: it is meat, it is still lying there, vanilla's own pick-up delay has run
     *  out -- so a player who throws a steak down has the two seconds vanilla gives them to pick it back up -- and no
     *  player who dropped it is standing over it. Everything a scavenger goes to is asked this, so "a wolf does not rob
     *  you" is one rule in one place rather than a clause in four goals. */
    public static boolean takeable(ItemEntity item) {
        return mayScavenge(item)&&is(item.getItem());
    }
    /** Applies to ground items a wild animal takes, breaks or moves, including bones and flowers. */
    public static boolean mayScavenge(ItemEntity item) {
        if(item==null||!item.isAlive()||item.hasPickUpDelay()||item.getItem().has(DataComponents.CUSTOM_NAME)
                ||!(item.level() instanceof ServerLevel level)||!NaturalSite.griefing(level))return false;
        return !(item.getOwner() instanceof Player owner)||!owner.isAlive()||owner.level()!=level
                ||owner.distanceToSqr(item)>OWNER_KEEP*OWNER_KEEP;
    }

    // ---------------------------------------------------------------- the index

    private static final Map<ResourceKey<Level>,ReferenceLinkedOpenHashSet<ItemEntity>> LOADED=new HashMap<>();

    /** From the initializer: keeps the index as items load and unload, and forgets it with the server. */
    public static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity,level)->{
            if(entity instanceof ItemEntity item&&is(item.getItem())&&MobSpawns.planet(level)!=null) track(level,item);
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity,level)->{
            if(entity instanceof ItemEntity item) untrack(level,item);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server->{LOADED.clear();});
    }
    static void track(ServerLevel level,ItemEntity item) {
        LOADED.computeIfAbsent(level.dimension(),k->new ReferenceLinkedOpenHashSet<>()).add(item);
    }
    static void untrack(ServerLevel level,ItemEntity item) {
        var set=LOADED.get(level.dimension());
        if(set!=null) set.remove(item);
    }
    /** THE GATE: whether any meat is lying in this level at all. One map read. */
    public static boolean any(ServerLevel level) {
        var set=LOADED.get(level.dimension());
        return set!=null&&!set.isEmpty();
    }
    /** How many pieces the level has lying loaded, for a report and a test. */
    public static int count(ServerLevel level) {
        var set=LOADED.get(level.dimension());
        return set==null?0:set.size();
    }

    // ---------------------------------------------------------------- finding it

    /** How close to a remembered spot a piece still counts as the one that was there: meat bobs, is nudged and merges. */
    public static final double STILL_THERE=2.5;

    /** The nearest meat within {@code radius} of {@code from} that {@code wanted} accepts. Null when there is none, and at
     *  once when the level has none. */
    public static ItemEntity nearest(ServerLevel level,BlockPos from,int radius,Predicate<ItemEntity> wanted) {
        var set=LOADED.get(level.dimension());
        if(set==null||set.isEmpty()) return null;
        double near=(double)radius*radius;
        double cx=from.getX()+.5,cy=from.getY(),cz=from.getZ()+.5;
        ItemEntity best=null;double closest=Double.MAX_VALUE;
        for(var it=set.iterator();it.hasNext();) {
            var item=it.next();
            if(!lying(item)) {if(item.isRemoved()) it.remove();continue;}
            double d=item.distanceToSqr(cx,cy,cz);
            if(d>=closest||d>near) continue;
            if(!wanted.test(item)) continue;
            closest=d;best=item;
        }
        return best;
    }
    /** The nearest meat within {@code radius} that anything may take. */
    public static ItemEntity nearest(ServerLevel level,BlockPos from,int radius) {return nearest(level,from,radius,Meat::takeable);}
    /** The meat still lying at a remembered spot -- the piece that was there, or the next piece of the same kill -- or
     *  null. Asked for NEAR the spot rather than at it, because an item bobs, is nudged by the animals round it and
     *  merges with its neighbours, so the block it is reckoned to be in is not fixed the way a block's is. */
    public static ItemEntity at(ServerLevel level,BlockPos spot) {
        var set=LOADED.get(level.dimension());
        if(set==null||set.isEmpty()||spot==null) return null;
        double cx=spot.getX()+.5,cy=spot.getY(),cz=spot.getZ()+.5;
        ItemEntity best=null;double closest=STILL_THERE*STILL_THERE;
        for(var item:set) {
            if(!takeable(item)) continue;
            double d=item.distanceToSqr(cx,cy+.2,cz);
            if(d<=closest) {closest=d;best=item;}
        }
        return best;
    }
    /** Whether a piece lies on land a walking animal can stand beside: not sunk under water. Floating is fine. */
    public static boolean onLand(ItemEntity item) {return !item.isUnderWater();}

    // ---------------------------------------------------------------- taking it and eating it

    /** How long an eater takes over the piece in its mouth, in ticks: a few seconds of chewing, with the sound and the
     *  crumbs, before it goes down. */
    public static final int EAT_TICKS=60;

    /** ONE PIECE OFF THE STACK, for {@code eater} to carry in its mouth: one item taken off what lies there, the rest
     *  left on the ground, and the stack gone when it is empty. Empty where there is nothing it may have. */
    public static ItemStack take(ItemEntity meat,Entity eater) {
        if(!takeable(meat)||eater.level()!=meat.level()||!eater.isAlive()) return ItemStack.EMPTY;
        var lying=meat.getItem();
        var piece=lying.copyWithCount(1);
        // Told BEFORE the stack is touched, so the watcher still has the piece where it lay: the pecking order is a
        // question about where everything was standing at the moment the meat left the ground.
        var watching=watcher;
        if(watching!=null) watching.took(eater,meat,piece);
        var rest=lying.copy();
        rest.shrink(1);
        if(rest.isEmpty()) meat.discard();
        else meat.setItem(rest);
        return piece;
    }
    /** CHEWS: the sound and the crumbs of one mouthful at the eater's mouth. Server side; the crumbs are sent to
     *  whoever is near enough to see them. */
    public static void chew(ServerLevel level,Entity eater,ItemStack piece) {chew(level,eater,piece,null);}
    /** As {@link #chew(ServerLevel,Entity,ItemStack)}, with the prey's own crunch in place of the generic eat sound when
     *  {@code crunch} is not null (a crayfish shell: quiet and high, as the crayfish's own feeding plays it). */
    public static void chew(ServerLevel level,Entity eater,ItemStack piece,net.minecraft.sounds.SoundEvent crunch) {
        if(piece.isEmpty()) return;
        var look=eater.getLookAngle();
        double reach=eater.getBbWidth()*.55;
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM,piece.getItem()),
                eater.getX()+look.x*reach,eater.getY()+eater.getBbHeight()*.45,eater.getZ()+look.z*reach,
                4,.08,.05,.08,.04);
        if(crunch!=null) eater.playSound(crunch,.5F,1.3F+eater.level().getRandom().nextFloat()*.3F);
        else eater.playSound(SoundEvents.GENERIC_EAT.value(),.5F,.85F+eater.level().getRandom().nextFloat()*.3F);
    }
    /** THE PIECE GOES DOWN. Told to the watcher, so the world smoke can put every mouthful to the animal that took it. */
    public static void swallowed(Entity eater,ItemStack piece) {
        var watching=watcher;
        if(watching!=null&&!piece.isEmpty()) watching.ate(eater,piece);
    }
    /** Told of every piece picked up and every piece eaten, for the world smoke's scavenger watch; null in play. */
    public interface Watcher {
        /** {@code from} is the stack on the ground, still where it lay and still holding the piece. */
        void took(Entity eater,ItemEntity from,ItemStack piece);
        void ate(Entity eater,ItemStack piece);
    }
    public static volatile Watcher watcher;

    // ---------------------------------------------------------------- the pecking order

    /** Something that eats meat off the ground, and where it stands in the queue for it. */
    public interface Eater {
        /** Higher eats first and everything lower gives way to it. */
        int carrionRank();
    }
    /** THE PECKING ORDER, written once: the fox is at the bottom, the bear at the top. */
    public static final int RANK_FOX=0,RANK_WOLF=1,RANK_PLAYER=2,RANK_BEAR=3;
    /** Where an animal stands at meat, or -1 if it does not eat it. Vanilla's wolf, fox and player are named here because
     *  they cannot implement {@link Eater}; everything of this mod's says for itself. */
    public static int rank(Entity entity) {
        if(entity instanceof Eater eater) return eater.carrionRank();
        if(entity instanceof Player player) return player.isSpectator()?-1:RANK_PLAYER;
        if(entity instanceof net.minecraft.world.entity.animal.wolf.Wolf wolf) return wolf.isTame()?-1:RANK_WOLF;
        if(entity instanceof net.minecraft.world.entity.animal.fox.Fox) return RANK_FOX;
        return -1;
    }
    /** How close to meat an animal has to be to count as AT it, for the pecking order. */
    public static final double AT_MEAT=3.2;
    /** Whether anything that outranks {@code eater} is at the meat at {@code spot} right now. A lower animal gives way:
     *  a bear or a wolf walking up moves a fox off the piece, which is the whole of the order. */
    public static boolean outranked(ServerLevel level,BlockPos spot,Entity eater) {
        int mine=rank(eater);
        var box=new AABB(spot).inflate(AT_MEAT);
        return !level.getEntities(eater,box,e->e.isAlive()&&rank(e)>mine).isEmpty();
    }
}
