package com.itq.monitordesalud.notification;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.itq.monitordesalud.MainActivity;
import com.itq.monitordesalud.R;
import com.itq.monitordesalud.service.StepTrackingService;

import java.text.NumberFormat;
import java.util.Locale;

/**
 * Clase de utilidad encargada de la creacion y configuracion de canales y notificaciones del sistema.
 * <p>
 * Abstrae las diferencias entre versiones de Android (compatibilidad con Android 8.0 Oreo NotificationChannels
 * y permisos en tiempo de ejecucion {@code POST_NOTIFICATIONS} en Android 13+).
 * </p>
 *
 * @author ITQ - Monitor de Salud
 */
public final class NotificationHelper {

    /** Identificador del canal para el servicio continuo en primer plano. */
    public static final String CHANNEL_TRACKING = "step_tracking_channel";

    /** Identificador del canal para alertas de metas alcanzadas. */
    public static final String CHANNEL_GOALS = "goal_reached_channel";

    /** ID unico para la notificacion del servicio persistente. */
    public static final int TRACKING_NOTIFICATION_ID = 1001;

    /** ID unico para la notificacion de felicitacion por meta. */
    public static final int GOAL_NOTIFICATION_ID = 1002;

    private NotificationHelper() {
        // Constructor privado para evitar instanciacion de clase de utilidad
    }

    /**
     * Asegura la creacion de los canales de notificacion requeridos en Android 8.0+ (API 26+).
     *
     * @param context Contexto de la aplicacion.
     */
    public static void ensureChannels(@NonNull Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }

        NotificationChannel trackingChannel = new NotificationChannel(
                CHANNEL_TRACKING,
                context.getString(R.string.canal_tracking_nombre),
                NotificationManager.IMPORTANCE_LOW
        );
        trackingChannel.setDescription(context.getString(R.string.canal_tracking_desc));
        trackingChannel.setShowBadge(false);
        manager.createNotificationChannel(trackingChannel);

        NotificationChannel goalsChannel = new NotificationChannel(
                CHANNEL_GOALS,
                context.getString(R.string.canal_metas_nombre),
                NotificationManager.IMPORTANCE_DEFAULT
        );
        goalsChannel.setDescription(context.getString(R.string.canal_metas_desc));
        manager.createNotificationChannel(goalsChannel);
    }

    /**
     * Construye la objeto {@link Notification} persistente utilizada por {@link StepTrackingService}.
     *
     * @param context Contexto de Android.
     * @param stepsToday Pasos acumulados hoy.
     * @param distanceKm Distancia calculada en kilometros.
     * @return Instancia de {@link Notification} lista para mostrarse.
     */
    @NonNull
    public static Notification buildTrackingNotification(@NonNull Context context,
                                                         int stepsToday,
                                                         double distanceKm) {
        ensureChannels(context);

        Intent openAppIntent = new Intent(context, MainActivity.class);
        openAppIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPendingIntent = PendingIntent.getActivity(
                context,
                0,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Intent stopIntent = new Intent(context, StepTrackingService.class);
        stopIntent.setAction(StepTrackingService.ACTION_STOP_TRACKING);
        PendingIntent stopPendingIntent = PendingIntent.getService(
                context,
                1,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        String formattedSteps = NumberFormat.getIntegerInstance(Locale.getDefault()).format(stepsToday);
        String contentText = context.getString(R.string.notif_tracking_texto, formattedSteps, distanceKm);

        return new NotificationCompat.Builder(context, CHANNEL_TRACKING)
                .setSmallIcon(R.drawable.ic_steps)
                .setContentTitle(context.getString(R.string.notif_tracking_titulo))
                .setContentText(contentText)
                .setContentIntent(openPendingIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .addAction(0, context.getString(R.string.notif_tracking_detener), stopPendingIntent)
                .build();
    }

    /**
     * Emite una notificacion de felicitacion cuando el usuario alcanza la meta diaria configurada.
     * Valida los permisos de notificacion requeridos en Android 13+ (API 33).
     *
     * @param context Contexto de la aplicacion.
     * @param stepsToday Total de pasos alcanzados.
     * @param dailyGoal Meta diaria objetivo.
     */
    public static void showGoalReachedNotification(@NonNull Context context,
                                                   int stepsToday,
                                                   int dailyGoal) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        ensureChannels(context);

        Intent openAppIntent = new Intent(context, MainActivity.class);
        openAppIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPendingIntent = PendingIntent.getActivity(
                context,
                2,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NumberFormat nf = NumberFormat.getIntegerInstance(Locale.getDefault());
        String body = context.getString(
                R.string.notif_meta_texto,
                nf.format(stepsToday),
                nf.format(dailyGoal)
        );

        Notification notification = new NotificationCompat.Builder(context, CHANNEL_GOALS)
                .setSmallIcon(R.drawable.ic_trophy)
                .setContentTitle(context.getString(R.string.notif_meta_titulo))
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(openPendingIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build();

        NotificationManagerCompat.from(context).notify(GOAL_NOTIFICATION_ID, notification);
    }
}

