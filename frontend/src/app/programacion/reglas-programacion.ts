import { esDiaHabil, sumarDiasTexto } from '../calendario/calendario-colombia';

export const MONTO_MINIMO = 10000;
export const LARGO_MAXIMO_CONCEPTO = 40;
export const DIAS_MAXIMOS_PROGRAMACION = 60;

export type CampoFormulario = 'beneficiarioId' | 'monto' | 'fechaEjecucion' | 'concepto';

export interface ValoresFormulario {
  beneficiarioId: string;
  monto: number | null;
  fechaEjecucion: string;
  concepto: string;
}

export type ErroresFormulario = Partial<Record<CampoFormulario, string>>;

const FORMATO_FECHA = /^\d{4}-\d{2}-\d{2}$/;

/**
 * Las mismas reglas que el backend (ProgramacionService). El servidor sigue siendo la
 * última palabra: aquí solo se avisa antes de enviar.
 */
export function validarFormulario(
  valores: ValoresFormulario,
  hoy: string,
  cupoDisponible?: number,
): ErroresFormulario {
  const errores: ErroresFormulario = {};

  if (!valores.beneficiarioId) {
    errores.beneficiarioId = 'Elige un beneficiario inscrito.';
  }

  if (valores.monto === null || !Number.isInteger(valores.monto)) {
    errores.monto = 'Escribe el monto en pesos enteros, sin puntos ni decimales.';
  } else if (valores.monto < MONTO_MINIMO) {
    errores.monto = 'El monto mínimo es 10.000 COP.';
  } else if (cupoDisponible !== undefined && valores.monto > cupoDisponible) {
    errores.monto = 'Superas el cupo disponible para esa fecha.';
  }

  if (!valores.fechaEjecucion) {
    errores.fechaEjecucion = 'Elige una fecha de ejecución.';
  } else if (!fechaProgramable(valores.fechaEjecucion, hoy)) {
    errores.fechaEjecucion = 'La fecha debe ser un día hábil entre mañana y dentro de 60 días.';
  }

  if (valores.concepto.length > LARGO_MAXIMO_CONCEPTO) {
    errores.concepto = 'El concepto no puede pasar de 40 caracteres.';
  }

  return errores;
}

function fechaProgramable(fecha: string, hoy: string): boolean {
  if (!FORMATO_FECHA.test(fecha)) {
    return false;
  }
  const primera = sumarDiasTexto(hoy, 1);
  const ultima = sumarDiasTexto(hoy, DIAS_MAXIMOS_PROGRAMACION);
  return fecha >= primera && fecha <= ultima && esDiaHabil(fecha);
}
