package cl.duoc.pedidos360.report.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cl.duoc.pedidos360.report.config.KafkaStreamingProperties;
import cl.duoc.pedidos360.report.dto.StreamDtos.SalesWindowView;
import cl.duoc.pedidos360.report.model.ProcessedEvent;
import cl.duoc.pedidos360.report.model.SalesWindow;
import cl.duoc.pedidos360.report.repository.ProcessedEventRepository;
import cl.duoc.pedidos360.report.repository.SalesWindowRepository;
import cl.duoc.pedidos360.report.streaming.OrderStreamEvent;

/**
 * Analítica en tiempo real sobre {@code pedidos360.orders.events}: agrupa los eventos en ventanas fijas (tumbling)
 * de {@code pedidos360.kafka.analytics.window-minutes} según la hora del evento, no la de llegada.
 *
 * <p>Idempotente: Kafka entrega "al menos una vez" (tras un rebalanceo o un reintento el mismo registro puede volver
 * a llegar); el eventId se guarda en la misma transacción que el incremento, así nunca se suma dos veces.
 */
@Service
public class SalesStreamService {

    static final String DEDUP_PREFIX = "kafka:";

    private final SalesWindowRepository windows;
    private final ProcessedEventRepository processedEvents;
    private final Clock clock;
    private final int windowMinutes;

    public SalesStreamService(SalesWindowRepository windows, ProcessedEventRepository processedEvents, Clock clock,
                              KafkaStreamingProperties properties) {
        this.windows = windows;
        this.processedEvents = processedEvents;
        this.clock = clock;
        this.windowMinutes = properties.analytics().windowMinutes();
    }

    /** @return true si el evento se sumó a su ventana, false si ya se había procesado. */
    @Transactional
    public boolean apply(OrderStreamEvent event) {
        String dedupKey = DEDUP_PREFIX + event.eventId();
        if (processedEvents.existsById(dedupKey)) {
            return false;
        }
        Instant start = windowStart(event.occurredAt());
        SalesWindow window = windows.findById(start).orElseGet(() -> new SalesWindow(start, windowMinutes));

        if (event.type() == OrderStreamEvent.Type.ORDER_CREATED) {
            window.orderCreated(event.order().total());
        } else {
            switch (event.order().status()) {
                case "ENTREGADO" -> window.orderDelivered(event.order().total());
                case "CANCELADO" -> window.orderCancelled();
                default -> window.statusChanged();
            }
        }
        window.touch(event.occurredAt());
        windows.save(window);
        processedEvents.save(new ProcessedEvent(dedupKey, Instant.now(clock)));
        return true;
    }

    /** Ventanas de las últimas {@code hours} horas, de la más antigua a la más reciente. */
    @Transactional(readOnly = true)
    public List<SalesWindowView> recent(int hours) {
        Instant from = windowStart(Instant.now(clock).minus(Duration.ofHours(Math.max(1, Math.min(hours, 168)))));
        return windows.findByWindowStartGreaterThanEqualOrderByWindowStartAsc(from).stream()
                .map(SalesWindowView::from)
                .toList();
    }

    Instant windowStart(Instant at) {
        long size = Duration.ofMinutes(windowMinutes).toMillis();
        return Instant.ofEpochMilli(Math.floorDiv(at.toEpochMilli(), size) * size);
    }
}
