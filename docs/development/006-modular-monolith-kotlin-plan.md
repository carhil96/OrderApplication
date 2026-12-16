# 006 — Plan: monolito modular de pedidos y productos con Kotlin

## Referencia

- Spec: [006-modular-monolith-kotlin-spec.md](006-modular-monolith-kotlin-spec.md)

## Estado general

`completada` (2026-12-15; preparación local; AWS fuera de alcance)

La dirección de alto nivel y los requisitos de relación, snapshots, API,
permisos, eliminación de pedidos/productos y lenguaje por contexto están
autorizados. Products está implementado en Kotlin y Orders permanece en Java.
La base PostgreSQL local usa los esquemas `orders` y `products`, con FK desde
`orders.order_lines.product_id` a `products.products.id` y borrado restringido.
Las Fases 1, 2, 3, 4 y 5 están completadas.

## Revisión del entorno local — 2026-12-15

Revisión de solo lectura solicitada por el usuario. Las recomendaciones de esta
sección no equivalen a actualizaciones de imágenes ni a migraciones ejecutadas.

Decisión posterior del usuario (2026-12-15): mantener las versiones instaladas
durante el trabajo local. Las actualizaciones descritas abajo quedan aplazadas
y no son un requisito previo de la modularización. Las comprobaciones de
persistencia, migraciones y funcionamiento de CDC siguen siendo necesarias.
Revisar de nuevo las versiones antes del despliegue AWS o si una incompatibilidad
bloquea una fase; conservar versiones no elimina los límites de soporte señalados.

### Configuración y estado observados

- El archivo actual es `compose.yaml`; `docker-compose.yml` figura eliminado
  como cambio local preexistente. `docker compose config --quiet` pasó.
- Compose contiene diez servicios de infraestructura y no contiene la API.
  El README indica ejecutar OrderApplication y el Gateway desde IntelliJ. Las
  conexiones de la API a `localhost:5432` y `localhost:29092`, y de Connect a
  `kafka:9092`, corresponden a ese modelo.
- Los diez contenedores del proyecto existen y están detenidos. Sus imágenes
  declaradas coinciden con las etiquetas del Compose. No se verificaron salud,
  contenido de las bases, historial Flyway ni estado de conectores en ejecución.
- Cuatro hashes de configuración difieren (PostgreSQL, ClickHouse, Logstash y
  Keycloak). La comparación de comando, variables de Compose y healthchecks no
  encontró diferencias en esos valores; hay diferencias de representación de
  rutas/montajes. Los hashes por sí solos no justifican una actualización de imagen.
- PostgreSQL tiene el volumen nombrado `orderapplication_postgres_data` y los
  parámetros de replicación lógica (`wal_level=logical`, diez slots y senders).
  Crear dos esquemas no requiere otro servidor ni más slots por esquema.
- Kafka, ZooKeeper y ClickHouse usan volúmenes anónimos para sus datos. Elasticsearch
  no tiene un volumen de datos montado; Keycloak solo monta la importación del
  realm. Recrearlos requiere tratar expresamente la conservación de sus datos.
- Flyway ya está en `pom.xml`, incluido su módulo PostgreSQL; está habilitado,
  valida migraciones y carga `classpath:db/migration`. Hibernate usa
  `ddl-auto: validate`. Spring Boot ejecuta Flyway durante el arranque:
  [documentación de inicialización](https://docs.spring.io/spring-boot/how-to/data-initialization.html).
- La migración de ClickHouse bajo `clickhouse/migrations` indica expresamente que
  no es una migración Flyway; su evolución debe tener un procedimiento aparte.

### Ajustes propuestos para la implementación local

1. Mantener Flyway integrado en la aplicación y una secuencia común de versiones
   para PostgreSQL. Fijar `spring.flyway.default-schema: public` para conservar
   la ubicación del historial, comprobándola antes en la base existente; crear
   `orders` y `products` en nuevas migraciones con nombres de tabla calificados.
   Conservar V1/V2 y `ddl-auto: validate`. Los scripts de inicialización Docker
   no sustituyen estas migraciones sobre volúmenes existentes.
2. Conservar inicialmente `public.outbox`, su publicación y el filtro actual de
   Debezium. Crear esquemas no exige cambiar `POSTGRES_DB=appdb`, la URL JDBC ni
   publicar más puertos. Los mapeos JPA especificarán el esquema por entidad.
3. Hacer explícita la persistencia de Kafka/ZooKeeper/ClickHouse y, si se conservan
   logs o cambios manuales del realm, de Elasticsearch/Keycloak. Reutilizar o
   transferir los datos actuales antes de asignar nuevos volúmenes; añadir un
   volumen vacío no migra los datos del contenedor anterior. Preservar topics y
   offsets de Connect, coordinados con el slot PostgreSQL.
4. Reutilizar las imágenes locales actuales; evitar un `pull` general que cambie
   inadvertidamente Kafbat, etiquetado como `latest`. La propuesta de fijar su
   versión/digest queda pendiente y deberá conservar la imagen instalada. Para
   el trabajo exclusivamente local, proponer bind de puertos publicados a
   `127.0.0.1` (actualmente solo lo hace Kafbat) y montajes de configuración de
   solo lectura.
5. Documentar el arranque: infraestructura lista, aplicación ejecuta Flyway,
   publicación/permisos Outbox disponibles y conector registrado/verificado.
   Un healthcheck del worker Connect no demuestra que la tarea CDC esté funcionando.

### Revisión de versiones — actualizaciones aplazadas

Versiones y candidatos consultados el 2026-12-15; son propuestas pendientes de
validar en local, incluyendo existencia de imágenes para la arquitectura del
equipo y compatibilidad de datos. El cambio a dos esquemas no obliga por sí mismo
a actualizar todos estos servicios.

| Servicio | Etiqueta actual | Recomendación y evidencia |
| --- | --- | --- |
| PostgreSQL | `17.11` | Mantener la versión mayor 17; evaluar el parche `17.12`, listado como actual en la [política oficial](https://www.postgresql.org/support/versioning/). No hace falta otra instancia para los esquemas. |
| Kafka y ZooKeeper | Confluent `7.5.0` | Planificar actualización coordinada con CDC. Pasar a Confluent 8.x exige migrar a KRaft: [guía oficial](https://docs.confluent.io/platform/8.0/installation/faq.html). No basta cambiar la etiqueta; revisar la [matriz de soporte](https://docs.confluent.io/platform/current/installation/versions-interoperability.html) antes de elegir destino. |
| Kafka Connect / Debezium | `2.7.4.Final` | La matriz de 2.7 enumera PostgreSQL 12–16, no 17; esto no prueba incompatibilidad, pero requiere validación. Evaluar una serie actual que incluya 17; la web lista `3.7.1.Final` como estable: [versiones y matriz](https://debezium.io/releases/). Verificar Outbox SMT, offsets y slots durante el cambio. |
| ClickHouse | `23.8` | Planificar actualización hacia una LTS vigente, por ejemplo [26.8 LTS](https://clickhouse.com/blog/clickHouse-release-26-08), con ruta de actualización y datos comprobados. Las LTS tienen un año de soporte según la [política publicada](https://clickhouse.com/docs/resources/support-center/knowledge-base/setup-installation/production). |
| Elasticsearch, Logstash y Kibana | `7.17.9` | Actualización conjunta a una línea soportada. El soporte de 7.17 terminó el 15-01-2026: [ciclo oficial](https://www.elastic.co/support/eol). Revisar índices, pipeline y dashboards antes de recrearlos. |
| Keycloak | `26.7.5` | Evaluar `26.8.2`, publicada en las [releases oficiales](https://github.com/keycloak/keycloak/releases/tag/26.8.2); verificar importación del realm, issuer, JWT y permisos. |
| Kafbat | `latest` | Fijar versión/digest para que el mismo Compose sea reproducible. |

Secuencia acordada: preparar persistencia y arranque local reproducible y validar
las migraciones de esquemas con las versiones actuales. Las propuestas de
actualización se conservan como trabajo posterior, sin versiones de destino
aprobadas. Si surge un bloqueo de compatibilidad, presentar una propuesta
concreta antes de cambiar imágenes. Durante la revisión no se ejecutó `pull`,
`up`, `down`, ninguna migración ni pruebas de aplicación; solo validación de
Compose e inspecciones.

## Fases

### Fase 1 — Requisitos de productos y límites de contexto

- Estado: `completada`
- Objetivo: decidir el modelo mínimo de producto, operaciones/API, reglas y
  relación con pedidos; confirmar la ubicación de Customer.
- Alcance: especificación de comportamiento y contratos; análisis de los
  contratos actuales de pedidos y eventos; sin cambios de código.
- Componentes previstos: spec 006 y documentación de contratos existente.
- Criterios de aceptación: código único; nombre y descripción no vacíos; precio
  y cantidad por línea mayores que cero; CRUD completo REST y GraphQL;
  `ORDER_READ` lee pedidos/productos y `ORDER_WRITE` escribe productos (y
  mantiene las escrituras actuales de pedidos); relación
  Order–OrderLine–Product con al menos una línea, múltiples unidades permitidas
  y snapshots de nombre/precio; pedido eliminable de persistencia y todos los
  ámbitos/proyecciones; producto eliminable solo si no está referenciado;
  Customer conserva su contexto, con su tabla en `orders`; datos de Productos
  en `products` y FK entre líneas y productos. No se requiere moneda.
- Pruebas previstas: no aplica a esta fase de descubrimiento; definir pruebas
  de aceptación y contratos para las fases de implementación.
- Riesgos: acceso directo desde Pedidos a entidades/repositorios internos de
  Productos. La FK entre esquemas constituye un acoplamiento de datos aceptado;
  la colaboración en código se realiza mediante contratos públicos.
- Condición de cierre: requisitos de dominio y contratos funcionales acordados,
  incluidos límites y permisos.
- Resultado y evidencia: el usuario aprobó los requisitos registrados en la
  spec el 2026-12-11 y precisó cantidad por línea y eliminación integral el
  2026-12-15; el 2026-12-15 confirmó validaciones y CRUD completo. Fase cerrada
  sin decisiones de negocio pendientes.
- Decisiones autorizadas: monolito modular Maven; Products en Kotlin y Orders
  en Java;
  relación Order–OrderLine–Product y snapshots; REST/GraphQL y permisos; Customer
  permanece en su ubicación; prioridad de completar el monolito antes del
  ejercicio de despliegue AWS; no se requiere moneda; se pueden eliminar
  pedidos de todos los ámbitos; varias unidades por OrderLine; productos
  referenciados no se pueden eliminar; validaciones de producto/cantidad y CRUD
  completo REST/GraphQL; dos esquemas en la misma base con FK entre líneas y
  productos, aprobados explícitamente el 2026-12-15.

### Fase 2 — Estructura modular y arquitectura hexagonal de pedidos

- Estado: `completada`
- Objetivo: establecer límites explícitos para el contexto existente de pedidos
  con el menor cambio compatible.
- Alcance: definir paquetes por contexto y separar los casos de uso/puertos de
  los adaptadores; migrar las tablas actuales de pedidos y clientes a `orders`
  mediante una nueva versión Flyway; mantener datos, contratos y flujo Outbox.
- Componentes previstos: `OrderService`, entidades y repositorios actuales,
  REST/GraphQL, Kafka/Outbox, migración Flyway, consultas nativas, permisos,
  pruebas y configuración Spring/JPA. La preparación local usará la revisión
  de Compose anterior y acordará conservación de volúmenes antes de recrear servicios.
- Criterios de aceptación: el contexto de pedidos no depende de adaptadores de
  entrada; casos de uso no requieren Spring MVC/GraphQL; los adaptadores llaman
  a puertos de aplicación; comportamiento y contratos existentes conservados;
  límites verificables; `orders.orders` y `orders.customers` conservan IDs,
  relaciones y datos; migraciones previas intactas; JPA y SQL usan los esquemas
  correctos. Propuesta: conservar Outbox e historial Flyway en su ubicación
  actual y verificar continuidad del conector que filtra `public.outbox`.
- Pruebas previstas: pruebas de comportamiento de casos de uso y regresión
  REST/GraphQL, persistencia y eventos; migración desde datos existentes y
  arranque desde base vacía, incluyendo consulta nativa de promedio y Outbox.
  Verificar primero en local con la infraestructura Compose y la API desde el
  host; no considerar el healthcheck de PostgreSQL prueba suficiente de la migración.
- Riesgos: una reubicación amplia puede cambiar el escaneo de Spring o la
  serialización; un cambio de esquema puede romper SQL sin calificar, permisos
  o CDC. Revisar la relación Customer y la transacción Outbox.
- Condición de cierre: límites hexagonales establecidos; V3 migra datos actuales
  sin pérdida; el build, las pruebas y el arranque local con Hibernate validan
  esquema, contratos y persistencia.
- Resultado y evidencia: se reorganizó Orders en Java por dominio, aplicación,
  puertos y adaptadores de entrada/salida. REST, GraphQL, Kafka, ClickHouse y JPA
  usan los puertos y modelos del contexto; el dominio y los casos de uso no
  importan Spring, JPA ni adaptadores. La transacción de escritura conserva el
  evento Outbox dentro de la misma transacción PostgreSQL. Se añadió
  `V3__orders_schema.sql`, dejando V1/V2 intactas y moviendo las tablas existentes
  `public.orders` y `public.customers` a `orders.orders` y `orders.customers`;
  `public.outbox`, su publicación y el historial Flyway permanecen en `public`.
  En PostgreSQL 17.11 desechable, dos pruebas pasaron para migración desde V2 con
  datos y desde base vacía, verificando conservación de IDs, filas, secuencias,
  restricciones, publication y Outbox. En la appdb local se guardó antes el
  backup `/private/tmp/orderapplication-appdb-before-orders-schema.dump`; Flyway
  aplicó V3 y los conteos se conservaron (16 pedidos, 14 clientes, 34 eventos).
  La API arrancó con Kafka listeners desactivados, Hibernate validó entidades,
  `/actuator/health` respondió `UP`, y luego se detuvo el proceso temporal.
  `mvn -o -B test`: 70 pruebas, 0 fallos, 0 errores. `git diff --check` pasó.
  Compose está activo. Al ejecutar la API desde el host, Logstash registró avisos
  DNS porque el nombre `logstash` solo resuelve dentro de la red Compose; no
  impidió el arranque ni el healthcheck.
- Decisiones autorizadas: mover las tablas de negocio de Pedidos y Customer al
  esquema `orders` con migración Flyway hacia adelante; conservar Outbox,
  publicación CDC e historial Flyway en `public`; mantener Orders en Java y
  conservar contratos REST/GraphQL y eventos existentes.

### Fase 3 — Base técnica Kotlin y contexto Products

- Estado: `completada`
- Objetivo: añadir Kotlin al build Maven y entregar el primer caso de uso de
  productos tras aprobar los requisitos de Fase 1.
- Alcance: configurar compilación mixta; implementar todo el contexto Products
  en Kotlin (dominio, aplicación, adaptadores Spring y persistencia); definir
  crear `products.products` mediante Flyway y el CRUD REST/GraphQL según los
  contratos aprobados; mantener Orders en Java.
- Componentes previstos: `pom.xml`, paquetes `products`, API, repositorio,
  migración Flyway y pruebas.
- Criterios de aceptación: compilación Java/Kotlin reproducible con JDK 21;
  todo el código propio de Products está en Kotlin y usa el límite hexagonal
  acordado; invariantes validadas en dominio;
  endpoints y permisos siguen contratos aprobados; migración preserva datos
  existentes; Orders sigue en Java y no accede al repositorio ni entidad de
  Products; interoperabilidad verificada mediante contratos explícitos.
- Pruebas previstas: unitarias de dominio/casos de uso, integración de
  persistencia y API/seguridad según los endpoints elegidos.
- Riesgos: compatibilidad de Kotlin, Spring Boot 4.1.1, JPA y plugins Maven;
  futuras referencias producto-pedido requieren snapshot y política de precio.
- Condición de cierre: criterios de aceptación y comprobaciones de build pasan;
  migración revisada y sin ejecución sobre entornos externos.
- Resultado y evidencia: Products quedó implementado íntegramente en Kotlin con
  dominio, casos de uso, puertos, adaptadores REST/GraphQL y persistencia JPA.
  Se configuró compilación mixta Java/Kotlin con Kotlin 2.2.0 y destino JVM 21;
  Orders continúa en Java y no depende de la entidad ni el repositorio de Products.
  El CRUD completo aplica `ORDER_READ` para lecturas y `ORDER_WRITE` para cambios;
  las validaciones del dominio y las respuestas de error REST/GraphQL están
  cubiertas. `V4__products_schema.sql` crea `products.products` con código único,
  campos obligatorios y precio positivo. `mvn -B test` pasó: 77 pruebas, 0 fallos
  y 0 errores; se incluyeron CRUD con PostgreSQL desechable y migraciones desde
  base vacía. En la `appdb` local se guardó
  `/private/tmp/orderapplication-appdb-before-products-schema.dump`, se aplicó
  V4, la aplicación arrancó con Hibernate validando el esquema y
  `/actuator/health` respondió `UP`; después se detuvo el proceso. Se observaron
  avisos DNS de Logstash al ejecutar la aplicación desde el host, sin impedir el
  arranque. `git diff --check` pasó.
- Decisiones autorizadas: agregar Kotlin al build Maven y entregar Products en
  Kotlin con CRUD REST/GraphQL, permisos e invariantes acordadas; mantener Orders
  en Java; crear el esquema de Productos mediante Flyway V4. La FK y la
  colaboración con líneas de pedido quedan para la Fase 4.

### Fase 4 — Líneas de pedido e integración entre contextos

- Estado: `completada` (2026-12-15)
- Objetivo: validar que Orders en Java y Products en Kotlin colaboran dentro del
  monolito sin acoplarse a detalles internos.
- Alcance: implementar la colaboración entre Orders y Products por contratos
  públicos; crear `orders.order_lines` con cantidad y snapshots; añadir la FK a
  `products.products` con `ON DELETE RESTRICT`; integrar las reglas de creación
  y eliminación acordadas, incluyendo propagación de borrados. Revisar
  interoperabilidad Java/Kotlin, composición Spring y contratos/eventos.
- Componentes previstos: puertos/contratos entre contextos, OrderLine en Java,
  migración Flyway para líneas/FK, configuración Spring, adaptadores de pedidos,
  traducción de errores de integridad en Productos, Outbox/consumidores y pruebas.
- Criterios de aceptación: Orders permanece en Java y Products en Kotlin;
  comunicación mediante contratos públicos del contexto; no se comparten
  entidades ni repositorios; las líneas guardan productId y snapshots; pedidos
  nuevos requieren al menos una línea y cantidades positivas. El borrado de un
  producto referenciado falla sin borrar pedidos; el borrado de un pedido retira
  sus líneas y sus datos de las proyecciones sin borrar productos. Build mixto
  y arranque de la aplicación funcionan.
- Pruebas previstas: pruebas de contrato e integración entre contextos,
  creación/lectura de pedidos con líneas, restricciones de la FK en PostgreSQL,
  eliminación de pedidos y propagación/idempotencia de borrados en proyecciones.
- Riesgos: interoperabilidad, nullability, proxies JPA y serialización de
  valores entre Java y Kotlin; la política de retención/limpieza de eventos
  Outbox/Kafka se revisará en la fase de operación.
- Condición de cierre: límites y colaboración verificados; contratos y eventos
  existentes preservados o cambios aprobados; migraciones y pruebas locales
  satisfactorias.
- Resultado y evidencia: Orders en Java consulta el catálogo mediante el puerto
  público `ProductCatalog` de Products en Kotlin, sin compartir entidades ni
  repositorios. REST y GraphQL crean pedidos con una o más líneas; cada línea
  guarda productId, cantidad y snapshots de nombre/precio, con precisión de
  cuatro decimales. `V5__order_lines_and_product_snapshots.sql` crea
  `orders.order_lines`, aplica la FK a Productos con `ON DELETE RESTRICT` y
  amplía el importe a `NUMERIC(19,4)`. Las órdenes históricas se conservaron
  sin líneas; las nuevas requieren al menos una. El borrado de producto
  referenciado se rechaza. El borrado de pedido genera un evento versionado de
  Outbox; Kafka lo propaga como tombstone y ClickHouse marca la versión como
  eliminada y la excluye de la vista actual. La migración ClickHouse V3 eleva
  el importe a `Decimal(19,4)` y mantiene la vista de compatibilidad.
  En local se guardaron respaldos PostgreSQL y ClickHouse antes de migrar;
  Flyway quedó en V5, las 16 órdenes visibles no recibieron líneas y ClickHouse
  conserva 16 órdenes visibles con cero tombstones históricos. `mvn -B test`
  pasó: 87 pruebas, 0 fallos y 0 errores. `git diff --check` pasó.
- Decisiones autorizadas: los pedidos nuevos reciben líneas por REST y GraphQL;
  las órdenes históricas permanecen sin líneas; no se agrega moneda; importes
  y precios usan cuatro decimales; el borrado se propaga mediante tombstone
  versionado de Outbox/Kafka y filtrado en ClickHouse.

### Fase 5 — Verificación de límites y preparación de operación

- Estado: `completada` (2026-12-15)
- Objetivo: verificar el monolito modular completo y dejar actualizada la guía
  de operación local para que sirva de base al posterior ejercicio de AWS, sin
  desplegarlo.
- Alcance: comprobaciones de dependencias entre contextos, recorrido integral,
  documentación y revisión de compatibilidad; ninguna acción AWS.
- Componentes previstos: build Maven, pruebas, documentación, Dockerfile y
  Compose si se requiere compatibilidad de empaquetado.
- Criterios de aceptación: una unidad desplegable; dependencias entre contextos
  explícitas; recorridos de pedidos/productos probados; contratos y eventos
  existentes compatibles o migrados mediante decisión aprobada; instrucciones
  operativas actualizadas.
- Pruebas previstas: suite establecida por el repositorio, integración y
  comprobaciones de empaquetado/arranque local según alcance autorizado.
- Riesgos: diferencias entre local, CI y AWS; el despliegue AWS queda para una
  iniciativa posterior con alcance y autorización propios.
- Condición de cierre: evidencia revisada, límites comprobados, artefacto
  empaquetado y guía de operación local actualizada; sin despliegue AWS.
- Resultado y evidencia: `sh scripts/check-module-boundaries.sh` confirmó que
  Orders depende de Products solo a través del puerto de entrada público y que
  Products no depende de Orders. `docker compose config --quiet` pasó.
  `mvn -B clean verify` pasó con 87 pruebas, 0 fallos y 0 errores, y generó el
  JAR ejecutable. `docker build -t orderapplication:phase5 .` construyó la
  imagen local correctamente. README actualizado con la arquitectura, contratos
  REST/GraphQL vigentes, migraciones y recorrido de operación. No se modificaron
  imágenes del Compose ni se realizaron acciones en AWS.
- Decisiones autorizadas: cerrar la verificación y preparación local del
  monolito; AWS se mantiene como iniciativa posterior con autorización propia.

## Siguiente iniciativa (fuera de alcance)

Practicar el despliegue en AWS con alcance, infraestructura, seguridad y
autorización propios. La iniciativa de monolito modular concluye con el trabajo
local; no se desplegó ni publicó la imagen `orderapplication:phase5`.
