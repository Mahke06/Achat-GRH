import { Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../../../core/auth/auth.service';

interface Metric { id: string; label: string; value: string; detail: string; icon: string; }
interface Action { label: string; route: string; icon: string; detail: string; }

@Component({
  selector: 'app-home-page',
  standalone: true,
  imports: [RouterLink],
  templateUrl: './home-page.component.html',
  styleUrl: './home-page.component.scss'
})
export class HomePageComponent {
  private readonly auth = inject(AuthService);
  readonly today = new Date();
  readonly session = this.auth.currentSession;

  readonly title = computed(() => {
    const name = this.session()?.username ?? 'équipe';
    return `Bonjour, ${name}`;
  });

  readonly metrics: Metric[] = [
    { id: 'da', label: 'Demandes d\'achat', value: '—', detail: 'à traiter / en cours', icon: 'pi-file-edit' },
    { id: 'reception', label: 'Réceptions', value: '—', detail: 'BC en attente de livraison', icon: 'pi-truck' },
    { id: 'stock', label: 'Articles en alerte', value: '—', detail: 'stock faible ou quarantaine', icon: 'pi-box' },
    { id: 'ventes', label: 'Commandes clients', value: '—', detail: 'à livrer / facturer', icon: 'pi-receipt' }
  ];

  readonly actions: Action[] = [
    { label: 'Nouvelle demande d\'achat', route: '/espace/achats', icon: 'pi-plus-circle', detail: 'Créer une DA et lancer la validation.' },
    { label: 'Consulter le stock', route: '/espace/stock', icon: 'pi-box', detail: 'Disponible, quarantaine et mouvements.' },
    { label: 'Suivre les ventes', route: '/espace/ventes', icon: 'pi-chart-line', detail: 'Devis, commandes, livraisons, factures.' }
  ];
}
