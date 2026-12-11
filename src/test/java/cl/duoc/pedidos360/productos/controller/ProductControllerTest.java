package cl.duoc.pedidos360.productos.controller;

import cl.duoc.pedidos360.productos.dto.ProductDTO;
import cl.duoc.pedidos360.productos.entity.Product;
import cl.duoc.pedidos360.productos.repository.ProductRepository;
import cl.duoc.pedidos360.productos.streaming.producer.ProductKafkaProducer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Pruebas unitarias del CRUD de productos (sin Oracle ni Kafka). */
@ExtendWith(MockitoExtension.class)
class ProductControllerTest {

    @Mock
    private ProductRepository productRepository;
    @Mock
    private ProductKafkaProducer productKafkaProducer;
    @InjectMocks
    private ProductController controller;

    private Jwt jwt;

    @BeforeEach
    void setUp() {
        jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .claim("preferred_username", "tester@duoc.cl")
                .build();
    }

    private Product producto(Long id, String nombre, int stock) {
        return Product.builder().id(id).nombre(nombre).descripcion("desc")
                .precio(new BigDecimal("1500.00")).stock(stock).categoria("Bebidas").estado("ACTIVO").build();
    }

    private ProductDTO dto(int stock) {
        return ProductDTO.builder().nombre("Cafe").descripcion("Cafe de grano")
                .precio(new BigDecimal("2500")).stock(stock).categoria("Bebidas").build();
    }

    @Test
    @DisplayName("GET lista: retorna 200 con todos los productos")
    void listaProductos() {
        when(productRepository.findAll()).thenReturn(List.of(producto(1L, "A", 5), producto(2L, "B", 0)));

        ResponseEntity<List<Product>> resp = controller.getAllProducts(jwt);

        assertEquals(HttpStatus.OK, resp.getStatusCode());
        assertEquals(2, resp.getBody().size());
    }

    @Test
    @DisplayName("GET por id existente: retorna 200")
    void obtienePorId() {
        when(productRepository.findById(1L)).thenReturn(Optional.of(producto(1L, "A", 5)));

        ResponseEntity<Product> resp = controller.getProductById(1L, jwt);

        assertEquals(HttpStatus.OK, resp.getStatusCode());
        assertEquals("A", resp.getBody().getNombre());
    }

    @Test
    @DisplayName("GET por id inexistente: retorna 404")
    void obtienePorIdNoExiste() {
        when(productRepository.findById(99L)).thenReturn(Optional.empty());

        assertEquals(HttpStatus.NOT_FOUND, controller.getProductById(99L, jwt).getStatusCode());
    }

    @Test
    @DisplayName("GET disponibles y por categoria delegan en el repositorio")
    void disponiblesYCategoria() {
        when(productRepository.findAvailableProducts()).thenReturn(List.of(producto(1L, "A", 5)));
        when(productRepository.findByCategoria("Bebidas")).thenReturn(List.of(producto(1L, "A", 5)));

        assertEquals(1, controller.getAvailableProducts().getBody().size());
        assertEquals(1, controller.getByCategoria("Bebidas").getBody().size());
    }

    @Test
    @DisplayName("POST crea producto (estado ACTIVO por defecto) y publica PRODUCT_CREATED")
    void creaProductoPublicaEvento() {
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> {
            Product p = inv.getArgument(0);
            p.setId(10L);
            return p;
        });

        ResponseEntity<Product> resp = controller.createProduct(dto(7), jwt);

        assertEquals(HttpStatus.CREATED, resp.getStatusCode());
        assertEquals(10L, resp.getBody().getId());
        assertEquals("ACTIVO", resp.getBody().getEstado());
        verify(productKafkaProducer).publishProductEvent(eq(resp.getBody()), eq("PRODUCT_CREATED"), contains("Cafe"));
    }

    @Test
    @DisplayName("POST respeta el estado enviado en el DTO")
    void creaProductoConEstado() {
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));
        ProductDTO d = dto(1);
        d.setEstado("INACTIVO");

        assertEquals("INACTIVO", controller.createProduct(d, jwt).getBody().getEstado());
    }

    @Test
    @DisplayName("PUT actualiza producto y publica PRODUCT_STOCK_UPDATED")
    void actualizaProductoPublicaEvento() {
        Product existente = producto(5L, "Viejo", 1);
        when(productRepository.findById(5L)).thenReturn(Optional.of(existente));
        when(productRepository.save(existente)).thenReturn(existente);

        ResponseEntity<Product> resp = controller.updateProduct(5L, dto(40), jwt);

        assertEquals(HttpStatus.OK, resp.getStatusCode());
        assertEquals("Cafe", resp.getBody().getNombre());
        assertEquals(40, resp.getBody().getStock());
        ArgumentCaptor<String> detalle = ArgumentCaptor.forClass(String.class);
        verify(productKafkaProducer).publishProductEvent(eq(existente), eq("PRODUCT_STOCK_UPDATED"), detalle.capture());
        assertTrue(detalle.getValue().contains("40"));
    }

    @Test
    @DisplayName("PUT sobre id inexistente: 404 y sin evento")
    void actualizaNoExiste() {
        when(productRepository.findById(404L)).thenReturn(Optional.empty());

        assertEquals(HttpStatus.NOT_FOUND, controller.updateProduct(404L, dto(1), jwt).getStatusCode());
        verifyNoInteractions(productKafkaProducer);
        verify(productRepository, never()).save(any());
    }

    @Test
    @DisplayName("DELETE existente: 204 y elimina")
    void eliminaProducto() {
        when(productRepository.existsById(3L)).thenReturn(true);

        assertEquals(HttpStatus.NO_CONTENT, controller.deleteProduct(3L, jwt).getStatusCode());
        verify(productRepository).deleteById(3L);
    }

    @Test
    @DisplayName("DELETE inexistente: 404 y no elimina")
    void eliminaNoExiste() {
        when(productRepository.existsById(3L)).thenReturn(false);

        assertEquals(HttpStatus.NOT_FOUND, controller.deleteProduct(3L, jwt).getStatusCode());
        verify(productRepository, never()).deleteById(any());
    }
}
