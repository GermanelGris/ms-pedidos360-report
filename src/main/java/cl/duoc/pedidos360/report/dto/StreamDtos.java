package cl.duoc.pedidos360.report.dto;

import java.math.BigDecimal;
import java.time.Instant;

import cl.duoc.pedidos360.report.model.ProductStockView;
import cl.duoc.pedidos360.report.model.SalesWindow;

/** Respuestas de la analítica alimentada por Kafka. */
public final class StreamDtos {

    private StreamDtos() {
    }

    public record SalesWindowView(Instant windowStart, Instant windowEnd, long ordersCreated, long ordersDelivered,
                                  long ordersCancelled, long statusChanges, BigDecimal revenueCreated,
                                  BigDecimal revenueDelivered, Instant lastEventAt) {

        public static SalesWindowView from(SalesWindow window) {
            return new SalesWindowView(window.getWindowStart(),
                    window.getWindowStart().plusSeconds(window.getWindowMinutes() * 60L), window.getOrdersCreated(),
                    window.getOrdersDelivered(), window.getOrdersCancelled(), window.getStatusChanges(),
                    window.getRevenueCreated(), window.getRevenueDelivered(), window.getLastEventAt());
        }
    }

    public record ProductStockItem(Long productId, String productName, int stock, boolean active, boolean lowStock,
                                   String lastEventType, Instant lastEventAt) {

        public static ProductStockItem from(ProductStockView view) {
            return new ProductStockItem(view.getProductId(), view.getProductName(), view.getStock(), view.isActive(),
                    view.isLowStock(), view.getLastEventType(), view.getLastEventAt());
        }
    }
}
