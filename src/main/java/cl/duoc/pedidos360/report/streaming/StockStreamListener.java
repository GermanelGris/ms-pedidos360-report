package cl.duoc.pedidos360.report.streaming;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import cl.duoc.pedidos360.report.service.StockMonitorService;
import cl.duoc.pedidos360.report.service.StockMonitorService.Outcome;

/**
 * Consumidor del tópico compactado {@code pedidos360.catalog.stock}, grupo {@code report-stock-monitor}.
 * ms-pedidos360-audit lee el mismo tópico con su propio grupo: cada servicio recibe todos los eventos.
 */
@Component
@ConditionalOnProperty(name = "pedidos360.kafka.enabled", havingValue = "true", matchIfMissing = true)
public class StockStreamListener {

    private static final Logger log = LoggerFactory.getLogger(StockStreamListener.class);

    private final StreamEventValidator validator;
    private final StockMonitorService stock;

    public StockStreamListener(StreamEventValidator validator, StockMonitorService stock) {
        this.validator = validator;
        this.stock = stock;
    }

    @KafkaListener(id = "report-stock-monitor",
            topics = "${pedidos360.kafka.topics.catalog-stock}",
            groupId = "${pedidos360.kafka.groups.stock-monitor}",
            concurrency = "${pedidos360.kafka.groups.concurrency}",
            properties = "spring.json.value.default.type=cl.duoc.pedidos360.report.streaming.StockStreamEvent")
    public void onEvent(ConsumerRecord<String, StockStreamEvent> record) {
        StockStreamEvent event = validator.validate(record);
        Outcome outcome = stock.apply(event);
        if (outcome == Outcome.LOW_STOCK) {
            log.warn("[{}] ALERTA stock bajo: {} (#{}) quedó con {} u", StreamEventValidator.position(record),
                    event.productName(), event.productId(), event.stock());
        } else {
            log.info("[{}] {} producto #{} stock={} -> {}", StreamEventValidator.position(record), event.type(),
                    event.productId(), event.stock(), outcome);
        }
    }
}
