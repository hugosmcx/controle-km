package br.hssoftware.kmctrls;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

final class KmDatabase extends SQLiteOpenHelper {
    private static final String DATABASE_NAME = "km_ctrls.db";
    private static final int DATABASE_VERSION = 3;

    KmDatabase(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE vehicles (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "plate TEXT NOT NULL UNIQUE, " +
                "fuel_type TEXT NOT NULL, " +
                "vehicle_kind TEXT NOT NULL, " +
                "current_km INTEGER NOT NULL, " +
                "initial_km INTEGER NOT NULL, " +
                "average_consumption REAL NOT NULL, " +
                "initial_average_consumption REAL NOT NULL, " +
                "tank_capacity REAL NOT NULL DEFAULT 0, " +
                "next_oil_km INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE records (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "vehicle_id INTEGER NOT NULL, " +
                "odometer_km INTEGER NOT NULL, " +
                "fuel_liters REAL NOT NULL DEFAULT 0, " +
                "full_tank INTEGER NOT NULL DEFAULT 0, " +
                "oil_changed INTEGER NOT NULL DEFAULT 0, " +
                "oil_interval_km INTEGER NOT NULL DEFAULT 0, " +
                "calculated_consumption REAL NOT NULL DEFAULT 0, " +
                "created_at INTEGER NOT NULL, " +
                "FOREIGN KEY(vehicle_id) REFERENCES vehicles(id) ON DELETE CASCADE)");
        db.execSQL("CREATE INDEX records_vehicle_id_id ON records(vehicle_id, id DESC)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE vehicles ADD COLUMN tank_capacity REAL NOT NULL DEFAULT 0");
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE vehicles ADD COLUMN initial_km INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE vehicles ADD COLUMN initial_average_consumption REAL NOT NULL DEFAULT 0");
            db.execSQL("UPDATE vehicles SET initial_km = COALESCE((SELECT odometer_km FROM records " +
                    "WHERE records.vehicle_id = vehicles.id ORDER BY id ASC LIMIT 1), current_km), " +
                    "initial_average_consumption = average_consumption");
        }
    }

    long addVehicle(String plate, String fuelType, String vehicleKind, long initialKm, double averageConsumption,
                    double tankCapacity) {
        ContentValues values = new ContentValues();
        values.put("plate", plate);
        values.put("fuel_type", fuelType);
        values.put("vehicle_kind", vehicleKind);
        values.put("current_km", initialKm);
        values.put("initial_km", initialKm);
        values.put("average_consumption", averageConsumption);
        values.put("initial_average_consumption", averageConsumption);
        values.put("tank_capacity", tankCapacity);
        return getWritableDatabase().insertOrThrow("vehicles", null, values);
    }

    void updateTankCapacity(long vehicleId, double tankCapacity) {
        ContentValues values = new ContentValues();
        values.put("tank_capacity", tankCapacity);
        getWritableDatabase().update("vehicles", values, "id = ?", new String[]{String.valueOf(vehicleId)});
    }

    List<Vehicle> getVehicles() {
        List<Vehicle> vehicles = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query("vehicles", null, null, null, null, null, "plate COLLATE NOCASE")) {
            while (cursor.moveToNext()) vehicles.add(readVehicle(cursor));
        }
        return vehicles;
    }

    Vehicle getVehicle(long id) {
        try (Cursor cursor = getReadableDatabase().query("vehicles", null, "id = ?", new String[]{String.valueOf(id)},
                null, null, null)) {
            return cursor.moveToFirst() ? readVehicle(cursor) : null;
        }
    }

    void addRecord(long vehicleId, long odometerKm, double fuelLiters, boolean fullTank,
                   boolean oilChanged, long oilIntervalKm) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues record = new ContentValues();
            record.put("vehicle_id", vehicleId);
            record.put("odometer_km", odometerKm);
            record.put("fuel_liters", fuelLiters);
            record.put("full_tank", fullTank ? 1 : 0);
            record.put("oil_changed", oilChanged ? 1 : 0);
            record.put("oil_interval_km", oilIntervalKm);
            record.put("created_at", System.currentTimeMillis());
            db.insertOrThrow("records", null, record);
            recalculateVehicle(db, vehicleId);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    boolean isRecordOdometerInOrder(long vehicleId, long recordId, long odometerKm) {
        Vehicle vehicle = getVehicle(vehicleId);
        if (vehicle == null) return false;
        long minimum = vehicle.initialKm;
        long maximum = Long.MAX_VALUE;
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor cursor = db.query("records", new String[]{"odometer_km"}, "vehicle_id = ? AND id < ?",
                new String[]{String.valueOf(vehicleId), String.valueOf(recordId)}, null, null, "id DESC", "1")) {
            if (cursor.moveToFirst()) minimum = cursor.getLong(0);
        }
        try (Cursor cursor = db.query("records", new String[]{"odometer_km"}, "vehicle_id = ? AND id > ?",
                new String[]{String.valueOf(vehicleId), String.valueOf(recordId)}, null, null, "id ASC", "1")) {
            if (cursor.moveToFirst()) maximum = cursor.getLong(0);
        }
        return odometerKm >= minimum && odometerKm <= maximum;
    }

    boolean updateRecord(long vehicleId, long recordId, long odometerKm, double fuelLiters, boolean fullTank,
                         boolean oilChanged, long oilIntervalKm) {
        if (!isRecordOdometerInOrder(vehicleId, recordId, odometerKm)) return false;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues values = new ContentValues();
            values.put("odometer_km", odometerKm);
            values.put("fuel_liters", fuelLiters);
            values.put("full_tank", fullTank && fuelLiters > 0 ? 1 : 0);
            values.put("oil_changed", oilChanged ? 1 : 0);
            values.put("oil_interval_km", oilChanged ? oilIntervalKm : 0);
            int updated = db.update("records", values, "id = ? AND vehicle_id = ?",
                    new String[]{String.valueOf(recordId), String.valueOf(vehicleId)});
            if (updated != 1) return false;
            recalculateVehicle(db, vehicleId);
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    private void recalculateVehicle(SQLiteDatabase db, long vehicleId) {
        long initialKm;
        double initialAverage;
        try (Cursor cursor = db.query("vehicles", new String[]{"initial_km", "initial_average_consumption"},
                "id = ?", new String[]{String.valueOf(vehicleId)}, null, null, null)) {
            if (!cursor.moveToFirst()) throw new IllegalStateException("Vehicle not found: " + vehicleId);
            initialKm = cursor.getLong(0);
            initialAverage = cursor.getDouble(1);
        }

        long currentKm = initialKm;
        long nextOilKm = 0;
        List<Long> recordIds = new ArrayList<>();
        List<FuelCalculator.FillEvent> fuelEvents = new ArrayList<>();

        try (Cursor cursor = db.query("records",
                new String[]{"id", "odometer_km", "fuel_liters", "full_tank", "oil_changed", "oil_interval_km"},
                "vehicle_id = ?", new String[]{String.valueOf(vehicleId)}, null, null, "id ASC")) {
            while (cursor.moveToNext()) {
                recordIds.add(cursor.getLong(0));
                long odometerKm = cursor.getLong(1);
                double fuelLiters = cursor.getDouble(2);
                boolean fullTank = cursor.getInt(3) == 1;
                boolean oilChanged = cursor.getInt(4) == 1;
                long oilIntervalKm = cursor.getLong(5);
                currentKm = odometerKm;
                fuelEvents.add(new FuelCalculator.FillEvent(odometerKm, fuelLiters, fullTank));
                if (oilChanged) nextOilKm = odometerKm + oilIntervalKm;
            }
        }

        FuelCalculator.HistoryResult fuelHistory = FuelCalculator.calculateHistory(initialAverage, fuelEvents);
        db.execSQL("UPDATE records SET calculated_consumption = 0 WHERE vehicle_id = ?",
                new Object[]{vehicleId});
        for (int i = 0; i < fuelHistory.calculatedAverages.length; i++) {
            double calculated = fuelHistory.calculatedAverages[i];
            if (calculated > 0) {
                ContentValues consumption = new ContentValues();
                consumption.put("calculated_consumption", calculated);
                db.update("records", consumption, "id = ?", new String[]{String.valueOf(recordIds.get(i))});
            }
        }

        ContentValues vehicleUpdate = new ContentValues();
        vehicleUpdate.put("current_km", currentKm);
        vehicleUpdate.put("average_consumption", fuelHistory.averageConsumption);
        vehicleUpdate.put("next_oil_km", nextOilKm);
        db.update("vehicles", vehicleUpdate, "id = ?", new String[]{String.valueOf(vehicleId)});
    }

    FuelStatus getFuelStatus(Vehicle vehicle) {
        SQLiteDatabase db = getReadableDatabase();
        long fullTankId;
        long fullTankKm;
        if (vehicle.tankCapacity <= 0) return FuelStatus.unknown();
        try (Cursor cursor = db.rawQuery(
                "SELECT id, odometer_km FROM records WHERE vehicle_id = ? AND full_tank = 1 ORDER BY id DESC LIMIT 1",
                new String[]{String.valueOf(vehicle.id)})) {
            if (!cursor.moveToFirst()) return FuelStatus.unknown();
            fullTankId = cursor.getLong(0);
            fullTankKm = cursor.getLong(1);
        }
        if (vehicle.averageConsumption <= 0) return FuelStatus.unknown();

        double addedSinceFull = 0;
        try (Cursor cursor = db.rawQuery(
                "SELECT COALESCE(SUM(fuel_liters), 0) FROM records WHERE vehicle_id = ? AND id > ?",
                new String[]{String.valueOf(vehicle.id), String.valueOf(fullTankId)})) {
            if (cursor.moveToFirst()) addedSinceFull = cursor.getDouble(0);
        }
        long distanceDriven = Math.max(0L, vehicle.currentKm - fullTankKm);
        double remaining = FuelCalculator.remainingLiters(vehicle.tankCapacity, addedSinceFull, distanceDriven,
                vehicle.averageConsumption);
        double rangeKm = remaining * vehicle.averageConsumption;
        return new FuelStatus(true, remaining, rangeKm, FuelCalculator.isLow(remaining, vehicle.tankCapacity));
    }

    List<Record> getRecords(long vehicleId) {
        List<Record> records = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query("records", null, "vehicle_id = ?",
                new String[]{String.valueOf(vehicleId)}, null, null, "id DESC", "30")) {
            while (cursor.moveToNext()) {
                records.add(new Record(cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                        cursor.getLong(cursor.getColumnIndexOrThrow("odometer_km")),
                        cursor.getDouble(cursor.getColumnIndexOrThrow("fuel_liters")),
                        cursor.getInt(cursor.getColumnIndexOrThrow("full_tank")) == 1,
                        cursor.getInt(cursor.getColumnIndexOrThrow("oil_changed")) == 1,
                        cursor.getLong(cursor.getColumnIndexOrThrow("oil_interval_km")),
                        cursor.getDouble(cursor.getColumnIndexOrThrow("calculated_consumption")),
                        cursor.getLong(cursor.getColumnIndexOrThrow("created_at"))));
            }
        }
        return records;
    }

    private Vehicle readVehicle(Cursor cursor) {
        return new Vehicle(cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                cursor.getString(cursor.getColumnIndexOrThrow("plate")),
                cursor.getString(cursor.getColumnIndexOrThrow("fuel_type")),
                cursor.getString(cursor.getColumnIndexOrThrow("vehicle_kind")),
                cursor.getLong(cursor.getColumnIndexOrThrow("current_km")),
                cursor.getLong(cursor.getColumnIndexOrThrow("initial_km")),
                cursor.getDouble(cursor.getColumnIndexOrThrow("average_consumption")),
                cursor.getDouble(cursor.getColumnIndexOrThrow("initial_average_consumption")),
                cursor.getDouble(cursor.getColumnIndexOrThrow("tank_capacity")),
                cursor.getLong(cursor.getColumnIndexOrThrow("next_oil_km")));
    }

    static final class Vehicle {
        final long id;
        final String plate;
        final String fuelType;
        final String vehicleKind;
        final long currentKm;
        final long initialKm;
        final double averageConsumption;
        final double initialAverageConsumption;
        final double tankCapacity;
        final long nextOilKm;

        Vehicle(long id, String plate, String fuelType, String vehicleKind, long currentKm,
                long initialKm, double averageConsumption, double initialAverageConsumption,
                double tankCapacity, long nextOilKm) {
            this.id = id;
            this.plate = plate;
            this.fuelType = fuelType;
            this.vehicleKind = vehicleKind;
            this.currentKm = currentKm;
            this.initialKm = initialKm;
            this.averageConsumption = averageConsumption;
            this.initialAverageConsumption = initialAverageConsumption;
            this.tankCapacity = tankCapacity;
            this.nextOilKm = nextOilKm;
        }
    }

    static final class Record {
        final long id;
        final long odometerKm;
        final double fuelLiters;
        final boolean fullTank;
        final boolean oilChanged;
        final long oilIntervalKm;
        final double calculatedConsumption;
        final long createdAt;

        Record(long id, long odometerKm, double fuelLiters, boolean fullTank, boolean oilChanged,
               long oilIntervalKm, double calculatedConsumption, long createdAt) {
            this.id = id;
            this.odometerKm = odometerKm;
            this.fuelLiters = fuelLiters;
            this.fullTank = fullTank;
            this.oilChanged = oilChanged;
            this.oilIntervalKm = oilIntervalKm;
            this.calculatedConsumption = calculatedConsumption;
            this.createdAt = createdAt;
        }
    }

    static final class FuelStatus {
        final boolean known;
        final double remainingLiters;
        final double rangeKm;
        final boolean low;

        FuelStatus(boolean known, double remainingLiters, double rangeKm, boolean low) {
            this.known = known;
            this.remainingLiters = remainingLiters;
            this.rangeKm = rangeKm;
            this.low = low;
        }

        static FuelStatus unknown() {
            return new FuelStatus(false, 0, 0, false);
        }
    }
}
