package br.hssoftware.kmctrls;

import android.app.AlertDialog;
import android.content.Intent;
import android.database.sqlite.SQLiteConstraintException;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;

import java.text.NumberFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {
    static final String EXTRA_WIDGET_VEHICLE_ID = "widget_vehicle_id";
    static final String EXTRA_WIDGET_ADD_RECORD = "widget_add_record";
    static final String ACTION_WIDGET_OPEN = "br.hssoftware.kmctrls.widget.OPEN";
    static final String ACTION_WIDGET_ADD_RECORD = "br.hssoftware.kmctrls.widget.ADD_RECORD";

    private static final int COLOR_BACKGROUND = Color.rgb(242, 246, 248);
    private static final int COLOR_PRIMARY = Color.rgb(0, 125, 115);
    private static final int COLOR_TEXT = Color.rgb(18, 42, 58);
    private static final int COLOR_MUTED = Color.rgb(96, 117, 131);
    private static final int COLOR_ACCENT = Color.rgb(238, 153, 75);
    private static final int COLOR_DANGER = Color.rgb(191, 73, 71);

    private KmDatabase database;
    private Long openVehicleId;
    private int selectedVehicleIndex;
    private OnBackPressedCallback detailsBackCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        database = new KmDatabase(this);
        detailsBackCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                showVehicleList();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, detailsBackCallback);
        showVehicleList();
        handleWidgetIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleWidgetIntent(intent);
    }

    private void handleWidgetIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (!ACTION_WIDGET_OPEN.equals(action) && !ACTION_WIDGET_ADD_RECORD.equals(action)) return;

        long vehicleId = intent.getLongExtra(EXTRA_WIDGET_VEHICLE_ID, -1);
        KmDatabase.Vehicle vehicle = vehicleId > 0 ? database.getVehicle(vehicleId) : null;
        if (vehicle == null) {
            showVehicleList();
            if (database.getVehicles().isEmpty()) showVehicleForm();
            return;
        }
        showVehicleDetails(vehicleId);
        if (ACTION_WIDGET_ADD_RECORD.equals(action)
                || intent.getBooleanExtra(EXTRA_WIDGET_ADD_RECORD, false)) {
            showRecordForm(vehicleId, null);
        }
    }

    @Override
    protected void onDestroy() {
        database.close();
        super.onDestroy();
    }

    private void showVehicleList() {
        openVehicleId = null;
        if (detailsBackCallback != null) detailsBackCallback.setEnabled(false);
        LinearLayout page = page();
        page.addView(heading("Sua garagem", "Consumo, combustível e manutenção em um só lugar."));

        List<KmDatabase.Vehicle> vehicles = database.getVehicles();
        if (vehicles.isEmpty()) {
            LinearLayout empty = card();
            empty.setPadding(dp(20), dp(24), dp(20), dp(24));
            TextView icon = text("KM", 14, COLOR_PRIMARY, true);
            icon.setGravity(Gravity.CENTER);
            icon.setBackground(roundBackground(Color.rgb(224, 242, 239), dp(16)));
            icon.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
            empty.addView(icon);
            addSpace(empty, 16);
            TextView title = text("Sua garagem começa aqui", 20, COLOR_TEXT, true);
            TextView subtitle = text("Cadastre um veículo para registrar abastecimentos, consumo e trocas de óleo.", 14, COLOR_MUTED, false);
            subtitle.setLineSpacing(dp(4), 1f);
            empty.addView(title);
            addSpace(empty, 8);
            empty.addView(subtitle);
            page.addView(empty);
        } else {
            addVehicleCarousel(page, vehicles);
        }

        Button add = primaryButton("＋  Cadastrar veículo");
        add.setOnClickListener(v -> showVehicleForm());
        LinearLayout.LayoutParams addParams = matchWrap();
        addParams.topMargin = dp(12);
        page.addView(add, addParams);
        setPage(page);
    }

    private void addVehicleCarousel(LinearLayout page, List<KmDatabase.Vehicle> vehicles) {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = text("SEUS VEÍCULOS", 12, COLOR_MUTED, true);
        header.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView count = text(" " + Math.min(selectedVehicleIndex + 1, vehicles.size()) + " / " + vehicles.size() + " ",
                12, COLOR_PRIMARY, true);
        count.setPadding(dp(10), dp(6), dp(10), dp(6));
        count.setBackground(roundBackground(Color.rgb(224, 242, 239), dp(20)));
        header.addView(count);
        LinearLayout.LayoutParams headerParams = matchWrap();
        headerParams.bottomMargin = dp(10);
        page.addView(header, headerParams);

        HorizontalScrollView carousel = new HorizontalScrollView(this);
        carousel.setHorizontalScrollBarEnabled(false);
        carousel.setOverScrollMode(View.OVER_SCROLL_NEVER);
        int viewportWidth = getResources().getDisplayMetrics().widthPixels - dp(40);
        int cardWidth = Math.max(dp(250), viewportWidth - dp(48));
        int stride = cardWidth + dp(12);
        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < vehicles.size(); i++) {
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(cardWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
            cardParams.rightMargin = i == vehicles.size() - 1 ? viewportWidth - cardWidth : dp(12);
            track.addView(vehicleCard(vehicles.get(i), i), cardParams);
        }
        carousel.addView(track);

        LinearLayout indicators = new LinearLayout(this);
        indicators.setGravity(Gravity.CENTER);
        indicators.setOrientation(LinearLayout.HORIZONTAL);
        List<View> dots = new java.util.ArrayList<>();
        for (int i = 0; i < vehicles.size(); i++) {
            final int index = i;
            View dot = new View(this);
            dot.setFocusable(true);
            dot.setClickable(true);
            dot.setContentDescription("Mostrar veículo " + (i + 1));
            dot.setOnClickListener(v -> carousel.smoothScrollTo(index * stride, 0));
            LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(8), dp(8));
            dotParams.leftMargin = dp(4);
            dotParams.rightMargin = dp(4);
            indicators.addView(dot, dotParams);
            dots.add(dot);
        }
        Runnable snapToPage = () -> {
            int index = Math.max(0, Math.min(vehicles.size() - 1,
                    Math.round(carousel.getScrollX() / (float) stride)));
            selectedVehicleIndex = index;
            count.setText(" " + (index + 1) + " / " + vehicles.size() + " ");
            carousel.smoothScrollTo(index * stride, 0);
            updateCarouselIndicators(dots, index);
        };
        carousel.setOnScrollChangeListener((view, scrollX, scrollY, oldScrollX, oldScrollY) -> {
            int index = Math.max(0, Math.min(vehicles.size() - 1, Math.round(scrollX / (float) stride)));
            selectedVehicleIndex = index;
            count.setText(" " + (index + 1) + " / " + vehicles.size() + " ");
            updateCarouselIndicators(dots, index);
            carousel.removeCallbacks(snapToPage);
            carousel.postDelayed(snapToPage, 120);
        });

        page.addView(carousel, matchWrap());
        LinearLayout.LayoutParams indicatorParams = matchWrap();
        indicatorParams.topMargin = dp(12);
        indicatorParams.bottomMargin = dp(4);
        page.addView(indicators, indicatorParams);
        if (vehicles.size() > 1) {
            TextView swipeHint = text("Deslize para alternar", 12, COLOR_MUTED, false);
            swipeHint.setGravity(Gravity.CENTER);
            page.addView(swipeHint, matchWrap());
        }
        int firstIndex = Math.max(0, Math.min(selectedVehicleIndex, vehicles.size() - 1));
        carousel.post(() -> {
            carousel.scrollTo(firstIndex * stride, 0);
            updateCarouselIndicators(dots, firstIndex);
        });
    }

    private void updateCarouselIndicators(List<View> dots, int selectedIndex) {
        for (int i = 0; i < dots.size(); i++) {
            View dot = dots.get(i);
            ViewGroup.LayoutParams params = dot.getLayoutParams();
            params.width = dp(i == selectedIndex ? 22 : 8);
            dot.setLayoutParams(params);
            dot.setBackground(roundBackground(i == selectedIndex ? COLOR_PRIMARY : Color.rgb(195, 209, 216), dp(8)));
        }
    }

    private View vehicleCard(KmDatabase.Vehicle vehicle, int index) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setPadding(dp(20), dp(20), dp(20), dp(18));
        item.setMinimumHeight(dp(288));
        GradientDrawable background = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(19, 51, 70), Color.rgb(0, 125, 115)});
        background.setCornerRadius(dp(24));
        background.setStroke(dp(1), Color.argb(40, 255, 255, 255));
        item.setBackground(background);
        item.setElevation(dp(4));
        item.setClickable(true);
        item.setFocusable(true);
        item.setOnClickListener(v -> {
            selectedVehicleIndex = index;
            showVehicleDetails(vehicle.id);
        });

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setOrientation(LinearLayout.HORIZONTAL);
        TextView overline = text("VEÍCULO  " + String.format(Locale.getDefault(), "%02d", index + 1), 11,
                Color.rgb(193, 221, 224), true);
        top.addView(overline, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView kind = text(vehicle.vehicleKind.toUpperCase(Locale.ROOT), 10, Color.rgb(49, 61, 69), true);
        kind.setPadding(dp(11), dp(6), dp(11), dp(6));
        kind.setBackground(roundBackground(COLOR_ACCENT, dp(18)));
        top.addView(kind);
        item.addView(top);
        addSpace(item, 15);
        item.addView(text(vehicle.plate, 26, Color.WHITE, true));
        addSpace(item, 3);
        item.addView(text(vehicle.fuelType + "  ·  Capacidade " +
                String.format(Locale.getDefault(), "%.0f L", vehicle.tankCapacity), 13,
                Color.rgb(204, 223, 225), false));
        addSpace(item, 18);

        LinearLayout metrics = new LinearLayout(this);
        metrics.setOrientation(LinearLayout.HORIZONTAL);
        addMetric(metrics, "ODÔMETRO", formatKm(vehicle.currentKm) + " km");
        addMetric(metrics, "MÉDIA", String.format(Locale.getDefault(), "%.1f km/L", vehicle.averageConsumption));
        item.addView(metrics);
        addSpace(item, 16);

        KmDatabase.FuelStatus fuel = database.getFuelStatus(vehicle);
        LinearLayout fuelPanel = new LinearLayout(this);
        fuelPanel.setOrientation(LinearLayout.VERTICAL);
        fuelPanel.setPadding(dp(14), dp(11), dp(14), dp(11));
        fuelPanel.setBackground(roundBackground(Color.argb(32, 255, 255, 255), dp(16)));
        if (fuel.known) {
            fuelPanel.addView(text(fuel.low ? "COMBUSTÍVEL BAIXO" : "COMBUSTÍVEL ESTIMADO", 10,
                    fuel.low ? Color.rgb(255, 203, 163) : Color.rgb(193, 221, 224), true));
            addSpace(fuelPanel, 3);
            fuelPanel.addView(text(String.format(Locale.getDefault(), "%.1f L  ·  autonomia %.0f km",
                    fuel.remainingLiters, fuel.rangeKm), 16, Color.WHITE, true));
        } else if (vehicle.tankCapacity <= 0) {
            fuelPanel.addView(text("INFORME A CAPACIDADE DO TANQUE", 11, Color.WHITE, true));
        } else {
            fuelPanel.addView(text("COMPLETE O TANQUE PARA INICIAR A ESTIMATIVA", 11, Color.WHITE, true));
        }
        item.addView(fuelPanel);
        addSpace(item, 12);
        if (vehicle.nextOilKm > 0) {
            long untilOil = vehicle.nextOilKm - vehicle.currentKm;
            String oilText = untilOil <= 0
                    ? "Troca de óleo vencida"
                    : untilOil <= 1000 ? "Troca de óleo próxima · " + formatKm(untilOil) + " km"
                    : "Próxima troca de óleo em " + formatKm(vehicle.nextOilKm) + " km";
            item.addView(text(oilText, 12, untilOil <= 1000 ? Color.rgb(255, 203, 163) : Color.WHITE, true));
        } else {
            item.addView(text("Troca de óleo ainda não registrada", 12, Color.rgb(204, 223, 225), false));
        }
        addSpace(item, 10);
        item.addView(text("Ver painel do veículo  →", 13, Color.WHITE, true));
        return item;
    }

    private void addMetric(LinearLayout parent, String label, String value) {
        LinearLayout metric = new LinearLayout(this);
        metric.setOrientation(LinearLayout.VERTICAL);
        metric.addView(text(label, 10, Color.rgb(193, 221, 224), true));
        addSpace(metric, 4);
        metric.addView(text(value, 16, Color.WHITE, true));
        parent.addView(metric, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
    }

    private void showVehicleDetails(long vehicleId) {
        KmDatabase.Vehicle vehicle = database.getVehicle(vehicleId);
        if (vehicle == null) {
            showVehicleList();
            return;
        }
        openVehicleId = vehicleId;
        detailsBackCallback.setEnabled(true);
        LinearLayout page = page();
        page.addView(backButton("←  Meus veículos", this::showVehicleList));
        page.addView(heading(vehicle.plate, vehicle.vehicleKind + "  ·  " + vehicle.fuelType));

        KmDatabase.FuelStatus fuel = database.getFuelStatus(vehicle);
        LinearLayout summary = card();
        summary.addView(text("RESUMO DO VEÍCULO", 12, COLOR_MUTED, true));
        addSpace(summary, 12);
        summary.addView(text("Último KM registrado", 13, COLOR_MUTED, false));
        summary.addView(text(formatKm(vehicle.currentKm) + " km", 23, COLOR_TEXT, true));
        addSpace(summary, 12);
        summary.addView(text(vehicle.averageConsumption > 0
                ? String.format(Locale.getDefault(), "Média: %.1f km/L", vehicle.averageConsumption)
                : "Média: aguardando dois tanques cheios", 15, COLOR_PRIMARY, true));
        addSpace(summary, 12);
        summary.addView(text(vehicle.tankCapacity > 0
                        ? String.format(Locale.getDefault(), "Capacidade do tanque: %.1f L", vehicle.tankCapacity)
                        : "Capacidade do tanque: não informada",
                14, COLOR_MUTED, false));
        if (fuel.known) {
            summary.addView(text(String.format(Locale.getDefault(), "Combustível estimado: %.1f L", fuel.remainingLiters), 15,
                    fuel.low ? COLOR_DANGER : COLOR_TEXT, true));
            summary.addView(text(String.format(Locale.getDefault(), "Autonomia estimada: %.0f km%s", fuel.rangeKm,
                    fuel.low ? "  ·  Combustível baixo" : ""), 13, fuel.low ? COLOR_DANGER : COLOR_MUTED, false));
        } else {
            summary.addView(text("Combustível restante: sem estimativa", 15, COLOR_TEXT, true));
            summary.addView(text(vehicle.tankCapacity <= 0
                    ? "Informe a capacidade do tanque para habilitar a estimativa."
                    : "Registre um abastecimento com tanque cheio para iniciar a estimativa.", 13, COLOR_MUTED, false));
        }
        addSpace(summary, 12);
        if (vehicle.nextOilKm > 0) {
            long untilOil = vehicle.nextOilKm - vehicle.currentKm;
            String oilText = untilOil <= 0
                    ? "Troca de óleo vencida há " + formatKm(Math.abs(untilOil)) + " km"
                    : "Próxima troca de óleo em " + formatKm(vehicle.nextOilKm) + " km (" + formatKm(untilOil) + " km restantes)";
            summary.addView(text(oilText, 15, untilOil <= 1000 ? COLOR_DANGER : COLOR_TEXT, true));
        } else {
            summary.addView(text("Próxima troca de óleo: não registrada", 14, COLOR_MUTED, false));
        }
        page.addView(summary);
        if (vehicle.tankCapacity <= 0) {
            Button setCapacity = primaryButton("Informar capacidade do tanque");
            setCapacity.setOnClickListener(v -> showTankCapacityForm(vehicle.id));
            page.addView(setCapacity, matchWrap());
        }

        Button addRecord = primaryButton("＋  Registrar KM");
        addRecord.setOnClickListener(v -> showRecordForm(vehicle.id, null));
        page.addView(addRecord, matchWrap());

        TextView historyTitle = text("Histórico recente", 18, COLOR_TEXT, true);
        LinearLayout.LayoutParams historyParams = matchWrap();
        historyParams.topMargin = dp(20);
        historyParams.bottomMargin = dp(8);
        page.addView(historyTitle, historyParams);

        List<KmDatabase.Record> records = database.getRecords(vehicle.id);
        if (records.isEmpty()) {
            page.addView(text("Ainda não há registros de KM.", 14, COLOR_MUTED, false));
        } else {
            for (KmDatabase.Record record : records) {
                page.addView(recordCard(vehicle.id, record));
            }
        }
        setPage(page);
    }

    private View recordCard(long vehicleId, KmDatabase.Record record) {
        LinearLayout item = card();
        item.setClickable(true);
        item.setFocusable(true);
        item.setOnClickListener(v -> showRecordForm(vehicleId, record));
        item.addView(text(formatKm(record.odometerKm) + " km", 17, COLOR_TEXT, true));
        String recordedDate = android.text.format.DateFormat.getDateFormat(this).format(new Date(record.createdAt));
        String recordedTime = android.text.format.DateFormat.getTimeFormat(this).format(new Date(record.createdAt));
        item.addView(text(recordedDate + " · " + recordedTime, 12, COLOR_MUTED, false));
        StringBuilder details = new StringBuilder();
        if (record.fuelLiters > 0) {
            details.append(String.format(Locale.getDefault(), "Abasteceu %.1f L%s", record.fuelLiters,
                    record.fullTank ? " · tanque cheio" : ""));
            if (record.calculatedConsumption > 0) {
                details.append(String.format(Locale.getDefault(), " · %.1f km/L", record.calculatedConsumption));
            }
        }
        if (record.oilChanged) {
            if (details.length() > 0) details.append("  ·  ");
            details.append("Troca de óleo a cada ").append(formatKm(record.oilIntervalKm)).append(" km");
        }
        if (details.length() == 0) details.append("Registro de KM");
        addSpace(item, 4);
        item.addView(text(details.toString(), 13, COLOR_MUTED, false));
        addSpace(item, 6);
        item.addView(text("Toque para editar", 11, COLOR_PRIMARY, true));
        return item;
    }

    private void showVehicleForm() {
        LinearLayout form = formColumn();
        EditText plate = field("Placa", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        EditText initialKm = field("KM inicial", InputType.TYPE_CLASS_NUMBER);
        EditText average = field("Média inicial (km/L)", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText tankCapacity = field("Capacidade do tanque (litros)", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        Spinner fuel = spinner(new String[]{"Gasolina", "Etanol", "Flex"});
        Spinner kind = spinner(new String[]{"Carro", "Moto"});

        form.addView(label("Placa"));
        form.addView(plate);
        form.addView(label("Tipo de combustível"));
        form.addView(fuel);
        form.addView(label("Tipo de veículo"));
        form.addView(kind);
        form.addView(label("KM inicial"));
        form.addView(initialKm);
        form.addView(label("Média inicial (km/L)"));
        form.addView(average);
        form.addView(label("Capacidade do tanque (litros)"));
        form.addView(tankCapacity);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Cadastrar veículo")
                .setView(form)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Salvar", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String plateValue = plate.getText().toString().trim().toUpperCase(Locale.ROOT);
            Long km = parseWholeNumber(initialKm.getText().toString());
            Double avg = parseDecimal(average.getText().toString());
            Double capacity = parseDecimal(tankCapacity.getText().toString());
            if (plateValue.isEmpty() || km == null || km < 0 || avg == null || avg <= 0
                    || capacity == null || capacity <= 0) {
                toast("Informe uma placa, KM válido, média e capacidade do tanque maiores que zero.");
                return;
            }
            long vehicleId;
            try {
                vehicleId = database.addVehicle(plateValue, fuel.getSelectedItem().toString(), kind.getSelectedItem().toString(),
                        km, avg, capacity);
            } catch (SQLiteConstraintException exception) {
                toast("Já existe um veículo cadastrado com essa placa.");
                return;
            }
            List<KmDatabase.Vehicle> savedVehicles = database.getVehicles();
            for (int i = 0; i < savedVehicles.size(); i++) {
                if (savedVehicles.get(i).id == vehicleId) {
                    selectedVehicleIndex = i;
                    break;
                }
            }
            dialog.dismiss();
            VehicleWidgetProvider.refreshAll(getApplicationContext());
            showVehicleList();
        }));
        dialog.show();
    }

    private void showTankCapacityForm(long vehicleId) {
        EditText capacity = field("Capacidade do tanque (litros)", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Capacidade do tanque")
                .setView(capacity)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Salvar", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            Double liters = parseDecimal(capacity.getText().toString());
            if (liters == null || liters <= 0) {
                toast("Informe uma capacidade maior que zero.");
                return;
            }
            database.updateTankCapacity(vehicleId, liters);
            dialog.dismiss();
            VehicleWidgetProvider.refreshAll(getApplicationContext());
            showVehicleDetails(vehicleId);
        }));
        dialog.show();
    }

    private void showRecordForm(long vehicleId, KmDatabase.Record record) {
        boolean editing = record != null;
        KmDatabase.Vehicle vehicle = database.getVehicle(vehicleId);
        if (vehicle == null) return;
        LinearLayout form = formColumn();
        EditText odometer = field("KM do veículo", InputType.TYPE_CLASS_NUMBER);
        CheckBox refueled = checkBox("Abasteceu");
        EditText liters = field("Quantidade abastecida (litros)", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        CheckBox fullTank = checkBox("Tanque cheio");
        CheckBox oilChanged = checkBox("Fez troca de óleo");
        Spinner oilInterval = spinner(new String[]{"1.000 km", "5.000 km", "10.000 km"});

        odometer.setText(String.valueOf(editing ? record.odometerKm : vehicle.currentKm));
        form.addView(label("KM atual"));
        form.addView(odometer);
        form.addView(refueled);
        form.addView(liters);
        form.addView(fullTank);
        form.addView(oilChanged);
        form.addView(label("Intervalo para a próxima troca"));
        form.addView(oilInterval);
        liters.setVisibility(View.GONE);
        fullTank.setVisibility(View.GONE);
        oilInterval.setVisibility(View.GONE);
        refueled.setOnCheckedChangeListener((button, checked) -> {
            liters.setVisibility(checked ? View.VISIBLE : View.GONE);
            fullTank.setVisibility(checked ? View.VISIBLE : View.GONE);
        });
        oilChanged.setOnCheckedChangeListener((button, checked) -> oilInterval.setVisibility(checked ? View.VISIBLE : View.GONE));
        if (editing) {
            refueled.setChecked(record.fuelLiters > 0);
            if (record.fuelLiters > 0) liters.setText(String.valueOf(record.fuelLiters));
            fullTank.setChecked(record.fullTank);
            oilChanged.setChecked(record.oilChanged);
            if (record.oilIntervalKm == 5000) oilInterval.setSelection(1);
            else if (record.oilIntervalKm == 10000) oilInterval.setSelection(2);
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(editing ? "Editar lançamento" : "Registrar KM")
                .setView(form)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton(editing ? "Salvar alterações" : "Salvar registro", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            Long km = parseWholeNumber(odometer.getText().toString());
            Double fuelLiters = refueled.isChecked()
                    ? parseDecimal(liters.getText().toString()) : Double.valueOf(0d);
            if (km == null || (!editing && km < vehicle.currentKm)) {
                toast("O KM informado não pode ser menor que o último registro (" + formatKm(vehicle.currentKm) + ").");
                return;
            }
            if (refueled.isChecked() && (fuelLiters == null || fuelLiters <= 0)) {
                toast("Informe uma quantidade de litros maior que zero.");
                return;
            }
            if (editing && !database.isRecordOdometerInOrder(vehicleId, record.id, km)) {
                toast("O KM deve ficar entre o lançamento anterior e o próximo.");
                return;
            }
            long interval = oilInterval.getSelectedItemPosition() == 0 ? 1000 : oilInterval.getSelectedItemPosition() == 1 ? 5000 : 10000;
            if (editing) {
                boolean updated = database.updateRecord(vehicleId, record.id, km, refueled.isChecked() ? fuelLiters : 0d,
                        refueled.isChecked() && fullTank.isChecked(), oilChanged.isChecked(),
                        oilChanged.isChecked() ? interval : 0);
                if (!updated) {
                    toast("Não foi possível atualizar o lançamento. Confira se ele ainda existe e se o KM está em ordem.");
                    return;
                }
            } else {
                database.addRecord(vehicleId, km, refueled.isChecked() ? fuelLiters : 0d,
                        refueled.isChecked() && fullTank.isChecked(),
                        oilChanged.isChecked(), oilChanged.isChecked() ? interval : 0);
            }
            dialog.dismiss();
            VehicleWidgetProvider.refreshAll(getApplicationContext());
            showVehicleDetails(vehicleId);
        }));
        dialog.show();
    }

    private LinearLayout heading(String title, String subtitle) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(dp(4), dp(8), dp(4), dp(18));
        TextView titleView = text(title, 28, COLOR_TEXT, true);
        titleView.setLetterSpacing(-0.02f);
        block.addView(titleView);
        TextView subtitleView = text(subtitle, 14, COLOR_MUTED, false);
        subtitleView.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(4);
        block.addView(subtitleView, params);
        return block;
    }

    private LinearLayout page() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(20), dp(20), dp(28));
        content.setBackgroundColor(COLOR_BACKGROUND);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(content);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        content.setTag(scroll);
        return content;
    }

    private void setPage(LinearLayout page) {
        ScrollView scroll = (ScrollView) page.getTag();
        setContentView(scroll);
    }

    private LinearLayout card() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.WHITE);
        background.setCornerRadius(dp(20));
        background.setStroke(dp(1), Color.rgb(226, 234, 238));
        layout.setBackground(background);
        layout.setElevation(dp(2));
        LinearLayout.LayoutParams params = matchWrap();
        params.bottomMargin = dp(12);
        layout.setLayoutParams(params);
        return layout;
    }

    private GradientDrawable roundBackground(int color, int radiusDp) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(radiusDp));
        return background;
    }

    private Button primaryButton(String value) {
        Button button = new Button(this);
        button.setText(value);
        button.setAllCaps(false);
        button.setTextSize(15);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(Color.WHITE);
        button.setBackground(roundBackground(COLOR_PRIMARY, 16));
        button.setMinHeight(dp(54));
        button.setPadding(dp(12), dp(8), dp(12), dp(8));
        return button;
    }

    private Button backButton(String value, Runnable action) {
        Button button = new Button(this);
        button.setText(value);
        button.setAllCaps(false);
        button.setTextColor(COLOR_PRIMARY);
        button.setBackgroundColor(Color.TRANSPARENT);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private TextView label(String value) {
        TextView view = text(value, 13, COLOR_MUTED, true);
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(10);
        params.bottomMargin = dp(4);
        view.setLayoutParams(params);
        return view;
    }

    private EditText field(String hint, int inputType) {
        EditText editText = new EditText(this);
        editText.setSingleLine(true);
        editText.setHint(hint);
        editText.setInputType(inputType);
        editText.setPadding(dp(12), dp(10), dp(12), dp(10));
        return editText;
    }

    private Spinner spinner(String[] options) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        return spinner;
    }

    private CheckBox checkBox(String title) {
        CheckBox checkBox = new CheckBox(this);
        checkBox.setText(title);
        checkBox.setTextSize(15);
        return checkBox;
    }

    private LinearLayout formColumn() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(24), dp(4), dp(24), dp(8));
        return form;
    }

    private void addSpace(LinearLayout parent, int heightDp) {
        View space = new View(this);
        parent.addView(space, new LinearLayout.LayoutParams(1, dp(heightDp)));
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private String formatKm(long value) {
        return NumberFormat.getIntegerInstance(new Locale("pt", "BR")).format(value);
    }

    private Long parseWholeNumber(String value) {
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private Double parseDecimal(String value) {
        try {
            return Double.parseDouble(value.trim().replace(',', '.'));
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
