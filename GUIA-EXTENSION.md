# Guía de extensión: cancelar una transferencia programada

Esta guía explica cómo agregar la cancelación de una transferencia programada, en el backend y en el frontend. Al cancelar, el cupo de su fecha de ejecución vuelve a quedar disponible.

Antes de empezar, lee el [README](README.md) y ejecuta las pruebas de los dos lados. Todo debe pasar antes de tocar código.

## 0. Antes de empezar: cómo funciona el cupo

El cupo **no se guarda** en ninguna columna. Se calcula cada vez, sumando las transferencias de un cliente para una fecha en los estados que consumen cupo (`PROGRAMADA` y `EJECUTADA`).

Por eso **cancelar no necesita actualizar ningún contador**. Basta con cambiar el estado: la suma deja de incluir esa transferencia y el cupo vuelve solo.

Si intentas guardar el cupo en una columna, vas a tener el mismo problema que causó el incidente del 15 de noviembre: dos peticiones leen el mismo saldo y el cupo queda negativo. Lee [INCIDENTE.md](INCIDENTE.md) si tienes dudas.

**Decisiones que tomamos para esta extensión:**
- La cancelación cambia el estado a `CANCELADA`. No se borra la fila, para conservar el historial.
- Solo se cancelan transferencias `PROGRAMADA`. Una `EJECUTADA` ya salió y una `RECHAZADA` no consume cupo.
- Un cliente no puede cancelar transferencias de otro cliente. La respuesta es 404, igual que si no existieran.

## 1. Backend

### 1.1 Agregar el estado

Archivo: [EstadoTransferencia.java](backend/src/main/java/com/ias/transferencias/programacion/domain/EstadoTransferencia.java)

```java
public enum EstadoTransferencia {
    PROGRAMADA,
    EJECUTADA,
    RECHAZADA,
    CANCELADA
}
```

No hace falta cambiar `ESTADOS_QUE_CONSUMEN` en [ReglasProducto.java](backend/src/main/java/com/ias/transferencias/programacion/ReglasProducto.java). Como `CANCELADA` no está en esa lista, ya no suma al cupo ni al tope de beneficiario nuevo.

Revisa que la columna `estado` siga siendo `EnumType.STRING`. Así Hibernate guarda el nombre y no el número.

### 1.2 Método de cambio en la entidad

Archivo: [Transferencia.java](backend/src/main/java/com/ias/transferencias/programacion/domain/Transferencia.java)

La entidad solo tiene `@Getter`, así que el cambio de estado va en un método con nombre de negocio:

```java
public void cancelar() {
    this.estado = EstadoTransferencia.CANCELADA;
}
```

No agregues `@Setter`. Si el estado se cambia con un setter, cualquier parte del código puede ponerlo en cualquier valor.

### 1.3 Buscar por id y cliente

Archivo: [TransferenciaRepository.java](backend/src/main/java/com/ias/transferencias/programacion/domain/TransferenciaRepository.java)

```java
Optional<Transferencia> findByIdAndClienteId(String id, String clienteId);
```

Es importante buscar por id **y** cliente. Si buscaras solo por id, un cliente podría cancelar la transferencia de otro.

### 1.4 Error 404

Archivo: [ApiException.java](backend/src/main/java/com/ias/transferencias/comun/ApiException.java)

Agrega un método junto a los que ya existen:

```java
public static ApiException noEncontrada(String codigo, String mensaje) {
    return new ApiException(HttpStatus.NOT_FOUND, codigo, null, mensaje);
}
```

El manejador global ya convierte cualquier `ApiException` en su respuesta JSON, así que no hay que tocar nada más.

### 1.5 Lógica de negocio

Archivo: [ProgramacionService.java](backend/src/main/java/com/ias/transferencias/programacion/ProgramacionService.java)

Agrega este método. Sigue el mismo patrón de `programar`:

```java
@Transactional
public CancelacionResponse cancelar(String clienteId, String transferenciaId) {
    // Mismo bloqueo que al programar: la cancelación y una nueva programación no leen el cupo a la vez.
    beneficiarios.bloquearPorCliente(clienteId);

    Transferencia transferencia = transferencias.findByIdAndClienteId(transferenciaId, clienteId)
            .orElseThrow(() -> ApiException.noEncontrada("TRANSFERENCIA_INEXISTENTE",
                    "La transferencia no existe para este cliente."));

    if (transferencia.getEstado() != EstadoTransferencia.PROGRAMADA) {
        throw ApiException.reglaNegocio("TRANSFERENCIA_NO_CANCELABLE", "estado",
                "Solo se pueden cancelar transferencias programadas.");
    }

    transferencia.cancelar();
    return new CancelacionResponse(
            TransferenciaResponse.desde(transferencia),
            cupoDisponible(clienteId, transferencia.getFechaEjecucion()));
}
```

Hay dos detalles que conviene entender:
- `transferencia.cancelar()` cambia la entidad dentro de la transacción. JPA guarda el cambio al terminar el método.
- `cupoDisponible(...)` corre después del cambio y, como Hibernate hace un *flush* antes de la consulta, el cupo ya refleja la cancelación. Si quieres verificarlo, revisa la prueba de la sección 1.7.

### 1.6 Respuesta y endpoint

Crea un record con el mismo formato que `ProgramarTransferenciaResponse`:

Archivo nuevo: `backend/src/main/java/com/ias/transferencias/programacion/dto/CancelacionResponse.java`

```java
package com.ias.transferencias.programacion.dto;

public record CancelacionResponse(
        TransferenciaResponse transferencia,
        long cupoDisponible
) {
}
```

Archivo: [ProgramacionController.java](backend/src/main/java/com/ias/transferencias/programacion/ProgramacionController.java)

```java
@DeleteMapping("/transferencias/{id}")
public CancelacionResponse cancelar(@RequestAttribute(SesionInterceptor.ATRIBUTO_CLIENTE) String clienteId,
                                    @PathVariable String id) {
    return programacion.cancelar(clienteId, id);
}
```

Recuerda importar `DeleteMapping` y `PathVariable`. El endpoint queda en `DELETE /api/v1/transferencias/{id}` y responde 200 con la transferencia y el cupo nuevo.

### 1.7 Pruebas

Archivo: [ProgramacionApiTest.java](backend/src/test/java/com/ias/transferencias/programacion/ProgramacionApiTest.java)

Agrega estas pruebas. Usa los mismos helpers que las existentes (`programar`, `cuerpo`, `TestFechas`):

1. **Cancelar devuelve el cupo.** Programa 2.000.000, cancela y verifica que `cupoDisponible` vuelva a 3.000.000.
2. **Un cliente no puede cancelar la transferencia de otro.** Usa una transferencia de CLI-000731 y una sesión distinta: debe responder 404.
3. **No se puede cancelar dos veces.** La segunda cancelación debe responder 422 con `TRANSFERENCIA_NO_CANCELABLE`.
4. **No se cancela una transferencia ejecutada.** Usa `T-104` del seed (EJECUTADA) y verifica que responda 422.

Corre las pruebas:

```powershell
cd backend
.\gradlew.bat test
```

## 2. Frontend

### 2.1 Modelo y servicio

Archivo: [programacion.models.ts](frontend/src/app/programacion/programacion.models.ts)

Agrega el nuevo estado al tipo:

```ts
export type EstadoTransferencia = 'PROGRAMADA' | 'EJECUTADA' | 'RECHAZADA' | 'CANCELADA';
```

Archivo: [programacion-api.ts](frontend/src/app/programacion/programacion-api.ts)

Agrega el método. Usa `conSesion`, así la renovación de sesión funciona igual que en las otras peticiones:

```ts
cancelar(transferenciaId: string): Observable<ProgramarTransferenciaResponse> {
  return this.conSesion((sesion) =>
    this.http.delete<ProgramarTransferenciaResponse>(`/api/v1/transferencias/${transferenciaId}`, {
      headers: { [ENCABEZADO_SESION]: sesion },
    }),
  );
}
```

Como la respuesta tiene la misma forma (`transferencia` y `cupoDisponible`), reutilizamos `ProgramarTransferenciaResponse`. Si quieres un tipo propio, crea `CancelacionResponse` igual que en el backend.

### 2.2 Pantalla

Archivo: [transferencias-programadas.component.html](frontend/src/app/programacion/transferencias-programadas.component.html)

En la tabla, agrega una columna **Acciones** y un botón solo en las transferencias programadas. El `aria-label` tiene que ser único por fila, para que un lector de pantalla diga de cuál transferencia se trata:

```html
<th scope="col">Acciones</th>
...
<td>
  @if (t.estado === 'PROGRAMADA') {
    <button type="button" class="boton"
            [attr.aria-label]="'Cancelar transferencia de ' + nombreBeneficiario(t.beneficiarioId) + ' por ' + formatear(t.monto)"
            (click)="cancelar(t.id)">Cancelar</button>
  }
</td>
```

Cambia también el `colspan` de la fila vacía a 5, porque la tabla ahora tiene cinco columnas.

Archivo: [transferencias-programadas.component.ts](frontend/src/app/programacion/transferencias-programadas.component.ts)

```ts
cancelar(transferenciaId: string): void {
  if (!confirm('¿Cancelar esta transferencia? Se libera su cupo para esa fecha.')) {
    return;
  }
  this.api.cancelar(transferenciaId).subscribe({
    next: (respuesta) => {
      this.mostrarAviso(`Transferencia cancelada. Cupo disponible: ${this.formatear(respuesta.cupoDisponible)}.`, false);
      this.cargar();
    },
    error: () => this.mostrarAviso('No pudimos cancelar la transferencia. Intenta de nuevo.', true),
  });
}
```

Usamos `confirm` porque es el cuadro nativo del navegador y los lectores de pantalla lo anuncian bien. Si quieres un diálogo propio, debe devolver el foco al botón al cerrarse.

### 2.3 Pruebas

Archivo: [transferencias-programadas.component.spec.ts](frontend/src/app/programacion/transferencias-programadas.component.spec.ts)

Agrega dos pruebas, con los helpers que ya existen (`montarPantalla`, `http`):

1. **El botón Cancelar aparece solo en transferencias programadas.** Carga una respuesta con una transferencia `PROGRAMADA` y otra `EJECUTADA`, y verifica que solo la primera tenga botón.
2. **Cancelar actualiza la lista y el cupo.** Haz un stub de `window.confirm` para que devuelva `true`, pulsa el botón, responde el DELETE y verifica el aviso y que se vuelva a pedir la programación.

También agrega la fila con el botón a la revisión de accesibilidad: axe debe seguir sin infracciones.

Corre las pruebas:

```powershell
cd frontend
npm test
```

## 3. Verificación de punta a punta

1. Levanta el backend y el frontend como indica el README.
2. Programa una transferencia en la pantalla.
3. Pulsa Cancelar y acepta el cuadro de confirmación. El aviso debe decir el cupo disponible después de la cancelación, y la fila debe quedar con estado `CANCELADA`.
4. Repite la cancelación desde la línea de comandos. Debe responder 422:

```powershell
curl.exe --% -i -X DELETE "http://localhost:8080/api/v1/transferencias/T-XXXXXXXX" -H "X-Session-Id: sesion-demo-cli-000731"
```

Reemplaza `T-XXXXXXXX` por el id de la transferencia. La primera vez responde 200 y la segunda 422.

## 4. Errores comunes

- **Guardar el cupo en una columna.** Vuelve a causar el cupo negativo del incidente. El cupo siempre se calcula.
- **Borrar la fila.** Se pierde el historial. Cambia el estado.
- **Olvidar `CANCELADA` en el tipo del frontend.** TypeScript no avisa si el backend devuelve un valor que no está en el tipo, así que revisa que coincidan.
- **Buscar por id sin cliente.** Permite cancelar transferencias ajenas.
- **Usar `localStorage` para recordar la cancelación pendiente.** Está prohibido por la norma del banco. Si necesitas recordarla, usa la memoria de la aplicación.
- **Botones con el mismo `aria-label`.** Un lector de pantalla no distingue entre filas.

## 5. Lista de verificación final

- [ ] `EstadoTransferencia` tiene `CANCELADA` y `ESTADOS_QUE_CONSUMEN` no lo incluye.
- [ ] La cancelación no toca ningún contador de cupo.
- [ ] La búsqueda es por id **y** cliente.
- [ ] Hay pruebas para cupo devuelto, cliente ajeno, doble cancelación y transferencia ejecutada.
- [ ] El botón solo aparece en transferencias programadas, con `aria-label` único.
- [ ] `npm test` y `gradlew test` pasan.
- [ ] El README sigue describiendo los comandos correctos.
