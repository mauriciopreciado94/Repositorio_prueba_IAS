# Registro de decisiones — DS-FS-20261119-hqqc
Inicio: 16:18 · Fin de la Parte 1: 17:02 (último commit de la parte: `04c7221`, el README del backend) · Fin: 18:01

> **Nota sobre las horas.** Las horas de inicio y de fin de la Parte 1 salen de la fecha de autor de los commits y de la hora de la primera pregunta del documento. Los commits se reescribieron para cambiar mensajes, pero las fechas de autor originales se conservan.

## Supuestos

| # | Supuesto | Por qué lo asumí | Qué cambiaría si es falso |
|---|---|---|---|
| S-01 | La lista de festivos colombianos se calcula con la Ley Emiliani y la Pascua. | El enunciado no trae festivos y calcularlos evita mantener una tabla por año. | Si el banco exige una lista oficial, cambiar `CalendarioColombia` por esa lista. |
| S-02 | «Hoy» es el día en `America/Bogota`. | La regla de fechas es colombiana y el servidor puede correr en UTC. | Si el banco usa otra zona, cambiar `ZONA_COLOMBIA` en un solo lugar. |
| S-03 | El tope de 500.000 COP para beneficiario recién inscrito suma lo creado dentro de las primeras 24 h desde la inscripción. | El enunciado no dice si suma lo programado en esa ventana o lo vigente. | Si suma lo vigente, cambiar la consulta `sumarPorBeneficiarioEntre`. |
| S-04 | La respuesta del POST incluye `cupoDisponible` dentro de un objeto con `transferencia`. | El enunciado dice «el campo cupoDisponible actualizado», sin formato exacto. | Si el contrato pide el campo en el nivel superior, mover el campo. |
| S-05 | Una misma `Idempotency-Key` con el mismo cuerpo devuelve la transferencia original con 201. | El enunciado no define la respuesta a un reintento. | Si debe responder 200, cambiar el código de estado del reintento. |
| S-06 | El concepto se recorta con `trim()` antes de guardarlo, y un concepto vacío se guarda como nulo. | El enunciado dice «texto libre opcional». | Si el banco quiere conservar espacios, quitar el `trim()`. |
| S-07 | La sesión demo de CLI-000731 es la única; el endpoint `POST /api/v1/sesion` crea sesiones nuevas para ese cliente. | La autenticación real está fuera del corte. | Con autenticación real, reemplazar el interceptor y el endpoint. |
| S-08 | El cupo, el tope y las fechas se validan con la hora del servidor. | No hay otra fuente de tiempo en el corte. | Si el reloj del servidor se desfasa, las reglas de fecha se mueven. |

## Decisiones

### D-01 Spring Boot 4.2 y no 3.x
- **Tema:** stack
- **Contexto:** pediste Spring Boot 3. Al revisar el Initializr, la línea 3.5 ya no recibía parches de código abierto desde junio de 2026.
- **Alternativas consideradas:**
  - *3.5.x:* lo que pediste, pero sin parches OSS y con soporte comercial hasta 2032. Para una prueba que se evalúa, es una decisión difícil de defender.
  - *4.1.x:* soporte OSS hasta julio de 2027.
  - *4.2.x:* la más nueva, soporte OSS hasta diciembre de 2027.
- **Decisión:** Spring Boot 4.2.0 con Java 21.
- **Por qué:** es la línea con más soporte y el código no usa nada específico de 3.x. Lo acordamos contigo antes de generar el proyecto.
- **Consecuencias y trade-offs:** gano soporte; sacrifico que la versión no es la que pediste. Algunos paquetes cambiaron de nombre en Boot 4, por ejemplo `AutoConfigureMockMvc`.
- **Dónde se ve:** [backend/build.gradle](backend/build.gradle).

### D-02 Gradle con wrapper y no Maven
- **Tema:** stack
- **Contexto:** pediste Gradle. No hay Maven ni Gradle globales en el equipo.
- **Alternativas consideradas:** Maven (más verboso para una prueba corta) y Gradle sin wrapper (obliga a instalarlo).
- **Decisión:** Gradle 9.9.4 con wrapper en el repositorio.
- **Por qué:** cualquiera clona el repositorio y corre `gradlew.bat` sin instalar nada.
- **Consecuencias:** el primer arranque descarga dependencias (unos minutos).
- **Dónde se ve:** [backend/gradlew.bat](backend/gradlew.bat).

### D-03 H2 en memoria con `ddl-auto=create-drop`, sin Flyway
- **Tema:** datos
- **Contexto:** pediste no agregar bases externas.
- **Alternativas consideradas:**
  - *H2 con archivo:* persiste entre reinicios, pero deja datos entre pruebas.
  - *Testcontainers con PostgreSQL u Oracle:* más fiel al motor real, pero exige Docker y más tiempo.
  - *Flyway:* migraciones versionadas, correctas para producción, pero innecesarias para un corte que se recrea en cada arranque.
- **Decisión:** H2 en memoria, con Hibernate creando el esquema al arrancar.
- **Por qué:** cero infraestructura y datos de ejemplo cargados en cada arranque.
- **Consecuencias y trade-offs:** H2 no decide planes de consulta igual que Oracle o SQL Server. Lo registro en [INCIDENTE.md](INCIDENTE.md) y en [RIESGOS.md](RIESGOS.md) (R-01). Sin Flyway no hay historial de migraciones; es deuda para producción.
- **Dónde se ve:** [application.properties](backend/src/main/resources/application.properties).

### D-04 Lombok solo en entidades; DTOs como records
- **Tema:** patrón
- **Contexto:** pediste usar librerías para ahorrar código, pero con cuidado.
- **Alternativas consideradas:** `@Data` en todo (oculta `equals`, `hashCode` y `toString` de entidades JPA y puede causar problemas con relaciones), o escribir todo a mano.
- **Decisión:** `@Getter`, `@Builder` y constructores en las entidades; records de Java para los DTO.
- **Por qué:** los records ya son inmutables y no necesitan Lombok. En las entidades, evitar `@Data` previene errores con relaciones perezosas.
- **Consecuencias:** las entidades no tienen setters. El cambio de estado va en métodos con nombre de negocio.
- **Dónde se ve:** [Transferencia.java](backend/src/main/java/com/ias/transferencias/programacion/domain/Transferencia.java), [TransferenciaResponse.java](backend/src/main/java/com/ias/transferencias/programacion/dto/TransferenciaResponse.java).

### D-05 Bloqueo pesimista sobre los beneficiarios del cliente
- **Tema:** datos y concurrencia
- **Contexto:** el enunciado exige que ninguna combinación de peticiones simultáneas supere el cupo. El incidente fue una lectura de cupo sin serializar.
- **Alternativas consideradas:**
  - *Bloqueo optimista con `@Version` en la transferencia:* bajo carga del doble clic, muchas peticiones fallan y hay que reintentar.
  - *Aislamiento SERIALIZABLE:* correcto, pero más costoso y depende del motor.
  - *Tabla de cupo por cliente y fecha:* correcta, pero agrega una tabla que el enunciado no pide.
  - *Bloqueo sobre la tabla de beneficiarios del cliente:* lo que elegí.
- **Decisión:** `SELECT ... FOR UPDATE` sobre los beneficiarios del cliente, antes de leer el cupo.
- **Por qué:** serializa las programaciones de un mismo cliente sin tablas nuevas, y el bloqueo no afecta a otros clientes. La prueba con 40 hilos muestra que sin el bloqueo se aceptan 10 transferencias de 1.000.000 cuando solo caben 3.
- **Consecuencias y trade-offs:** las programaciones de un mismo cliente van en fila. Es aceptable porque un cliente no programa decenas de transferencias por segundo. Riesgo R-03 y R-04.
- **Dónde se ve:** [BeneficiarioRepository.java](backend/src/main/java/com/ias/transferencias/programacion/domain/BeneficiarioRepository.java), [ProgramacionConcurrenciaTest.java](backend/src/test/java/com/ias/transferencias/programacion/ProgramacionConcurrenciaTest.java).

### D-06 El cupo se calcula con `SUM`, no se guarda en una columna
- **Tema:** datos
- **Contexto:** el cupo negativo del incidente nació de un contador desincronizado.
- **Alternativas consideradas:** una columna `cupo_consumido` por cliente y fecha, actualizada en cada operación. Más rápida de leer, pero cada escritura tiene que coincidir con la suma.
- **Decisión:** `SUM(monto)` de las transferencias del cliente y la fecha en estado `PROGRAMADA` o `EJECUTADA`.
- **Por qué:** no hay forma de desincronizarse. Cancelar en el futuro solo cambia el estado.
- **Consecuencias y trade-offs:** la suma se hace en cada consulta, lo que depende del índice de D-07.
- **Dónde se ve:** [TransferenciaRepository.java](backend/src/main/java/com/ias/transferencias/programacion/domain/TransferenciaRepository.java) (`sumarCupo`).

### D-07 Índice `(cliente_id, fecha_ejecucion, estado)`
- **Tema:** datos y rendimiento
- **Contexto:** la consulta de cupo filtra por cliente y fecha. En el incidente, el índice existente era por estado y casi no filtraba.
- **Alternativas consideradas:** índice solo por fecha (tendría demasiadas filas por día), índice solo por cliente (sin la fecha, arrastra todas las transferencias del cliente), índice por estado (lo que ya tenía el módulo actual).
- **Decisión:** índice compuesto en ese orden. El cliente va primero porque es el filtro más selectivo.
- **Por qué:** cada consulta lee las filas de un cliente en una fecha.
- **Consecuencias y trade-offs:** las escrituras pagan un índice más. Pendiente: confirmar el plan en el motor del banco (R-01).
- **Dónde se ve:** [Transferencia.java](backend/src/main/java/com/ias/transferencias/programacion/domain/Transferencia.java).

### D-08 Idempotencia con restricción única y huella del cuerpo
- **Tema:** datos y API
- **Contexto:** el reintento automático de la banca web creó duplicados en el incidente.
- **Alternativas consideradas:**
  - *Guardar la respuesta completa del primer intento:* sirve, pero duplica datos.
  - *Clave global, no por cliente:* permite colisiones entre clientes.
  - *Sin huella del cuerpo:* una clave reutilizada con datos distintos devolvería una transferencia equivocada.
- **Decisión:** restricción única `(cliente_id, idempotency_key)` y una huella SHA-256 de los campos del cuerpo. Misma clave y misma huella devuelven la transferencia original. Misma clave con otra huella responde 409.
- **Por qué:** la base hace cumplir la unicidad, no el código.
- **Consecuencias y trade-offs:** el reintento devuelve el cupo **actual**, no el de cuando se creó. Es una decisión que se puede discutir. No guardamos la respuesta completa.
- **Dónde se ve:** [ProgramacionService.java](backend/src/main/java/com/ias/transferencias/programacion/ProgramacionService.java) (`reintento`, `huella`).

### D-09 Errores de validación como 422 con código de negocio
- **Tema:** API
- **Contexto:** el contrato pide 422 con `codigo`, `campo` y `mensaje`, y 400 para una fecha inválida en el GET.
- **Alternativas consideradas:** 400 para todo (no sigue el contrato) y un código genérico para todos los campos (la pantalla no sabría a qué campo asociar el error).
- **Decisión:** `@Valid` en el cuerpo y un manejador que traduce cada campo a su código de negocio. La fecha de la consulta, que va en la URL, sigue en 400.
- **Por qué:** la pantalla necesita el campo para mostrar el error junto a él.
- **Consecuencias:** la traducción campo→código vive en un solo método de [ManejadorErrores.java](backend/src/main/java/com/ias/transferencias/comun/ManejadorErrores.java).
- **Dónde se ve:** [ManejadorErrores.java](backend/src/main/java/com/ias/transferencias/comun/ManejadorErrores.java).

### D-10 Calendario de festivos calculado y no tabla fija
- **Tema:** diseño
- **Contexto:** las fechas de ejecución deben ser días hábiles, y el enunciado no trae festivos.
- **Alternativas consideradas:** tabla por año (hay que mantenerla) y una librería de festivos (dependencia nueva para una sola regla).
- **Decisión:** algoritmo propio con fechas fijas, Ley Emiliani y Pascua. Comprobado contra los 18 festivos de 2026.
- **Por qué:** funciona para cualquier año sin mantenimiento. Así no hay que tocar código cada enero.
- **Consecuencias y trade-offs:** si cambia la ley, hay que cambiar el algoritmo. Lo registro como R-08 junto con la copia del frontend.
- **Dónde se ve:** [CalendarioColombia.java](backend/src/main/java/com/ias/transferencias/calendario/CalendarioColombia.java).

### D-11 Reloj inyectado con `Clock`
- **Tema:** pruebas
- **Contexto:** las reglas de fechas y la sesión dependen de «ahora».
- **Alternativas consideradas:** `LocalDate.now()` directo (las pruebas dependen del día en que se corran) y mockear métodos estáticos (frágil).
- **Decisión:** `Clock` como bean, y en las pruebas de sesión un reloj manual que avanza a voluntad.
- **Por qué:** la prueba de expiración de cinco minutos corre al instante.
- **Dónde se ve:** [RelojConfig.java](backend/src/main/java/com/ias/transferencias/config/RelojConfig.java), [SesionServiceTest.java](backend/src/test/java/com/ias/transferencias/sesion/SesionServiceTest.java).

### D-12 Sesión simulada con encabezado `X-Session-Id` y expiración por inactividad
- **Tema:** seguridad
- **Contexto:** la autenticación está fuera del corte, pero el glosario exige expirar la sesión a los cinco minutos de inactividad.
- **Alternativas consideradas:**
  - *Cookie HttpOnly, Secure, SameSite=Strict:* es lo que exige la norma del banco. Requiere HTTPS y un flujo de cookies que el corte no tiene.
  - *JWT:* sin estado en servidor, pero agrega firma, expiración y revocación sin que el enunciado lo pida.
  - *Spring Security:* completo, pero excesivo para un corte.
- **Decisión:** encabezado `X-Session-Id` con sesiones en memoria. Cada petición autenticada renueva la actividad.
- **Por qué:** es lo mínimo que permite probar la expiración de punta a punta.
- **Consecuencias y trade-offs:** **no cumple la norma de cookies.** Lo registro como R-06. La pantalla no guarda la sesión en el navegador: solo la conserva en memoria del servicio.
- **Dónde se ve:** [SesionService.java](backend/src/main/java/com/ias/transferencias/sesion/SesionService.java), [SesionInterceptor.java](backend/src/main/java/com/ias/transferencias/sesion/SesionInterceptor.java).

### D-13 Endpoint `POST /api/v1/sesion` para renovar la sesión
- **Tema:** API
- **Contexto:** sin él, la pantalla no puede recuperarse de la expiración. Pedí la aprobación explícita antes de agregarlo.
- **Alternativas consideradas:** reiniciar la API para reactivar la sesión (no permite probar el flujo) y dejar la expiración sin recuperación (la pantalla quedaría bloqueada).
- **Decisión:** endpoint mínimo que crea una sesión nueva para CLI-000731, fuera del interceptor.
- **Por qué:** permite probar el caso que pide el enunciado: la sesión expira con el formulario a medio llenar.
- **Consecuencias:** cualquier cliente puede crear sesiones para CLI-000731. Solo existe porque la autenticación real está fuera del corte. Hay que quitarlo al integrar la autenticación.
- **Dónde se ve:** [SesionController.java](backend/src/main/java/com/ias/transferencias/sesion/SesionController.java).

### D-14 Datos sensibles: solo los últimos cuatro dígitos salen del servidor
- **Tema:** seguridad
- **Contexto:** el enunciado exige que la cuenta completa no salga del servidor ni aparezca en los logs.
- **Alternativas consideradas:** cifrar la cuenta en la base (lo mejor para producción, pero exige gestión de claves) o guardarla en claro y solo recortar la respuesta (lo que elegí para el corte).
- **Decisión:** la respuesta solo expone `cuentaFinal`. La entidad no tiene `toString`, así que no se imprime en logs.
- **Por qué:** cumple el requisito del enunciado sin gestionar claves.
- **Consecuencias y trade-offs:** la cuenta sigue en claro en la base, lo que es deuda (R-07). No hay prueba automática de los logs.
- **Dónde se ve:** [BeneficiarioResponse.java](backend/src/main/java/com/ias/transferencias/programacion/dto/BeneficiarioResponse.java).

### D-15 Sin consola de H2 y sin `open-in-view`
- **Tema:** seguridad y rendimiento
- **Contexto:** el starter de la consola de H2 deja una ruta web abierta.
- **Alternativas consideradas:** dejar la consola solo en el perfil de desarrollo (complica la configuración) o quitarla.
- **Decisión:** quité `spring-boot-h2console`. Desactivé `open-in-view` para que las consultas perezosas no se ejecuten en la capa web.
- **Por qué:** una consola de base de datos expuesta en un banco es un riesgo, aunque sea local.
- **Dónde se ve:** [build.gradle](backend/build.gradle), [application.properties](backend/src/main/resources/application.properties).

### D-16 Angular 22 y no 20 ni 19
- **Tema:** stack frontend
- **Contexto:** pediste Angular 19 con Node 22. Después pediste no instalar otro Node. Angular 20 no documenta soporte para Node 26.
- **Alternativas consideradas:**
  - *Angular 19 con Node 22 portable:* lo que pediste al principio, pero la carpeta portable habría sido una instalación extra.
  - *Angular 20 con Node 22 portable:* mismo problema de instalación.
  - *Angular 20 con Node 26:* sin soporte oficial.
  - *Angular 22 con Node 26:* soportado y sin instalar nada más.
- **Decisión:** Angular 22.3 con Node 26.15.
- **Por qué:** es la única opción soportada sin instalar otro Node. Borré el Node 22 portable.
- **Consecuencias y trade-offs:** es la versión más nueva, con menos material de estudio para un principiante en Angular.
- **Dónde se ve:** [frontend/package.json](frontend/package.json).

### D-17 Vitest como runner de pruebas y no Karma
- **Tema:** pruebas frontend
- **Contexto:** elegiste Karma con base en Angular 19, donde era el default.
- **Alternativas consideradas:** Karma con Chrome (lo que elegiste; en Angular 22 no es el default) y Vitest con jsdom (default del CLI).
- **Decisión:** Vitest, el runner por defecto de Angular 22.
- **Por qué:** no agregué configuración de Karma para una versión que no lo trae por defecto.
- **Consecuencias y trade-offs:** las pruebas corren en jsdom, no en un navegador real. Por eso el contraste no se puede medir ahí (ver D-24).
- **Dónde se ve:** [angular.json](frontend/angular.json).

### D-18 Componentes standalone, signals y formularios reactivos
- **Tema:** patrón
- **Contexto:** eres principiante en Angular y debes poder explicar el código.
- **Alternativas consideradas:** NgModules (más código ceremonial) y formularios basados en plantilla (menos control de validación).
- **Decisión:** componentes standalone, signals para el estado y formularios reactivos para validar.
- **Por qué:** es el estilo recomendado en Angular 22 y mantiene el código directo.
- **Dónde se ve:** [transferencias-programadas.component.ts](frontend/src/app/programacion/transferencias-programadas.component.ts).

### D-19 Proxy de Angular hacia la API y no CORS en el backend
- **Tema:** arquitectura
- **Contexto:** el frontend corre en el puerto 4200 y la API en el 8080.
- **Alternativas consideradas:** habilitar CORS en el backend (abre la API a cualquier origen configurado) y una URL absoluta en el frontend (acopla el código al puerto).
- **Decisión:** `proxy.conf.json` reenvía `/api` al backend durante el desarrollo.
- **Por qué:** el navegador ve un solo origen. No cambia el backend.
- **Consecuencias:** en producción habrá que resolver el mismo problema con un proxy del servidor. No lo hice porque no hay despliegue.
- **Dónde se ve:** [proxy.conf.json](frontend/proxy.conf.json).

### D-20 Validación duplicada en el cliente con mensajes iguales al servidor
- **Tema:** diseño
- **Contexto:** el enunciado pide validación coherente en cliente y servidor.
- **Alternativas consideradas:** validar solo en el servidor (la pantalla espera a la respuesta) y un endpoint de validación (una petición extra por campo).
- **Decisión:** replicar las reglas y el calendario en TypeScript, con los mismos mensajes. El servidor sigue siendo la última palabra.
- **Por qué:** el usuario ve el error antes de enviar, sin esperar la red.
- **Consecuencias y trade-offs:** hay dos copias de las reglas (R-08). La regla de tope de beneficiario nuevo no se valida en el cliente, porque no tiene el historial completo.
- **Dónde se ve:** [reglas-programacion.ts](frontend/src/app/programacion/reglas-programacion.ts), [calendario-colombia.ts](frontend/src/app/calendario/calendario-colombia.ts).

### D-21 Borrador en memoria, sin storage
- **Tema:** seguridad y experiencia de usuario
- **Contexto:** la norma prohíbe `localStorage`, `sessionStorage`, `IndexedDB` y cookies ajenas a la sesión, y el enunciado pide no perder lo escrito cuando la sesión expira.
- **Alternativas consideradas:**
  - *`sessionStorage`:* prohibido por la norma.
  - *Borrador en el servidor con un endpoint nuevo:* no lo pide el enunciado y no tenía sentido agregar otro endpoint después de la aprobación de D-13.
  - *Borrador en memoria del servicio de Angular:* lo que elegí.
- **Decisión:** `BorradorProgramacion` es un servicio singleton con una signal. Sobrevive a que la sesión expire.
- **Por qué:** cumple la norma y resuelve el caso de la sesión expirada.
- **Consecuencias y trade-offs:** si se recarga la página, se pierde lo escrito. El 18 % de abandonos puede seguir ocurriendo en ese caso (R-10).
- **Dónde se ve:** [borrador-programacion.ts](frontend/src/app/programacion/borrador-programacion.ts).

### D-22 Renovación silenciosa de sesión con un solo reintento
- **Tema:** arquitectura frontend
- **Contexto:** cuando la sesión expira, la pantalla debe recuperarse sin perder lo escrito.
- **Alternativas consideradas:** mostrar un login (la autenticación real está fuera del corte) y reintentar en bucle (puede saturar al servidor).
- **Decisión:** ante un 401, pedir una sesión nueva y repetir la petición una sola vez. En los POST se reenvía con la misma `Idempotency-Key`.
- **Por qué:** un 401 significa que el servidor no procesó la petición, así que repetirla es seguro. Con la misma clave, aunque sí se hubiera procesado, no se duplica.
- **Dónde se ve:** [programacion-api.ts](frontend/src/app/programacion/programacion-api.ts).

### D-23 Idempotency-Key por intento y sin reintento automático de POST
- **Tema:** API y frontend
- **Contexto:** el reintento automático de la banca web causó los duplicados del incidente.
- **Alternativas consideradas:** una clave por formulario (si el usuario cambia los datos, el servidor responde 409) y reintentos automáticos con la misma clave (lo que causó el incidente cuando la clave no existía).
- **Decisión:** la clave se genera al enviar y se conserva mientras el cuerpo no cambie. Si el servidor responde con un error definitivo, la clave se libera. El frontend **no** reintenta solo: si no hubo respuesta, el usuario vuelve a enviar.
- **Por qué:** un reenvío manual con la misma clave es seguro, y el usuario sabe cuándo hace clic.
- **Dónde se ve:** [transferencias-programadas.component.ts](frontend/src/app/programacion/transferencias-programadas.component.ts) (`enviar`, `gestionarError`).

### D-24 Accesibilidad: validación al salir del campo, errores junto al campo y revisión automática
- **Tema:** accesibilidad
- **Contexto:** WCAG 2.2 AA es requisito, y la pantalla la usan clientes con lector de pantalla y con teclado.
- **Decisiones concretas:**
  - Cada campo tiene `label`, `aria-invalid` y `aria-describedby` que apunta al error y a la ayuda.
  - El foco pasa al primer campo con error.
  - El aviso de resultado es una región `role="status"` que ya existe al cargar la página.
  - Los botones miden al menos 44 px de alto.
  - Revisión automática con axe sobre la pantalla con datos y con errores visibles.
- **Contraste, revisado a mano:** no lo mide axe en jsdom. Calculé la proporción WCAG de cada par de colores:

  | Par | Proporción | Mínimo |
  |---|---|---|
  | Texto principal `#1f2933` sobre blanco | 14,76:1 | 4,5:1 |
  | Ayuda `#3e4c59` sobre blanco | 8,81:1 | 4,5:1 |
  | Error `#b42318` sobre blanco | 6,57:1 | 4,5:1 |
  | Aviso de éxito `#1d5f2e` sobre blanco | 7,70:1 | 4,5:1 |
  | Botón blanco sobre `#1a4fb8` | 7,36:1 | 4,5:1 |
  | Botón deshabilitado blanco sobre `#52647a` | 6,06:1 | 4,5:1 |
  | Borde del campo `#7b8794` sobre blanco | 3,66:1 | 3:1 (no textual) |
  | Indicador de foco `#1a4fb8` sobre blanco | 7,36:1 | 3:1 |

- **Alternativas consideradas:** Playwright con axe en un navegador real (más fiel, pero más lento y más trabajo de configuración) y solo revisión manual (no es repetible).
- **Por qué:** axe se corre en cada prueba y el contraste se calculó con la fórmula de WCAG.
- **Consecuencias y trade-offs:** axe no cubre los lectores de pantalla reales ni Firefox y Edge (R-11).
- **Dónde se ve:** [transferencias-programadas.component.html](frontend/src/app/programacion/transferencias-programadas.component.html), [transferencias-programadas.component.css](frontend/src/app/programacion/transferencias-programadas.component.css).

### D-25 Pruebas de concurrencia y rendimiento fuera de la suite normal
- **Tema:** pruebas
- **Contexto:** la prueba de rendimiento genera 50.000 transferencias y tarda decenas de segundos.
- **Alternativas consideradas:** incluirla en `test` (lenta para cada cambio) y un proyecto separado (más configuración).
- **Decisión:** la etiqueta `rendimiento` la saca de `test`. Se corre con la tarea `gradlew rendimiento`. La concurrencia sí va en `test`, porque es rápida.
- **Por qué:** `test` debe ser rápido para usarse en cada cambio.
- **Dónde se ve:** [build.gradle](backend/build.gradle), [RendimientoTest.java](backend/src/test/java/com/ias/transferencias/programacion/RendimientoTest.java).

### D-26 Cancelación documentada y no implementada
- **Tema:** alcance
- **Contexto:** la Parte 3 pide dejar lista la extensión para cancelar, en ambas capas, sin mi ayuda.
- **Alternativas consideradas:** implementar la cancelación (fuera de lo que pide la Parte 3) o solo describirla.
- **Decisión:** escribí la guía completa en [GUIA-EXTENSION.md](GUIA-EXTENSION.md), con código y pruebas, sin implementarla.
- **Por qué:** así se valida que la guía es suficiente para que otro la siga.
- **Dónde se ve:** [GUIA-EXTENSION.md](GUIA-EXTENSION.md).

## Verificación: qué probé y qué no

**Probé:**
- Backend: 14 pruebas pasan con `gradlew test`. Cubren las reglas de negocio, la idempotencia, la expiración de sesión, el calendario y la concurrencia.
- Concurrencia: retiré el bloqueo a propósito y la prueba falló (10 aceptadas en vez de 3). Lo restauré y pasa de forma repetida.
- Rendimiento: con 50.000 transferencias, 500 clientes y 20 hilos, p95 de POST = 64 ms y de GET = 48 ms. Los objetivos son 300 y 200 ms. **Medido en H2 local, sin red.**
- Frontend: 20 pruebas pasan con `npm test`. Incluyen la renovación de sesión, la misma clave en el reintento, el doble clic y la accesibilidad con axe.
- Build de producción de Angular sin advertencias.
- Prueba en navegador integrado: crear una transferencia, ver los errores junto a cada campo, y reiniciar el backend con el formulario lleno para comprobar que la sesión se renueva y lo escrito se conserva. La página no guardó nada en `localStorage`, `sessionStorage` ni cookies.

**No probé:**
- **Firefox y Edge.** El enunciado pide Chrome, Edge y Firefox. Solo probé en el navegador integrado.
- **Lectores de pantalla.** No probé con NVDA ni JAWS. La accesibilidad está verificada solo con axe y con el cálculo de contraste.
- **El motor de base de datos del banco.** No sé qué plan de ejecución elige. Es el punto más importante para cerrar el incidente (R-01).
- **Carga real.** La prueba de rendimiento es local, sin red.

**Por qué no probé lo anterior:** el tiempo de la prueba y la falta de acceso al motor del banco. Lo dejé en RIESGOS.md con una forma de verificarlo.

## Lo que dejé fuera y por qué

- **Autenticación real:** el enunciado la excluye. La sesión es simulada (D-12).
- **Cancelación de transferencias:** solo documentada en la guía (D-26). Es el ejercicio de extensión.
- **Cookies HttpOnly, Secure, SameSite=Strict:** requieren HTTPS y autenticación real (R-06).
- **Cifrado de la cuenta completa:** requiere gestión de claves. Lo dejé como riesgo (R-07).
- **Migraciones con Flyway:** innecesarias con H2 en memoria (D-03).
- **Despliegue, Docker y CI:** el enunciado no los pide.
- **Renderizado del lado del servidor:** no aporta para una pantalla autenticada.
- **Borrador en el servidor:** lo descarté por la norma de storage y por no sumar un endpoint extra (D-21).
- **Depuración de transferencias antiguas:** es parte del incidente, pero no del corte (INCIDENTE.md, sección 7).

## Si tuviera más tiempo

1. **Verificar el plan de ejecución en el motor del banco** con `EXPLAIN` y un volumen de 20 millones de filas. Es la prueba que más reduce el riesgo del incidente.
2. **Probar con Firefox y Edge**, y con NVDA o JAWS en el flujo completo.
3. **Medir el contraste en el navegador real** con una herramienta que lo calcule sobre la pantalla renderizada.
4. **Sacar la copia del calendario del frontend** y exponer la lista de festivos desde el backend (R-08).
5. **Cifrar la cuenta completa** y agregar una prueba que confirme que los logs no la contienen (R-07).
6. **Sesiones en un almacén compartido** antes de tener más de una instancia (R-05).
7. **Tiempo máximo de espera en el bloqueo de beneficiarios**, con un error controlado (R-03).
8. **Corregir `frontend/README.md`,** que sigue con el texto por defecto de Angular.
