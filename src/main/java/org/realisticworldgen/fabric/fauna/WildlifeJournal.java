package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;

/** Observations use the same permanent forms as the renderers. Vanilla keeps each
 *  player's individual criteria, including partial progress, across sessions. */
public final class WildlifeJournal {
    private WildlifeJournal() {}
    private static final Identifier COMMON=id("field_guide_v2"),FIRST=id("one_in_a_thousand"),ALL=id("rare_sightings_v2");
    private static final double RANGE=32;
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath("realistic_worldgen","wildlife/"+path);}

    public static void install() {
        WildlifeChecklist.install(COMMON,ALL);
        WildlifeSightings.install(COMMON,ALL);
        ServerTickEvents.END_LEVEL_TICK.register(level->{
            for(var player:level.players()) {
                if((player.tickCount+player.getId())%10==0) observe(level,player);
            }
        });
    }

    /** Aiming at an animal counts. Nearby mobs behind the observer or a wall do not. */
    static void observe(ServerLevel level,ServerPlayer player) {
        if(!player.isAlive()||player.isSpectator()) return;
        var start=player.getEyePosition();
        var end=start.add(player.getViewVector(1F).scale(RANGE));
        var contact=level.clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
        var ray=contact.getLocation().subtract(start);
        var hit=ProjectileUtil.getEntityHitResult(player,start,contact.getLocation(),
                player.getBoundingBox().expandTowards(ray).inflate(1),
                e->observable(e)&&!e.isInvisibleTo(player),ray.lengthSqr());
        var mob=hit==null?BatSight.find(level,player,start,contact):hit.getEntity();
        if(mob==null) return;
        var path=WildlifeMorphs.species(mob);
        if(path==null) return;
        if(mob instanceof org.realisticworldgen.fabric.RiverOtter otter) OtterObservation.watch(level,player,otter);
        String form=form(path,mob);
        if(form.equals("shiny")) {
            record(level,player,FIRST,"first",null);
            record(level,player,ALL,path,mob);
        } else record(level,player,COMMON,path+"."+form,mob);
    }

    static boolean observable(Entity entity) {
        // A roosting bat entity is only the room anchor. Its members hang elsewhere.
        if(entity instanceof CaveColony c&&c.bats()&&(c.isInvisible()||c.mode()==BirdFlock.Mode.ROOST))return false;
        // BadgerRenderState hides the body at 99% while its hitbox remains at the sett mouth.
        if(entity instanceof Badger badger&&badger.burrowed()>=.99F) return false;
        // Ant trails are visible, but intentionally cannot be attacked or picked up.
        return entity.isAlive()&&(entity.isPickable()||entity instanceof AntTrail trail&&!trail.leaving());
    }

    static String form(String path,Entity mob) {
        return WildlifeMorphs.form(path,mob);
    }

    private static void record(ServerLevel level,ServerPlayer player,Identifier id,String key,Entity animal) {
        var entry=level.getServer().getAdvancements().get(id);
        if(entry==null) return;
        var journal=player.getAdvancements();
        var criterion=journal.getOrStartProgress(entry).getCriterion(key);
        if(criterion==null) return;
        boolean earned=!criterion.isDone()&&journal.award(entry,key);
        if(animal!=null&&criterion.isDone())
            WildlifeSightings.observed(player,animal,id.equals(ALL)?key+".shiny":key,earned);
    }
}
