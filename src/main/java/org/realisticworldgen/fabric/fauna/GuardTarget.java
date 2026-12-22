package org.realisticworldgen.fabric.fauna;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.pathfinder.Path;

/** A warning can outlive a player transfer. Check the actual target before looking, pursuing or striking. */
final class GuardTarget {
    private GuardTarget() {}

    // Vanilla stop clears the path, but a throttled block update can recreate it on a later tick.
    // Keep ordinary ground navigation for all other goals, including their own retries.
    static final class Navigation extends GroundPathNavigation {
        Navigation(Mob mob,Level level) {super(mob,level);}
        private void cancelRetry() {hasDelayedRecomputation=false;}
    }

    static void stop(Mob defender) {
        var nav=defender.getNavigation();
        if(nav instanceof Navigation guard) guard.cancelRetry();
        nav.stop();
    }

    // Allow a full rush and a retreat. The longest charge is the wild boar's 16 blocks.
    private static final double MAX_DISTANCE=32;

    static boolean present(LivingEntity defender,LivingEntity target) {
        return defender.isAlive()&&!defender.isBaby()&&target!=null&&target!=defender&&target.isAlive()
                &&target.level()==defender.level()&&(!(target instanceof Player p)||!p.isCreative()&&!p.isSpectator())
                &&defender.distanceToSqr(target)<=MAX_DISTANCE*MAX_DISTANCE;
    }

    // Test fresh sight only at impact, after the warning and reach checks.
    static boolean exposed(Mob defender,LivingEntity target) {
        // A collision ray extends just past its endpoints. Include the cells under both bodies.
        var bounds=defender.getBoundingBox().minmax(target.getBoundingBox());
        return ready(defender.level(),(int)Math.floor(bounds.minX)>>4,(int)Math.floor(bounds.minZ)>>4,
                (int)Math.floor(bounds.maxX)>>4,(int)Math.floor(bounds.maxZ)>>4)&&defender.hasLineOfSight(target);
    }

    static boolean rush(Mob defender,LivingEntity target) {
        var level=defender.level();
        int x=target.getBlockX()>>4,z=target.getBlockZ()>>4;
        if(!ready(level,x,z,x,z))return false;
        var nav=defender.getNavigation();
        var route=nav.createPath(target,1);
        // Close encounters need no route. A failed search must not keep an old destination alive.
        if(route==null) {stop(defender);return true;}
        boolean continuing=route==nav.getPath();
        if(!loaded(level,route,continuing,(int)defender.getBbWidth()))return false;
        if(!continuing)nav.moveTo(route,1.7);
        return true;
    }

    // moveTo trims every node, even passed ones. A continuing path needs no new moveTo. Check its
    // remaining nodes including the wide moose's offset walking point used by getGroundY.
    static boolean loaded(LevelReader level,Path path,boolean continuing,int extra) {
        int x0=Integer.MIN_VALUE,z0=0,x1=0,z1=0;
        for(int i=continuing?path.getNextNodeIndex():0;i<path.getNodeCount();i++) {
            var node=path.getNode(i);
            int x=node.x,z=node.z;
            if((x>>4)==x0&&(z>>4)==z0&&((x+extra)>>4)==x1&&((z+extra)>>4)==z1)continue;
            x0=x>>4;z0=z>>4;x1=(x+extra)>>4;z1=(z+extra)>>4;
            if(!ready(level,x0,z0,x1,z1))return false;
        }
        return true;
    }

    // A full-chunk ticket does not guarantee that the chunk has finished loading.
    private static boolean ready(LevelReader level,int x0,int z0,int x1,int z1) {
        for(int x=x0;x<=x1;x++)for(int z=z0;z<=z1;z++) {
            if(level instanceof ServerLevel server?server.getChunkSource().getChunkNow(x,z)==null:!level.hasChunk(x,z))
                return false;
        }
        return true;
    }
}
