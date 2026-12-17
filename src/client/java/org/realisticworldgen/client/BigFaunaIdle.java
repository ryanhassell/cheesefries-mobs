package org.realisticworldgen.client;

import net.minecraft.world.entity.LivingEntity;
import org.realisticworldgen.fabric.fauna.*;
import org.realisticworldgen.fabric.season.Seasons;

import static org.realisticworldgen.fabric.fauna.BigFaunaCall.*;

/** Choose a call only when this animal's turn comes around. Alarm, feeding
 * and display sounds come from the server on the corresponding action. */
final class BigFaunaIdle {
    private BigFaunaIdle() {}

    static boolean supported(LivingEntity a) {
        return a instanceof Bison||a instanceof Moose||a instanceof SnowLeopard||a instanceof GreySeal
                ||a instanceof Saiga||a instanceof Elephant||a instanceof Hippo||a instanceof Crocodile||a instanceof Condor;
    }

    static BigFaunaCall moose(boolean young,boolean male,boolean dusk,int month) {
        if(young)return MOOSE_CALF_BLEAT;
        if(male)return month>=8&&month<=10?MOOSE_CROAK:null;
        return dusk?MOOSE_MOAN:null;
    }

    static BigFaunaCall choose(LivingEntity a,int chance) {
        if(a.isSilent()||!a.isAlive()||a.isUnderWater())return null;
        boolean young=a.isBaby();
        boolean dusk=HoverDropRules.dusk(a.level().getDefaultClockTime());
        return switch(a) {
            case Bison b -> switch(b.work()) {
                case IDLE,WALK,GRAZE -> young?BISON_CALF_BLEAT:BISON_GRUNT;
                default -> null;
            };
            case Moose m -> switch(m.work()) {
                case IDLE,WADE,GRAZE,BROWSE -> moose(young,m.male(),dusk,
                        MooseRack.month(Seasons.localPhase(m.level(),m.blockPosition())));
                default -> null;
            };
            case SnowLeopard l -> switch(l.work()) {
                case IDLE,REST -> young?SNOW_LEOPARD_MEW:dusk&&chance==0?SNOW_LEOPARD_YOWL:SNOW_LEOPARD_CHUFF;
                default -> null;
            };
            case GreySeal s -> switch(s.work()) {
                case HAUL,IDLE,BOTTLE,NURSE -> young?GREY_SEAL_PUP_WAIL:dusk?GREY_SEAL_MOAN:GREY_SEAL_SNORT;
                default -> null;
            };
            case Saiga s -> switch(s.work()) {
                case IDLE,WALK,GRAZE -> young?SAIGA_LAMB_BLEAT:SAIGA_NASAL_GRUNT;
                default -> null;
            };
            case Elephant e -> switch(e.work()) {
                case IDLE,WALK,BROWSE -> young?ELEPHANT_CALF_SQUEAL:ELEPHANT_RUMBLE;
                default -> null;
            };
            case Hippo h -> switch(h.work()) {
                case IDLE,GRAZE -> young?HIPPO_CALF_SQUEAK:HIPPO_GRUNT;
                default -> null;
            };
            case Crocodile c -> switch(c.work()) {
                case IDLE,BASK,GAPE -> young?CROCODILE_HATCHLING_CHIRP:chance==0?CROCODILE_BELLOW:null;
                default -> null;
            };
            case Condor c -> !c.soaring()&&!Condor.night(c.level().getDefaultClockTime())
                    &&c.doing()==org.realisticworldgen.fabric.mob.MobBehaviour.Doing.IDLE&&chance==0?ANDEAN_CONDOR_HISS:null;
            default -> null;
        };
    }
}
