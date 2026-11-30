package cl.duoc.pedidos360.report.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import cl.duoc.pedidos360.report.dto.StreamDtos.ProductStockItem;
import cl.duoc.pedidos360.report.dto.StreamDtos.SalesWindowView;
import cl.duoc.pedidos360.report.service.SalesStreamService;
import cl.duoc.pedidos360.report.service.StockMonitorService;

/** Lectura de la analítica en tiempo real que alimentan los consumidores Kafka. */
@RestController
@RequestMapping("/api/report/stream")
@Tag(name = "Analítica en tiempo real (Kafka)")
public class StreamController {

    private final SalesStreamService sales;
    private final StockMonitorService stock;

    public StreamController(SalesStreamService sales, StockMonitorService stock) {
        this.sales = sales;
        this.stock = stock;
    }

    @GetMapping("/sales-windows")
    @Operation(summary = "Pedidos creados, entregados y cancelados por ventana de tiempo (tópico pedidos360.orders.events)")
    public List<SalesWindowView> salesWindows(@RequestParam(defaultValue = "6") int hours) {
        return sales.recent(hours);
    }

    @GetMapping("/stock")
    @Operation(summary = "Stock vigente por producto (tópico compactado pedidos360.catalog.stock)")
    public List<ProductStockItem> stock(@RequestParam(defaultValue = "false") boolean onlyLow) {
        return stock.list(onlyLow);
    }
}
