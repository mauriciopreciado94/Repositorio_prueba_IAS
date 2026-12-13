const UN_DIA_MS = 24 * 60 * 60 * 1000;
const ZONA_COLOMBIA = 'America/Bogota';

/**
 * Mismo cálculo que CalendarioColombia del backend: festivos por año (Ley Emiliani y Pascua).
 * Las fechas se manejan como texto AAAA-MM-DD y los cálculos en UTC, para no depender de la zona del navegador.
 */
export function esDiaHabil(fecha: string): boolean {
  const dia = aFecha(fecha).getUTCDay();
  return dia !== 0 && dia !== 6 && !festivos(Number(fecha.slice(0, 4))).has(fecha);
}

export function festivos(anio: number): Set<string> {
  const pascuaDate = pascua(anio);
  const resultado = new Set<string>();

  for (const [mes, dia] of [[1, 1], [5, 1], [7, 20], [8, 7], [12, 8], [12, 25]]) {
    resultado.add(aTexto(new Date(Date.UTC(anio, mes - 1, dia))));
  }

  for (const [mes, dia] of [[1, 6], [3, 19], [6, 29], [8, 15], [10, 12], [11, 1], [11, 11]]) {
    resultado.add(aTexto(siguienteLunes(new Date(Date.UTC(anio, mes - 1, dia)))));
  }

  resultado.add(aTexto(sumarDias(pascuaDate, -3)));
  resultado.add(aTexto(sumarDias(pascuaDate, -2)));
  resultado.add(aTexto(siguienteLunes(sumarDias(pascuaDate, 39))));
  resultado.add(aTexto(siguienteLunes(sumarDias(pascuaDate, 60))));
  resultado.add(aTexto(siguienteLunes(sumarDias(pascuaDate, 68))));
  return resultado;
}

/** Hoy según el calendario colombiano, en formato AAAA-MM-DD. */
export function hoyEnColombia(ahora: Date = new Date()): string {
  return new Intl.DateTimeFormat('en-CA', {
    timeZone: ZONA_COLOMBIA,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).format(ahora);
}

export function sumarDiasTexto(fecha: string, dias: number): string {
  return aTexto(sumarDias(aFecha(fecha), dias));
}

/** Próximo día hábil a partir de mañana, para proponer una fecha válida por defecto. */
export function primerDiaHabilDesde(hoy: string): string {
  let candidato = sumarDiasTexto(hoy, 1);
  while (!esDiaHabil(candidato)) {
    candidato = sumarDiasTexto(candidato, 1);
  }
  return candidato;
}

function pascua(anio: number): Date {
  const a = anio % 19;
  const b = Math.floor(anio / 100);
  const c = anio % 100;
  const d = Math.floor(b / 4);
  const e = b % 4;
  const f = Math.floor((b + 8) / 25);
  const g = Math.floor((b - f + 1) / 3);
  const h = (19 * a + b - d - g + 15) % 30;
  const i = Math.floor(c / 4);
  const k = c % 4;
  const l = (32 + 2 * e + 2 * i - h - k) % 7;
  const m = Math.floor((a + 11 * h + 22 * l) / 451);
  const mes = Math.floor((h + l - 7 * m + 114) / 31);
  const dia = ((h + l - 7 * m + 114) % 31) + 1;
  return new Date(Date.UTC(anio, mes - 1, dia));
}

function siguienteLunes(fecha: Date): Date {
  const ajuste = (8 - fecha.getUTCDay()) % 7;
  return sumarDias(fecha, ajuste);
}

function sumarDias(fecha: Date, dias: number): Date {
  return new Date(fecha.getTime() + dias * UN_DIA_MS);
}

function aFecha(texto: string): Date {
  return new Date(`${texto}T00:00:00Z`);
}

function aTexto(fecha: Date): string {
  return fecha.toISOString().slice(0, 10);
}
