export type TipoCuenta = 'AHORROS' | 'CORRIENTE';
export type EstadoTransferencia = 'PROGRAMADA' | 'EJECUTADA' | 'RECHAZADA';

export interface Beneficiario {
  id: string;
  alias: string;
  banco: string;
  tipoCuenta: TipoCuenta;
  cuentaFinal: string;
  inscritoEn: string;
}

export interface Transferencia {
  id: string;
  beneficiarioId: string;
  monto: number;
  fechaEjecucion: string;
  concepto: string | null;
  estado: EstadoTransferencia;
  creadaEn: string;
}

export interface Programacion {
  fecha: string;
  cupoDiario: number;
  cupoDisponible: number;
  beneficiarios: Beneficiario[];
  transferencias: Transferencia[];
}

export interface ProgramarTransferenciaRequest {
  beneficiarioId: string;
  monto: number;
  fechaEjecucion: string;
  concepto?: string;
}

export interface ProgramarTransferenciaResponse {
  transferencia: Transferencia;
  cupoDisponible: number;
}

export interface ErrorApi {
  codigo: string;
  campo: string | null;
  mensaje: string;
}
