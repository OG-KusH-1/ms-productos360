package cl.duoc.pedidos360.productos.streaming;

import cl.duoc.pedidos360.productos.entity.Product;
import cl.duoc.pedidos360.productos.streaming.dto.AnalyticsMetricEventDTO;
import cl.duoc.pedidos360.productos.streaming.producer.ProductKafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductKafkaProducerTest {

    private static final String TOPIC = "pedidos360.analytics.metrics";

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;
    private ProductKafkaProducer producer;

    @BeforeEach
    void setUp() {
        producer = new ProductKafkaProducer(kafkaTemplate);
        ReflectionTestUtils.setField(producer, "analyticsMetricsTopic", TOPIC);
        when(kafkaTemplate.send(org.mockito.ArgumentMatchers.<ProducerRecord<String, Object>>any()))
                .thenReturn(new CompletableFuture<SendResult<String, Object>>());
    }

    @SuppressWarnings("unchecked")
    private ProducerRecord<String, Object> capturar() {
        ArgumentCaptor<ProducerRecord<String, Object>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate).send(captor.capture());
        return captor.getValue();
    }

    private Product producto(Long id) {
        return Product.builder().id(id).nombre("Cafe").precio(new BigDecimal("2500")).stock(12)
                .categoria("Bebidas").estado("ACTIVO").build();
    }

    @Test
    void publicaEnTopicYConClaveProductId() {
        producer.publishProductEvent(producto(7L), "PRODUCT_CREATED", "detalle");

        ProducerRecord<String, Object> rec = capturar();
        assertEquals(TOPIC, rec.topic());
        assertEquals("product-7", rec.key());
    }

    @Test
    void adjuntaHeaderCorrelationId() {
        producer.publishProductEvent(producto(7L), "PRODUCT_CREATED", "detalle");

        var header = capturar().headers().lastHeader("X-Correlation-Id");
        assertNotNull(header);
        assertTrue(new String(header.value(), StandardCharsets.UTF_8).startsWith("corr-"));
    }

    @Test
    void construyeEventoConDatosDelProducto() {
        producer.publishProductEvent(producto(7L), "PRODUCT_STOCK_UPDATED", "Stock actualizado a 12");

        AnalyticsMetricEventDTO ev = (AnalyticsMetricEventDTO) capturar().value();
        assertEquals("ms-productos360", ev.getSourceService());
        assertEquals("PRODUCT_STOCK_UPDATED", ev.getCategory());
        assertEquals(7L, ev.getEntityId());
        assertEquals("Cafe", ev.getEntityName());
        assertEquals(12, ev.getQuantityDelta());
        assertEquals(new BigDecimal("2500"), ev.getAmount());
        assertNotNull(ev.getMetricId());
        assertNotNull(ev.getTimestamp());
    }

    @Test
    void sinIdUsaClaveUuid() {
        producer.publishProductEvent(producto(null), "PRODUCT_CREATED", "detalle");

        assertFalse(capturar().key().startsWith("product-"));
    }
}
