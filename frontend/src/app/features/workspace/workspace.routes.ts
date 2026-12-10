import { Routes } from '@angular/router';
import { WorkspaceLayoutComponent } from './layout/workspace-layout.component';

export const WORKSPACE_ROUTES: Routes = [
  {
    path: '',
    component: WorkspaceLayoutComponent,
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'accueil' },
      { path: 'accueil', loadComponent: () => import('./pages/home/home-page.component').then((p) => p.HomePageComponent) },
      { path: 'achats', loadComponent: () => import('./pages/achats/achats-page.component').then((p) => p.AchatsPageComponent) },
      { path: 'bons-commande', loadComponent: () => import('./pages/achats/bons-commande-page.component').then((p) => p.BonsCommandePageComponent) },
      { path: 'stock', loadComponent: () => import('./pages/stock/stock-page.component').then((p) => p.StockPageComponent) },
      { path: 'ventes', loadComponent: () => import('./pages/ventes/ventes-page.component').then((p) => p.VentesPageComponent) },
      { path: 'parametres', loadComponent: () => import('./pages/parametres/parametres-page.component').then((p) => p.ParametresPageComponent) },
      { path: '**', redirectTo: 'accueil' }
    ]
  }
];
