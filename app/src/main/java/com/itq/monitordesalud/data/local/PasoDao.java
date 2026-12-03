package com.itq.monitordesalud.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

/**
 * Data Access Object (DAO) para la entidad {@link PasoEntity}.
 * <p>
 * En la arquitectura de Android con Room, la interfaz DAO define los metodos de acceso
 * y manipulacion de datos en SQLite mediante sentencias SQL tipadas. Room genera en tiempo
 * de compilacion la implementacion concreta ({@code PasoDao_Impl}).
 * </p>
 *
 * @author ITQ - Monitor de Salud
 */
@Dao
public interface PasoDao {

    /**
     * Consulta los ultimos 7 registros diarios ordenados descendentemente por fecha.
     * Retorna un {@link LiveData} que emite automaticamente una nueva lista cuando los datos cambian.
     *
     * @return {@link LiveData} con la lista de los ultimos 7 dias registrados.
     */
    @Query("SELECT * FROM registro_pasos ORDER BY fechaId DESC LIMIT 7")
    LiveData<List<PasoEntity>> getUltimosSieteDias();

    /**
     * Observa el registro correspondiente a la fecha de hoy de forma reactiva.
     *
     * @param fechaHoy Identificador de fecha en formato YYYY-MM-DD.
     * @return {@link LiveData} con la entidad de la fecha especificada o null si no existe.
     */
    @Query("SELECT * FROM registro_pasos WHERE fechaId = :fechaHoy LIMIT 1")
    LiveData<PasoEntity> observeRegistroHoy(String fechaHoy);

    /**
     * Obtiene el registro de hoy de forma sincrona en un hilo secundario (Worker Thread).
     *
     * @param fechaHoy Identificador de fecha en formato YYYY-MM-DD.
     * @return Instancia de {@link PasoEntity} o {@code null} si no existe registro previo.
     */
    @Query("SELECT * FROM registro_pasos WHERE fechaId = :fechaHoy LIMIT 1")
    PasoEntity getRegistroHoySync(String fechaHoy);

    /**
     * Inserta un nuevo registro o actualiza uno existente si la clave primaria ({@code fechaId}) colisiona.
     *
     * @param paso Instancia de {@link PasoEntity} a guardar o actualizar.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertOrUpdate(PasoEntity paso);

    /**
     * Elimina todos los registros de pasos almacenados localmente.
     */
    @Query("DELETE FROM registro_pasos")
    void deleteAll();
}

