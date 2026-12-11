package cl.duoc.pedidos360.productos.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.cors.CorsConfiguration;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SecurityConfigCorsTest {

    private CorsConfiguration cargar(List<String> origenes) {
        SecurityConfig cfg = new SecurityConfig();
        ReflectionTestUtils.setField(cfg, "allowedOrigins", origenes);
        return cfg.corsConfigurationSource().getCorsConfiguration(new MockHttpServletRequest("GET", "/api/productos"));
    }

    @Test
    void usaOrigenesConfigurados() {
        CorsConfiguration c = cargar(List.of("http://localhost:4200", "https://c77751dk3i.execute-api.us-east-1.amazonaws.com"));
        assertEquals(2, c.getAllowedOrigins().size());
        assertTrue(c.getAllowedOrigins().contains("https://c77751dk3i.execute-api.us-east-1.amazonaws.com"));
    }

    @Test
    void permiteMetodosRequeridos() {
        CorsConfiguration c = cargar(List.of("http://localhost:4200"));
        assertTrue(c.getAllowedMethods().containsAll(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS")));
    }
}
