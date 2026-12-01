package com.itq.monitordesalud.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

/**
 * Entidad de Room que representa la tabla SQL {@code registro_pasos}.
 * <p>
 * En la arquitectura MVVM de Android, esta clase actua como el modelo de datos persistente.
 * Almacena la telemetria diaria de pasos de un usuario identificada de forma unica por la fecha
 * en formato ISO {@code YYYY-MM-DD}.
 * </p>
 *
 * @author ITQ - Monitor de Salud
 */
@Entity(tableName = "registro_pasos")
public class PasoEntity {

    /** Clave primaria en la base de datos (Ej. "2026-03-30"). */
    @PrimaryKey
    @NonNull
    private String fechaId;

    /** Cantidad total de pasos acumulados durante el dia. */
    private int pasosAcumulados;

    /** Distancia estimada en kilometros (calculada como pasos * 0.75m / 1000). */
    private double distanciaKm;

    /** Calorias estimadas quemadas en kilocalorias (calculadas como pasos * 0.04 kcal). */
    private double caloriasKcal;

    /** Indica si el usuario alcanzo la meta diaria establecida para este dia. */
    private boolean metaAlcanzada;

    /** Estampa de tiempo Unix (milisegundos) de la ultima actualizacion en BD. */
    private long lastUpdatedAt;

    /**
     * Constructor principal utilizado por la libreria Room para reconstruir objetos desde la base de datos.
     *
     * @param fechaId Clave primaria en formato YYYY-MM-DD.
     * @param pasosAcumulados Total de pasos registrados.
     * @param distanciaKm Distancia estimada en kilometros.
     * @param caloriasKcal Calorias estimadas quemadas.
     * @param metaAlcanzada Estado de cumplimiento de la meta.
     * @param lastUpdatedAt Marca de tiempo de ultima modificacion.
     */
    public PasoEntity(@NonNull String fechaId,
                      int pasosAcumulados,
                      double distanciaKm,
                      double caloriasKcal,
                      boolean metaAlcanzada,
                      long lastUpdatedAt) {
        this.fechaId = fechaId;
        this.pasosAcumulados = pasosAcumulados;
        this.distanciaKm = distanciaKm;
        this.caloriasKcal = caloriasKcal;
        this.metaAlcanzada = metaAlcanzada;
        this.lastUpdatedAt = lastUpdatedAt;
    }

    /**
     * Constructor secundario de conveniencia para inicializar un registro limpio para un nuevo dia.
     * Se marca con {@link Ignore} para que Room no intente utilizarlo al mapear consultas SQL.
     *
     * @param fechaId Clave primaria para el nuevo dia (YYYY-MM-DD).
     */
    @Ignore
    public PasoEntity(@NonNull String fechaId) {
        this(fechaId, 0, 0.0, 0.0, false, System.currentTimeMillis());
    }

    @NonNull
    public String getFechaId() {
        return fechaId;
    }

    public void setFechaId(@NonNull String fechaId) {
        this.fechaId = fechaId;
    }

    public int getPasosAcumulados() {
        return pasosAcumulados;
    }

    public void setPasosAcumulados(int pasosAcumulados) {
        this.pasosAcumulados = pasosAcumulados;
    }

    public double getDistanciaKm() {
        return distanciaKm;
    }

    public void setDistanciaKm(double distanciaKm) {
        this.distanciaKm = distanciaKm;
    }

    public double getCaloriasKcal() {
        return caloriasKcal;
    }

    public void setCaloriasKcal(double caloriasKcal) {
        this.caloriasKcal = caloriasKcal;
    }

    public boolean isMetaAlcanzada() {
        return metaAlcanzada;
    }

    public void setMetaAlcanzada(boolean metaAlcanzada) {
        this.metaAlcanzada = metaAlcanzada;
    }

    public long getLastUpdatedAt() {
        return lastUpdatedAt;
    }

    public void setLastUpdatedAt(long lastUpdatedAt) {
        this.lastUpdatedAt = lastUpdatedAt;
    }

    /**
     * Crea una copia inmutable del objeto en memoria para evitar modificar referencias compartidas.
     *
     * @return Una nueva instancia de {@link PasoEntity} con los mismos valores.
     */
    @NonNull
    public PasoEntity copy() {
        return new PasoEntity(
                fechaId,
                pasosAcumulados,
                distanciaKm,
                caloriasKcal,
                metaAlcanzada,
                lastUpdatedAt
        );
    }
}

