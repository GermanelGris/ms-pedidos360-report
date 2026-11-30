package cl.duoc.pedidos360.report.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import cl.duoc.pedidos360.report.config.KafkaStreamingProperties;
import cl.duoc.pedidos360.report.model.ProcessedEvent;
import cl.duoc.pedidos360.report.model.ProductStockView;
import cl.duoc.pedidos360.report.model.SalesWindow;
import cl.duoc.pedidos360.report.repository.ProcessedEventRepository;
import cl.duoc.pedidos360.report.repository.ProductStockViewRepository;
import cl.duoc.pedidos360.report.repository.SalesWindowRepository;
import cl.duoc.pedidos360.report.service.StockMonitorService.Outcome;
import cl.duoc.pedidos360.report.streaming.OrderStreamEvent;
import cl.duoc.pedidos360.report.streaming.OrderStreamEvent.OrderSnapshot;
import cl.duoc.pedidos360.report.streaming.StockStreamEvent;

@ExtendWith(MockitoExtension.class)
class StreamServicesTest {

    static final KafkaStreamingProperties PROPERTIES = new KafkaStreamingProperties(true,
            new KafkaStreamingProperties.Topics("pedidos360.orders.events", "pedidos360.catalog.stock"),
            new KafkaStreamingProperties.DeadLetter(".DLT", 3, 3, 2_592_000_000L),
            new KafkaStreamingProperties.Groups("report-sales-analytics", "report-stock-monitor",
                    "report-dlt-monitor", 3),
            new KafkaStreamingProperties.Retry(3, 1000, 2.0, 10000),
            new KafkaStreamingProperties.Analytics(5),
            new KafkaStreamingProperties.Stock(5));

    private static final Instant NOW = Instant.parse("2026-11-30T15:07:30Z");

    @Mock
    private SalesWindowRepository windows;

    @Mock
    private ProcessedEventRepository processedEvents;

    @Mock
    private ProductStockViewRepository stockViews;

    private SalesStreamService sales;
    private StockMonitorService stock;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        sales = new SalesStreamService(windows, processedEvents, clock, PROPERTIES);
        stock = new StockMonitorService(stockViews, clock, PROPERTIES);
    }

    private static OrderStreamEvent order(String eventId, OrderStreamEvent.Type type, String status, String total) {
        return new OrderStreamEvent(1, eventId, type, NOW, "ms-pedidos360-orders", null,
                new OrderSnapshot(7L, status, new BigDecimal(total)));
    }

    @Test
    void elEventoSeSumaASuVentanaDeCincoMinutos() {
        given(windows.findById(Instant.parse("2026-11-30T15:05:00Z"))).willReturn(Optional.empty());

        boolean applied = sales.apply(order("e1", OrderStreamEvent.Type.ORDER_CREATED, "CREADO", "17980"));

        assertThat(applied).isTrue();
        ArgumentCaptor<SalesWindow> saved = ArgumentCaptor.forClass(SalesWindow.class);
        verify(windows).save(saved.capture());
        assertThat(saved.getValue().getWindowStart()).isEqualTo(Instant.parse("2026-11-30T15:05:00Z"));
        assertThat(saved.getValue().getOrdersCreated()).isEqualTo(1);
        assertThat(saved.getValue().getRevenueCreated()).isEqualByComparingTo("17980");
        ArgumentCaptor<ProcessedEvent> processed = ArgumentCaptor.forClass(ProcessedEvent.class);
        verify(processedEvents).save(processed.capture());
        assertThat(processed.getValue().getEventId()).isEqualTo("kafka:e1");
    }

    @Test
    void entregaSumaIngresoYCancelacionSoloCuenta() {
        SalesWindow window = new SalesWindow(Instant.parse("2026-11-30T15:05:00Z"), 5);
        given(windows.findById(any())).willReturn(Optional.of(window));

        sales.apply(order("e2", OrderStreamEvent.Type.ORDER_STATUS_CHANGED, "ENTREGADO", "5000"));
        sales.apply(order("e3", OrderStreamEvent.Type.ORDER_STATUS_CHANGED, "CANCELADO", "8000"));
        sales.apply(order("e4", OrderStreamEvent.Type.ORDER_STATUS_CHANGED, "ACEPTADO", "8000"));

        assertThat(window.getOrdersDelivered()).isEqualTo(1);
        assertThat(window.getRevenueDelivered()).isEqualByComparingTo("5000");
        assertThat(window.getOrdersCancelled()).isEqualTo(1);
        assertThat(window.getStatusChanges()).isEqualTo(3);
    }

    @Test
    void eventoRepetidoNoSeSumaDosVeces() {
        given(processedEvents.existsById("kafka:e1")).willReturn(true);

        boolean applied = sales.apply(order("e1", OrderStreamEvent.Type.ORDER_CREATED, "CREADO", "17980"));

        assertThat(applied).isFalse();
        verify(windows, never()).save(any());
    }

    private static StockStreamEvent stockEvent(String type, int stock, boolean active, Instant at) {
        return new StockStreamEvent(1, "s-" + stock, type, at, "ms-pedidos360-catalog", 3L, "Pizza", null, stock,
                active);
    }

    @Test
    void stockBajoElUmbralGeneraAlerta() {
        given(stockViews.findById(3L)).willReturn(Optional.empty());

        Outcome outcome = stock.apply(stockEvent("STOCK_DECREASED", 4, true, NOW));

        assertThat(outcome).isEqualTo(Outcome.LOW_STOCK);
        ArgumentCaptor<ProductStockView> saved = ArgumentCaptor.forClass(ProductStockView.class);
        verify(stockViews).save(saved.capture());
        assertThat(saved.getValue().isLowStock()).isTrue();
        assertThat(saved.getValue().getStock()).isEqualTo(4);
    }

    @Test
    void productoEliminadoQuedaInactivoYSinAlerta() {
        given(stockViews.findById(3L)).willReturn(Optional.empty());

        Outcome outcome = stock.apply(stockEvent(StockStreamEvent.PRODUCT_DELETED, 0, false, NOW));

        assertThat(outcome).isEqualTo(Outcome.UPDATED);
    }

    @Test
    void eventoMasAntiguoQueElAplicadoSeIgnora() {
        ProductStockView view = new ProductStockView(3L);
        view.update("Pizza", 10, true, false, "SNAPSHOT", NOW, NOW);
        given(stockViews.findById(3L)).willReturn(Optional.of(view));

        Outcome outcome = stock.apply(stockEvent("STOCK_DECREASED", 2, true, NOW.minusSeconds(60)));

        assertThat(outcome).isEqualTo(Outcome.STALE_IGNORED);
        verify(stockViews, never()).save(any());
        assertThat(view.getStock()).isEqualTo(10);
    }
}
