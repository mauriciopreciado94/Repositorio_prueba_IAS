# Frontend: transferencias programadas

Pantalla de transferencias programadas de CLI-000731, construida con Angular 22 (componentes standalone, signals y formularios reactivos).

Los comandos para instalar, ejecutar y probar están en el [README general](../README.md). Este archivo describe solo la estructura del código.

## Estructura

- `src/app/programacion/`: la pantalla, su formulario, el servicio que habla con la API y el borrador en memoria.
- `src/app/calendario/`: festivos de Colombia y día hábil, con el mismo cálculo que el backend.
- `src/app/programacion/reglas-programacion.ts`: validación del formulario, con los mismos mensajes que el servidor.
- `proxy.conf.json`: reenvía `/api` al backend (`http://localhost:8080`) durante el desarrollo.

## Notas

- La sesión vive solo en memoria del servicio de la API. No se guarda en `localStorage`, `sessionStorage`, `IndexedDB` ni cookies.
- Las pruebas corren con Vitest, el runner por defecto de Angular 22. La revisión de accesibilidad usa axe-core.
- No hay pruebas end-to-end configuradas.
