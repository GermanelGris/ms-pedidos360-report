package cl.duoc.pedidos360.report.model;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Ventana de tiempo fija (tumbling) con la actividad de pedidos recibida por Kafka. Varios hilos del consumer group
 * pueden sumar a la misma ventana: {@link Version} evita que un incremento pise a otro (el que pierde se reintenta).
 */
@Entity
@Table(name = "stream_sales_windows")
public class SalesWindow {

    @Id
    private Instant windowStart;

    @Column(nullable = false)
    private int windowMinutes;

    private long ordersCreated;
    private long ordersDelivered;
    private long ordersCancelled;
    private long statusChanges;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal revenueCreated = BigDecimal.ZERO;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal revenueDelivered = BigDecimal.ZERO;

    private Instant lastEventAt;

    @Version
    private long version;

    protected SalesWindow() {
    }

    public SalesWindow(Instant windowStart, int windowMinutes) {
        this.windowStart = windowStart;
        this.windowMinutes = windowMinutes;
    }

    public void orderCreated(BigDecimal total) {
        ordersCreated++;
        revenueCreated = revenueCreated.add(total);
    }

    public void orderDelivered(BigDecimal total) {
        ordersDelivered++;
        statusChanges++;
        revenueDelivered = revenueDelivered.add(total);
    }

    public void orderCancelled() {
        ordersCancelled++;
        statusChanges++;
    }

    public void statusChanged() {
        statusChanges++;
    }

    public void touch(Instant eventAt) {
        if (lastEventAt == null || eventAt.isAfter(lastEventAt)) {
            lastEventAt = eventAt;
        }
    }

    public Instant getWindowStart() {
        return windowStart;
    }

    public int getWindowMinutes() {
        return windowMinutes;
    }

    public long getOrdersCreated() {
        return ordersCreated;
    }

    public long getOrdersDelivered() {
        return ordersDelivered;
    }

    public long getOrdersCancelled() {
        return ordersCancelled;
    }

    public long getStatusChanges() {
        return statusChanges;
    }

    public BigDecimal getRevenueCreated() {
        return revenueCreated;
    }

    public BigDecimal getRevenueDelivered() {
        return revenueDelivered;
    }

    public Instant getLastEventAt() {
        return lastEventAt;
    }
}
