package cl.duoc.pedidos360.report.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Stock vigente de un producto según el tópico compactado {@code pedidos360.catalog.stock}. */
@Entity
@Table(name = "stream_product_stock")
public class ProductStockView {

    @Id
    private Long productId;

    @Column(nullable = false, length = 150)
    private String productName;

    private int stock;

    private boolean active;

    private boolean lowStock;

    @Column(length = 40)
    private String lastEventType;

    @Column(nullable = false)
    private Instant lastEventAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected ProductStockView() {
    }

    public ProductStockView(Long productId) {
        this.productId = productId;
    }

    public void update(String productName, int stock, boolean active, boolean lowStock, String eventType,
                       Instant eventAt, Instant now) {
        this.productName = productName;
        this.stock = stock;
        this.active = active;
        this.lowStock = lowStock;
        this.lastEventType = eventType;
        this.lastEventAt = eventAt;
        this.updatedAt = now;
    }

    public Long getProductId() {
        return productId;
    }

    public String getProductName() {
        return productName;
    }

    public int getStock() {
        return stock;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isLowStock() {
        return lowStock;
    }

    public String getLastEventType() {
        return lastEventType;
    }

    public Instant getLastEventAt() {
        return lastEventAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
