package cl.duoc.pedidos360.report.streaming;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import cl.duoc.pedidos360.report.service.SalesStreamService;

/**
 * Consumidor del tópico {@code pedidos360.orders.events}, grupo {@code report-sales-analytics}.
 * Solo infraestructura: recibe el registro, valida el payload, delega en {@link SalesStreamService} y deja el
 * resultado en el log. Los errores los maneja el DefaultErrorHandler (reintentos y DLT).
 * Con concurrency=3 cada hilo atiende una de las 3 particiones del tópico.
 */
@Component
@ConditionalOnProperty(name = "pedidos360.kafka.enabled", havingValue = "true", matchIfMissing = true)
public class SalesStreamListener {

    private static final Logger log = LoggerFactory.getLogger(SalesStreamListener.class);

    private final StreamEventValidator validator;
    private final SalesStreamService sales;

    public SalesStreamListener(StreamEventValidator validator, SalesStreamService sales) {
        this.validator = validator;
        this.sales = sales;
    }

    @KafkaListener(id = "report-sales-analytics",
            topics = "${pedidos360.kafka.topics.orders-events}",
            groupId = "${pedidos360.kafka.groups.sales-analytics}",
            concurrency = "${pedidos360.kafka.groups.concurrency}",
            properties = "spring.json.value.default.type=cl.duoc.pedidos360.report.streaming.OrderStreamEvent")
    public void onEvent(ConsumerRecord<String, OrderStreamEvent> record) {
        OrderStreamEvent event = validator.validate(record);
        boolean applied = sales.apply(event);
        log.info("[{}] {} pedido #{} ({}) {}", StreamEventValidator.position(record), event.type(),
                event.order().id(), event.order().status(), applied ? "sumado a la ventana" : "duplicado, se omite");
    }
}
