# 006 — Monolito modular de pedidos y productos con Kotlin: especificación

## Estado

`aprobada; Fases 1–5 completadas`

## Problema y contexto

OrderApplication es una aplicación Spring Boot 4.1.1 empaquetada como un único
JAR ejecutable, con Orders en Java y Products en Kotlin. Gestiona pedidos,
clientes y productos; expone REST y GraphQL; y usa PostgreSQL, Kafka,
Debezium/Outbox y ClickHouse. La iniciativa la organizó como monolito modular
con puertos y adaptadores, preservando los datos y contratos acordados.

Hechos observados en el repositorio:

- La aplicación ya se ejecuta y despliega como una unidad; el código está
  organizado principalmente por tipo técnico (`domain`, `service`, `repository`,
  `graphql`, `controller`, `kafka`).
- `OrderService` coordina pedidos, clientes, persistencia, Outbox y serialización
  de eventos.
- Clientes y pedidos comparten actualmente el mismo esquema PostgreSQL y el
  cliente está relacionado con pedidos mediante `customer_id`.
- El contrato de pedido y sus eventos alimentan consumidores y proyecciones
  externas, por lo que su compatibilidad requiere atención durante la evolución.
- El repositorio usa Maven. Hay cambios locales preexistentes en `compose.yaml`
  y documentos de modernización; no forman parte de esta iniciativa.

## Resultado esperado y criterios de éxito

- Mantener una sola aplicación desplegable y un solo proceso/runtime.
- Desarrollar y verificar primero en local: infraestructura mediante Compose y
  aplicación desde IntelliJ/Maven, según el flujo actual. La preparación de AWS
  se aborda después de demostrar migraciones, contratos y eventos localmente.
- Hacer visibles los límites de los contextos `orders` y `products` en el código.
- Usar una única base PostgreSQL con los esquemas de negocio `orders` y
  `products`, cada uno propiedad de su contexto, y una clave foránea entre
  líneas de pedido y productos que impida borrar productos referenciados.
- Aplicar puertos y adaptadores donde separen el dominio y los casos de uso de
  Spring, PostgreSQL, Kafka, ClickHouse y los protocolos de entrada.
- Implementar completamente el contexto de Productos en Kotlin y mantener el
  contexto de Pedidos en Java.
- Hacer que la interoperabilidad Java/Kotlin permita a ambos contextos convivir
  en la misma aplicación sin compartir entidades ni repositorios internos.
- Permitir operaciones de lectura y escritura del catálogo por REST y GraphQL,
  con permisos acordes a los roles existentes.
- Exigir uno o más productos por pedido y preservar en cada línea el nombre y
  precio aplicados al momento de crear el pedido.
- Permitir eliminar pedidos; permitir eliminar productos solo cuando ninguna
  línea de pedido los referencie.
- Evitar que el código de un contexto utilice entidades o repositorios internos
  de otro contexto. La clave foránea entre esquemas es una dependencia de datos
  explícitamente aceptada para preservar la integridad referencial.
- Conservar el comportamiento de pedidos, clientes, Outbox y proyecciones,
  salvo cambios aprobados expresamente. Los contratos de creación de pedidos
  REST/GraphQL reciben líneas; las órdenes históricas permanecen sin líneas.
- Poder verificar los límites entre módulos/contextos automáticamente o con
  comprobaciones reproducibles y probar casos de uso sin infraestructura externa.

## Alcance y exclusiones

Incluye:

- Modularización interna de la aplicación existente bajo Maven.
- Contextos iniciales de pedidos y productos. Customer conserva su responsabilidad
  actual junto a Pedidos; su tabla se ubicará en `orders.customers`.
- Migraciones de datos existentes al esquema `orders` y nuevas tablas en
  `products`, con conservación de datos, identificadores y relaciones.
- Contexto Products implementado en Kotlin y contexto Orders conservado en Java,
  con configuración de compilación mixta Java/Kotlin.
- Arquitectura hexagonal proporcional: dominio, aplicación (casos de uso y
  puertos) y adaptadores de entrada/salida en los contextos que lo justifiquen.
- Pruebas de comportamiento, compatibilidad de contratos y límites entre
  contextos.
- Persistencia de productos, API y reglas comerciales solo después de acordar
  los requisitos pendientes enumerados abajo.

Excluye por ahora:

- Despliegue en AWS, cambios de infraestructura/cloud o sustitución del
  despliegue actual.
- Separar los contextos en servicios desplegables o bases de datos independientes.
- Rediseñar REST/GraphQL, la seguridad, el pipeline analítico o la semántica de
  eventos existentes sin una decisión específica.
- Definir reglas comerciales de productos por inferencia.

## Restricciones, dependencias y supuestos

- Restricción: mantener Maven y el empaquetado como una aplicación Spring Boot.
- Mantener las versiones actuales de los contenedores durante el desarrollo
  local del monolito. Las actualizaciones de plataforma quedan aplazadas; si
  aparece una incompatibilidad que bloquee una fase, presentar el ajuste mínimo
  necesario antes de cambiar versiones.
- Flyway ya está incluido en la aplicación y habilitado en `application.yml`.
  Para la ejecución local no se necesita añadir un servicio Flyway a Compose;
  las migraciones PostgreSQL se ejecutan al arrancar Spring Boot.
- Restricción: preservar la base de datos y la ruta actual de eventos hasta que
  una fase aprobada justifique cambios compatibles y reversibles.
- Decisión autorizada: monolito modular en un único proyecto Maven; Products
  será Kotlin y Orders permanecerá en Java.
- Decisión autorizada: `orders` y `products` son esquemas de la misma base de
  datos; cada contexto mantiene sus modelos, casos de uso y tablas.
- Configuración verificada: Kotlin 2.2.0 con destino JVM 21 en el build Maven
  mixto con Spring Boot 4.1.1.

## Brainstorming y alternativas

### Alternativa 1 — Un proyecto Maven, módulos por contexto en el código

Organizar por contexto con límites hexagonales, añadir controles de dependencias
y mantener un build mixto. Products se implementa en Kotlin y Orders permanece
en Java.

### Alternativa 2 — Varios módulos Maven desde el inicio

Separar contextos y aplicación en módulos Maven con límites de compilación más
fuertes. Mejora el enforcement estructural, pero requiere reubicar la aplicación,
configuración y pruebas de forma más amplia antes de entregar valor de producto.

### Alternativa 3 — Mantener pedidos como servicio y crear productos aparte

Conserva aislamiento de despliegue y permite Kotlin independiente, pero no
alcanza el objetivo solicitado de monolito modular y añade comunicación
distribuida.

## Comparación y recomendación

Se recomienda la alternativa 1: reduce el riesgo de migración, conserva el
despliegue y las integraciones existentes, permite aprender el límite de
productos sin mezclarlo con la conversión completa de pedidos y facilita
evolucionar después hacia módulos Maven si los límites necesitan enforcement
más fuerte. La estructura debe agruparse por contexto, no crear capas genéricas
sin una responsabilidad concreta.

Dirección inicial propuesta (a validar en el diseño de fase):

```text
com.example.app
├── orders
│   ├── domain
│   ├── application
│   └── adapters
│       ├── in
│       └── out
├── products
│   ├── domain
│   ├── application
│   └── adapters
│       ├── in
│       └── out
└── shared
```

`shared` se limitará a tipos técnicos realmente neutrales; no será un lugar para
compartir modelos de negocio. Los contextos colaborarán mediante contratos
explícitos de aplicación o eventos internos, no accediendo a persistencia ajena.

### Esquemas y propiedad de datos

Decisión autorizada el 2026-12-15: una base PostgreSQL compartida con dos esquemas
de negocio y una clave foránea entre ellos.

| Esquema | Tablas de negocio | Contexto responsable |
| --- | --- | --- |
| `orders` | `orders`, `order_lines`, `customers` | Pedidos, Java |
| `products` | `products` | Productos, Kotlin |

La referencia será `orders.order_lines.product_id → products.products.id`, con
borrado restringido (`ON DELETE RESTRICT`). Borrar un pedido elimina sus líneas;
no elimina sus productos. Un producto podrá borrarse cuando no queden líneas
que lo referencien. La restricción debe mantener esta regla también ante
creación de pedidos y eliminación de productos concurrentes.

Pedidos obtendrá los datos del catálogo mediante un contrato público de
Productos y guardará `productId`, cantidad, nombre y precio histórico en sus
líneas. La clave foránea no requiere una asociación JPA con la entidad interna
Product. Los esquemas organizan la propiedad; la integridad referencial introduce
una dependencia entre sus tablas que se acepta para este monolito.

La migración se hará mediante nuevas versiones Flyway, preservando las versiones
ya aplicadas, IDs, relaciones y datos existentes. Se deberán adaptar los mapeos
JPA, consultas nativas y permisos. Customer conserva su comportamiento y contexto;
el cambio de su tabla a `orders.customers` es una reorganización de persistencia.

Propuesta técnica para revisar al ejecutar la fase: conservar inicialmente
`public.outbox` y el historial de Flyway en su ubicación actual. Son tablas
técnicas, no otro contexto de negocio. El conector actual filtra `public.outbox`
y sus permisos están ligados a `public`; mantener esa ubicación reduce el
impacto en CDC. Si se propone mover Outbox, deberá incluirse el ajuste coordinado
del conector, los permisos y la publicación, con evidencia de continuidad de eventos.

Relación de pedido y catálogo acordada:

```text
Order 1 ── N OrderLine N ── 1 Product
```

Un producto puede participar en líneas de muchos pedidos. Cada `OrderLine`
referencia al producto y conserva una instantánea del nombre y precio vigentes
al crear el pedido. Un pedido debe tener al menos una línea. No se requiere
moneda. Cada línea puede incluir varias unidades del mismo producto.
Los precios e importes se almacenan con cuatro decimales. Los pedidos existentes
antes de esta integración permanecen como históricos sin líneas; solo las
nuevas órdenes incluyen productos. La cantidad de cada línea debe ser mayor
que cero. El código de producto es
único; nombre y descripción son obligatorios y no pueden estar vacíos; el precio
debe ser mayor que cero. Productos tendrá CRUD completo en REST y GraphQL,
protegido por los permisos acordados.

El usuario confirma que los pedidos se deben eliminar de todos los ámbitos. La
eliminación debe retirar el pedido y sus líneas de la persistencia operativa y de
las proyecciones analíticas, incluida ClickHouse. Para propagarla, el sistema
publicará un evento de eliminación por Outbox/Kafka; ese evento de control puede
existir durante la entrega y no representa que el pedido siga disponible. Un
producto solo se puede eliminar cuando ninguna línea de pedido lo referencia;
en caso contrario, la operación debe rechazarse.

Permisos y API acordados:

- Productos se podrá leer y escribir mediante REST y GraphQL.
- `ORDER_READ` podrá consultar pedidos y productos.
- `ORDER_WRITE` podrá escribir productos; mantiene además las escrituras de
  pedidos que ya permite la aplicación.
- Customer conserva su contexto y comportamiento; su tabla pasa al esquema `orders`.
- La prioridad es completar y verificar el monolito modular localmente para
  practicar después el despliegue en AWS. El despliegue AWS queda fuera de esta
  iniciativa y necesitará su propio alcance/autorización.

## Decisiones autorizadas

| Fecha | Decisión | Motivo | Autorización |
| --- | --- | --- | --- |
| 2026-12-11 | Adoptar un monolito modular en un proyecto Maven con contextos de pedidos y productos y arquitectura hexagonal; la elección inicial de Kotlin gradual queda precisada por la decisión del 2026-12-15. | Evolucionar la aplicación sin introducir despliegues distribuidos. | Aprobación explícita del usuario en la conversación. |
| 2026-12-11 | Crear esta spec y el plan de iniciativa para revisión antes de comenzar cambios de código. | Mantener alcance, fases y decisiones trazables. | Aprobación explícita del usuario en la conversación. |
| 2026-12-11 | Modelar Order con una o más OrderLine; un Product puede estar en líneas de muchos pedidos; guardar nombre y precio de catálogo en cada línea al crear el pedido. | Reutilizar productos sin perder los datos comerciales históricos del pedido. | Requisitos explícitos del usuario. |
| 2026-12-11 | Exponer lectura/escritura de productos por REST y GraphQL; `ORDER_READ` consulta pedidos/productos y `ORDER_WRITE` escribe productos, conservando sus escrituras de pedidos. Mantener Customer en su ubicación actual y priorizar el monolito antes del ejercicio AWS. | Aprovechar los permisos y contratos existentes y acotar esta iniciativa al monolito. | Requisitos explícitos del usuario. |
| 2026-12-11 | No modelar moneda; permitir eliminar pedidos y bloquear la eliminación de productos referenciados por pedidos. | Requisitos explícitos del usuario y protección de referencias históricas. | Requisitos explícitos del usuario. |
| 2026-12-15 | Implementar Products completamente en Kotlin y mantener Orders en Java. | Acotar la adopción de Kotlin al contexto nuevo y dejar pedidos estable en Java. | Requisito explícito del usuario. |
| 2026-12-15 | Permitir varias unidades de un producto en una OrderLine; al eliminar un pedido, retirarlo de persistencia operativa y de todos los ámbitos/proyecciones mediante propagación de borrado. | Requisitos explícitos del usuario y consistencia entre almacenes. | Requisito explícito del usuario. |
| 2026-12-15 | Validar código único, nombre y descripción no vacíos, precio mayor que cero y cantidad por línea mayor que cero; ofrecer CRUD completo de Productos en REST y GraphQL. | Reglas de catálogo y pedido acordadas. | Requisito explícito del usuario. |
| 2026-12-15 | Usar una base PostgreSQL con esquemas `orders` y `products` y FK desde `orders.order_lines.product_id` a `products.products.id`, restringiendo el borrado de productos referenciados. | Separar propiedad por contexto y asegurar integridad referencial, aceptando esa dependencia entre esquemas. | Usuario: «estoy de acuerdo con que lo hagamos así, con los 2 esquemas y la clave foránea». |
| 2026-12-15 | Realizar primero el trabajo en local y revisar Compose, Flyway y las versiones de los contenedores. | Preparar un entorno reproducible antes de practicar AWS. | Solicitud explícita del usuario de revisar la configuración y los contenedores. |
| 2026-12-15 | Conservar las versiones actuales de los contenedores para el desarrollo local y aplazar las actualizaciones propuestas. | Priorizar el monolito; separar esquemas no exige actualizar imágenes. | Usuario: «podemos quedarnos con las versiones que estamos». |
| 2026-12-15 | Mantener órdenes existentes sin líneas; las órdenes nuevas reciben líneas tanto por REST como por GraphQL. Usar precisión de cuatro decimales y no agregar moneda. | Conservar los datos históricos y fijar el contrato del nuevo flujo. | Decisiones explícitas del usuario durante Fase 4. |
| 2026-12-15 | Propagar el borrado de órdenes mediante tombstone versionado en Outbox/Kafka y excluir esas versiones de la vista actual de ClickHouse. | Retirar órdenes eliminadas de todos los ámbitos manteniendo el procesamiento asíncrono. | Usuario aprobó tombstone durante Fase 4. |

## Riesgos, preguntas y decisiones pendientes

- La política operativa de retención/limpieza de eventos Outbox/Kafka requiere
  una decisión antes de definir su operación de largo plazo.
- La práctica/despliegue en AWS se hará después de esta iniciativa; no se
  incluyen despliegues ni cambios cloud aquí.

## Implementación de Fase 4

Fase completada el 2026-12-15. Orders consume `ProductCatalog` como puerto
público de Products y persiste snapshots de producto por línea, sin asociaciones
JPA entre las entidades de ambos contextos. La migración Flyway V5 crea
`orders.order_lines`, enlaza su `product_id` con `products.products.id` mediante
FK restrictiva y amplía `orders.orders.amount` a `NUMERIC(19,4)`. Las líneas
persisten cantidad, nombre y precio unitario con cuatro decimales. La creación
de pedidos por REST y GraphQL requiere líneas; las órdenes históricas no se
rellenan ni se alteran.

El borrado físico del pedido y la escritura de un evento versionado de
eliminación se realizan en la transacción de Outbox. Kafka entrega el evento a
ClickHouse, que conserva una versión tombstone (`is_deleted=1`) y la excluye de
la vista actual, incluso si llega después una versión anterior. La migración
ClickHouse V3 adapta la precisión y preserva la vista de compatibilidad.

Verificación local: respaldo previo de PostgreSQL y exportación previa de las
17 filas de ClickHouse; Flyway en V5; 16 órdenes históricas conservadas sin
líneas; 16 órdenes visibles en ClickHouse y cero tombstones históricos. Suite
completa: 87 pruebas aprobadas; `git diff --check` sin errores.

Decisión pendiente de la fase posterior: política operativa de retención y
limpieza de Outbox/Kafka.

## Cierre de Fase 5

Fase completada el 2026-12-15. Se añadió `scripts/check-module-boundaries.sh`
para verificar que Orders solo consume el puerto público de Products y que
Products no depende de Orders. La guía local del README se actualizó con el
contrato de líneas, CRUD de Productos, esquema modular, build Kotlin/Java,
migraciones PostgreSQL/ClickHouse y el recorrido local de operación.

Verificación: el chequeo modular y `docker compose config --quiet` pasaron;
`mvn -B clean verify` pasó con 87 pruebas y generó el JAR ejecutable;
`docker build -t orderapplication:phase5 .` construyó la imagen local. No se
desplegó la imagen ni se ejecutaron acciones en AWS. La preparación local del
monolito modular queda completada; el despliegue AWS tendrá alcance propio.
