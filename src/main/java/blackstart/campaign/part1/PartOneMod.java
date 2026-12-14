package blackstart.campaign.part1;

import blackstart.art.EditionArt;

/** The client presentation follows the complete stage-one registration and initialization. */
public final class PartOneMod extends blackstart.BlackstartMod {
    @Override public void init() {
        super.init();
        PartOneCampaign.install();
        PartOneUi.install();
        blackstart.visual.RoundConduitSkin.install();
        blackstart.industry.e1.E1WorldState.install();
        blackstart.industry.e1.E1FuelGenerator.install();
        blackstart.industry.e1.E1TechTree.install();
        blackstart.industry.e1.E1Ui.install();
        EditionArt.install();
    }

    @Override public void loadContent() {
        super.loadContent();
        blackstart.process.ProcessContent.load();
        PartOneCampaign.load();
        blackstart.industry.e1.E1Content.load();
        EditionArt.registerContentArt();
        blackstart.arsenal.VehicleContent.load();
        new blackstart.arsenal.TwinAutocannon();
        blackstart.arsenal.RosterUnits.load();
        blackstart.arsenal.RosterFactories.load();
        blackstart.arsenal.RosterGuns.load();
        blackstart.arsenal.SpecialistWorks.load();
        blackstart.arsenal.ServicePayloads.load();
        blackstart.arsenal.ServiceFreight.load();
        blackstart.arsenal.EscortModels.load();
        blackstart.arsenal.WingModels.load();
        blackstart.arsenal.ConvoyModels.load();
        blackstart.arsenal.VariantPlans.load();
        blackstart.art.ArsenalTrackArt.load();
    }
}
