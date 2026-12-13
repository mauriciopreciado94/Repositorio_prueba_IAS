# Incidente del 15 de noviembre de 2026: análisis

**Módulo:** transferencias programadas (banca web de Banco Cordillera)
**Fuente:** registro del incidente del enunciado (sección 4.1). Los datos de cliente vienen enmascarados.

## 1. Resumen

El 15 de noviembre, en la quincena, el módulo actual tuvo tiempos de respuesta de hasta 9,4 s en `POST /transferencias`. Por eso la banca web cortó a los 8 s y reintentó la petición automáticamente. Como el POST no tenía clave de idempotencia, cada reintento creó otra transferencia. Soporte recibió 1.140 reclamos: 1.012 por transferencias duplicadas y 128 por cupo disponible negativo.

**Causa raíz:** la consulta de cupo se ejecuta en cada programación y en cada consulta de la pantalla, y no tiene un índice por cliente y fecha de ejecución. Con más de 21,8 millones de filas, la consulta lee casi toda la tabla.

**Capa:** datos (persistencia). Hay dos causas que se suman en otras capas: la API no garantiza idempotencia ni valida el cupo de forma atómica, y la banca web reintenta sin clave. Las tres aparecen en el registro.

## 2. Línea de tiempo

| Hora | Evento | Lectura |
|---|---|---|
| 05:30 | Deploy de banca-web v4.2.0 (textos y estilos del botón Programar) | Cambio de presentación, sin lógica de cupo |
| 06:00 | POST p95 = 210 ms, 6 rps, pool 9/50 | Operación normal |
| 06:20 | POST p95 = 1.850 ms, 19 rps, DB CPU 58 % | Primer deterioro, con más carga |
| 06:31 | `cupo_dia` lee 21.874.310 filas en 1.912 ms | La consulta ya lee casi toda la tabla |
| 06:44:17 | `POST req=a91f`: la consulta de cupo tarda 7.880 ms | Las filas leídas son casi las mismas, pero el tiempo se cuadruplicó |
| 06:44:25 | La web: «sin respuesta en 8000 ms; reintento automático 1/1» | Aquí nace el duplicado |
| 06:44:26 | `req=a91f` termina con 201 en 9.140 ms | La web ya había cortado; el usuario no vio esa respuesta |
| 06:44:33 | `req=c07e` (el reintento) lee cupo = 2.400.000 e inserta otro 900.000 | La lectura no incluye la transferencia que acaba de insertarse |
| 06:47:10 | GET devuelve `cupoDisponible = -1.200.000` | 2.400.000 + 900.000 + 900.000 = 4.200.000; 3.000.000 − 4.200.000 = −1.200.000 |
| 06:50 | Pool 50/50, p95 = 9.400 ms, 12 % de timeouts en el cliente, 388 pares duplicados | Saturación de conexiones |
| 06:58 | DBA: el plan usa `idx_transf_estado` (estado IN PROGRAMADA, EJECUTADA); no hay índice por cliente y fecha | Causa estructural identificada |
| 07:10 | Histórico: POST p95 en quincena 1.200 ms (15-ago), 3.400 ms (30-sep), 5.100 ms (15-oct) | El deterioro empezó semanas antes |
| 09:15 | POST p95 = 240 ms, 7 rps | Con menos carga, el sistema se recupera |
| 09:30 | Reclamos acumulados: 1.140 (1.012 duplicados, 128 cupo negativo) | Impacto final |

## 3. Hipótesis evaluadas

### H1. El deploy de v4.2.0 causó el incidente: descartada

- **A favor:** el deploy fue a las 05:30 y el problema apareció después.
- **En contra:** a las 06:00 el POST tenía p95 = 210 ms, así que el deploy no degradó nada en la primera media hora. El deterioro sigue la carga y el volumen de datos, no la hora del deploy. A las 09:20 el registro dice «sin cambios de código» y el sistema ya se había recuperado a las 09:15 con 7 rps.
- **Pendiente:** el registro no muestra el diff del botón. Hay que revisar que el cambio de estilos no haya quitado el estado deshabilitado durante el envío. Es el único punto del deploy que podría afectar a los clics.

### H2. El cliente hizo doble clic en Programar: descartada como causa principal

- **A favor:** soporte atribuye el duplicado a dos clics, y 4 de los 1.140 reclamos muestran dos clics (0,35 %).
- **En contra:** 1.012 de 1.140 reclamos son duplicados, y el patrón es otro. En el caso de 06:44, la segunda petición llega 8 s después de la primera, con el mismo cuerpo, y el registro dice «reintento automático 1/1». Los 388 pares con mismo cliente, monto y fecha en menos de 60 s son ese patrón. El caso CLI-xxx093 («1 clic, 2 POST») también coincide con un reintento de la web, no con un clic del usuario.
- **Conclusión:** el doble clic puede producir duplicados, pero en el registro los duplicados los produce el reintento automático. El clic solo dispara el primer envío.

### H3. Saturación del pool de conexiones: descartada como causa, confirmada como consecuencia

- **Evidencia:** el pool estaba en 9/50 a las 06:00, con p95 de 210 ms. Llegó a 50/50 a las 06:50, cuando la latencia ya era de 9,4 s. Las conexiones se quedan ocupadas porque cada consulta de cupo tarda varios segundos.
- **Conclusión:** el pool se satura porque la consulta es lenta. Subir el tamaño del pool solo movería el cuello de botella hacia la base de datos, que ya tenía 96 % de CPU.

### H4. El volumen de tráfico por sí solo: descartada como causa única

- **Evidencia:** 19 rps dieron p95 = 1.850 ms, y 12 rps dieron 2.300 ms a las 07:30. A 7 rps a las 09:15 el p95 fue de 240 ms. El tráfico no explica por qué el costo por petición cambia tanto.
- **Conclusión:** la carga expone el problema. Lo que lo causa es el costo de la consulta.

### H5. El volumen de la tabla: causa estructural, no disparador

- **Evidencia:** la consulta de cupo lee 21.874.310 filas de una tabla de 21,9 millones, o sea casi toda la tabla. El histórico muestra que el POST de quincena pasó de 1.200 ms en agosto a 5.100 ms en octubre, con 16,1 M y 20,5 M de filas. La tabla no tiene depuración en 18 meses.
- **Conclusión:** el volumen convierte una consulta mala en una consulta insoportable. No es la causa raíz, porque con un índice adecuado el volumen no le importa a esta consulta.

### H6. Índice inadecuado: **causa raíz** (capa de datos)

- **Evidencia:**
  - El plan usa `idx_transf_estado` sobre `estado IN (PROGRAMADA, EJECUTADA)`. Casi todas las filas están en esos estados, así que el índice no filtra casi nada. Por eso la consulta termina leyendo la tabla completa.
  - No existe un índice por `cliente` y `fecha_ejecucion`, que es el filtro real de la consulta.
  - La misma consulta tarda 1.912 ms con 58 % de CPU y 7.880 ms con 96 % de CPU, leyendo casi las mismas filas. El costo sube con la concurrencia porque cada consulta recorre la tabla completa.
- **Por qué es la raíz:** si la consulta usara un índice por cliente y fecha, leería unas pocas filas por petición. Sin importar el volumen de la tabla, ni la carga ni el pool se saturarían, y el reintento de la web no llegaría a los 8 s.

### H7. Cupo negativo por lectura no atómica: causa del segundo problema (capa de servicio)

- **Evidencia:** el cupo leído en `c07e` (06:44:33) es 2.400.000, pero la transferencia de `a91f` (900.000, insertada a las 06:44:26) no aparece. Las dos programaciones validaron el cupo contra el mismo saldo. El resultado es 2.400.000 + 900.000 + 900.000 = 4.200.000 frente a un cupo de 3.000.000.
- **Límite de la evidencia:** el registro no dice si la inserción de `a91f` ya estaba confirmada cuando se leyó el cupo de `c07e`. Lo que sí muestra es que la lectura del cupo y la escritura no estaban serializadas.

### H8. Acceso indebido o fraude: descartada

- **Evidencia:** los duplicados son del mismo cliente, con el mismo monto y la misma fecha, con segundos de diferencia y el mismo patrón de reintento. No hay evidencia de terceros ni de montos fuera de lo normal.

### H9. Falla del núcleo bancario: descartada

- **Evidencia:** el incidente ocurre al programar, cuando la transferencia se registra en la tabla. El núcleo ejecuta el día de la fecha de ejecución, y no interviene en la programación.

## 4. Cadena causal

1. La tabla crece sin depuración y la consulta de cupo no tiene índice por cliente y fecha (H6, H5).
2. Cada consulta de cupo lee casi toda la tabla. Bajo carga, la CPU de la base llega a 96 % y la consulta pasa de 1,9 s a 7,9 s (H6).
3. Las conexiones se saturan y el POST supera los 8 s (H3).
4. La banca web corta a los 8 s y reintenta sin clave de idempotencia. Como ya había un primer POST en curso, se crea una segunda transferencia (H2).
5. Como la validación de cupo no está serializada con la escritura, dos programaciones leen el mismo saldo y el cupo queda negativo (H7).

## 5. Capa y responsabilidad

| Causa | Capa | Papel |
|---|---|---|
| Consulta de cupo sin índice por cliente y fecha | Datos | **Raíz** |
| Validación de cupo y escritura no atómicas | Servicio (API) | Causa del cupo negativo |
| POST sin idempotencia | API (contrato) | Permite el duplicado |
| Reintento automático sin clave | Cliente (banca web) | Dispara el duplicado |

La causa raíz está en la capa de datos. Las otras tres explican por qué el problema se convirtió en reclamos.

## 6. Qué evita el corte

| Causa del incidente | Control en el corte | Evidencia |
|---|---|---|
| Consulta sin índice | Índice `(cliente_id, fecha_ejecucion, estado)` en `transferencia`. La consulta de cupo filtra por cliente y fecha | Prueba de rendimiento con 50.000 transferencias: p95 de POST = 64 ms y de GET = 48 ms (objetivos: 300 y 200). **Medido en H2 local; no verificado en el motor del banco** |
| POST sin idempotencia | `Idempotency-Key` con restricción única `(cliente_id, idempotency_key)`. La misma clave con el mismo cuerpo devuelve la transferencia original. Con otro cuerpo responde 409 | Prueba `mismaClaveYMismoCuerpoDevuelveLaMismaTransferencia` y `mismaClaveConOtroCuerpoEsConflicto` |
| Cupo no atómico | Bloqueo pesimista de los beneficiarios del cliente antes de leer el cupo | Prueba de concurrencia: 40 peticiones simultáneas de 1.000.000 aceptan exactamente 3 (cupo de 3.000.000). Sin el bloqueo, aceptaron 10 |
| Reintento automático en la web | La pantalla nueva no reintenta el POST por su cuenta. Solo reenvía con la misma clave cuando el usuario lo pide | Prueba `reenvía con la misma Idempotency-Key si no hubo respuesta` |

### Lo que el corte no resuelve

- **Los datos históricos:** los 21,9 millones de filas del módulo actual siguen ahí. El corte no depura ni migra datos.
- **El motor real:** H2 no elige el plan de ejecución igual que Oracle o SQL Server. Hay que comprobar el plan en el motor del banco antes de dar por resuelta la causa raíz.
- **La sesión:** en el corte vive en memoria. Si hubiera varias instancias, cada una tendría sus propias sesiones.

## 7. Qué faltaría para cerrar el incidente en producción

1. Comprobar con `EXPLAIN` en el motor del banco que la consulta de cupo usa el índice nuevo.
2. Revisar el diff del botón de v4.2.0 para descartar que el estado deshabilitado se haya perdido.
3. Revisar en la banca web la configuración del reintento automático: idealmente, no reintentar POST sin clave.
4. Definir una depuración o archivado de transferencias antiguas.
