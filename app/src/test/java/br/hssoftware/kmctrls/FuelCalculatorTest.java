package br.hssoftware.kmctrls;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FuelCalculatorTest {
    @Test
    public void calculatesAverageFromDistanceBetweenFullTanksAndFuelAdded() {
        assertEquals(11.0, FuelCalculator.consumptionBetweenFullTanks(550, 50), 0.001);
    }

    @Test
    public void estimatesRemainingFuelIncludingPartialRefills() {
        assertEquals(18.0, FuelCalculator.remainingLiters(40, 8, 300, 10), 0.001);
    }

    @Test
    public void startsAtRegisteredCapacityAfterAFullTank() {
        assertEquals(40.0, FuelCalculator.remainingLiters(50, 0, 100, 10), 0.001);
    }

    @Test
    public void recalculatesConsumptionThroughLatestFullTankAfterEditingARefill() {
        List<FuelCalculator.FillEvent> beforeEdit = Arrays.asList(
                new FuelCalculator.FillEvent(100, 30, true),
                new FuelCalculator.FillEvent(200, 10, false),
                new FuelCalculator.FillEvent(300, 20, true),
                new FuelCalculator.FillEvent(400, 10, false),
                new FuelCalculator.FillEvent(500, 20, true));
        List<FuelCalculator.FillEvent> afterEdit = Arrays.asList(
                new FuelCalculator.FillEvent(100, 30, true),
                new FuelCalculator.FillEvent(200, 10, false),
                new FuelCalculator.FillEvent(300, 20, true),
                new FuelCalculator.FillEvent(400, 20, false),
                new FuelCalculator.FillEvent(500, 20, true));

        FuelCalculator.HistoryResult original = FuelCalculator.calculateHistory(10, beforeEdit);
        FuelCalculator.HistoryResult result = FuelCalculator.calculateHistory(10, afterEdit);

        assertEquals(200.0 / 30.0, original.averageConsumption, 0.001);
        assertEquals(200.0 / 40.0, result.calculatedAverages[4], 0.001);
        assertEquals(200.0 / 40.0, result.averageConsumption, 0.001);
        assertEquals(35.0, FuelCalculator.remainingLiters(50, 0, 100, original.averageConsumption), 0.001);
        assertEquals(30.0, FuelCalculator.remainingLiters(50, 0, 100, result.averageConsumption), 0.001);
    }

    @Test
    public void clampsFuelEstimateAndWarnsAtTwentyPercent() {
        assertEquals(0.0, FuelCalculator.remainingLiters(40, 0, 500, 10), 0.001);
        assertTrue(FuelCalculator.isLow(8, 40));
        assertFalse(FuelCalculator.isLow(9, 40));
    }
}
