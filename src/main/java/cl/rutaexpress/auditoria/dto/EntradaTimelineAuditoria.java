package cl.rutaexpress.auditoria.dto;

import cl.rutaexpress.auditoria.entity.HistorialAuditoria;
import com.fasterxml.jackson.annotation.JsonFormat;
import org.apache.kafka.clients.consumer.ConsumerRecord;

import java.time.LocalDateTime;

public record EntradaTimelineAuditoria(
        Long envioId,
        String codigoSeguimiento,
        String eventoId,
        String estadoAnterior,
        String estadoNuevo,
        String usuarioEmail,
        String usuarioRol,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime fechaEvento,
        String topicoOrigen,
        int particionOrigen,
        long offsetOrigen
) {
    public static EntradaTimelineAuditoria desde(HistorialAuditoria h, ConsumerRecord<?, ?> origen) {
        return new EntradaTimelineAuditoria(h.getEnvioId(), h.getCodigoSeguimiento(), h.getEventoId(),
                h.getEstadoAnterior(), h.getEstadoNuevo(), h.getUsuarioEmail(), h.getUsuarioRol(),
                h.getFechaEvento(), origen.topic(), origen.partition(), origen.offset());
    }
}
