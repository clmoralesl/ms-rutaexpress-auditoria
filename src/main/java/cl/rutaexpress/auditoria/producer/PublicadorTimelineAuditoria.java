package cl.rutaexpress.auditoria.producer;

import cl.rutaexpress.auditoria.dto.EntradaTimelineAuditoria;
import cl.rutaexpress.auditoria.entity.HistorialAuditoria;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class PublicadorTimelineAuditoria {

    static final String METRICA_FALLOS = "auditoria.timeline.publicacion.fallida";
    private static final Logger log = LoggerFactory.getLogger(PublicadorTimelineAuditoria.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final MeterRegistry meterRegistry;
    private final String topico;

    public PublicadorTimelineAuditoria(KafkaTemplate<String, Object> kafkaTemplate, MeterRegistry meterRegistry,
                                       @Value("${kafka.topic.audit-timeline:audit.timeline}") String topico) {
        this.kafkaTemplate = kafkaTemplate;
        this.meterRegistry = meterRegistry;
        this.topico = topico;
    }

    /** Publica la entrada compacta. Nunca lanza: el evento ya esta persistido en HISTORIAL_AUDITORIA (D7). */
    public void publicar(HistorialAuditoria historial, ConsumerRecord<?, ?> origen) {
        EntradaTimelineAuditoria entrada = EntradaTimelineAuditoria.desde(historial, origen);
        try {
            kafkaTemplate.send(topico, String.valueOf(entrada.envioId()), entrada)
                    .whenComplete((resultado, ex) -> {
                        if (ex != null) {
                            registrarFallo(entrada, ex);
                        }
                    });
        } catch (RuntimeException ex) {
            registrarFallo(entrada, ex);
        }
    }

    private void registrarFallo(EntradaTimelineAuditoria entrada, Throwable ex) {
        meterRegistry.counter(METRICA_FALLOS).increment();
        log.error("No se pudo publicar en audit.timeline; el evento ya esta persistido [eventoId={}, envioId={}]: {}",
                entrada.eventoId(), entrada.envioId(), ex.getMessage());
    }
}
