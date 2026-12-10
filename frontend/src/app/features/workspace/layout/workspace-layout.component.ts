import { Component, computed, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { ToastModule } from 'primeng/toast';
import { AuthService } from '../../../core/auth/auth.service';

interface NavItem { label: string; icon: string; route: string; exact?: boolean; }

@Component({
  selector: 'app-workspace-layout',
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive, ToastModule],
  templateUrl: './workspace-layout.component.html',
  styleUrl: './workspace-layout.component.scss'
})
export class WorkspaceLayoutComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  readonly session = this.auth.currentSession;
  readonly displayName = computed(() => this.session()?.username ?? 'Utilisateur');
  readonly roleLabel = computed(() => {
    const roles = this.session()?.roles ?? [];
    if (roles.includes('ADMIN')) return 'Administration';
    if (roles.includes('ACHETEUR')) return 'Achats';
    if (roles.includes('MAGASINIER')) return 'Magasin';
    if (roles.includes('FINANCE')) return 'Finance';
    return roles[0] ?? 'Espace';
  });

  readonly navItems: NavItem[] = [
    { label: 'Accueil', icon: 'pi-home', route: '/espace/accueil', exact: true },
    { label: 'Demandes d\'achat', icon: 'pi-shopping-cart', route: '/espace/achats' },
    { label: 'Bons de commande', icon: 'pi-file', route: '/espace/bons-commande' },
    { label: 'Stock', icon: 'pi-box', route: '/espace/stock' },
    { label: 'Ventes', icon: 'pi-receipt', route: '/espace/ventes' },
    { label: 'Paramétrage', icon: 'pi-cog', route: '/espace/parametres' }
  ];

  logout(): void {
    this.auth.logout().subscribe(() => this.router.navigateByUrl('/connexion'));
  }
}
