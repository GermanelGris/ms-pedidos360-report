package cl.duoc.pedidos360.report.streaming;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.stereotype.Component;

import cl.duoc.pedidos360.report.config.KafkaStreamingProperties;

/**
 * Registra en el log los eventos que este microservicio envió a las DLT (origen, motivo y payload) para revisarlos.
 * Las DLT son compartidas por todos los consumidores del tópico: solo se registran los que fallaron en un grupo
 * propio (header {@code kafka_dlt-original-consumer-group}).
 */
@Component
@ConditionalOnProperty(name = "pedidos360.kafka.enabled", havingValue = "true", matchIfMissing = true)
public class DeadLetterTopicListener {

    private static final Logger log = LoggerFactory.getLogger(DeadLetterTopicListener.class);
    private static final int MAX_PAYLOAD = 2000;

    private final Set<String> ownGroups;

    public DeadLetterTopicListener(KafkaStreamingProperties properties) {
        this.ownGroups = Set.of(properties.groups().salesAnalytics(), properties.groups().stockMonitor());
    }

    @KafkaListener(id = "report-dlt-monitor",
            topics = {"${pedidos360.kafka.topics.orders-events}${pedidos360.kafka.dead-letter.suffix}",
                    "${pedidos360.kafka.topics.catalog-stock}${pedidos360.kafka.dead-letter.suffix}"},
            groupId = "${pedidos360.kafka.groups.dead-letter-monitor}",
            properties = "value.deserializer=org.apache.kafka.common.serialization.StringDeserializer")
    public void onDeadLetter(ConsumerRecord<String, String> record) {
        String group = header(record, KafkaHeaders.DLT_ORIGINAL_CONSUMER_GROUP);
        if (group != null && !ownGroups.contains(group)) {
            return;
        }
        String payload = record.value() == null ? "(sin cuerpo)" : record.value();
        if (payload.length() > MAX_PAYLOAD) {
            payload = payload.substring(0, MAX_PAYLOAD) + "...";
        }
        log.error("DLT {}: origen={}-{}@{} grupo={} key={} motivo={}: {} payload={}",
                StreamEventValidator.position(record),
                header(record, KafkaHeaders.DLT_ORIGINAL_TOPIC),
                headerInt(record, KafkaHeaders.DLT_ORIGINAL_PARTITION),
                headerLong(record, KafkaHeaders.DLT_ORIGINAL_OFFSET),
                group, record.key(),
                header(record, KafkaHeaders.DLT_EXCEPTION_FQCN),
                header(record, KafkaHeaders.DLT_EXCEPTION_MESSAGE),
                payload);
    }

    static String header(ConsumerRecord<?, ?> record, String name) {
        Header header = record.headers().lastHeader(name);
        return header == null || header.value() == null ? null : new String(header.value(), StandardCharsets.UTF_8);
    }

    /** La partición y el offset de origen se guardan como enteros binarios (4 y 8 bytes). */
    static Integer headerInt(ConsumerRecord<?, ?> record, String name) {
        Header header = record.headers().lastHeader(name);
        return header == null || header.value() == null || header.value().length != 4 ? null
                : ByteBuffer.wrap(header.value()).getInt();
    }

    static Long headerLong(ConsumerRecord<?, ?> record, String name) {
        Header header = record.headers().lastHeader(name);
        return header == null || header.value() == null || header.value().length != 8 ? null
                : ByteBuffer.wrap(header.value()).getLong();
    }
}
