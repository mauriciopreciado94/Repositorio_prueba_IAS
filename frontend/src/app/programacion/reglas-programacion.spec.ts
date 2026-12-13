import { ValoresFormulario, validarFormulario } from './reglas-programacion';

const HOY = '2026-12-13';
const VALIDO: ValoresFormulario = {
  beneficiarioId: 'B-01',
  monto: 250000,
  fechaEjecucion: '2026-12-15',
  concepto: 'Mercado',
};

describe('validarFormulario', () => {
  it('no reporta errores con una transferencia válida', () => {
    expect(validarFormulario(VALIDO, HOY)).toEqual({});
  });

  it('rechaza montos por debajo de 10.000 COP y montos con decimales', () => {
    expect(validarFormulario({ ...VALIDO, monto: 9999 }, HOY).monto).toBe('El monto mínimo es 10.000 COP.');
    expect(validarFormulario({ ...VALIDO, monto: 10000.5 }, HOY).monto).toBeDefined();
  });

  it('rechaza un monto mayor al cupo disponible de la fecha', () => {
    expect(validarFormulario(VALIDO, HOY, 100000).monto).toBe('Superas el cupo disponible para esa fecha.');
  });

  it('rechaza el día de hoy, fechas de fin de semana, festivos y más de 60 días', () => {
    expect(validarFormulario({ ...VALIDO, fechaEjecucion: '2026-12-13' }, HOY).fechaEjecucion).toBeDefined();
    expect(validarFormulario({ ...VALIDO, fechaEjecucion: '2026-12-19' }, HOY).fechaEjecucion).toBeDefined();
    expect(validarFormulario({ ...VALIDO, fechaEjecucion: '2026-12-08' }, HOY).fechaEjecucion).toBeDefined();
    expect(validarFormulario({ ...VALIDO, fechaEjecucion: '2027-02-12' }, HOY).fechaEjecucion).toBeDefined();
  });

  it('rechaza conceptos de más de 40 caracteres', () => {
    expect(validarFormulario({ ...VALIDO, concepto: 'x'.repeat(41) }, HOY).concepto).toBeDefined();
    expect(validarFormulario({ ...VALIDO, concepto: 'x'.repeat(40) }, HOY)).toEqual({});
  });
});
