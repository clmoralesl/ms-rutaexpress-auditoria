package cl.rutaexpress.auditoria.consumer;

import cl.rutaexpress.auditoria.dto.EventoEnvioKafkaDTO;
import cl.rutaexpress.auditoria.repository.HistorialAuditoriaRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.serializer.JsonSerializer;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.annotation.DirtiesContext;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        "spring.kafka.consumer.group-id=auditoria-timeline-test",
        "rutaexpress.kafka.reintentos.intervalo-ms=100",
        "rutaexpress.kafka.reintentos.maximo=2"
})
@EmbeddedKafka(partitions = 1, topics = {"shipments.events", "shipments.events.DLT", "audit.timeline"})
@DirtiesContext
class AuditTimelinePublicacionIntegrationTest {

    @Autowired
    private EmbeddedKafkaBroker broker;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private HistorialAuditoriaRepository repository;

    private KafkaTemplate<String, Object> productor;

    @BeforeEach
    void setUp() {
        Map<String, Object> props = new HashMap<>(KafkaTestUtils.producerProps(broker));
        JsonSerializer<Object> jsonSerializer = new JsonSerializer<>(objectMapper);
        jsonSerializer.setAddTypeInfo(false);
        productor = new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(props, new StringSerializer(), jsonSerializer));
    }

    @AfterEach
    void tearDown() {
        if (productor != null) {
            productor.destroy();
        }
    }

    @Test
    void eventoNuevoPublicaEntradaEnTimeline() throws Exception {
        try (Consumer<String, byte[]> timeline = lector(broker, "audit.timeline")) {
            EventoEnvioKafkaDTO ev = evento(1035L, "op@rutaexpress.cl");
            productor.send("shipments.events", "1035", ev).get();

            List<ConsumerRecord<String, byte[]>> entradas = registrosConClave(timeline, "1035", Duration.ofSeconds(8));
            assertEquals(1, entradas.size());
            JsonNode e = objectMapper.readTree(entradas.get(0).value());
            assertEquals(ev.eventoId().toString(), e.get("eventoId").asText());
            assertEquals("CREADO", e.get("estadoNuevo").asText());
            assertEquals("op@rutaexpress.cl", e.get("usuarioEmail").asText());
            assertEquals("2026-12-12T10:00:00", e.get("fechaEvento").asText());
            assertEquals("shipments.events", e.get("topicoOrigen").asText());
            assertTrue(e.has("offsetOrigen"));
            assertEquals(1, repository.findByEnvioIdOrderByFechaEventoAsc(1035L).size());
        }
    }

    @Test
    void eventoDuplicadoNoRepublica() throws Exception {
        try (Consumer<String, byte[]> timeline = lector(broker, "audit.timeline")) {
            EventoEnvioKafkaDTO ev = evento(1036L, "op@rutaexpress.cl");
            productor.send("shipments.events", "1036", ev).get();
            productor.send("shipments.events", "1036", ev).get();

            assertEquals(1, registrosConClave(timeline, "1036", Duration.ofSeconds(8)).size());
            assertEquals(1, repository.findByEnvioIdOrderByFechaEventoAsc(1036L).size());
        }
    }

    private Consumer<String, byte[]> lector(EmbeddedKafkaBroker broker, String topico) {
        Map<String, Object> props = KafkaTestUtils.consumerProps("lector-" + UUID.randomUUID(), "false", broker);
        Consumer<String, byte[]> c = new DefaultKafkaConsumerFactory<>(props,
                new StringDeserializer(), new ByteArrayDeserializer()).createConsumer();
        broker.consumeFromAnEmbeddedTopic(c, topico);
        return c;
    }

    /** Registros con la clave dada durante toda la ventana (sirve para afirmar presencia y ausencia). */
    private List<ConsumerRecord<String, byte[]>> registrosConClave(Consumer<String, byte[]> c, String clave, Duration ventana) {
        List<ConsumerRecord<String, byte[]>> encontrados = new ArrayList<>();
        long fin = System.currentTimeMillis() + ventana.toMillis();
        while (System.currentTimeMillis() < fin) {
            c.poll(Duration.ofMillis(200)).forEach(r -> {
                if (clave.equals(r.key())) {
                    encontrados.add(r);
                }
            });
        }
        return encontrados;
    }

    private EventoEnvioKafkaDTO evento(long envioId, String email) {
        return new EventoEnvioKafkaDTO(UUID.randomUUID(), envioId, "RE-103-" + envioId, null, "CREADO",
                email, "OPERADOR", LocalDateTime.of(2026, 12, 12, 10, 0, 0), Map.of());
    }
}
