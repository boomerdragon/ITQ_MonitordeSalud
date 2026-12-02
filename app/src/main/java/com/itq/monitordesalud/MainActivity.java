package com.itq.monitordesalud;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.components.LimitLine;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.firebase.auth.FirebaseUser;
import com.itq.monitordesalud.data.auth.FirebaseAuthManager;
import com.itq.monitordesalud.data.local.PasoEntity;
import com.itq.monitordesalud.notification.NotificationHelper;
import com.itq.monitordesalud.sensor.StepSensorManager;
import com.itq.monitordesalud.service.StepTrackingService;
import com.itq.monitordesalud.ui.HistorialAdapter;
import com.itq.monitordesalud.ui.SaludViewModel;
import com.itq.monitordesalud.worker.VerificacionMetaWorker;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Actividad principal de la aplicacion (Dashboard de Salud).
 * <p>
 * Representa la Vista (View) en la arquitectura MVVM. Coordina la presentacion visual,
 * permisos en tiempo de ejecucion, configuracion del grafico de barras semanal y sincronizacion
 * del estado de rastreo entre el servicio en primer plano y el sensor en primer plano.
 * </p>
 * <h3>Funcionalidades clave:</h3>
 * <ul>
 *   <li><b>Diseno Edge-to-Edge:</b> Ajusta insets del sistema para integracion visual completa con la barra de estado y navegacion.</li>
 *   <li><b>Gestion de Permisos:</b> Solicita permisos {@code ACTIVITY_RECOGNITION} y {@code POST_NOTIFICATIONS} con {@link ActivityResultContracts}.</li>
 *   <li><b>Grafica de Barras MPAndroidChart:</b> Renderiza los ultimos 7 dias cronologicos resaltando los dias que alcanzaron la meta y mostrando la linea de limite ({@link LimitLine}).</li>
 *   <li><b>Gestion Eficiente de Sensores (RF-06):</b> Si el servicio continuo en segundo plano esta desactivado, los sensores se desregistran en {@link #onPause()} y operan con {@link SensorManager#SENSOR_DELAY_UI} en primer plano.</li>
 * </ul>
 *
 * @author ITQ - Monitor de Salud
 */
public class MainActivity extends AppCompatActivity {

    private static final DateTimeFormatter CHART_LABEL_FORMATTER =
            DateTimeFormatter.ofPattern("dd/MM", Locale.getDefault());

    private SaludViewModel viewModel;
    private StepSensorManager foregroundSensorManager;
    private HistorialAdapter historialAdapter;
    private final NumberFormat integerFormat = NumberFormat.getIntegerInstance(Locale.getDefault());

    private TextView tvPasosHoy;
    private TextView tvMetaHoy;
    private TextView tvDistanciaHoy;
    private TextView tvCaloriasHoy;
    private TextView tvHistorialVacio;
    private TextView tvUsuarioEmail;
    private TextView tvUsuarioEstadoSync;
    private MaterialButton btnAuthAccion;
    private LinearProgressIndicator progressMeta;
    private MaterialCardView cardPermisos;
    private MaterialSwitch switchBackgroundService;
    private BarChart barChartSemanal;

    private List<PasoEntity> latestHistory = new ArrayList<>();
    private PasoEntity latestTodayPaso;
    private int currentGoal = 10000;
    private boolean updatingSwitchProgrammatically = false;

    /** Launcher moderno para solicitud multiple de permisos en tiempo de ejecucion. */
    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                updatePermissionBanner();
                syncTrackingState();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_main);

        View root = findViewById(R.id.main);
        final int basePaddingLeft = root.getPaddingLeft();
        final int basePaddingTop = root.getPaddingTop();
        final int basePaddingRight = root.getPaddingRight();
        final int basePaddingBottom = root.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(
                    basePaddingLeft + systemBars.left,
                    basePaddingTop + systemBars.top,
                    basePaddingRight + systemBars.right,
                    basePaddingBottom + systemBars.bottom
            );
            return insets;
        });

        NotificationHelper.ensureChannels(this);
        VerificacionMetaWorker.schedule(this);

        foregroundSensorManager = new StepSensorManager(this);
        viewModel = new ViewModelProvider(this).get(SaludViewModel.class);

        bindViews();
        configureChart();
        observeViewModel();
        updatePermissionBanner();

        if (!hasRequiredPermissions()) {
            requestMissingPermissions();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        viewModel.refreshDateIfNeeded();
        updatePermissionBanner();
        syncTrackingState();
    }

    @Override
    protected void onPause() {
        // RF-06: Si no hay Foreground Service activo, se desregistran los sensores en onPause()
        if (!viewModel.isServiceRunningNow()) {
            foregroundSensorManager.stop();
        }
        super.onPause();
    }

    @Override
    protected void onStop() {
        viewModel.flushPendingSteps();
        super.onStop();
    }

    /** Vincula componentes del layout XML a atributos de la clase y configura listeners de eventos. */
    private void bindViews() {
        TextView tvSensorMode = findViewById(R.id.tv_sensor_mode);
        tvPasosHoy = findViewById(R.id.tv_pasos_hoy);
        tvMetaHoy = findViewById(R.id.tv_meta_hoy);
        tvDistanciaHoy = findViewById(R.id.tv_distancia_hoy);
        tvCaloriasHoy = findViewById(R.id.tv_calorias_hoy);
        tvHistorialVacio = findViewById(R.id.tv_historial_vacio);
        tvUsuarioEmail = findViewById(R.id.tv_usuario_email);
        tvUsuarioEstadoSync = findViewById(R.id.tv_usuario_estado_sync);
        btnAuthAccion = findViewById(R.id.btn_auth_accion);
        progressMeta = findViewById(R.id.progress_meta);
        cardPermisos = findViewById(R.id.card_permisos);
        switchBackgroundService = findViewById(R.id.switch_background_service);
        barChartSemanal = findViewById(R.id.bar_chart_semanal);

        switch (foregroundSensorManager.getActiveMode()) {
            case STEP_COUNTER:
                tvSensorMode.setText(R.string.sensor_step_counter);
                break;
            case ACCELEROMETER_FALLBACK:
                tvSensorMode.setText(R.string.sensor_accelerometer);
                break;
            case UNAVAILABLE:
                tvSensorMode.setText(R.string.sensor_unavailable);
                break;
        }

        MaterialButton btnPermisos = findViewById(R.id.btn_otorgar_permisos);
        btnPermisos.setOnClickListener(v -> requestMissingPermissions());

        MaterialButton btnEditarMeta = findViewById(R.id.btn_editar_meta);
        btnEditarMeta.setOnClickListener(v -> showEditGoalDialog());

        btnAuthAccion.setOnClickListener(v -> {
            FirebaseUser currentUser = viewModel.getCurrentUserLiveData().getValue();
            if (currentUser != null) {
                viewModel.signOut();
                Toast.makeText(this, "Sesión cerrada", Toast.LENGTH_SHORT).show();
            }
            Intent intent = new Intent(this, com.itq.monitordesalud.ui.auth.LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            finish();
        });

        updatingSwitchProgrammatically = true;
        switchBackgroundService.setChecked(viewModel.isBackgroundTrackingEnabled());
        updatingSwitchProgrammatically = false;

        switchBackgroundService.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (updatingSwitchProgrammatically) {
                return;
            }
            if (isChecked && !StepTrackingService.hasActivityRecognitionPermission(this)) {
                updatingSwitchProgrammatically = true;
                switchBackgroundService.setChecked(false);
                updatingSwitchProgrammatically = false;
                requestMissingPermissions();
                return;
            }
            viewModel.setBackgroundTrackingEnabled(isChecked);
            syncTrackingState();
        });

        RecyclerView rvHistorial = findViewById(R.id.rv_historial);
        rvHistorial.setLayoutManager(new LinearLayoutManager(this));
        historialAdapter = new HistorialAdapter();
        rvHistorial.setAdapter(historialAdapter);
    }

    /** Suscribe la interfaz a los cambios emitidos por los flujos LiveData del ViewModel. */
    private void observeViewModel() {
        viewModel.getCurrentUserLiveData().observe(this, user -> {
            if (user != null) {
                tvUsuarioEmail.setText(user.getEmail() != null ? user.getEmail() : user.getUid());
                tvUsuarioEstadoSync.setText(R.string.sync_activo);
                btnAuthAccion.setText(R.string.btn_cerrar_sesion);
            } else {
                tvUsuarioEmail.setText(R.string.usuario_anonimo);
                tvUsuarioEstadoSync.setText(R.string.sync_desactivado);
                btnAuthAccion.setText(R.string.btn_iniciar_sesion);
            }
        });

        viewModel.getTodayPaso().observe(this, paso -> {
            latestTodayPaso = paso;
            renderTodaySummary();
            renderWeeklyChart();
        });

        viewModel.getDailyGoal().observe(this, goal -> {
            currentGoal = goal != null ? goal : 10000;
            renderTodaySummary();
            renderWeeklyChart();
        });

        viewModel.getUltimosSieteDias().observe(this, history -> {
            latestHistory = history != null ? history : new ArrayList<>();
            boolean empty = latestHistory.isEmpty();
            tvHistorialVacio.setVisibility(empty ? View.VISIBLE : View.GONE);
            historialAdapter.submitList(latestHistory);
            renderWeeklyChart();
        });

        viewModel.isServiceRunning().observe(this, running -> {
            updatingSwitchProgrammatically = true;
            switchBackgroundService.setChecked(
                    Boolean.TRUE.equals(running) || viewModel.isBackgroundTrackingEnabled()
            );
            updatingSwitchProgrammatically = false;
        });
    }

    /** Actualiza la tarjeta principal con los conteos de pasos, distancia, calorias y la barra de progreso. */
    private void renderTodaySummary() {
        int steps = latestTodayPaso != null ? latestTodayPaso.getPasosAcumulados() : 0;
        double distanceKm = latestTodayPaso != null ? latestTodayPaso.getDistanciaKm() : 0.0;
        double calories = latestTodayPaso != null ? latestTodayPaso.getCaloriasKcal() : 0.0;

        tvPasosHoy.setText(integerFormat.format(steps));
        tvMetaHoy.setText(getString(R.string.formato_meta, integerFormat.format(currentGoal)));
        tvDistanciaHoy.setText(getString(R.string.formato_distancia, distanceKm));
        tvCaloriasHoy.setText(getString(R.string.formato_calorias, calories));

        int progressPercent = currentGoal > 0
                ? (int) Math.min(100L, Math.round((steps * 100.0) / currentGoal))
                : 0;
        progressMeta.setProgress(progressPercent, true);

        int indicatorColor = ContextCompat.getColor(
                this,
                steps >= currentGoal ? R.color.salud_goal_reached : R.color.salud_primary
        );
        progressMeta.setIndicatorColor(indicatorColor);
    }

    /** Estiliza los ejes, leyendas y comportamientos de escala de MPAndroidChart. */
    private void configureChart() {
        barChartSemanal.getDescription().setEnabled(false);
        barChartSemanal.getLegend().setEnabled(false);
        barChartSemanal.setDrawGridBackground(false);
        barChartSemanal.setDrawBarShadow(false);
        barChartSemanal.setFitBars(true);
        barChartSemanal.setScaleEnabled(false);
        barChartSemanal.setPinchZoom(false);

        XAxis xAxis = barChartSemanal.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setDrawGridLines(false);
        xAxis.setGranularity(1f);
        xAxis.setTextColor(ContextCompat.getColor(this, R.color.salud_text_secondary));

        YAxis leftAxis = barChartSemanal.getAxisLeft();
        leftAxis.setAxisMinimum(0f);
        leftAxis.setTextColor(ContextCompat.getColor(this, R.color.salud_text_secondary));
        barChartSemanal.getAxisRight().setEnabled(false);
    }

    /** Genera y renderiza las barras de los ultimos 7 dias cronologicos agregando la linea de meta objetivo. */
    private void renderWeeklyChart() {
        Map<String, Integer> stepsByDate = new HashMap<>();
        for (PasoEntity item : latestHistory) {
            stepsByDate.put(item.getFechaId(), item.getPasosAcumulados());
        }
        if (latestTodayPaso != null) {
            stepsByDate.put(latestTodayPaso.getFechaId(), latestTodayPaso.getPasosAcumulados());
        }

        LocalDate today = LocalDate.now();
        List<BarEntry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();

        int colorNormal = ContextCompat.getColor(this, R.color.salud_primary);
        int colorGoalReached = ContextCompat.getColor(this, R.color.salud_goal_reached);

        for (int i = 6; i >= 0; i--) {
            LocalDate date = today.minusDays(i);
            String dateId = date.toString();
            Integer stored = stepsByDate.get(dateId);
            int steps = stored != null ? stored : 0;
            int xIndex = 6 - i;

            entries.add(new BarEntry(xIndex, steps));
            labels.add(date.format(CHART_LABEL_FORMATTER));
            colors.add(steps >= currentGoal ? colorGoalReached : colorNormal);
        }

        BarDataSet dataSet = new BarDataSet(entries, getString(R.string.etiqueta_pasos));
        dataSet.setColors(colors);
        dataSet.setValueTextSize(10f);
        dataSet.setValueTextColor(ContextCompat.getColor(this, R.color.salud_text_primary));

        BarData barData = new BarData(dataSet);
        barData.setBarWidth(0.55f);

        barChartSemanal.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));

        YAxis leftAxis = barChartSemanal.getAxisLeft();
        leftAxis.removeAllLimitLines();
        LimitLine goalLine = new LimitLine(currentGoal, "");
        goalLine.setLineColor(colorGoalReached);
        goalLine.setLineWidth(1.5f);
        goalLine.enableDashedLine(10f, 8f, 0f);
        leftAxis.addLimitLine(goalLine);

        barChartSemanal.setData(barData);
        barChartSemanal.invalidate();
    }

    /**
     * Sincroniza el estado del rastreo. Si el monitoreo continuo esta activo, inicia el Foreground Service.
     * Si esta inactivo, detiene el servicio e inicia la escucha local con {@code SENSOR_DELAY_UI}.
     */
    private void syncTrackingState() {
        if (!StepTrackingService.hasActivityRecognitionPermission(this)) {
            foregroundSensorManager.stop();
            return;
        }

        if (viewModel.isBackgroundTrackingEnabled()) {
            // Evitar doble conteo: el Foreground Service mantiene el listener continuo
            foregroundSensorManager.stop();
            StepTrackingService.start(this);
        } else {
            StepTrackingService.stop(this);
            // En primer plano sin servicio en segundo plano, usar SENSOR_DELAY_UI
            foregroundSensorManager.start(SensorManager.SENSOR_DELAY_UI);
        }
    }

    /** Comprueba si todos los permisos requeridos estan otorgados. */
    private boolean hasRequiredPermissions() {
        boolean activityOk = StepTrackingService.hasActivityRecognitionPermission(this);
        boolean notificationsOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        return activityOk && notificationsOk;
    }

    /** Muestra u oculta la tarjeta informativa de solicitud de permisos. */
    private void updatePermissionBanner() {
        cardPermisos.setVisibility(hasRequiredPermissions() ? View.GONE : View.VISIBLE);
    }

    /** Solicita los permisos faltantes mediante el launcher del sistema. */
    private void requestMissingPermissions() {
        List<String> needed = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                && ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.ACTIVITY_RECOGNITION);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!needed.isEmpty()) {
            permissionLauncher.launch(needed.toArray(new String[0]));
        }
    }

    /** Despliega un cuadro de dialogo Material 3 para editar la meta diaria de pasos. */
    private void showEditGoalDialog() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint(R.string.dialogo_meta_hint);
        input.setText(String.valueOf(currentGoal));
        int paddingPx = Math.round(20 * getResources().getDisplayMetrics().density);
        input.setPadding(paddingPx, paddingPx / 2, paddingPx, paddingPx / 2);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialogo_meta_titulo)
                .setView(input)
                .setNegativeButton(R.string.accion_cancelar, null)
                .setPositiveButton(R.string.accion_guardar, (dialog, which) -> {
                    String raw = input.getText() != null ? input.getText().toString().trim() : "";
                    try {
                        int parsed = Integer.parseInt(raw);
                        if (parsed > 0) {
                            viewModel.setDailyGoal(parsed);
                        } else {
                            Toast.makeText(this, R.string.error_meta_invalida, Toast.LENGTH_SHORT).show();
                        }
                    } catch (NumberFormatException e) {
                        Toast.makeText(this, R.string.error_meta_invalida, Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }
}

