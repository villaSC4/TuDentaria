import {
  Component,
  inject,
  signal,
} from "@angular/core";
import { CommonModule } from "@angular/common";
import { RouterLink, ActivatedRoute } from "@angular/router";
import {
  AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from "@angular/forms";
import { EMPTY, catchError, finalize, switchMap } from "rxjs";
import { ApiService } from "../../core/api.service";
import { AuthService } from "../../core/auth.service";
import { FieldErrorComponent } from "../../shared/field-error";
import { GoogleSignInComponent } from "./google-sign-in";
import {
  aplicarErrores,
  limpiarErroresServidor,
  mensajeErrorAutenticacionGoogle,
} from "../../shared/form-errors";

type LoginStep = "registro" | "password";

@Component({
  selector: "app-login",
  standalone: true,
  imports: [
    CommonModule,
    RouterLink,
    ReactiveFormsModule,
    FieldErrorComponent,
    GoogleSignInComponent,
  ],
  templateUrl: "./login.html",
})
export class LoginComponent {
  api = inject(ApiService);
  auth = inject(AuthService);
  fb = inject(FormBuilder);
  route = inject(ActivatedRoute);

  paso = signal<LoginStep>("password");
  error = signal("");
  exito = signal("");
  enviando = signal(false);
  mostrarPassword = signal(false);

  registroForm = this.fb.nonNullable.group(
    {
      nombre: ["", [Validators.required, Validators.minLength(2), Validators.maxLength(50)]],
      apellido: ["", [Validators.required, Validators.minLength(2), Validators.maxLength(50)]],
      dni: ["", [Validators.required, Validators.pattern(/^\d{8}$/)]],
      telefono: ["", [Validators.required, Validators.pattern(/^\d{9}$/)]],
      password: ["", [Validators.required, Validators.minLength(6), Validators.maxLength(72)]],
      confirmarPassword: ["", Validators.required],
    },
    {
      validators: (group: AbstractControl): ValidationErrors | null =>
        group.get("password")?.value === group.get("confirmarPassword")?.value
          ? null
          : { noCoincide: true },
    },
  );

  passwordForm = this.fb.nonNullable.group({
    email: ["", [Validators.required, Validators.email, Validators.maxLength(150)]],
    password: ["", [Validators.required, Validators.maxLength(72)]],
  });

  constructor() {
    if (this.route.snapshot.queryParamMap.has("registrado")) {
      this.exito.set("Cuenta creada. Ya puedes ingresar.");
    }
  }

  crearCuenta() {
    limpiarErroresServidor(this.registroForm);
    if (this.registroForm.invalid) {
      this.registroForm.markAllAsTouched();
      return;
    }

    const email = this.passwordForm.controls.email.value.trim().toLowerCase();
    const password = this.registroForm.controls.password.value;
    this.enviando.set(true);
    this.error.set("");

    this.api
      .registrar({ ...this.registroForm.getRawValue(), email })
      .pipe(
        switchMap(() =>
          this.auth.login({ email, password }).pipe(
            catchError(() => {
              this.passwordForm.controls.email.setValue(email);
              this.paso.set("password");
              this.error.set(
                "La cuenta se creó, pero no se pudo iniciar sesión automáticamente. Ingresa con tu contraseña.",
              );
              return EMPTY;
            }),
          ),
        ),
        finalize(() => this.enviando.set(false)),
      )
      .subscribe({
        next: () => this.irAlDestino(),
        error: (e) => this.error.set(aplicarErrores(this.registroForm, e)),
      });
  }

  ingresarConPassword() {
    this.error.set("");
    limpiarErroresServidor(this.passwordForm);
    if (this.passwordForm.invalid) {
      this.passwordForm.markAllAsTouched();
      return;
    }

    const email = this.passwordForm.controls.email.value.trim().toLowerCase();
    this.enviando.set(true);
    this.auth
      .login({ email, password: this.passwordForm.controls.password.value })
      .pipe(finalize(() => this.enviando.set(false)))
      .subscribe({
        next: () => this.irAlDestino(),
        error: (e) => this.error.set(aplicarErrores(this.passwordForm, e)),
      });
  }

  irAlRegistro() {
    this.error.set("");
    this.paso.set("registro");
  }

  volverAlLogin() {
    this.error.set("");
    this.paso.set("password");
  }

  ingresarConGoogle(credential: string) {
    if (this.enviando()) {
      return;
    }
    this.error.set("");
    this.enviando.set(true);
    this.auth
      .loginConGoogle(credential)
      .pipe(finalize(() => this.enviando.set(false)))
      .subscribe({
        next: () =>
          this.auth.redirigirTrasLogin(
            this.route.snapshot.queryParamMap.get("returnUrl"),
          ),
        error: (e) =>
          this.error.set(mensajeErrorAutenticacionGoogle(e, this.passwordForm)),
      });
  }

  private irAlDestino() {
    this.auth.redirigirTrasLogin(
      this.route.snapshot.queryParamMap.get("returnUrl"),
    );
  }
}
