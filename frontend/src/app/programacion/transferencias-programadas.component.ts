import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, ElementRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';

import { hoyEnColombia, primerDiaHabilDesde } from '../calendario/calendario-colombia';
import { BorradorProgramacion } from './borrador-programacion';
import { ProgramacionApi } from './programacion-api';
import { Programacion, ProgramarTransferenciaRequest, ErrorApi } from './programacion.models';
import {
  CampoFormulario,
  ErroresFormulario,
  ValoresFormulario,
  validarFormulario,
} from './reglas-programacion';

const CAMPOS: CampoFormulario[] = ['beneficiarioId', 'monto', 'fechaEjecucion', 'concepto'];
const FORMATO_PESOS = new Intl.NumberFormat('es-CO', { maximumFractionDigits: 0 });

@Component({
  selector: 'app-transferencias-programadas',
  imports: [ReactiveFormsModule],
  templateUrl: './transferencias-programadas.component.html',
  styleUrl: './transferencias-programadas.component.css',
})
export class TransferenciasProgramadasComponent implements OnInit {
  private readonly api = inject(ProgramacionApi);
  private readonly borrador = inject(BorradorProgramacion);
  private readonly elemento = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly destruccion = inject(DestroyRef);
  private readonly hoy = hoyEnColombia();

  // La Idempotency-Key se mantiene mientras se reenvíe el mismo cuerpo. Si cambia, es otra transferencia.
  private claveEnCurso: { clave: string; cuerpo: string } | null = null;

  readonly fechaConsulta = signal('');
  readonly programacion = signal<Programacion | null>(null);
  readonly cargando = signal(false);
  readonly enviando = signal(false);
  readonly intentoEnvio = signal(false);
  readonly tocados = signal<Partial<Record<CampoFormulario, boolean>>>({});
  readonly erroresServidor = signal<ErroresFormulario>({});
  readonly aviso = signal('');
  readonly avisoEsError = signal(false);

  readonly form = new FormGroup({
    beneficiarioId: new FormControl('', { nonNullable: true }),
    monto: new FormControl<number | null>(null),
    fechaEjecucion: new FormControl('', { nonNullable: true }),
    concepto: new FormControl('', { nonNullable: true }),
  });

  readonly valores = signal<ValoresFormulario>(this.borrador.valores());

  private readonly cupoParaFecha = computed(() => {
    const p = this.programacion();
    return p && p.fecha === this.valores().fechaEjecucion ? p.cupoDisponible : undefined;
  });

  private readonly erroresCliente = computed(() =>
    validarFormulario(this.valores(), this.hoy, this.cupoParaFecha()),
  );

  private readonly errores = computed<ErroresFormulario>(() => ({
    ...this.erroresCliente(),
    ...this.erroresServidor(),
  }));

  ngOnInit(): void {
    const guardado = this.borrador.valores();
    this.form.setValue({
      ...guardado,
      fechaEjecucion: guardado.fechaEjecucion || primerDiaHabilDesde(this.hoy),
    });
    this.valores.set(this.form.getRawValue());
    this.borrador.valores.set(this.form.getRawValue());
    this.fechaConsulta.set(this.form.controls.fechaEjecucion.value);
    this.sincronizarValores();
    this.cargar();
  }

  cambiarFechaConsulta(evento: Event): void {
    this.fechaConsulta.set((evento.target as HTMLInputElement).value);
    this.cargar();
  }

  cargar(): void {
    const fecha = this.fechaConsulta();
    if (!fecha) {
      return;
    }
    this.cargando.set(true);
    this.api.consultar(fecha).subscribe({
      next: (programacion) => {
        if (programacion.fecha === this.fechaConsulta()) {
          this.programacion.set(programacion);
          this.cargando.set(false);
        }
      },
      error: () => {
        this.cargando.set(false);
        this.mostrarAviso('No pudimos cargar la programación de esa fecha. Intenta de nuevo.', true);
      },
    });
  }

  enviar(): void {
    this.intentoEnvio.set(true);
    this.aviso.set('');
    if (this.enviando()) {
      return;
    }

    const errores = this.errores();
    const primerError = CAMPOS.find((campo) => errores[campo]);
    if (primerError) {
      this.enfocar(primerError);
      return;
    }

    const v = this.valores();
    if (v.monto === null) {
      return;
    }
    const solicitud: ProgramarTransferenciaRequest = {
      beneficiarioId: v.beneficiarioId,
      monto: v.monto,
      fechaEjecucion: v.fechaEjecucion,
      ...(v.concepto.trim() ? { concepto: v.concepto.trim() } : {}),
    };

    const cuerpo = JSON.stringify(solicitud);
    if (this.claveEnCurso?.cuerpo !== cuerpo) {
      this.claveEnCurso = { clave: crypto.randomUUID(), cuerpo };
    }

    this.enviando.set(true);
    this.api.programar(solicitud, this.claveEnCurso.clave).subscribe({
      next: (respuesta) => {
        this.claveEnCurso = null;
        this.enviando.set(false);
        this.intentoEnvio.set(false);
        this.tocados.set({});
        this.erroresServidor.set({});
        this.form.reset({ beneficiarioId: '', monto: null, fechaEjecucion: v.fechaEjecucion, concepto: '' });
        this.mostrarAviso(
          `Transferencia programada para el ${respuesta.transferencia.fechaEjecucion}. ` +
            `Cupo disponible: $ ${FORMATO_PESOS.format(respuesta.cupoDisponible)}.`,
          false,
        );
        this.cargar();
      },
      error: (error: HttpErrorResponse) => this.gestionarError(error),
    });
  }

  tocar(campo: CampoFormulario): void {
    this.tocados.update((actuales) => ({ ...actuales, [campo]: true }));
  }

  error(campo: CampoFormulario): string | null {
    const mensaje = this.errores()[campo];
    return mensaje && (this.intentoEnvio() || this.tocados()[campo]) ? mensaje : null;
  }

  describir(campo: CampoFormulario, ayuda?: string): string | null {
    const ids = [ayuda, this.error(campo) ? `error-${campo}` : null].filter(Boolean);
    return ids.length ? ids.join(' ') : null;
  }

  formatear(monto: number): string {
    return `$ ${FORMATO_PESOS.format(monto)}`;
  }

  nombreBeneficiario(id: string): string {
    const beneficiario = this.programacion()?.beneficiarios.find((b) => b.id === id);
    return beneficiario ? beneficiario.alias : id;
  }

  private gestionarError(error: HttpErrorResponse): void {
    this.enviando.set(false);
    const cuerpo = error.error as ErrorApi | null;

    if (error.status === 422 && cuerpo?.campo && CAMPOS.includes(cuerpo.campo as CampoFormulario)) {
      const campo = cuerpo.campo as CampoFormulario;
      this.erroresServidor.update((actuales) => ({ ...actuales, [campo]: cuerpo.mensaje }));
      this.claveEnCurso = null;
      this.enfocar(campo);
      return;
    }

    if (error.status === 400 || error.status === 409 || error.status === 422) {
      this.claveEnCurso = null;
      this.mostrarAviso(cuerpo?.mensaje ?? 'No pudimos programar la transferencia.', true);
      return;
    }

    if (error.status === 401) {
      this.mostrarAviso('No pudimos renovar tu sesión. Tu formulario sigue igual; intenta de nuevo.', true);
      return;
    }

    // Sin respuesta o con error del servidor no sabemos si se creó. Conservamos la clave:
    // al reenviar, el servidor no duplica la transferencia.
    this.mostrarAviso(
      'No recibimos respuesta del servidor y no sabemos si la transferencia se creó. ' +
        'Vuelve a intentar: no se duplicará.',
      true,
    );
  }

  private mostrarAviso(mensaje: string, esError: boolean): void {
    this.aviso.set(mensaje);
    this.avisoEsError.set(esError);
  }

  private enfocar(campo: CampoFormulario): void {
    setTimeout(() => this.elemento.nativeElement.querySelector<HTMLElement>(`#${campo}`)?.focus());
  }

  // Cada cambio guarda el borrador y limpia el error de servidor del campo que el usuario corrigió.
  private sincronizarValores(): void {
    let anterior = this.form.getRawValue();
    this.form.valueChanges.pipe(takeUntilDestroyed(this.destruccion)).subscribe(() => {
      const actual = this.form.getRawValue();
      const cambiados = CAMPOS.filter((campo) => anterior[campo] !== actual[campo]);
      if (cambiados.length) {
        this.erroresServidor.update((actuales) => {
          const restantes = { ...actuales };
          cambiados.forEach((campo) => delete restantes[campo]);
          return restantes;
        });
      }
      anterior = actual;
      this.valores.set(actual);
      this.borrador.valores.set(actual);
    });
  }
}
