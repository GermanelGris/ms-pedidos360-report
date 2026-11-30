package cl.duoc.pedidos360.report.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Tópicos, consumer groups y política de reintentos de Kafka, leídos de {@code pedidos360.kafka} en application.yml.
 * Ninguna otra clase escribe nombres de tópicos o grupos en el código (los listeners usan los placeholders).
 */
@Validated
@ConfigurationProperties("pedidos360.kafka")
public record KafkaStreamingProperties(
        boolean enabled,
        @Valid @NotNull Topics topics,
        @Valid @NotNull DeadLetter deadLetter,
        @Valid @NotNull Groups groups,
        @Valid @NotNull Retry retry,
        @Valid @NotNull Analytics analytics,
        @Valid @NotNull Stock stock) {

    public record Topics(@NotBlank String ordersEvents, @NotBlank String catalogStock) {
    }

    /** Tópicos .DLT: mismas particiones que el original (el recoverer publica en la misma partición). */
    public record DeadLetter(@NotBlank String suffix, @Min(1) int partitions, @Min(1) @Max(5) int replicas,
                             @Min(60_000) long retentionMs) {
    }

    /**
     * Un consumer group por responsabilidad: cada grupo lee todos los eventos del tópico con sus propios offsets, y
     * dentro del grupo las particiones se reparten entre los hilos/instancias (concurrency).
     */
    public record Groups(@NotBlank String salesAnalytics, @NotBlank String stockMonitor,
                         @NotBlank String deadLetterMonitor, @Min(1) @Max(10) int concurrency) {
    }

    /** Reintentos con espera exponencial antes de enviar el registro a la DLT. */
    public record Retry(@Min(0) @Max(10) int maxRetries, @Min(100) long initialIntervalMs,
                        @DecimalMin("1.0") double multiplier, @Min(100) long maxIntervalMs) {
    }

    /** Ventanas de tiempo fijas (tumbling) de la analítica de ventas. */
    public record Analytics(@Min(1) @Max(1440) int windowMinutes) {
    }

    /** Umbral de stock bajo que dispara la alerta. */
    public record Stock(@Min(0) int lowThreshold) {
    }
}
