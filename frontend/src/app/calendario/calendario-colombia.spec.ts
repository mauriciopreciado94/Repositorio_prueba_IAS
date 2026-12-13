import { esDiaHabil, festivos, hoyEnColombia, primerDiaHabilDesde, sumarDiasTexto } from './calendario-colombia';

describe('calendario de Colombia', () => {
  it('lista los festivos de 2026 igual que el backend', () => {
    expect([...festivos(2026)].sort()).toEqual([
      '2026-01-01', '2026-01-12', '2026-03-23', '2026-04-02', '2026-04-03', '2026-05-01',
      '2026-05-18', '2026-06-08', '2026-06-15', '2026-06-29', '2026-07-20', '2026-08-07',
      '2026-08-17', '2026-10-12', '2026-11-02', '2026-11-16', '2026-12-08', '2026-12-25',
    ]);
  });

  it('no considera hábiles los fines de semana ni los festivos', () => {
    expect(esDiaHabil('2026-12-14')).toBe(true);
    expect(esDiaHabil('2026-12-12')).toBe(false);
    expect(esDiaHabil('2026-11-16')).toBe(false);
  });

  it('toma el día de hoy en Colombia y no en UTC', () => {
    // 03:00 UTC del 13 de diciembre es la noche del 12 en Bogotá (UTC−5).
    expect(hoyEnColombia(new Date('2026-12-13T03:00:00Z'))).toBe('2026-12-12');
  });

  it('propone el primer día hábil a partir de mañana', () => {
    // Hoy es viernes 11: sábado y domingo no son hábiles, así que el lunes 14 es el primero.
    expect(primerDiaHabilDesde('2026-12-11')).toBe('2026-12-14');
    expect(sumarDiasTexto('2026-12-31', 1)).toBe('2027-01-01');
  });
});
