import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import axe from 'axe-core';

import { TransferenciasProgramadasComponent } from './transferencias-programadas.component';
import { Programacion } from './programacion.models';

const transferenciaCreada = {
  id: 'T-1',
  beneficiarioId: 'B-01',
  monto: 250000,
  fechaEjecucion: '2026-12-15',
  concepto: null,
  estado: 'PROGRAMADA',
  creadaEn: '2026-12-13T22:00:00Z',
};

describe('TransferenciasProgramadasComponent', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [TransferenciasProgramadasComponent],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function montarPantalla() {
    const fixture = TestBed.createComponent(TransferenciasProgramadasComponent);
    fixture.detectChanges();
    http.match('/api/v1/sesion').forEach((sesion) => sesion.flush({ sesionId: 'sesion-1' }));
    const consulta = http.expectOne((r) => r.url === '/api/v1/programacion');
    consulta.flush(programacion(consulta.request.params.get('fecha') ?? ''));
    fixture.detectChanges();
    return fixture;
  }

  function llenar(fixture: ReturnType<typeof montarPantalla>, valores: { beneficiarioId?: string; monto?: number | null }) {
    fixture.componentInstance.form.patchValue(valores);
    fixture.detectChanges();
  }

  function enviar(fixture: ReturnType<typeof montarPantalla>) {
    (fixture.nativeElement.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit', { cancelable: true }));
    fixture.detectChanges();
  }

  function campo<T extends HTMLElement>(fixture: ReturnType<typeof montarPantalla>, selector: string): T {
    return fixture.nativeElement.querySelector(selector) as T;
  }

  it('muestra el cupo disponible de la fecha consultada', () => {
    const fixture = montarPantalla();
    expect(fixture.nativeElement.textContent).toContain('Cupo disponible para');
    expect(fixture.nativeElement.textContent).toContain('$ 3.000.000');
  });

  it('muestra el error junto al campo cuando el monto falta al enviar', () => {
    const fixture = montarPantalla();
    llenar(fixture, { beneficiarioId: 'B-01', monto: null });
    enviar(fixture);

    expect(campo(fixture, '#error-monto').textContent).toContain('Escribe el monto');
    expect(campo<HTMLInputElement>(fixture, '#monto').getAttribute('aria-invalid')).toBe('true');
    expect(campo<HTMLInputElement>(fixture, '#monto').getAttribute('aria-describedby')).toContain('error-monto');
    http.expectNone('/api/v1/transferencias');
  });

  it('muestra en su campo el error que devuelve el servidor', () => {
    const fixture = montarPantalla();
    llenar(fixture, { beneficiarioId: 'B-01', monto: 250000 });
    enviar(fixture);

    http.expectOne('/api/v1/transferencias').flush(
      { codigo: 'CUPO_EXCEDIDO', campo: 'monto', mensaje: 'Superas el cupo diario.' },
      { status: 422, statusText: 'Unprocessable Content' },
    );
    fixture.detectChanges();

    expect(campo(fixture, '#error-monto').textContent).toContain('Superas el cupo diario.');
  });

  it('no envía dos veces si el usuario hace doble clic', () => {
    const fixture = montarPantalla();
    llenar(fixture, { beneficiarioId: 'B-01', monto: 250000 });
    enviar(fixture);
    enviar(fixture);

    const envios = http.match('/api/v1/transferencias');
    expect(envios.length).toBe(1);
    envios[0].flush({ codigo: 'CUPO_EXCEDIDO', campo: 'monto', mensaje: 'Superas el cupo diario.' }, { status: 422, statusText: 'Unprocessable Content' });
  });

  it('reenvía con la misma Idempotency-Key si no hubo respuesta', () => {
    const fixture = montarPantalla();
    llenar(fixture, { beneficiarioId: 'B-01', monto: 250000 });
    enviar(fixture);

    const primero = http.expectOne('/api/v1/transferencias');
    const clave = primero.request.headers.get('Idempotency-Key');
    primero.error(new ProgressEvent('error'));
    fixture.detectChanges();
    expect(campo(fixture, '[role="status"]').textContent).toContain('no sabemos si la transferencia se creó');

    enviar(fixture);
    const reintento = http.expectOne('/api/v1/transferencias');
    expect(reintento.request.headers.get('Idempotency-Key')).toBe(clave);
    reintento.flush(
      { transferencia: transferenciaCreada, cupoDisponible: 2750000 },
      { status: 201, statusText: 'Created' },
    );
    http.expectOne((r) => r.url === '/api/v1/programacion').flush(programacion('2026-12-15'));
    fixture.detectChanges();

    expect(campo(fixture, '[role="status"]').textContent).toContain('Transferencia programada');
  });

  it('conserva lo escrito cuando la pantalla se vuelve a montar', () => {
    const primera = montarPantalla();
    llenar(primera, { monto: 250000 });
    primera.destroy();

    const segunda = montarPantalla();
    expect(campo<HTMLInputElement>(segunda, '#monto').value).toBe('250000');
  });

  describe('accesibilidad (WCAG 2.2 AA, revisión automática)', () => {
    it('no tiene infracciones con los datos cargados', async () => {
      const fixture = montarPantalla();
      expect(await violacionesDe(fixture.nativeElement)).toEqual([]);
    });

    it('no tiene infracciones con los errores visibles', async () => {
      const fixture = montarPantalla();
      enviar(fixture);
      expect(await violacionesDe(fixture.nativeElement)).toEqual([]);
    });
  });
});

async function violacionesDe(elemento: HTMLElement): Promise<string[]> {
  const resultado = await axe.run(elemento, {
    runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21aa', 'wcag22aa'] },
    // jsdom no calcula colores reales: el contraste se revisa a mano y se documenta en DECISIONES.md.
    rules: { 'color-contrast': { enabled: false } },
  });
  return resultado.violations.map((violacion) => `${violacion.id}: ${violacion.help}`);
}

function programacion(fecha: string): Programacion {
  return {
    fecha,
    cupoDiario: 3000000,
    cupoDisponible: 3000000,
    beneficiarios: [
      { id: 'B-01', alias: 'Arriendo apto', banco: 'Banco Cordillera', tipoCuenta: 'AHORROS', cuentaFinal: '7314', inscritoEn: '2025-03-02T14:05:00Z' },
    ],
    transferencias: [],
  };
}
