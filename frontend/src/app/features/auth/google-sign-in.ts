import {
  AfterViewInit,
  Component,
  ElementRef,
  EventEmitter,
  Output,
  ViewChild,
  inject,
  signal,
} from "@angular/core";
import { ApiService } from "../../core/api.service";
import { mensajeErrorHttp } from "../../shared/form-errors";

interface GoogleCredentialResponse {
  credential: string;
}

interface GoogleButtonOptions {
  theme: "outline";
  size: "large";
  text: "continue_with";
  shape: "rectangular";
  logo_alignment: "left";
  width: number;
}

interface GoogleIdentityServices {
  accounts: {
    id: {
      initialize(options: {
        client_id: string;
        callback: (response: GoogleCredentialResponse) => void;
      }): void;
      renderButton(element: HTMLElement, options: GoogleButtonOptions): void;
    };
  };
}

declare global {
  interface Window {
    google?: GoogleIdentityServices;
  }
}

@Component({
  selector: "app-google-sign-in",
  standalone: true,
  templateUrl: "./google-sign-in.html",
})
export class GoogleSignInComponent implements AfterViewInit {
  private readonly api = inject(ApiService);
  private googleButtonElement: HTMLElement | null = null;
  private googleIdentityReady = false;
  private googleScriptPromise: Promise<void> | null = null;
  readonly clientIdGoogle = signal("");
  readonly errorGoogle = signal("");

  @Output() credential = new EventEmitter<string>();

  @ViewChild("googleButton")
  set googleButton(container: ElementRef<HTMLElement> | undefined) {
    this.googleButtonElement = container?.nativeElement ?? null;
    this.renderizarBotonGoogle();
  }

  ngAfterViewInit() {
    this.api.googleAuthConfig().subscribe({
      next: ({ clientId }) => {
        this.clientIdGoogle.set(clientId.trim());
        if (!clientId.trim()) {
          return;
        }
        this.cargarGoogleIdentity()
          .then(() => {
            this.googleIdentityReady = true;
            this.renderizarBotonGoogle();
          })
          .catch(() => {
            this.errorGoogle.set(
              "No se pudo cargar el inicio de sesión de Google. Recarga la página para intentarlo de nuevo.",
            );
          });
      },
      error: (error) => this.errorGoogle.set(mensajeErrorHttp(error)),
    });
  }

  private cargarGoogleIdentity(): Promise<void> {
    if (window.google?.accounts.id) {
      return Promise.resolve();
    }
    if (this.googleScriptPromise) {
      return this.googleScriptPromise;
    }

    this.googleScriptPromise = new Promise((resolve, reject) => {
      const script = document.createElement("script");
      script.src = "https://accounts.google.com/gsi/client";
      script.async = true;
      script.defer = true;
      script.onload = () => {
        if (window.google?.accounts.id) {
          resolve();
        } else {
          reject(new Error("Google Identity Services no está disponible."));
        }
      };
      script.onerror = () =>
        reject(new Error("No se pudo cargar Google Identity Services."));
      document.head.appendChild(script);
    });
    return this.googleScriptPromise;
  }

  private renderizarBotonGoogle() {
    if (!this.googleButtonElement || !this.clientIdGoogle() || !this.googleIdentityReady) {
      return;
    }

    this.googleButtonElement.replaceChildren();
    window.google?.accounts.id.initialize({
      client_id: this.clientIdGoogle(),
      callback: ({ credential }) => this.credential.emit(credential),
    });
    window.google?.accounts.id.renderButton(this.googleButtonElement, {
      theme: "outline",
      size: "large",
      text: "continue_with",
      shape: "rectangular",
      logo_alignment: "left",
      width: Math.min(this.googleButtonElement.clientWidth || 360, 400),
    });
  }
}
