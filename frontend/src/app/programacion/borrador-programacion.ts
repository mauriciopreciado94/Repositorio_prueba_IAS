import { Injectable, signal } from '@angular/core';

import { ValoresFormulario } from './reglas-programacion';

/**
 * Lo que el usuario lleva escrito. Vive en memoria de la aplicación: sobrevive a que
 * expire la sesión, pero no a recargar la página. No usamos storage por la norma del banco.
 */
@Injectable({ providedIn: 'root' })
export class BorradorProgramacion {
  readonly valores = signal<ValoresFormulario>({
    beneficiarioId: '',
    monto: null,
    fechaEjecucion: '',
    concepto: '',
  });
}
