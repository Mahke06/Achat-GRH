import { inject } from '@angular/core';
import { ActivatedRouteSnapshot, CanActivateFn, Router } from '@angular/router';
import { map } from 'rxjs';
import { AuthService } from './auth.service';

export const roleGuard: CanActivateFn = (route: ActivatedRouteSnapshot) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const roles = (route.data['roles'] as string[] | undefined) ?? [];
  return auth.ensureCurrentSession().pipe(map((session) => {
    if (!session) return router.createUrlTree(['/connexion']);
    if (roles.length === 0 || session.roles.some((r) => roles.includes(r))) return true;
    return router.createUrlTree(['/espace']);
  }));
};
