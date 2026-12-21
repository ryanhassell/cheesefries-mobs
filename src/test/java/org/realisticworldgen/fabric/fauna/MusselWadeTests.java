package org.realisticworldgen.fabric.fauna;

import java.util.List;
import java.util.UUID;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.FreshwaterMusselModel;
import org.realisticworldgen.client.FreshwaterMusselRenderer;
import org.realisticworldgen.client.FreshwaterMusselRenderState;

import static org.junit.jupiter.api.Assertions.*;

class MusselWadeTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final UUID A=new UUID(1,2),B=new UUID(1,3);
    private static final Vec3 BANK=new Vec3(-16.5,62,15.5);
    private final FreshwaterMussel.Waders waders=new FreshwaterMussel.Waders();

    private boolean scan(Vec3 at) {
        boolean moved=waders.disturbs(A,at,false);
        waders.finishScan();
        return moved;
    }

    @Test void quietWaderLetsEveryScanPhaseReopenThenTriggersAnotherClamp() {
        // Model the existing Crawler countdown around the actual wader and clamp decisions.
        var rng=RandomSource.create(17419L);
        for(int phase=0;phase<FreshwaterMussel.SCAN_EVERY;phase++) {
            waders.finishScan();
            int remaining=0,closedAt=-1,openedAt=-1,clicks=0;
            for(int tick=1;tick<=260;tick++) {
                boolean closed=remaining>0;
                if(closed) remaining--;
                if((tick+phase)%FreshwaterMussel.SCAN_EVERY==0&&scan(tick<=240?BANK:BANK.add(.2,0,0)))
                    remaining=Math.max(remaining,Crawler.withdrawTicks(rng));
                if(FreshwaterMussel.clampNow(closed,remaining>0)) {
                    if(clicks==0) closedAt=tick;
                    clicks++;
                }
                if(closed&&remaining==0) openedAt=tick;
                if(tick==240) assertEquals(0,remaining);
            }
            assertTrue(closedAt>=1&&closedAt<=20);
            assertTrue(openedAt-closedAt>=60&&openedAt-closedAt<=200);
            assertEquals(2,clicks);
            assertTrue(remaining>0);
        }
    }

    @Test void bothKindsShowTheSiphonAgainWhenTheTimerRunsOut() {
        var root=FreshwaterMusselModel.createBodyLayer().bakeRoot();
        var model=new FreshwaterMusselModel(root);
        var valve=root.getChild("valve_left");
        var siphon=valve.getChild("siphon");
        for(var kind:FreshwaterMusselRenderState.Kind.values()) {
            var state=new FreshwaterMusselRenderState();
            state.kind=kind;
            state.siphon=FreshwaterMusselRenderer.siphonStep(1,true,3);
            state.gape=0;
            state.bury=FreshwaterMussel.buryTarget(true,false);
            model.setupAnim(state);
            assertEquals(-1.25F,siphon.x,.001F);
            float shutY=valve.y;
            for(int tick=1;tick<=20;tick++) {
                state.ageInTicks=60+tick;
                state.siphon=FreshwaterMusselRenderer.siphonStep(state.siphon,false,1);
                state.gape=Math.min(1,tick*Crawler.EASE);
                state.bury=Math.max(FreshwaterMussel.buryTarget(false,false),state.bury-FreshwaterMussel.BURY_EASE);
                model.setupAnim(state);
                if(tick<20) assertTrue(state.siphon<1);
            }
            assertTrue(siphon.x>=0&&valve.y<shutY);
        }
    }

    @Test void standaloneHasFreshwaterBedsAwayFromPlanetTerrain() {
        assertTrue(VanillaHabitats.accepts("freshwater_mussel","river"));
        assertTrue(VanillaHabitats.accepts("freshwater_mussel","swamp"));
        assertFalse(VanillaHabitats.accepts("freshwater_mussel","ocean"));
    }

    @Test void jitterIsQuietButSlowStepsAccumulateAndDivingCounts() {
        assertTrue(scan(BANK));
        for(int j=-3;j<4;j++) assertFalse(scan(BANK.add(0,0,j/64.0)));
        assertTrue(scan(BANK.add(0,0,4/64.0)));
        assertTrue(scan(BANK.add(0,-.2,4/64.0)));
    }

    @Test void otherPlayersHaveIndependentFootfallsEvenAtTheSameSpot() {
        assertTrue(scan(BANK));
        assertTrue(waders.disturbs(B,BANK,false));
        assertFalse(waders.disturbs(A,BANK,false));
        waders.finishScan();
        assertFalse(waders.disturbs(A,BANK,false));
        assertFalse(waders.disturbs(B,BANK,false));
        waders.finishScan();
        assertFalse(scan(BANK));
        assertTrue(waders.disturbs(B,BANK,false));
        waders.finishScan();
    }

    @Test void leavingOrChangingModesClearsTheAnchor() {
        assertTrue(scan(BANK));
        assertFalse(waders.disturbs(A,BANK,true));
        assertFalse(waders.disturbs(B,BANK,true));
        waders.finishScan();
        assertTrue(scan(BANK));
        waders.finishScan();
        assertTrue(scan(BANK));
    }

    @Test void otherThreatsStillCloseTheShellBesideAQuietWader() {
        var still=new FreshwaterMussel.Threat(true,true,false,"minecraft:player");
        var boat=new FreshwaterMussel.Threat(false,false,true,"minecraft:oak_boat");
        var hunter=new FreshwaterMussel.Threat(false,false,false,FoodWeb.STURGEON);
        var minnow=new FreshwaterMussel.Threat(false,false,false,FoodWeb.MINNOW);
        assertFalse(FreshwaterMussel.anyThreat(List.of(still,minnow)));
        assertTrue(FreshwaterMussel.anyThreat(List.of(still,boat)));
        assertTrue(FreshwaterMussel.anyThreat(List.of(still,hunter)));
    }
}
