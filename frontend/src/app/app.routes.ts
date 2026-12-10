import { Routes } from '@angular/router';

export const appRoutes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'espace' },
  {
    path: '',
    loadChildren: () => import('./features/auth/auth.routes').then((routes) => routes.AUTH_ROUTES)
  },
  {
    path: 'espace',
    loadChildren: () => import('./features/workspace/workspace.routes').then((routes) => routes.WORKSPACE_ROUTES)
  },
  { path: '**', redirectTo: 'espace' }
];
