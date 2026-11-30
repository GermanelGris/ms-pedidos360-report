package cl.duoc.pedidos360.report.streaming;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/** Evento del tópico compactado {@code pedidos360.catalog.stock}: stock vigente de un producto. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record StockStreamEvent(int schemaVersion,
                               @NotBlank String eventId,
                               @NotBlank String type,
                               @NotNull Instant occurredAt,
                               String source,
                               @NotNull Long productId,
                               @NotBlank String productName,
                               Integer previousStock,
                               @PositiveOrZero int stock,
                               boolean active) {

    public static final String PRODUCT_DELETED = "PRODUCT_DELETED";
}
