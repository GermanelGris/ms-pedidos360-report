package cl.duoc.pedidos360.report.streaming;

import java.math.BigDecimal;
import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * Evento del tópico {@code pedidos360.orders.events} (solo los campos que usa la analítica). Las anotaciones son el
 * contrato mínimo: un evento que no las cumple nunca podrá procesarse y va directo a la DLT, sin reintentos.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OrderStreamEvent(int schemaVersion,
                               @NotBlank String eventId,
                               @NotNull Type type,
                               @NotNull Instant occurredAt,
                               String source,
                               String previousStatus,
                               @NotNull @Valid OrderSnapshot order) {

    public enum Type { ORDER_CREATED, ORDER_STATUS_CHANGED }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record OrderSnapshot(@NotNull Long id,
                                @NotBlank String status,
                                @NotNull @PositiveOrZero BigDecimal total) {
    }
}
