package cl.duoc.pedidos360.report.streaming;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

class StreamEventValidatorTest {

    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private final StreamEventValidator validator = new StreamEventValidator(FACTORY.getValidator());

    @AfterAll
    static void close() {
        FACTORY.close();
    }

    private static ConsumerRecord<String, OrderStreamEvent> record(OrderStreamEvent value) {
        return new ConsumerRecord<>("pedidos360.orders.events", 1, 42L, "7", value);
    }

    @Test
    void eventoCompletoPasa() {
        OrderStreamEvent event = new OrderStreamEvent(1, "e1", OrderStreamEvent.Type.ORDER_CREATED, Instant.now(),
                "orders", null, new OrderStreamEvent.OrderSnapshot(7L, "CREADO", new BigDecimal("100")));

        assertThat(validator.validate(record(event))).isSameAs(event);
    }

    @Test
    void registroSinCuerpoEsInvalidoConSuPosicion() {
        assertThatThrownBy(() -> validator.validate(record(null)))
                .isInstanceOf(InvalidStreamEventException.class)
                .hasMessageContaining("pedidos360.orders.events-1@42");
    }

    @Test
    void camposObligatoriosYValoresNegativosSonInvalidos() {
        OrderStreamEvent event = new OrderStreamEvent(1, " ", null, Instant.now(), "orders", null,
                new OrderStreamEvent.OrderSnapshot(null, "CREADO", new BigDecimal("-1")));

        assertThatThrownBy(() -> validator.validate(record(event)))
                .isInstanceOf(InvalidStreamEventException.class)
                .hasMessageContaining("eventId")
                .hasMessageContaining("type")
                .hasMessageContaining("order.id")
                .hasMessageContaining("order.total");
    }
}
