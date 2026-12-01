package com.itq.monitordesalud.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.itq.monitordesalud.R;
import com.itq.monitordesalud.data.local.PasoEntity;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Adaptador de {@link RecyclerView} encargado de renderizar el historial de pasos diarios.
 * <p>
 * Mapea instancias de {@link PasoEntity} a las vistas definidas en {@code res/layout/item_paso_dia.xml}.
 * </p>
 * <h3>Caracteristicas UI:</h3>
 * <ul>
 *   <li>Formatea las fechas de forma amigable ("Hoy", "Ayer" o patron en espanol mexico "lun., 30 mar.").</li>
 *   <li>Estiliza chips de Material 3 dinamicamente segun la meta alcanzada.</li>
 *   <li>Aplica formato numerico localizado con separadores de miles.</li>
 * </ul>
 *
 * @author ITQ - Monitor de Salud
 */
public class HistorialAdapter extends RecyclerView.Adapter<HistorialAdapter.ViewHolder> {

    /** Formateador de fechas localizado para espanol de Mexico (es-MX). */
    private static final DateTimeFormatter DISPLAY_FORMATTER =
            DateTimeFormatter.ofPattern("EEE, d MMM", Locale.forLanguageTag("es-MX"));

    private final List<PasoEntity> items = new ArrayList<>();
    private final NumberFormat integerFormat = NumberFormat.getIntegerInstance(Locale.getDefault());

    /**
     * Reemplaza la lista actual de elementos y notifica al RecyclerView para redibujar el contenido.
     *
     * @param newItems Nueva lista de registros diarios.
     */
    public void submitList(@NonNull List<PasoEntity> newItems) {
        items.clear();
        items.addAll(newItems);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_paso_dia, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        PasoEntity item = items.get(position);
        Context context = holder.itemView.getContext();

        holder.tvFecha.setText(formatFecha(context, item.getFechaId()));
        holder.tvPasos.setText(context.getString(
                R.string.formato_pasos_cantidad,
                integerFormat.format(item.getPasosAcumulados())
        ));
        holder.tvMetricas.setText(context.getString(
                R.string.formato_metricas_dia,
                item.getDistanciaKm(),
                item.getCaloriasKcal()
        ));

        if (item.isMetaAlcanzada()) {
            holder.chipEstado.setText(R.string.estado_meta_alcanzada);
            holder.chipEstado.setChipBackgroundColorResource(R.color.salud_goal_reached_bg);
            holder.chipEstado.setTextColor(ContextCompat.getColor(context, R.color.salud_goal_reached));
        } else {
            holder.chipEstado.setText(R.string.estado_en_progreso);
            holder.chipEstado.setChipBackgroundColorResource(R.color.salud_primary_light);
            holder.chipEstado.setTextColor(ContextCompat.getColor(context, R.color.salud_primary));
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    /**
     * Transforma una cadena de fecha YYYY-MM-DD en un texto amigable para el usuario.
     */
    @NonNull
    private String formatFecha(@NonNull Context context, @NonNull String fechaId) {
        try {
            LocalDate date = LocalDate.parse(fechaId);
            LocalDate today = LocalDate.now();
            if (date.equals(today)) {
                return context.getString(R.string.hoy);
            } else if (date.equals(today.minusDays(1))) {
                return context.getString(R.string.ayer);
            }
            return date.format(DISPLAY_FORMATTER);
        } catch (DateTimeParseException e) {
            return fechaId;
        }
    }

    /**
     * ViewHolder que mantiene referencias directas a las vistas de cada elemento de la lista.
     */
    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvFecha;
        final TextView tvPasos;
        final TextView tvMetricas;
        final Chip chipEstado;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvFecha = itemView.findViewById(R.id.tv_item_fecha);
            tvPasos = itemView.findViewById(R.id.tv_item_pasos);
            tvMetricas = itemView.findViewById(R.id.tv_item_metricas);
            chipEstado = itemView.findViewById(R.id.chip_item_estado);
        }
    }
}

