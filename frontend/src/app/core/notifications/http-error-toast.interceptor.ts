import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { NotificationService } from './notification.service';

export const httpErrorToastInterceptor: HttpInterceptorFn = (request, next) => {
  if (!request.url.includes('/api/')) return next(request);
  const notifications = inject(NotificationService);
  return next(request).pipe(catchError((error: unknown) => {
    if (error instanceof HttpErrorResponse) {
      if (request.url.endsWith('/api/auth/me') && error.status === 401) return throwError(() => error);
      const body = error.error as { detail?: string; message?: string } | null;
      const backendMessage = body?.detail ?? body?.message;
      const detail = backendMessage ?? defaultMessage(request.url, error.status);
      notifications.error('Erreur', detail);
    }
    return throwError(() => error);
  }));
};

function defaultMessage(url: string, status: number): string {
  if (url.endsWith('/api/auth/login')) {
    if (status === 401) return 'Identifiant ou mot de passe incorrect.';
    if (status === 0) return 'Serveur indisponible.';
  }
  if (status === 0) return 'Connexion au serveur impossible.';
  if (status === 403) return 'Accès refusé.';
  if (status === 404) return 'Ressource introuvable.';
  if (status >= 500) return 'Erreur serveur. Réessayez.';
  return 'La requête a échoué.';
}
