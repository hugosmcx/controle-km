package br.hssoftware.kmctrls;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.widget.RemoteViews;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

public final class VehicleWidgetProvider extends AppWidgetProvider {
    private static final String ACTION_PREVIOUS = "br.hssoftware.kmctrls.widget.PREVIOUS";
    private static final String ACTION_NEXT = "br.hssoftware.kmctrls.widget.NEXT";
    private static final String ACTION_OPEN = MainActivity.ACTION_WIDGET_OPEN;
    private static final String ACTION_ADD_RECORD = MainActivity.ACTION_WIDGET_ADD_RECORD;
    private static final String PREFERENCES = "vehicle_widget";
    private static final String VEHICLE_ID_PREFIX = "vehicle_id_";
    private static final String EXTRA_WIDGET_ID = "widget_id";

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) updateWidget(context, manager, appWidgetId);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int appWidgetId,
                                          Bundle newOptions) {
        super.onAppWidgetOptionsChanged(context, manager, appWidgetId, newOptions);
        updateWidget(context, manager, appWidgetId);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (intent == null) return;
        String action = intent.getAction();
        if (!ACTION_PREVIOUS.equals(action) && !ACTION_NEXT.equals(action)) return;

        int appWidgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return;

        KmDatabase database = new KmDatabase(context);
        try {
            List<KmDatabase.Vehicle> vehicles = database.getVehicles();
            if (vehicles.isEmpty()) return;
            SharedPreferences preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
            String key = VEHICLE_ID_PREFIX + appWidgetId;
            long selectedId = preferences.getLong(key, vehicles.get(0).id);
            int currentIndex = findVehicleIndex(vehicles, selectedId);
            int offset = ACTION_NEXT.equals(action) ? 1 : -1;
            int nextIndex = (currentIndex + offset + vehicles.size()) % vehicles.size();
            preferences.edit().putLong(key, vehicles.get(nextIndex).id).apply();
        } finally {
            database.close();
        }
        updateWidget(context, AppWidgetManager.getInstance(context), appWidgetId);
    }

    @Override
    public void onDeleted(Context context, int[] appWidgetIds) {
        SharedPreferences.Editor editor = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit();
        for (int appWidgetId : appWidgetIds) editor.remove(VEHICLE_ID_PREFIX + appWidgetId);
        editor.apply();
        super.onDeleted(context, appWidgetIds);
    }

    static void refreshAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        ComponentName provider = new ComponentName(context, VehicleWidgetProvider.class);
        int[] appWidgetIds = manager.getAppWidgetIds(provider);
        for (int appWidgetId : appWidgetIds) updateWidget(context, manager, appWidgetId);
    }

    private static void updateWidget(Context context, AppWidgetManager manager, int appWidgetId) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_vehicle);
        if (isCompactWidget(manager.getAppWidgetOptions(appWidgetId))) {
            applyCompactLayout(context, views);
        }
        KmDatabase database = new KmDatabase(context);
        try {
            List<KmDatabase.Vehicle> vehicles = database.getVehicles();
            if (vehicles.isEmpty()) {
                views.setTextViewText(R.id.widget_plate, context.getString(R.string.widget_empty_title));
                views.setTextViewText(R.id.widget_fuel_type, context.getString(R.string.widget_empty_subtitle));
                views.setTextViewText(R.id.widget_odometer, "—");
                views.setTextViewText(R.id.widget_average, "—");
                views.setTextViewText(R.id.widget_fuel, "—");
                views.setTextViewText(R.id.widget_oil, context.getString(R.string.widget_empty_add_vehicle));
                views.setTextViewText(R.id.widget_position, "0 / 0");
                views.setViewVisibility(R.id.widget_previous, android.view.View.GONE);
                views.setViewVisibility(R.id.widget_next, android.view.View.GONE);
                views.setViewVisibility(R.id.widget_add_record, android.view.View.GONE);
                views.setOnClickPendingIntent(R.id.widget_content, activityPendingIntent(
                        context, appWidgetId, ACTION_OPEN, AppWidgetManager.INVALID_APPWIDGET_ID, false));
            } else {
                SharedPreferences preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
                String key = VEHICLE_ID_PREFIX + appWidgetId;
                long selectedId = preferences.getLong(key, vehicles.get(0).id);
                int index = findVehicleIndex(vehicles, selectedId);
                KmDatabase.Vehicle vehicle = vehicles.get(index);
                preferences.edit().putLong(key, vehicle.id).apply();

                KmDatabase.FuelStatus fuel = database.getFuelStatus(vehicle);
                views.setTextViewText(R.id.widget_plate, vehicle.plate);
                views.setTextViewText(R.id.widget_fuel_type, vehicle.vehicleKind + "  ·  " + vehicle.fuelType);
                views.setTextViewText(R.id.widget_odometer, formatKm(vehicle.currentKm) + " km");
                views.setTextViewText(R.id.widget_average, String.format(Locale.getDefault(), "%.1f km/L",
                        vehicle.averageConsumption));
                views.setTextViewText(R.id.widget_fuel, fuel.known
                        ? String.format(Locale.getDefault(), "%.1f L  ·  %.0f km", fuel.remainingLiters, fuel.rangeKm)
                        : context.getString(R.string.widget_fuel_unknown));
                views.setTextColor(R.id.widget_fuel, fuel.known && fuel.low
                        ? Color.rgb(255, 202, 159) : Color.WHITE);
                views.setTextViewText(R.id.widget_oil, oilStatus(context, vehicle));
                views.setTextViewText(R.id.widget_position, (index + 1) + " / " + vehicles.size());
                views.setViewVisibility(R.id.widget_previous, vehicles.size() > 1 ? android.view.View.VISIBLE : android.view.View.GONE);
                views.setViewVisibility(R.id.widget_next, vehicles.size() > 1 ? android.view.View.VISIBLE : android.view.View.GONE);
                views.setViewVisibility(R.id.widget_add_record, android.view.View.VISIBLE);
                views.setOnClickPendingIntent(R.id.widget_previous,
                        broadcastPendingIntent(context, appWidgetId, ACTION_PREVIOUS));
                views.setOnClickPendingIntent(R.id.widget_next,
                        broadcastPendingIntent(context, appWidgetId, ACTION_NEXT));
                views.setOnClickPendingIntent(R.id.widget_content,
                        activityPendingIntent(context, appWidgetId, ACTION_OPEN, vehicle.id, false));
                views.setOnClickPendingIntent(R.id.widget_add_record,
                        activityPendingIntent(context, appWidgetId, ACTION_ADD_RECORD, vehicle.id, true));
            }
        } finally {
            database.close();
        }
        manager.updateAppWidget(appWidgetId, views);
    }

    private static boolean isCompactWidget(Bundle options) {
        int height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        if (height <= 0) height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0);
        return height > 0 && height < 140;
    }

    private static void applyCompactLayout(Context context, RemoteViews views) {
        views.setViewVisibility(R.id.widget_oil, android.view.View.GONE);
        views.setViewVisibility(R.id.widget_position, android.view.View.GONE);
        views.setViewPadding(R.id.widget_root, dp(context, 6), dp(context, 5), dp(context, 6), dp(context, 5));
        views.setViewPadding(R.id.widget_content, dp(context, 3), 0, dp(context, 4), 0);
        views.setTextViewTextSize(R.id.widget_plate, TypedValue.COMPLEX_UNIT_SP, 20);
        views.setTextViewTextSize(R.id.widget_fuel_type, TypedValue.COMPLEX_UNIT_SP, 11);
        views.setTextViewTextSize(R.id.widget_average, TypedValue.COMPLEX_UNIT_SP, 13);
        views.setTextViewTextSize(R.id.widget_odometer, TypedValue.COMPLEX_UNIT_SP, 13);
        views.setTextViewTextSize(R.id.widget_fuel, TypedValue.COMPLEX_UNIT_SP, 10);
    }

    private static int dp(Context context, int value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    private static String oilStatus(Context context, KmDatabase.Vehicle vehicle) {
        if (vehicle.nextOilKm <= 0) return context.getString(R.string.widget_oil_unknown);
        long remainingKm = vehicle.nextOilKm - vehicle.currentKm;
        if (remainingKm <= 0) return context.getString(R.string.widget_oil_overdue, formatKm(Math.abs(remainingKm)));
        if (remainingKm <= 1000) return context.getString(R.string.widget_oil_soon, formatKm(remainingKm));
        return context.getString(R.string.widget_oil_next, formatKm(vehicle.nextOilKm));
    }

    private static int findVehicleIndex(List<KmDatabase.Vehicle> vehicles, long vehicleId) {
        for (int i = 0; i < vehicles.size(); i++) {
            if (vehicles.get(i).id == vehicleId) return i;
        }
        return 0;
    }

    private static String formatKm(long value) {
        return NumberFormat.getIntegerInstance(new Locale("pt", "BR")).format(value);
    }

    private static PendingIntent broadcastPendingIntent(Context context, int widgetId, String action) {
        Intent intent = new Intent(context, VehicleWidgetProvider.class);
        intent.setAction(action);
        intent.putExtra(EXTRA_WIDGET_ID, widgetId);
        intent.setData(new Uri.Builder().scheme("kmctrls").authority("widget")
                .appendPath(action).appendPath(String.valueOf(widgetId)).build());
        return PendingIntent.getBroadcast(context, widgetId + action.hashCode(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent activityPendingIntent(Context context, int widgetId, String action,
                                                       long vehicleId, boolean addRecord) {
        Intent intent = new Intent(context, MainActivity.class);
        intent.setAction(action);
        intent.putExtra(MainActivity.EXTRA_WIDGET_VEHICLE_ID, vehicleId);
        intent.putExtra(MainActivity.EXTRA_WIDGET_ADD_RECORD, addRecord);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        intent.setData(new Uri.Builder().scheme("kmctrls").authority("widget")
                .appendPath(action).appendPath(String.valueOf(widgetId)).build());
        return PendingIntent.getActivity(context, widgetId + action.hashCode(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
