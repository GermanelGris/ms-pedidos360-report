package cl.duoc.pedidos360.report.streaming;

import java.util.Set;
import java.util.stream.Collectors;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.stereotype.Component;

/** Valida el payload deserializado contra las anotaciones del DTO antes de entregarlo a la lógica de negocio. */
@Component
public class StreamEventValidator {

    private final Validator validator;

    public StreamEventValidator(Validator validator) {
        this.validator = validator;
    }

    /** @return el payload válido; si no lo es lanza {@link InvalidStreamEventException} (no se reintenta). */
    public <T> T validate(ConsumerRecord<String, T> record) {
        T payload = record.value();
        if (payload == null) {
            throw new InvalidStreamEventException("Registro sin cuerpo en " + position(record));
        }
        Set<ConstraintViolation<T>> violations = validator.validate(payload);
        if (!violations.isEmpty()) {
            String detail = violations.stream()
                    .map(v -> v.getPropertyPath() + " " + v.getMessage())
                    .sorted()
                    .collect(Collectors.joining(", "));
            throw new InvalidStreamEventException("Evento inválido en " + position(record) + ": " + detail);
        }
        return payload;
    }

    public static String position(ConsumerRecord<?, ?> record) {
        return record.topic() + "-" + record.partition() + "@" + record.offset() + " key=" + record.key();
    }
}
