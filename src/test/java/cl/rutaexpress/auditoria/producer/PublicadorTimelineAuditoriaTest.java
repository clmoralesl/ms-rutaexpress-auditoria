package cl.rutaexpress.auditoria.producer;

import cl.rutaexpress.auditoria.dto.EntradaTimelineAuditoria;
import cl.rutaexpress.auditoria.entity.HistorialAuditoria;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PublicadorTimelineAuditoriaTest {

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, Object> template = mock(KafkaTemplate.class);
    private final SimpleMeterRegistry metricas = new SimpleMeterRegistry();
    private final PublicadorTimelineAuditoria publicador =
            new PublicadorTimelineAuditoria(template, metricas, "audit.timeline");

    private HistorialAuditoria historial() {
        return new HistorialAuditoria(UUID.randomUUID().toString(), 1037L, "RE-103-1037", null, "CREADO",
                "op@rutaexpress.cl", "OPERADOR", LocalDateTime.of(2026, 12, 12, 10, 0), null);
    }

    private final ConsumerRecord<String, Object> origen = new ConsumerRecord<>("shipments.events", 0, 42L, "1037", null);

    @Test
    void fallaSincronaNoSePropagaYSeCuenta() {
        when(template.send(anyString(), anyString(), any())).thenThrow(new KafkaException("broker caido simulado"));

        assertDoesNotThrow(() -> publicador.publicar(historial(), origen));
        assertEquals(1.0, metricas.counter(PublicadorTimelineAuditoria.METRICA_FALLOS).count());
    }

    @Test
    void fallaAsincronaSeCuenta() {
        when(template.send(anyString(), anyString(), any()))
                .thenReturn(CompletableFuture.failedFuture(new KafkaException("timeout simulado")));

        assertDoesNotThrow(() -> publicador.publicar(historial(), origen));
        assertEquals(1.0, metricas.counter(PublicadorTimelineAuditoria.METRICA_FALLOS).count());
        verify(template).send(eq("audit.timeline"), eq("1037"), any(EntradaTimelineAuditoria.class));
    }
}
