import { Component, OnInit, inject } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';
import { AchatWorkflowService, BonCommandeDetail, BonCommandeRow, FactureRow, ReceptionRow } from '../../services/achat-workflow.service';
import { NotificationService } from '../../../../core/notifications/notification.service';
import { AuthService } from '../../../../core/auth/auth.service';

@Component({
  selector: 'app-bons-commande-page',
  standalone: true,
  imports: [DatePipe, DecimalPipe, FormsModule, ButtonModule, DialogModule, InputTextModule],
  templateUrl: './bons-commande-page.component.html',
  styleUrl: './achats-page.component.scss'
})
export class BonsCommandePageComponent implements OnInit {
  private readonly wf = inject(AchatWorkflowService);
  private readonly notifications = inject(NotificationService);
  private readonly auth = inject(AuthService);
  readonly session = this.auth.currentSession;

  rows: BonCommandeRow[] = [];
  loading = true;
  selected: BonCommandeDetail | null = null;
  receptions: ReceptionRow[] = [];
  factures: FactureRow[] = [];
  dialog = false;
  saving = false;

  // reception draft
  bl = ''; comment = '';
  receptionLines: Array<{ ligneBonCommandeId: number; articleLibelle: string; reliquat: number; quantiteRecue: number; quantiteAcceptee: number; quantiteRefusee: number; quantiteEnQuarantaine: number; motifRefus: string; }> = [];

  // facture draft
  numeroFacture = ''; dateFacture = new Date().toISOString().slice(0, 10);
  factureLines: Array<{ ligneBonCommandeId: number; articleLibelle: string; quantiteFacturee: number; prixUnitaire: number; }> = [];

  ngOnInit(): void { this.load(); }
  load(): void { this.loading = true; this.wf.bonsCommande().subscribe({ next: r => { this.rows = r; this.loading = false; }, error: () => this.loading = false }); }

  open(bc: BonCommandeRow): void {
    this.wf.bonCommande(bc.id).subscribe(detail => {
      this.selected = detail;
      this.receptionLines = detail.lignes.map(l => ({ ligneBonCommandeId: l.id, articleLibelle: l.articleLibelle, reliquat: l.reliquat, quantiteRecue: l.reliquat, quantiteAcceptee: l.reliquat, quantiteRefusee: 0, quantiteEnQuarantaine: 0, motifRefus: '' }));
      this.factureLines = detail.lignes.map(l => ({ ligneBonCommandeId: l.id, articleLibelle: l.articleLibelle, quantiteFacturee: Math.max(0, l.quantiteAcceptee - l.quantiteFacturee), prixUnitaire: l.prixUnitaire }));
      this.bl = ''; this.comment = ''; this.numeroFacture = '';
      this.refreshSide(detail.id);
      this.dialog = true;
    });
  }

  refreshSide(id: number): void {
    this.wf.receptions(id).subscribe(r => this.receptions = r);
    this.wf.factures(id).subscribe(r => this.factures = r);
  }

  submitReception(): void {
    if (!this.selected) return; this.saving = true;
    this.wf.creerReception(this.selected.id, { numeroBlFournisseur: this.bl, commentaire: this.comment, lignes: this.receptionLines }).subscribe({
      next: (r) => { this.saving = false; this.notifications.success('Réception créée', `BR ${r.numero} créée (brouillon).`); this.refreshSide(this.selected!.id); this.load(); },
      error: () => this.saving = false
    });
  }

  validerReception(r: ReceptionRow): void {
    if (!this.selected) return; this.saving = true;
    this.wf.validerReception(r.id).subscribe({
      next: () => { this.saving = false; this.notifications.success('Réception validée', 'Stock mis à jour (opération idempotente).'); this.refreshSide(this.selected!.id); this.load(); },
      error: () => this.saving = false
    });
  }

  submitFacture(): void {
    if (!this.selected) return; this.saving = true;
    this.wf.creerFacture(this.selected.id, { numeroFacture: this.numeroFacture, dateFacture: this.dateFacture, lignes: this.factureLines }).subscribe({
      next: (r) => {
        this.saving = false;
        if (r.statut === 'BLOQUEE') this.notifications.error('Facture bloquée', r.motifBlocage || 'Écart détecté (rapprochement 3 pièces).');
        else this.notifications.success('Facture enregistrée', `Facture ${r.statut}.`);
        this.refreshSide(this.selected!.id);
      },
      error: () => this.saving = false
    });
  }
  payer(f: FactureRow): void {
    if (!this.selected) return;
    const montant = window.prompt(`Montant à payer (reste: ${f['resteAPayer'] ?? f.montantTotal}) :`);
    if (!montant) return;
    const surplus = window.confirm('Ce paiement concerne-t-il le surplus accepté ?');
    const referencePaiement = window.prompt('Référence de paiement (optionnelle) :') ?? '';
    this.saving = true;
    this.wf.payerFacture(f.id, { montant: Number(montant), datePaiement: new Date().toISOString().slice(0, 10), modePaiement: 'VIREMENT', referencePaiement, estPaiementSurplus: surplus }).subscribe({
      next: () => { this.saving = false; this.notifications.success('Paiement enregistré', 'Paiement fournisseur enregistré.'); this.refreshSide(this.selected!.id); },
      error: () => { this.saving = false; }
    });
  }

  creerAvenant(): void {
    if (!this.selected) return;
    const motif = window.prompt('Motif de l\'avenant :');
    if (!motif) return;
    const montant = window.prompt('Nouveau montant total (laisser vide si inchangé) :') || '';
    const date = window.prompt('Nouvelle date livraison YYYY-MM-DD (laisser vide si inchangée) :') || '';
    this.wf.creerAvenant(this.selected.id, { motif, nouveauMontant: montant || null, nouvelleDateLivraison: date || null }).subscribe({
      next: () => { this.notifications.success('Avenant créé', 'Bon de commande mis à jour.'); this.load(); if (this.selected) this.open(this.selected as any); },
      error: () => {}
    });
  }

  bonRetour(r: ReceptionRow): void {
    const motif = window.prompt('Motif du bon de retour :', 'Marchandise non conforme');
    if (!motif) return;
    this.wf.creerBonRetour(r.id, motif).subscribe({ next: () => this.notifications.success('Bon de retour créé', 'Retour fournisseur enregistré.') });
  }

  reclamer(r: ReceptionRow): void {
    const objet = window.prompt('Objet de la réclamation :', 'Non-conformité réception');
    if (!objet) return;
    const desc = window.prompt('Description / action demandée :', '') || '';
    this.wf.creerReclamation(r.id, objet, desc).subscribe({ next: () => this.notifications.success('Réclamation enregistrée', 'Réclamation tracée et notifiée (journalisée).') });
  }

  resoudreLitige(f: FactureRow): void {
    const commentaire = window.prompt('Motif obligatoire de l’exception financière :');
    if (!commentaire?.trim()) return;
    this.saving = true;
    this.wf.resoudreLitige(f.id, commentaire.trim()).subscribe({
      next: () => { this.saving = false; this.notifications.success('Litige résolu', 'Exception motivée enregistrée.'); this.refreshSide(this.selected!.id); },
      error: () => { this.saving = false; }
    });
  }

  canManageFinance(): boolean { const roles = this.session()?.roles ?? []; return roles.includes('FINANCE') || roles.includes('ADMIN'); }
  canReceive(): boolean { const roles = this.session()?.roles ?? []; return roles.includes('MAGASINIER') || roles.includes('RECEPTIONNEUR') || roles.includes('ADMIN'); }
}
