package com.itq.monitordesalud.data.local;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

/**
 * Base de datos principal de la aplicacion implementada con la libreria Room ORM.
 * <p>
 * Implementa el patron <b>Singleton</b> con garantias de subscripcion mediante {@code volatile}
 * y bloqueo sincronizado para asegurar que solo exista una instancia activa de la base de datos
 * SQLite en toda la aplicacion.
 * </p>
 *
 * @author ITQ - Monitor de Salud
 */
@Database(entities = {PasoEntity.class}, version = 1, exportSchema = false)
public abstract class AppDatabase extends RoomDatabase {

    /** Instancia unica de la base de datos (Patron Singleton). */
    private static volatile AppDatabase instance;

    /**
     * Proporciona acceso al DAO de pasos.
     *
     * @return Instancia del DAO {@link PasoDao}.
     */
    public abstract PasoDao pasoDao();

    /**
     * Retorna la instancia Singleton de {@link AppDatabase}.
     *
     * @param context Contexto de la aplicacion (se convierte internamente a {@code getApplicationContext()}).
     * @return Instancia unica de la base de datos {@code salud_database}.
     */
    @NonNull
    public static AppDatabase getInstance(@NonNull Context context) {
        if (instance == null) {
            synchronized (AppDatabase.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                            context.getApplicationContext(),
                            AppDatabase.class,
                            "salud_database"
                    ).build();
                }
            }
        }
        return instance;
    }
}

