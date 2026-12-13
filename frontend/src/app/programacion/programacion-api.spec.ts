import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { ProgramacionApi } from './programacion-api';

describe('ProgramacionApi', () => {
  let api: ProgramacionApi;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    api = TestBed.inject(ProgramacionApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('renueva la sesión y repite la consulta una sola vez cuando la anterior expiró', () => {
    let fueRespuesta = false;
    api.consultar('2026-12-15').subscribe(() => (fueRespuesta = true));

    http.expectOne('/api/v1/sesion').flush({ sesionId: 'sesion-1' });
    http.expectOne((r) => r.url === '/api/v1/programacion').flush(null, { status: 401, statusText: 'Unauthorized' });

    http.expectOne('/api/v1/sesion').flush({ sesionId: 'sesion-2' });
    const reintento = http.expectOne((r) => r.url === '/api/v1/programacion');
    expect(reintento.request.headers.get('X-Session-Id')).toBe('sesion-2');
    reintento.flush({ fecha: '2026-12-15', cupoDiario: 3000000, cupoDisponible: 3000000, beneficiarios: [], transferencias: [] });

    expect(fueRespuesta).toBe(true);
  });

  it('repite la transferencia con la misma Idempotency-Key tras una sesión expirada', () => {
    api.programar({ beneficiarioId: 'B-01', monto: 250000, fechaEjecucion: '2026-12-15' }, 'clave-fija').subscribe();

    http.expectOne('/api/v1/sesion').flush({ sesionId: 'sesion-1' });
    http.expectOne((r) => r.url === '/api/v1/transferencias').flush(null, { status: 401, statusText: 'Unauthorized' });

    http.expectOne('/api/v1/sesion').flush({ sesionId: 'sesion-2' });
    const reintento = http.expectOne((r) => r.url === '/api/v1/transferencias');
    expect(reintento.request.headers.get('Idempotency-Key')).toBe('clave-fija');
    reintento.flush({ transferencia: {}, cupoDisponible: 0 });
  });

  it('no reintenta cuando el error no es de sesión', () => {
    let codigo = 0;
    api.programar({ beneficiarioId: 'B-01', monto: 5000, fechaEjecucion: '2026-12-15' }, 'clave').subscribe({
      error: (error) => (codigo = error.status),
    });

    http.expectOne('/api/v1/sesion').flush({ sesionId: 'sesion-1' });
    http.expectOne((r) => r.url === '/api/v1/transferencias').flush(
      { codigo: 'MONTO_INVALIDO', campo: 'monto', mensaje: 'El monto mínimo es 10.000 COP.' },
      { status: 422, statusText: 'Unprocessable Content' },
    );

    expect(codigo).toBe(422);
  });
});
