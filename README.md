# ms-productos360

Microservicio REST de **catalogo de productos** del sistema **Pedidos360** (Duoc UC, DSY1107 Cloud Native).
Expone un CRUD de productos sobre Oracle Autonomous DB, protegido con tokens JWT de Microsoft Entra ID, y publica
eventos de cambios de catalogo en Apache Kafka para analitica y auditoria.

## Stack

- Java 21, Spring Boot 3.3.2
- Spring Web, Spring Data JPA / Hibernate, Bean Validation
- Spring Security OAuth2 Resource Server (JWT de Azure Entra ID) con `@PreAuthorize`
- Oracle JDBC `ojdbc11` + Wallet TNS (`src/main/resources/wallet`, no se versiona ni se modifica)
- Spring Kafka (productor), Spring Boot Actuator
- Pruebas: JUnit 5 + Mockito (sin necesidad de Oracle ni Kafka)

## Endpoints

Base: `/api/productos` (tambien responde bajo `/productos`). Puerto por defecto: **8081**.

| Metodo | Ruta | Autoridad requerida | Descripcion |
|--------|------|---------------------|-------------|
| GET | `/api/productos` | `APPROLE_Operador` o `SCOPE_Read` | Lista todos los productos |
| GET | `/api/productos/{id}` | `APPROLE_Operador` o `SCOPE_Read` | Producto por ID (404 si no existe) |
| GET | `/api/productos/disponibles` | `APPROLE_Operador` o `SCOPE_Read` | Productos activos con stock > 0 |
| GET | `/api/productos/categoria/{categoria}` | `APPROLE_Operador` o `SCOPE_Read` | Filtra por categoria |
| POST | `/api/productos` | `APPROLE_Operador`, `APPROLE_Admin`, `SCOPE_Write` o `SCOPE_Read` | Crea producto (201) |
| PUT | `/api/productos/{id}` | idem POST | Actualiza producto (404 si no existe) |
| DELETE | `/api/productos/{id}` | idem POST | Elimina producto (204, 404 si no existe) |
| GET | `/actuator/health`, `/actuator/info` | Publico | Salud e informacion |

Validaciones del `ProductDTO`: `nombre` obligatorio (max. 150), `precio` obligatorio y >= 0, `stock` obligatorio y >= 0,
`categoria` obligatoria, `descripcion` max. 500. Si `estado` no se envia al crear, se asume `ACTIVO`.

## Seguridad

- Toda ruta, salvo `/actuator/health` e `/actuator/info`, exige `Authorization: Bearer <JWT>` emitido por Entra ID.
- Los claims `scp` (prefijo `SCOPE_`) y `roles` (prefijo `APPROLE_`) se convierten en autoridades de Spring Security.
- Sesion stateless y CSRF deshabilitado (API pura con token).
- **CORS configurable** con la propiedad `app.cors.allowed-origins` (lista separada por comas). Valor por defecto:
  `http://localhost:4200,https://c77751dk3i.execute-api.us-east-1.amazonaws.com`.
  Metodos permitidos: GET, POST, PUT, PATCH, DELETE, OPTIONS. Se puede sobreescribir con la variable de entorno
  `APP_CORS_ALLOWED_ORIGINS`.

## Mensajeria (Kafka)

Al crear un producto se publica un evento `PRODUCT_CREATED` y al actualizarlo `PRODUCT_STOCK_UPDATED`
(`ProductKafkaProducer`):

- Topico: `pedidos360.analytics.metrics` (propiedad `app.kafka.topics.analytics-metrics`).
- Clave del registro: `product-{id}` (UUID aleatorio si el producto no tiene id).
- Header `X-Correlation-Id` con valor `corr-<8 caracteres>`.
- Valor: `AnalyticsMetricEventDTO` en JSON (`metricId`, `sourceService`, `category`, `entityId`, `entityName`,
  `amount`, `quantityDelta`, `details`, `timestamp`).
- Productor idempotente con `acks=all`. Broker configurable con `KAFKA_BOOTSTRAP_SERVERS`.
- Estos eventos son consumidos por `ms-pedidos360-notify` (grupo `cg-audit-logger`).

## Estructura

```
src/main/java/cl/duoc/pedidos360/productos/
├── config/SecurityConfig.java            # JWT + CORS
├── controller/ProductController.java     # CRUD
├── dto/ProductDTO.java                   # DTO con validaciones
├── entity/Product.java                   # Entidad JPA (tabla PRODUCTS)
├── repository/ProductRepository.java
└── streaming/                            # Productor Kafka y DTO del evento
src/main/resources/db/001_create_products_table.sql   # DDL Oracle
src/test/java/...                         # Pruebas unitarias
```

## Compilar, probar y ejecutar

```bash
mvn clean verify          # compila y ejecuta las pruebas unitarias (no requiere Oracle ni Kafka)
mvn spring-boot:run       # requiere Oracle (wallet), Kafka y configuracion de Entra ID
```

Las pruebas usan Mockito y validacion de beans; no levantan el contexto completo de Spring.
