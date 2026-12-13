# Transferencias programadas: corte vertical

Corte vertical del módulo de transferencias programadas (API + persistencia). La parte de interfaz va después.

## Requisitos

- Java 21.
- No hace falta instalar Gradle: el proyecto trae el wrapper (`gradlew.bat`).

## Backend (`backend/`)

Ejecutar la API (queda en http://localhost:8080/api/v1):

```powershell
cd backend
.\gradlew.bat bootRun
```

La base es H2 en memoria. Al arrancar se cargan los datos de ejemplo de CLI-000731 y se pierden al apagar.

Probar (pruebas de reglas, API y concurrencia):

```powershell
.\gradlew.bat test
```

Rendimiento (genera 50.000 transferencias de 500 clientes y mide el p95 con 20 hilos). Tarda unos segundos más:

```powershell
.\gradlew.bat rendimiento
```

El resultado aparece en `backend\build\test-results\rendimiento\` buscando la palabra `RENDIMIENTO`.

### Probar la API

La sesión está simulada con el encabezado `X-Session-Id`. Para CLI-000731 el valor es `sesion-demo-cli-000731`. La sesión expira tras 5 minutos sin actividad (401).

```powershell
Invoke-RestMethod "http://localhost:8080/api/v1/programacion?fecha=2026-12-15" `
  -Headers @{ "X-Session-Id" = "sesion-demo-cli-000731" }

Invoke-RestMethod -Method Post "http://localhost:8080/api/v1/transferencias" `
  -Headers @{ "X-Session-Id" = "sesion-demo-cli-000731"; "Idempotency-Key" = [guid]::NewGuid().ToString() } `
  -ContentType "application/json" `
  -Body '{"beneficiarioId":"B-01","monto":250000,"fechaEjecucion":"2026-12-15","concepto":"Mercado"}'
```

Beneficiarios de CLI-000731: `B-01`, `B-02`, `B-03` y `B-04`. La fecha de ejecución debe ser un día hábil entre mañana y dentro de 60 días; si `2026-12-15` ya no cumple, cambia la fecha en los ejemplos.

## Frontend (`frontend/`)

Requisitos: Node 26 (Angular 22 lo soporta) y el backend corriendo en el puerto 8080.

```powershell
cd frontend
npm install
npm start      # http://localhost:4200; el proxy envía /api al backend
npm test       # pruebas de reglas, servicio, pantalla y accesibilidad (axe)
npm run build  # build de producción
```

La pantalla crea sola la sesión de CLI-000731 al abrirse. Si la sesión expira, la renueva y repite la petición una vez, sin perder lo escrito en el formulario.
