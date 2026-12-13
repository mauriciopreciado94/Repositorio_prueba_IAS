import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, map, of, switchMap, tap, throwError } from 'rxjs';

import {
  Programacion,
  ProgramarTransferenciaRequest,
  ProgramarTransferenciaResponse,
} from './programacion.models';

const ENCABEZADO_SESION = 'X-Session-Id';

/**
 * Habla con la API. La sesión vive solo en memoria: si expira (401), pide una nueva
 * y repite la petición una sola vez. La Idempotency-Key la pone quien llama,
 * así que el reintento no crea una transferencia duplicada.
 */
@Injectable({ providedIn: 'root' })
export class ProgramacionApi {
  private readonly http = inject(HttpClient);
  private sesionId: string | null = null;

  consultar(fecha: string): Observable<Programacion> {
    return this.conSesion((sesion) =>
      this.http.get<Programacion>('/api/v1/programacion', {
        params: { fecha },
        headers: { [ENCABEZADO_SESION]: sesion },
      }),
    );
  }

  programar(
    solicitud: ProgramarTransferenciaRequest,
    idempotencyKey: string,
  ): Observable<ProgramarTransferenciaResponse> {
    return this.conSesion((sesion) =>
      this.http.post<ProgramarTransferenciaResponse>('/api/v1/transferencias', solicitud, {
        headers: { [ENCABEZADO_SESION]: sesion, 'Idempotency-Key': idempotencyKey },
      }),
    );
  }

  private conSesion<T>(peticion: (sesionId: string) => Observable<T>): Observable<T> {
    const sesion$ = this.sesionId ? of(this.sesionId) : this.iniciarSesion();
    return sesion$.pipe(
      switchMap((sesionId) =>
        peticion(sesionId).pipe(
          catchError((error: HttpErrorResponse) => {
            if (error.status !== 401) {
              return throwError(() => error);
            }
            return this.iniciarSesion().pipe(switchMap((nueva) => peticion(nueva)));
          }),
        ),
      ),
    );
  }

  private iniciarSesion(): Observable<string> {
    return this.http.post<{ sesionId: string }>('/api/v1/sesion', null).pipe(
      map((respuesta) => respuesta.sesionId),
      tap((sesionId) => (this.sesionId = sesionId)),
    );
  }
}
