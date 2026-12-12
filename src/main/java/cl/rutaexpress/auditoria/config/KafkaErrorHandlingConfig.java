package cl.rutaexpress.auditoria.config;

import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaErrorHandlingConfig {

    static final String SUFIJO_DLT = ".DLT";

    @Bean
    public DefaultErrorHandler kafkaErrorHandler(
            KafkaTemplate<String, Object> kafkaTemplate,
            @Value("${rutaexpress.kafka.reintentos.intervalo-ms:2000}") long intervaloMs,
            @Value("${rutaexpress.kafka.reintentos.maximo:2}") long maximoReintentos) {

        // Particion -1: Kafka elige la particion por clave; no depende de que origen y DLT tengan igual numero.
        DeadLetterPublishingRecoverer recuperador = new DeadLetterPublishingRecoverer(kafkaTemplate,
                (registro, ex) -> new TopicPartition(registro.topic() + SUFIJO_DLT, -1));

        DefaultErrorHandler handler = new DefaultErrorHandler(recuperador,
                new FixedBackOff(intervaloMs, maximoReintentos));
        handler.addNotRetryableExceptions(DataIntegrityViolationException.class, IllegalArgumentException.class);
        return handler;
    }
}
