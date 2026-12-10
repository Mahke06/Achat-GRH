import { Routes } from '@angular/router';
import { AuthShellComponent } from './layout/auth-shell.component';

export const AUTH_ROUTES: Routes = [
  {
    path: '',
    component: AuthShellComponent,
    children: [
      { path: 'connexion', loadComponent: () => import('./pages/login/login-page.component').then((p) => p.LoginPageComponent) },
      { path: '', pathMatch: 'full', redirectTo: 'connexion' }
    ]
  }
];
