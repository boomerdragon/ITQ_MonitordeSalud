package com.itq.monitordesalud.service;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.Observer;

import com.itq.monitordesalud.data.local.PasoEntity;
import com.itq.monitordesalud.data.repository.SaludRepository;
import com.itq.monitordesalud.notification.NotificationHelper;
import com.itq.monitordesalud.sensor.StepSensorManager;

/**
 * Servicio en primer plano (Foreground Service) dedicado al monitoreo continuo de pasos en segundo plano.
 * <p>
 * Declara el tipo de servicio {@code foregroundServiceType="health"} en Android 14+ (API 34+) para cumplir
 * con las politicas de privacidad y consumo energetico del sistema operativo.
 * </p>
 * <h3>Caracteristicas Principales:</h3>
 * <ul>
 *   <li>Mantiene activa la escucha de sensores a nivel {@link SensorManager#SENSOR_DELAY_NORMAL} cuando la pantalla esta apagada o la app minimizada.</li>
 *   <li>Muestra una notificacion permanente e ininterrumpible con el conteo de pasos y distancia en tiempo real.</li>
 *   <li>Implementa una cuota de refresco (throttling) de 2 segundos para no saturar el sistema con actualizaciones de notificacion.</li>
 *   <li>Permite la detencion directa desde el boton "Detener" en la notificacion enviando el intent {@link #ACTION_STOP_TRACKING}.</li>
 * </ul>
 *
 * @author ITQ - Monitor de Salud
 */
public class StepTrackingService extends Service {

    /** Accion del Intent para iniciar el servicio de monitoreo. */
    public static final String ACTION_START_TRACKING = "com.itq.monitordesalud.action.START_TRACKING";

    /** Accion del Intent para detener el servicio desde la notificacion o interfaz. */
    public static final String ACTION_STOP_TRACKING = "com.itq.monitordesalud.action.STOP_TRACKING";

    /** Tiempo minimo en milisegundos entre actualizaciones de la notificacion (2 segundos). */
    private static final long NOTIFICATION_THROTTLE_MS = 2000L;

    private SaludRepository repository;
    private StepSensorManager stepSensorManager;
    private NotificationManager notificationManager;
    private long lastNotificationUpdateMs = 0L;
    private boolean foregroundStarted = false;

    /**
     * Observador de LiveData que actualiza la notificacion persistente respetando el intervalo de throttle.
     */
    private final Observer<PasoEntity> todayObserver = paso -> {
        if (paso == null || !foregroundStarted) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastNotificationUpdateMs >= NOTIFICATION_THROTTLE_MS) {
            lastNotificationUpdateMs = now;
            updateNotification(paso.getPasosAcumulados(), paso.getDistanciaKm());
        }
    };

    /**
     * Metodo estatico de conveniencia para iniciar el servicio en primer plano de forma segura.
     *
     * @param context Contexto de Android.
     */
    public static void start(@NonNull Context context) {
        Intent intent = new Intent(context, StepTrackingService.class);
        intent.setAction(ACTION_START_TRACKING);
        ContextCompat.startForegroundService(context, intent);
    }

    /**
     * Metodo estatico de conveniencia para detener el servicio de monitoreo.
     *
     * @param context Contexto de Android.
     */
    public static void stop(@NonNull Context context) {
        Intent intent = new Intent(context, StepTrackingService.class);
        context.stopService(intent);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        repository = SaludRepository.getInstance(this);
        stepSensorManager = new StepSensorManager(this);
        notificationManager = getSystemService(NotificationManager.class);
    }

    @Override
    public int onStartCommand(@Nullable Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP_TRACKING.equals(intent.getAction())) {
            repository.setBackgroundTrackingEnabled(false);
            stopForegroundAndSelf();
            return START_NOT_STICKY;
        }

        if (!hasActivityRecognitionPermission(this)) {
            stopForegroundAndSelf();
            return START_NOT_STICKY;
        }

        if (!foregroundStarted) {
            PasoEntity current = repository.getTodayPaso().getValue();
            int steps = current != null ? current.getPasosAcumulados() : 0;
            double distanceKm = current != null ? current.getDistanciaKm() : 0.0;
            Notification notification = NotificationHelper.buildTrackingNotification(this, steps, distanceKm);

            int fgsType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
                    ? ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
                    : 0;
            ServiceCompat.startForeground(this, NotificationHelper.TRACKING_NOTIFICATION_ID, notification, fgsType);
            foregroundStarted = true;
            lastNotificationUpdateMs = System.currentTimeMillis();

            repository.setServiceRunning(true);
            repository.getTodayPaso().observeForever(todayObserver);
        }

        stepSensorManager.start(SensorManager.SENSOR_DELAY_NORMAL);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (stepSensorManager != null) {
            stepSensorManager.stop();
        }
        if (repository != null) {
            repository.getTodayPaso().removeObserver(todayObserver);
            repository.setServiceRunning(false);
            repository.flushPendingStepsAsync();
        }
        foregroundStarted = false;
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        // Servicio no enlazado (Started Service), se retorna null
        return null;
    }

    /**
     * Actualiza el contenido de la notificacion activa en la barra de estado.
     */
    private void updateNotification(int stepsToday, double distanceKm) {
        if (notificationManager == null) {
            return;
        }
        Notification notification = NotificationHelper.buildTrackingNotification(this, stepsToday, distanceKm);
        notificationManager.notify(NotificationHelper.TRACKING_NOTIFICATION_ID, notification);
    }

    /**
     * Detiene el estado de primer plano y destruye la instancia del servicio.
     */
    private void stopForegroundAndSelf() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
        foregroundStarted = false;
        stopSelf();
    }

    /**
     * Comprueba si la aplicacion tiene concedido el permiso de reconocimiento de actividad fisica.
     *
     * @param context Contexto de Android.
     * @return {@code true} si el permiso esta otorgado o si la version del SO es anterior a Android 10.
     */
    public static boolean hasActivityRecognitionPermission(@NonNull Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }
}

