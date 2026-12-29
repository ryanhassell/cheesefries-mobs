package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** Exercise interruptions in the full suite as well as in the focused scenario runner. */
public class InterruptedWildlifeGameTests {
    @GameTest public void orphanIgnoresSelfLink(GameTestHelper helper) {
        InterruptedWildlifeChecks.orphanIgnoresSelfLink(helper);
    }
    @GameTest public void orphanIgnoresDifferentSpecies(GameTestHelper helper) {
        InterruptedWildlifeChecks.orphanIgnoresDifferentSpecies(helper);
    }
    @GameTest public void orphanFindsNewCarrier(GameTestHelper helper) {
        InterruptedWildlifeChecks.orphanFindsNewCarrier(helper);
    }
    @GameTest public void pupWaitsForBusyParent(GameTestHelper helper) {
        InterruptedWildlifeChecks.pupWaitsForBusyParent(helper);
    }
    @GameTest public void pupStopsForChangedParent(GameTestHelper helper) {
        InterruptedWildlifeChecks.pupStopsForChangedParent(helper);
    }
    @GameTest public void leashedPupKeepsLead(GameTestHelper helper) {
        InterruptedWildlifeChecks.leashedPupKeepsLead(helper);
    }
    @GameTest public void pupLeavesRemovedParent(GameTestHelper helper) {
        InterruptedWildlifeChecks.pupLeavesRemovedParent(helper);
    }
    @GameTest public void pupWaitsForDistantParent(GameTestHelper helper) {
        InterruptedWildlifeChecks.pupWaitsForDistantParent(helper);
    }
    @GameTest public void leashedPupSkipsBoarding(GameTestHelper helper) {
        InterruptedWildlifeChecks.leashedPupSkipsBoarding(helper);
    }
    @GameTest public void opossumCarrierNavigates(GameTestHelper helper) {
        InterruptedWildlifeChecks.opossumCarrierNavigates(helper);
    }
    @GameTest public void gorillaCarrierNavigates(GameTestHelper helper) {
        InterruptedWildlifeChecks.gorillaCarrierNavigates(helper);
    }
    @GameTest public void opossumTransferReloads(GameTestHelper helper) {
        InterruptedWildlifeChecks.opossumTransferReloads(helper);
    }
    @GameTest public void gorillaTransferReloads(GameTestHelper helper) {
        InterruptedWildlifeChecks.gorillaTransferReloads(helper);
    }
    @GameTest public void kittenClearsAmbushAsPlayerPasses(GameTestHelper helper) {
        InterruptedWildlifeChecks.kittenAmbush(helper,"pass");
    }
    @GameTest public void kittenStopsAtBlockedAmbushStep(GameTestHelper helper) {
        InterruptedWildlifeChecks.kittenAmbush(helper,"wall");
    }
    @GameTest public void kittenStopsWhenMotherUnloads(GameTestHelper helper) {
        InterruptedWildlifeChecks.kittenAmbush(helper,"unload");
    }
    @GameTest public void kittenReleasesWhenMotherSprings(GameTestHelper helper) {
        InterruptedWildlifeChecks.kittenAmbush(helper,"spring");
    }

    @GameTest public void kittenWaitsForUnloadedMother(GameTestHelper helper) {
        InterruptedWildlifeChecks.kittenWaitsForUnloadedMother(helper);
    }
    @GameTest public void kittenResolvesUpdatedMother(GameTestHelper helper) {
        InterruptedWildlifeChecks.kittenResolvesUpdatedMother(helper);
    }
    @GameTest public void kittenIgnoresOwnId(GameTestHelper helper) {
        InterruptedWildlifeChecks.kittenIgnoresOwnId(helper);
    }
    @GameTest public void joeyFollowsAdultAfterReload(GameTestHelper helper) {
        InterruptedWildlifeChecks.joeyFollowsAdultAfterReload(helper);
    }
    @GameTest public void joeyFindsMotherAfterReload(GameTestHelper helper) {
        InterruptedWildlifeChecks.joeyFindsMotherAfterReload(helper);
    }
    @GameTest public void orphanedJoeyFindsPouch(GameTestHelper helper) {
        InterruptedWildlifeChecks.orphanedJoeyFindsPouch(helper);
    }
    @GameTest public void joeyWaitsForOwnMother(GameTestHelper helper) {
        InterruptedWildlifeChecks.joeyWaitsForOwnMother(helper);
    }
    @GameTest public void joeyBoardsDuringAlarm(GameTestHelper helper) {
        InterruptedWildlifeChecks.joeyBoardsDuringAlarm(helper);
    }
    @GameTest public void infantFindsCarrierWhenLinkedToSilverback(GameTestHelper helper) {
        InterruptedWildlifeChecks.infantFindsCarrierWhenLinkedToSilverback(helper);
    }
    @GameTest public void jacanaShelterReloads(GameTestHelper helper) {
        InterruptedWildlifeChecks.jacanaShelterReloads(helper);
    }
    @GameTest public void jacanaKeepsSmallerSibling(GameTestHelper helper) {
        InterruptedWildlifeChecks.jacanaKeepsSmallerSibling(helper);
    }
    @GameTest public void jacanaStopsWhenLeashed(GameTestHelper helper) {
        InterruptedWildlifeChecks.jacanaStopsWhenLeashed(helper);
    }
    @GameTest public void jacanaDoesNotTakeLeashedChick(GameTestHelper helper) {
        InterruptedWildlifeChecks.jacanaDoesNotTakeLeashedChick(helper);
    }
    @GameTest public void jacanaCarriesAndReleasesBoth(GameTestHelper helper) {
        InterruptedWildlifeChecks.jacanaCarriesAndReleasesBoth(helper);
    }
    @GameTest public void lynxLeavesRabbitWithRuleOff(GameTestHelper helper) {
        InterruptedWildlifeChecks.lynxLeavesRabbitWithRuleOff(helper);
    }
    @GameTest public void lynxClaimsFreshRabbit(GameTestHelper helper) {
        InterruptedWildlifeChecks.lynxClaimsFreshRabbit(helper);
    }
    @GameTest public void bowerbirdRespectsRule(GameTestHelper helper) {
        InterruptedWildlifeChecks.bowerbirdRespectsRule(helper);
    }
    @GameTest public void bowerbirdRespectsOwner(GameTestHelper helper) {
        InterruptedWildlifeChecks.bowerbirdRespectsOwner(helper);
    }
    @GameTest public void bowerbirdRespectsDelay(GameTestHelper helper) {
        InterruptedWildlifeChecks.bowerbirdRespectsDelay(helper);
    }
    @GameTest public void bowerbirdRespectsName(GameTestHelper helper) {
        InterruptedWildlifeChecks.bowerbirdRespectsName(helper);
    }
    @GameTest public void bowerbirdMovesLooseFlower(GameTestHelper helper) {
        InterruptedWildlifeChecks.bowerbirdMovesLooseFlower(helper);
    }
    @GameTest public void wolfStopsForRuleChange(GameTestHelper helper) {
        InterruptedWildlifeChecks.wolfStopsForRuleChange(helper);
    }
    @GameTest public void wolfLeavesNamedMeat(GameTestHelper helper) {
        InterruptedWildlifeChecks.wolfLeavesNamedMeat(helper);
    }
    @GameTest public void wolfRespectsReturningOwner(GameTestHelper helper) {
        InterruptedWildlifeChecks.wolfRespectsReturningOwner(helper);
    }
    @GameTest public void raccoonRespectsReturningOwner(GameTestHelper helper) {
        AnimalCarryChecks.returningOwner(helper);
    }
    @GameTest public void woodratLeavesNamedTrinket(GameTestHelper helper) {
        AnimalCarryChecks.namedTrinket(helper);
    }
    @GameTest public void wolfRestartsOnNextItem(GameTestHelper helper) {
        InterruptedWildlifeChecks.wolfRestartsOnNextItem(helper);
    }
    @GameTest public void wolfFinishesOnlyHeldBite(GameTestHelper helper) {
        InterruptedWildlifeChecks.wolfFinishesOnlyHeldBite(helper);
    }
    @GameTest public void wolfEatsOrdinaryMeat(GameTestHelper helper) {
        InterruptedWildlifeChecks.wolfEatsOrdinaryMeat(helper);
    }
    @GameTest public void vultureLeavesProtectedBone(GameTestHelper helper) {
        InterruptedWildlifeChecks.vultureLeavesProtectedBone(helper);
    }
    @GameTest public void vultureStopsCrackingProtectedBone(GameTestHelper helper) {
        InterruptedWildlifeChecks.vultureStopsCrackingProtectedBone(helper);
    }
    @GameTest public void vultureRespectsBoneOwner(GameTestHelper helper) {
        InterruptedWildlifeChecks.vultureRespectsBoneOwner(helper);
    }
    @GameTest public void vultureCracksItsOwnBone(GameTestHelper helper) {
        InterruptedWildlifeChecks.vultureCracksItsOwnBone(helper);
    }
    @GameTest public void wolverineLeavesNewlyNamedFood(GameTestHelper helper) {
        InterruptedWildlifeChecks.wolverineLeavesNewlyNamedFood(helper);
    }
    @GameTest public void hyraxBrowsesFynbos(GameTestHelper helper) {
        InterruptedWildlifeChecks.hyraxBrowsesFynbos(helper);
    }
    @GameTest public void kangarooCanFinishGrazing(GameTestHelper helper) {
        InterruptedWildlifeChecks.kangarooCanFinishGrazing(helper);
    }
    @GameTest public void grazerLosesPatch(GameTestHelper helper) {
        InterruptedWildlifeChecks.grazerLosesPatch(helper);
    }
    @GameTest public void grazerCannotEatThroughStone(GameTestHelper helper) {
        InterruptedWildlifeChecks.grazerCannotEatThroughStone(helper);
    }
    @GameTest public void grazerCannotEatFromAbove(GameTestHelper helper) {
        InterruptedWildlifeChecks.grazerCannotEatFromAbove(helper);
    }
    @GameTest public void grazerStopsOnBoarding(GameTestHelper helper) {
        InterruptedWildlifeChecks.grazerStopsOnBoarding(helper);
    }
    @GameTest public void grazerStopsWhenSated(GameTestHelper helper) {
        InterruptedWildlifeChecks.grazerStopsWhenSated(helper);
    }
    @GameTest public void grazerYieldsClaimedPatch(GameTestHelper helper) {
        InterruptedWildlifeChecks.grazerYieldsClaimedPatch(helper);
    }
    @GameTest public void grazerLeavesGrassIntact(GameTestHelper helper) {
        InterruptedWildlifeChecks.grazerLeavesGrassIntact(helper);
    }
}
