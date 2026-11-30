package cl.duoc.pedidos360.report.config;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.config.TopicConfig;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.Serializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.converter.ConversionException;
import org.springframework.kafka.support.serializer.DelegatingByTypeSerializer;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.kafka.support.serializer.JacksonJsonSerializer;
import org.springframework.util.backoff.ExponentialBackOff;

import cl.duoc.pedidos360.report.streaming.InvalidStreamEventException;
import cl.duoc.pedidos360.report.streaming.StreamEventValidator;

/**
 * Manejo de errores de los consumidores Kafka (lo aplica Spring Boot a todos los @KafkaListener).
 *
 * <pre>
 * Error                                         Acción
 * JSON ilegible (ErrorHandlingDeserializer)     sin reintentos -> DLT (se publican los bytes originales)
 * Payload inválido (InvalidStreamEventException) sin reintentos -> DLT
 * Cualquier otro (base de datos caída, bloqueo
 * optimista entre hilos, etc.)                  reintentos con espera exponencial 1 s, 2 s, 4 s... -> DLT
 * </pre>
 *
 * La DLT es {@code <tópico>.DLT}, misma partición. El recoverer agrega headers con el tópico, partición y offset de
 * origen, el consumer group y la excepción; {@code DeadLetterTopicListener} los registra en el log. El offset del
 * registro fallido se confirma después de enviarlo a la DLT: un mensaje malo no detiene la partición.
 */
@Configuration
@ConditionalOnProperty(name = "pedidos360.kafka.enabled", havingValue = "true", matchIfMissing = true)
public class KafkaConsumerConfig {

    private static final Logger log = LoggerFactory.getLogger(KafkaConsumerConfig.class);

    private final KafkaStreamingProperties properties;

    public KafkaConsumerConfig(KafkaStreamingProperties properties) {
        this.properties = properties;
    }

    /**
     * Productor exclusivo de la DLT: los bytes de un registro que no se pudo deserializar se reenvían tal cual; los
     * objetos ya deserializados (fallaron en la lógica) se vuelven a escribir como JSON.
     */
    @Bean
    KafkaTemplate<Object, Object> deadLetterTemplate(@Value("${spring.kafka.bootstrap-servers}") String bootstrap,
                                                     @Value("${spring.application.name}") String application) {
        Map<String, Object> config = new HashMap<>();
        config.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap);
        config.put(ProducerConfig.CLIENT_ID_CONFIG, application + "-dlt");
        config.put(ProducerConfig.ACKS_CONFIG, "all");
        config.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
        config.put(ProducerConfig.MAX_BLOCK_MS_CONFIG, 5000);
        Map<Class<?>, Serializer<?>> byType = new LinkedHashMap<>();
        byType.put(byte[].class, new ByteArraySerializer());
        JacksonJsonSerializer<Object> json = new JacksonJsonSerializer<>();
        json.setAddTypeInfo(false);
        byType.put(Object.class, json);
        DefaultKafkaProducerFactory<Object, Object> factory = new DefaultKafkaProducerFactory<>(config,
                () -> castKey(new StringSerializer()), () -> new DelegatingByTypeSerializer(byType, true));
        return new KafkaTemplate<>(factory);
    }

    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<Object, Object> deadLetterTemplate) {
        String suffix = properties.deadLetter().suffix();
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(deadLetterTemplate,
                (record, ex) -> new TopicPartition(record.topic() + suffix, record.partition()));

        KafkaStreamingProperties.Retry retry = properties.retry();
        ExponentialBackOff backOff = new ExponentialBackOff();
        backOff.setMaxAttempts(retry.maxRetries());     // reintentos después del primer intento
        backOff.setInitialInterval(retry.initialIntervalMs());
        backOff.setMultiplier(retry.multiplier());
        backOff.setMaxInterval(retry.maxIntervalMs());

        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, backOff);
        // Nunca van a funcionar: se envían a la DLT sin gastar reintentos
        handler.addNotRetryableExceptions(InvalidStreamEventException.class, DeserializationException.class,
                ConversionException.class, IllegalArgumentException.class);
        handler.setRetryListeners((record, ex, attempt) -> log.warn("[{}] Intento {}/{} fallido: {}",
                StreamEventValidator.position(record), attempt, retry.maxRetries() + 1, rootMessage(ex)));
        handler.setCommitRecovered(true);
        return handler;
    }

    // ---- DLT de cada tópico que consume este microservicio (los tópicos principales los declara su productor) ----

    @Bean
    NewTopic ordersEventsDeadLetterTopic() {
        return deadLetterTopic(properties.topics().ordersEvents());
    }

    @Bean
    NewTopic catalogStockDeadLetterTopic() {
        return deadLetterTopic(properties.topics().catalogStock());
    }

    private NewTopic deadLetterTopic(String topic) {
        KafkaStreamingProperties.DeadLetter dlt = properties.deadLetter();
        return TopicBuilder.name(topic + dlt.suffix())
                .partitions(dlt.partitions())
                .replicas(dlt.replicas())
                .config(TopicConfig.CLEANUP_POLICY_CONFIG, TopicConfig.CLEANUP_POLICY_DELETE)
                .config(TopicConfig.RETENTION_MS_CONFIG, String.valueOf(dlt.retentionMs()))
                .build();
    }

    @SuppressWarnings("unchecked")
    private static Serializer<Object> castKey(Serializer<?> serializer) {
        return (Serializer<Object>) serializer;
    }

    private static String rootMessage(Throwable ex) {
        Throwable cause = ex;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        return cause.getClass().getSimpleName() + ": " + cause.getMessage();
    }
}
