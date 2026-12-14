import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export interface ArticleOption {
  id: number; sku: string; libelle: string; unite: string;
  matierePremiere: boolean; surplusReceptionAutorise: boolean;
  stockDisponible: number; stockQuarantaine: number;
}
export interface DepartementOption { id: number; code: string; nom: string; }

export interface DemandeAchatSummary {
  id: number; numero: string; dateSouhaitee: string | null; priorite: string;
  typeBesoin: string; statut: string; statutLibelle: string; montantEstime: number; createdAt: string;
}

export interface DemandeAchatDetail extends DemandeAchatSummary {
  demandeurId: number; centreCout: string | null; justification: string;
  budgetConfirme: boolean; submittedAt: string | null;
  lignes: Array<{ id: number; articleId: number; articleLibelle: string; unite: string; quantite: number; prixEstime: number; motif: string | null; }>;
}

export interface CreateDemandeAchatPayload {
  departementId: number | null;
  dateSouhaitee: string | null;
  centreCout: string | null;
  justification: string;
  priorite: string;
  typeBesoin: string;
  lignes: Array<{ articleId: number; quantite: number; prixEstime: number; motif: string | null; }>;
}

@Injectable({ providedIn: 'root' })
export class AchatService {
  constructor(private readonly http: HttpClient) {}

  articles(): Observable<ArticleOption[]> {
    return this.http.get<ArticleOption[]>('/api/achats/articles', { withCredentials: true });
  }
  departements(): Observable<DepartementOption[]> {
    return this.http.get<DepartementOption[]>('/api/achats/departements', { withCredentials: true });
  }
  mesDemandes(): Observable<DemandeAchatSummary[]> {
    return this.http.get<DemandeAchatSummary[]>('/api/achats/demandes', { withCredentials: true });
  }
  demandesAValider(): Observable<DemandeAchatDetail[]> {
    return this.http.get<DemandeAchatDetail[]>('/api/achats/demandes/validation', { withCredentials: true });
  }
  detail(id: number): Observable<DemandeAchatDetail> {
    return this.http.get<DemandeAchatDetail>(`/api/achats/demandes/${id}`, { withCredentials: true });
  }
  creer(payload: CreateDemandeAchatPayload): Observable<DemandeAchatDetail> {
    return this.http.post<DemandeAchatDetail>('/api/achats/demandes', payload, { withCredentials: true });
  }
  soumettre(id: number): Observable<DemandeAchatDetail> {
    return this.http.post<DemandeAchatDetail>(`/api/achats/demandes/${id}/soumettre`, {}, { withCredentials: true });
  }
  decider(id: number, decision: 'APPROUVE'|'REJETE', commentaire: string): Observable<DemandeAchatDetail> {
    return this.http.post<DemandeAchatDetail>(`/api/achats/demandes/${id}/decision`, { decision, commentaire }, { withCredentials: true });
  }
  servirDepuisStock(id: number): Observable<{ ok: boolean; statut: string }> {
    return this.http.post<{ ok: boolean; statut: string }>(`/api/achats/demandes/${id}/servir-stock`, {}, { withCredentials: true });
  }
}
