package br.hssoftware.kmctrls;

import java.util.ArrayList;
import java.util.List;

final class FuelCalculator {
    private FuelCalculator() {
    }

    static double consumptionBetweenFullTanks(long distanceKm, double litersAdded) {
        if (distanceKm <= 0 || litersAdded <= 0) return 0;
        return distanceKm / litersAdded;
    }

    static double remainingLiters(double fullTankLiters, double litersAddedSinceFull,
                                 long distanceDrivenKm, double averageConsumption) {
        if (fullTankLiters < 0 || litersAddedSinceFull < 0 || averageConsumption <= 0) return 0;
        double consumed = Math.max(0, distanceDrivenKm) / averageConsumption;
        return Math.max(0, fullTankLiters + litersAddedSinceFull - consumed);
    }

    static boolean isLow(double remainingLiters, double fullTankLiters) {
        return fullTankLiters > 0 && remainingLiters <= fullTankLiters * 0.2;
    }

    static HistoryResult calculateHistory(double initialAverage, List<FillEvent> events) {
        double average = initialAverage;
        double litersSinceFullTank = 0;
        long lastFullTankKm = -1;
        List<Double> measuredAverages = new ArrayList<>();

        for (FillEvent event : events) {
            double measuredAverage = 0;
            if (event.liters > 0) litersSinceFullTank += event.liters;
            if (event.fullTank) {
                if (lastFullTankKm >= 0 && event.odometerKm > lastFullTankKm) {
                    measuredAverage = consumptionBetweenFullTanks(
                            event.odometerKm - lastFullTankKm, litersSinceFullTank);
                    if (measuredAverage > 0) average = measuredAverage;
                }
                lastFullTankKm = event.odometerKm;
                litersSinceFullTank = 0;
            }
            measuredAverages.add(measuredAverage);
        }

        double[] values = new double[measuredAverages.size()];
        for (int i = 0; i < measuredAverages.size(); i++) values[i] = measuredAverages.get(i);
        return new HistoryResult(average, values);
    }

    static final class FillEvent {
        final long odometerKm;
        final double liters;
        final boolean fullTank;

        FillEvent(long odometerKm, double liters, boolean fullTank) {
            this.odometerKm = odometerKm;
            this.liters = liters;
            this.fullTank = fullTank;
        }
    }

    static final class HistoryResult {
        final double averageConsumption;
        final double[] calculatedAverages;

        HistoryResult(double averageConsumption, double[] calculatedAverages) {
            this.averageConsumption = averageConsumption;
            this.calculatedAverages = calculatedAverages;
        }
    }
}
