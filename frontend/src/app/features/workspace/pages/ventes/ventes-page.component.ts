import { Component, OnInit, inject } from '@angular/core';
import { DecimalPipe, DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient } from '@angular/common/http';
import { ButtonModule } from 'primeng/button';
import { AuthService } from '../../../../core/auth/auth.service';
import { NotificationService } from '../../../../core/notifications/notification.service';

@Component({
  selector: 'app-ventes-page',
  standalone: true,
  imports: [DecimalPipe, DatePipe, FormsModule, ButtonModule],
  templateUrl: './ventes-page.component.html',
  styleUrl: '../achats/achats-page.component.scss'
})
export class VentesPageComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  private readonly notifications = inject(NotificationService);
  readonly session = this.auth.currentSession;
  clients: Record<string, any>[] = [];
  articles: Record<string, any>[] = [];
  devis: Record<string, any>[] = [];
  commandes: Record<string, any>[] = [];
  lignesCommandes: Record<string, any>[] = [];
  factures: Record<string, any>[] = [];
  clientId: number | null = null;
  articleId: number | null = null;
  quantite = 1;
  prixUnitaire = 0;
  busy = false;
  ngOnInit(): void { this.load(); }
  load(): void {
    this.http.get<Record<string, any>>('/api/ventes/references', { withCredentials: true }).subscribe({ next: r => { this.clients=r['clients']; this.articles=r['articles']; } });
    this.http.get<Record<string, any>>('/api/ventes', { withCredentials: true }).subscribe({ next: r => { this.devis=r['devis']; this.commandes=r['commandes']; this.lignesCommandes=r['lignesCommandes']; this.factures=r['factures']; } });
  }
  creerDevis(): void {
    if (!this.clientId || !this.articleId || this.quantite <= 0 || this.prixUnitaire < 0) return;
    this.busy=true;
    this.http.post('/api/ventes/devis',{clientId:this.clientId,lignes:[{articleId:this.articleId,quantite:this.quantite,prixUnitaire:this.prixUnitaire}]},{withCredentials:true}).subscribe({next:()=>{this.busy=false;this.notifications.success('Devis créé','Le devis client est enregistré en brouillon.');this.load();},error:()=>this.busy=false});
  }
  envoyerDevis(d: Record<string, any>): void {
    this.http.post(`/api/ventes/devis/${d['id']}/statut`,{statut:'ENVOYE'},{withCredentials:true})
      .subscribe({next:()=>{this.notifications.success('Devis envoyé','Le devis attend maintenant la décision du client.');this.load();}});
  }
  accepter(d: Record<string, any>): void {
    this.http.post(`/api/ventes/devis/${d['id']}/accepter`,{},{withCredentials:true})
      .subscribe({next:()=>{this.notifications.success('Commande réservée','Le devis accepté a créé la commande et la réservation atomiquement.');this.load();}});
  }
  livrer(c: Record<string, any>): void {
    const lines=this.lignesCommandes.filter(l=>l['commande_client_id']===c['id'] && Number(l['quantite_reservee'])>Number(l['quantite_livree'])).map(l=>({ligneCommandeClientId:l['id'],quantite:Number(l['quantite_reservee'])-Number(l['quantite_livree'])}));
    if(!lines.length)return;
    this.http.post(`/api/ventes/commandes/${c['id']}/livraisons`,{lignes:lines},{withCredentials:true}).subscribe({next:()=>{this.notifications.success('Livraison enregistrée','Le stock a été décrémenté et le mouvement tracé.');this.load();}});
  }
  facturer(c: Record<string, any>): void { this.http.post(`/api/ventes/commandes/${c['id']}/factures`,{},{withCredentials:true}).subscribe({next:()=>{this.notifications.success('Facture émise','Facture client créée depuis les quantités livrées.');this.load();}}); }
  encaisser(f: Record<string, any>): void { const montant=Number(window.prompt(`Montant encaissé pour ${f['numero_facture']} :`));if(!montant)return;this.http.post(`/api/ventes/factures/${f['id']}/encaissements`,{montant,dateEncaissement:new Date().toISOString().slice(0,10),modePaiement:'VIREMENT'},{withCredentials:true}).subscribe({next:()=>{this.notifications.success('Encaissement enregistré','Le solde de la facture a été mis à jour.');this.load();}}); }
  hasRole(...roles: string[]): boolean { const userRoles=this.session()?.roles??[];return userRoles.includes('ADMIN')||roles.some(role=>userRoles.includes(role)); }
}
