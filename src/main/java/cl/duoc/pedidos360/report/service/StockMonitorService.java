package cl.duoc.pedidos360.report.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cl.duoc.pedidos360.report.config.KafkaStreamingProperties;
import cl.duoc.pedidos360.report.dto.StreamDtos.ProductStockItem;
import cl.duoc.pedidos360.report.model.ProductStockView;
import cl.duoc.pedidos360.report.repository.ProductStockViewRepository;
import cl.duoc.pedidos360.report.streaming.StockStreamEvent;

/**
 * Monitor de stock sobre el tópico compactado {@code pedidos360.catalog.stock}: mantiene el último stock de cada
 * producto y marca los que quedan bajo el umbral. Es idempotente por naturaleza (guarda el último valor), y como la
 * key es el id del producto, todos los eventos de un producto llegan en orden por la misma partición; aun así, un
 * evento más antiguo que el aplicado se ignora.
 */
@Service
public class StockMonitorService {

    public enum Outcome { UPDATED, LOW_STOCK, STALE_IGNORED }

    private final ProductStockViewRepository repository;
    private final Clock clock;
    private final int lowThreshold;

    public StockMonitorService(ProductStockViewRepository repository, Clock clock,
                               KafkaStreamingProperties properties) {
        this.repository = repository;
        this.clock = clock;
        this.lowThreshold = properties.stock().lowThreshold();
    }

    @Transactional
    public Outcome apply(StockStreamEvent event) {
        ProductStockView view = repository.findById(event.productId())
                .orElseGet(() -> new ProductStockView(event.productId()));
        if (view.getLastEventAt() != null && event.occurredAt().isBefore(view.getLastEventAt())) {
            return Outcome.STALE_IGNORED;
        }
        boolean deleted = StockStreamEvent.PRODUCT_DELETED.equals(event.type());
        boolean active = event.active() && !deleted;
        boolean low = active && event.stock() <= lowThreshold;
        view.update(event.productName(), event.stock(), active, low, event.type(), event.occurredAt(),
                Instant.now(clock));
        repository.save(view);
        return low ? Outcome.LOW_STOCK : Outcome.UPDATED;
    }

    @Transactional(readOnly = true)
    public List<ProductStockItem> list(boolean onlyLow) {
        List<ProductStockView> rows = onlyLow
                ? repository.findByLowStockTrueOrderByStockAsc()
                : repository.findAllByOrderByStockAscProductNameAsc();
        return rows.stream().map(ProductStockItem::from).toList();
    }
}
