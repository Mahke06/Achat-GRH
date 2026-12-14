import { Component, OnInit, inject } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormArray, FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';
import { AchatService, ArticleOption, DepartementOption, DemandeAchatDetail, DemandeAchatSummary } from '../../services/achat.service';
import { AchatWorkflowService, FournisseurOption, ProformaRow } from '../../services/achat-workflow.service';
import { NotificationService } from '../../../../core/notifications/notification.service';
import { AuthService } from '../../../../core/auth/auth.service';

@Component({
  selector: 'app-achats-page',
  standalone: true,
  imports: [DatePipe, DecimalPipe, ReactiveFormsModule, ButtonModule, DialogModule, InputTextModule],
  templateUrl: './achats-page.component.html',
  styleUrl: './achats-page.component.scss'
})
export class AchatsPageComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly achat = inject(AchatService);
  private readonly workflow = inject(AchatWorkflowService);
  private readonly notifications = inject(NotificationService);
  private readonly auth = inject(AuthService);
  readonly session = this.auth.currentSession;

  articles: ArticleOption[] = [];
  departements: DepartementOption[] = [];
  demandes: DemandeAchatSummary[] = [];
  validationQueue: DemandeAchatDetail[] = [];
  loading = true;
  submitting = false;
  detailVisible = false;
  selected: DemandeAchatDetail | null = null;
  fournisseurs: FournisseurOption[] = [];
  proformas: ProformaRow[] = [];
  decisions: Record<string, unknown>[] = [];
  offerPrices: Record<number, number> = {};
  proformaForm = this.fb.nonNullable.group({
    fournisseurId: [null as number | null, Validators.required],
    referenceProforma: [''],
    delaiLivraisonJours: [0, [Validators.required, Validators.min(0)]],
    delaiPaiementJours: [0, [Validators.required, Validators.min(0)]],
    conditions: [''],
    qualiteNote: ['']
  });

  readonly form = this.fb.group({
    departementId: [null as number | null],
    dateSouhaitee: [''],
    centreCout: [''],
    priorite: ['NORMALE', Validators.required],
    typeBesoin: ['HORS_MP', Validators.required],
    justification: ['', [Validators.required, Validators.maxLength(5000)]],
    lignes: this.fb.array([this.newLigne()])
  });

  get lignes(): FormArray { return this.form.controls.lignes as FormArray; }

  ngOnInit(): void { this.refresh(); }

  refresh(): void {
    this.loading = true;
    this.achat.departements().subscribe({ next: (rows) => this.departements = rows });
    this.achat.articles().subscribe({
      next: (rows) => { this.articles = rows; this.loadDemandes(); },
      error: () => { this.loading = false; }
    });
  }

  loadDemandes(): void {
    this.achat.mesDemandes().subscribe({
      next: (rows) => { this.demandes = rows; this.loading = false; this.loadValidationQueue(); },
      error: () => { this.loading = false; }
    });
  }
  loadValidationQueue(): void {
    this.achat.demandesAValider().subscribe({ next: (rows) => this.validationQueue = rows, error: () => this.validationQueue = [] });
  }

  newLigne() {
    return this.fb.nonNullable.group({
      articleId: [null as number | null, Validators.required],
      quantite: [1, [Validators.required, Validators.min(0.001)]],
      prixEstime: [0, [Validators.required, Validators.min(0)]],
      motif: ['']
    });
  }

  addLigne(): void { this.lignes.push(this.newLigne()); }
  removeLigne(i: number): void { if (this.lignes.length > 1) this.lignes.removeAt(i); }

  submit(): void {
    if (this.form.invalid || this.submitting) { this.form.markAllAsTouched(); return; }
    this.submitting = true;
    const raw = this.form.getRawValue();
    this.achat.creer({
      departementId: raw.departementId,
      dateSouhaitee: raw.dateSouhaitee || null,
      centreCout: raw.centreCout || null,
      justification: raw.justification,
      priorite: raw.priorite,
      typeBesoin: raw.typeBesoin,
      lignes: raw.lignes.map((l: any) => ({
        articleId: Number(l.articleId),
        quantite: Number(l.quantite),
        prixEstime: Number(l.prixEstime),
        motif: l.motif || null
      }))
    }).subscribe({
      next: () => {
        this.submitting = false;
        this.notifications.success('Demande créée', 'La demande d\'achat a été enregistrée en brouillon.');
        this.form.reset({ departementId: null, dateSouhaitee: '', centreCout: '', priorite: 'NORMALE', typeBesoin: 'HORS_MP', justification: '' });
        this.lignes.clear(); this.lignes.push(this.newLigne());
        this.loadDemandes();
      },
      error: () => { this.submitting = false; }
    });
  }

  openDetail(id: number): void {
    this.achat.detail(id).subscribe({
      next: (d) => { this.selected = d; this.detailVisible = true; this.offerPrices = Object.fromEntries(d.lignes.map((line) => [line.id, line.prixEstime])); this.loadProformas(d.id); this.loadChoix(d.id); this.loadFournisseurs(); }
    });
  }

  loadFournisseurs(): void {
    if (this.fournisseurs.length) return;
    this.workflow.fournisseurs().subscribe({ next: (rows) => this.fournisseurs = rows });
  }
  loadProformas(demandeId: number): void {
    this.workflow.proformas(demandeId).subscribe({ next: (rows) => this.proformas = rows });
  }
  loadChoix(demandeId: number): void { this.workflow.choixDemande(demandeId).subscribe({ next: (rows) => this.decisions = rows }); }
  setOfferPrice(lineId: number, event: Event): void { this.offerPrices[lineId] = Number((event.target as HTMLInputElement).value); }
  canChoice(role: string): boolean {
    const roles = this.session()?.roles ?? [];
    if (roles.includes('ADMIN')) return true;
    if (role === 'DEMANDEUR') return roles.includes('DEMANDEUR');
    if (role === 'RECEPTIONNEUR') return roles.includes('MAGASINIER') || roles.includes('RECEPTIONNEUR');
    if (role === 'FINANCE') return roles.includes('FINANCE');
    if (role === 'DG') return roles.includes('DIRECTION');
    return false;
  }
  canCreateProforma(): boolean {
    const roles = this.session()?.roles ?? [];
    return roles.includes('ACHETEUR') || roles.includes('ADMIN');
  }
  canServeStock(): boolean {
    const roles = this.session()?.roles ?? [];
    return roles.includes('ACHETEUR') || roles.includes('MAGASINIER') || roles.includes('ADMIN');
  }
  servirDepuisStock(): void {
    if (!this.selected) return;
    this.achat.servirDepuisStock(this.selected.id).subscribe({
      next: () => { this.notifications.success('Demande servie', 'Les sorties de stock sont tracées et la demande est clôturée.'); this.detailVisible = false; this.loadDemandes(); },
      error: (e) => this.notifications.error('Stock insuffisant ou demande invalide', e?.error?.message || 'La demande doit être approuvée et le stock disponible doit couvrir toutes les lignes.')
    });
  }
  canApproveSelected(): boolean {
    if (!this.selected || this.selected.demandeurId === this.session()?.userId) return false;
    return this.validationQueue.some((d) => d.id === this.selected!.id);
  }
  chooseOffer(proforma: ProformaRow, acteurRole: string): void {
    if (!this.selected) return;
    const decisionText = window.prompt('Décision : RETENU ou REJETE', 'RETENU');
    if (!decisionText) return;
    const decision = decisionText.trim().toUpperCase();
    if (decision !== 'RETENU' && decision !== 'REJETE') { this.notifications.warn('Décision invalide', 'Saisissez RETENU ou REJETE.'); return; }
    const commentaire = window.prompt('Expliquez le choix et les priorités prises en compte :');
    if (!commentaire?.trim()) return;
    const prioriteAppliquee = window.prompt('Priorité : URGENCE, DISPONIBILITE, MARGE, PAIEMENT ou PRIX', 'PRIX') ?? 'PRIX';
    this.workflow.choix(this.selected.id, { proformaId: proforma.id, acteurRole, decision, prioriteAppliquee, commentaire }).subscribe({
      next: () => { this.notifications.success('Choix enregistré', `Décision ${acteurRole} ajoutée à l’historique.`); this.loadChoix(this.selected!.id); this.loadProformas(this.selected!.id); },
      error: () => this.notifications.error('Choix non enregistré', 'Vérifiez votre rôle et l’ordre des validations précédentes.')
    });
  }

  addProforma(): void {
    if (!this.selected || this.proformaForm.invalid) { this.proformaForm.markAllAsTouched(); return; }
    const v = this.proformaForm.getRawValue();
    // build lines from DA lines with same price = 0 by default (user can adjust later) -> use DA estimated price
    const lignes = this.selected.lignes.map(l => ({ ligneDemandeAchatId: l.id, articleId: l.articleId, quantite: l.quantite, prixUnitaire: Number(this.offerPrices[l.id] ?? l.prixEstime) }));
    this.workflow.creerProforma(this.selected.id, {
      fournisseurId: Number(v.fournisseurId),
      referenceProforma: v.referenceProforma,
      delaiLivraisonJours: Number(v.delaiLivraisonJours),
      delaiPaiementJours: Number(v.delaiPaiementJours),
      conditions: v.conditions,
      qualiteNote: v.qualiteNote,
      lignes
    }).subscribe({
      next: () => { this.notifications.success('Proforma ajoutée', 'Offre fournisseur enregistrée.'); this.proformaForm.reset({ fournisseurId: null, referenceProforma: '', delaiLivraisonJours: 0, delaiPaiementJours: 0, conditions: '', qualiteNote: '' }); this.loadProformas(this.selected!.id); },
    });
  }

  choisir(proformaId: number): void {
    // DG final choice shortcut
    this.chooseOffer({ id: proformaId } as ProformaRow, 'DIRECTION');
  }

  genererBc(proformaId: number): void {
    this.workflow.genererBc(proformaId).subscribe({
      next: (r) => { this.notifications.success('BC généré', `Bon de commande ${r.numero} créé.`); if (this.selected) this.loadProformas(this.selected.id); this.loadDemandes(); },
      error: (e) => this.notifications.error('BC non généré', e?.error?.message || 'Vérifiez DA approuvée, budget confirmé, 3 proformas et choix DG.')
    });
  }

  confirmerBudget(): void {
    if (!this.selected) return; this.submitting = true;
    this.workflow.confirmerBudget(this.selected.id, 'Budget confirmé').subscribe({
      next: () => { this.submitting = false; this.notifications.success('Budget confirmé', 'La disponibilité budgétaire est enregistrée.'); },
      error: () => { this.submitting = false; }
    });
  }

  approuver(): void {
    if (!this.selected) return; this.submitting = true;
    const commentaire = window.prompt('Commentaire de validation :', 'Validation conforme');
    if (!commentaire?.trim()) { this.submitting = false; return; }
    this.achat.decider(this.selected.id, 'APPROUVE', commentaire.trim()).subscribe({
      next: (d) => { this.submitting = false; this.selected = d; this.notifications.success('Demande approuvée', `Statut: ${d.statutLibelle}`); this.loadDemandes(); this.loadValidationQueue(); },
      error: () => { this.submitting = false; }
    });
  }
  rejeter(): void {
    if (!this.selected) return;
    const motif = window.prompt('Motif de rejet (obligatoire) :');
    if (!motif) return;
    this.submitting = true;
    this.achat.decider(this.selected.id, 'REJETE', motif).subscribe({
      next: (d) => { this.submitting = false; this.selected = d; this.notifications.warn('Demande rejetée', `Motif: ${motif}`); this.loadDemandes(); this.loadValidationQueue(); },
      error: () => { this.submitting = false; }
    });
  }

  soumettre(): void {
    if (!this.selected || this.submitting) return;
    this.submitting = true;
    this.achat.soumettre(this.selected.id).subscribe({
      next: (d) => {
        this.submitting = false; this.selected = d;
        this.notifications.success('Demande soumise', 'La demande est passée en validation.');
        this.loadDemandes(); this.loadValidationQueue();
      },
      error: () => { this.submitting = false; }
    });
  }

  statusClass(code: string): string {
    if (code === 'APPROUVEE' || code === 'COMMANDEE') return 'badge-success';
    if (code === 'REJETEE') return 'badge-danger';
    if (code === 'SOUMISE' || code === 'EN_VALIDATION' || code === 'EN_COURS_ACHAT') return 'badge-warn';
    return 'badge-muted';
  }
}
