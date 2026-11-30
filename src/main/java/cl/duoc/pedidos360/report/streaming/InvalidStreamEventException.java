package cl.duoc.pedidos360.report.streaming;

/**
 * El registro nunca podrá procesarse (sin cuerpo, campos obligatorios faltantes, valores inválidos). El
 * DefaultErrorHandler no lo reintenta: lo envía de inmediato a la DLT.
 */
public class InvalidStreamEventException extends RuntimeException {

    public InvalidStreamEventException(String message) {
        super(message);
    }
}
