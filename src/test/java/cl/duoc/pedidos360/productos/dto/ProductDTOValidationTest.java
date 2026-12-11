package cl.duoc.pedidos360.productos.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProductDTOValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private ProductDTO.ProductDTOBuilder valido() {
        return ProductDTO.builder().nombre("Cafe").precio(BigDecimal.TEN).stock(1).categoria("Bebidas");
    }

    @Test
    void dtoValidoNoTieneViolaciones() {
        assertTrue(validator.validate(valido().build()).isEmpty());
    }

    @Test
    void nombreVacioEsInvalido() {
        assertEquals(1, validator.validate(valido().nombre(" ").build()).size());
    }

    @Test
    void precioNegativoEsInvalido() {
        assertEquals(1, validator.validate(valido().precio(new BigDecimal("-1")).build()).size());
    }

    @Test
    void stockNegativoEsInvalido() {
        assertEquals(1, validator.validate(valido().stock(-5).build()).size());
    }

    @Test
    void camposObligatoriosNulos() {
        assertEquals(4, validator.validate(new ProductDTO()).size());
    }
}
