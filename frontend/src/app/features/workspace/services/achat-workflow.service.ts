import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export interface FournisseurOption { id: number; code: string; nom: string; email: string; conditionsPaiementDefaut: string; }
export interface ProformaRow {
  id: number; demandeAchatId: number; fournisseurId: number; fournisseurNom: string;
  referenceProforma: string | null; dateProforma: string; delaiLivraisonJours: number; delaiPaiementJours: number;
  montantTotal: number; statut: string; conditions: string | null; qualiteNote: string | null;
  ecartPrix: number; ecartLivraisonJours: number; ecartPaiementJours: number;
  prixEquivalent: boolean; livraisonEquivalente: boolean; paiementEquivalent: boolean;
}
export interface BonCommandeRow {
  id: number; numero: string; demandeAchatId: number; fournisseurId: number; fournisseurNom: string;
  statut: string; dateCommande: string; montantTotal: number; versionNumero: number;
}
export interface LigneBc { id: number; articleId: number; articleLibelle: string; quantiteCommandee: number; prixUnitaire: number; quantiteAcceptee: number; reliquat: number; quantiteFacturee: number; }
export interface BonCommandeDetail { id: number; numero: string; demandeAchatId: number; fournisseurId: number; dateCommande: string; montantTotal: number; statutCode: string; lignes: LigneBc[]; }
export interface ReceptionRow { id: number; numero: string; statut: string; stockApplique: boolean; }
export interface FactureRow { id: number; numeroFacture: string; dateFacture: string; montantTotal: number; dejaPaye?: number; resteAPayer?: number; statut: string; motifBlocage: string | null; }

@Injectable({ providedIn: 'root' })
export class AchatWorkflowService {
  constructor(private readonly http: HttpClient) {}

  fournisseurs(): Observable<FournisseurOption[]> { return this.http.get<FournisseurOption[]>('/api/achats/fournisseurs', { withCredentials: true }); }
  proformas(demandeId: number): Observable<ProformaRow[]> { return this.http.get<ProformaRow[]>(`/api/achats/demandes/${demandeId}/proformas`, { withCredentials: true }); }
  choixDemande(demandeId: number): Observable<Record<string, unknown>[]> { return this.http.get<Record<string, unknown>[]>(`/api/achats/demandes/${demandeId}/choix`, { withCredentials: true }); }
  creerProforma(demandeId: number, payload: any): Observable<any> { return this.http.post(`/api/achats/demandes/${demandeId}/proformas`, payload, { withCredentials: true }); }
  confirmerBudget(demandeId: number, commentaire: string): Observable<any> { return this.http.post(`/api/achats/demandes/${demandeId}/budget-confirmation`, { commentaire }, { withCredentials: true }); }
  choix(demandeId: number, payload: any): Observable<any> { return this.http.post(`/api/achats/demandes/${demandeId}/choix`, payload, { withCredentials: true }); }
  genererBc(proformaId: number): Observable<any> { return this.http.post(`/api/achats/proformas/${proformaId}/generer-bc`, {}, { withCredentials: true }); }

  bonsCommande(): Observable<BonCommandeRow[]> { return this.http.get<BonCommandeRow[]>('/api/achats/bons-commande', { withCredentials: true }); }
  bonCommande(id: number): Observable<BonCommandeDetail> { return this.http.get<BonCommandeDetail>(`/api/achats/bons-commande/${id}`, { withCredentials: true }); }
  approuverBonCommande(id:number): Observable<any> { return this.http.post(`/api/achats/bons-commande/${id}/approbation`, {}, { withCredentials: true }); }

  receptions(bcId: number): Observable<ReceptionRow[]> { return this.http.get<ReceptionRow[]>(`/api/achats/bons-commande/${bcId}/receptions`, { withCredentials: true }); }
  creerReception(bcId: number, payload: any): Observable<any> { return this.http.post(`/api/achats/bons-commande/${bcId}/receptions`, payload, { withCredentials: true }); }
  validerReception(id: number): Observable<any> { return this.http.post(`/api/achats/receptions/${id}/valider`, {}, { withCredentials: true }); }

  factures(bcId: number): Observable<FactureRow[]> { return this.http.get<FactureRow[]>(`/api/achats/bons-commande/${bcId}/factures`, { withCredentials: true }); }
  creerFacture(bcId: number, payload: any): Observable<any> { return this.http.post(`/api/achats/bons-commande/${bcId}/factures`, payload, { withCredentials: true }); }
  payerFacture(factureId: number, payload: any): Observable<any> { return this.http.post(`/api/achats/factures/${factureId}/paiements`, payload, { withCredentials: true }); }
  resoudreLitige(factureId: number, commentaire: string): Observable<any> { return this.http.post(`/api/achats/factures/${factureId}/exception-finance`, { commentaire }, { withCredentials: true }); }
  creerAvenant(bcId:number, payload:any): Observable<any> { return this.http.post(`/api/achats/bons-commande/${bcId}/avenant`, payload, { withCredentials: true }); }
  creerBonRetour(receptionId:number, motif:string): Observable<any> { return this.http.post(`/api/achats/receptions/${receptionId}/bon-retour`, {motif}, { withCredentials: true }); }
  creerReclamation(receptionId:number, ligneBonCommandeId:number, type:string, commentaire:string): Observable<any> {
    return this.http.post(`/api/achats/receptions/${receptionId}/reclamation`, {ligneBonCommandeId,type,commentaire}, { withCredentials: true });
  }
}
