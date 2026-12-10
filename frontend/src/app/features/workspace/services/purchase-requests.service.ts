import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export interface ArticleOption {
  id: number;
  sku: string;
  libelle: string;
  unite: string;
  matierePremiere: boolean;
  surplusReceptionAutorise: boolean;
  stockDisponible: number;
  stockQuarantaine: number;
}

export interface PurchaseRequestLinePayload {
  articleId: number;
  quantite: number;
  prixEstime: number;
  motif?: string;
}

export interface CreatePurchaseRequestPayload {
  departementId?: number;
  dateSouhaitee?: string;
  centreCout?: string;
  justification: string;
  priorite: string;
  typeBesoin: 'MP' | 'HORS_MP';
  lignes: PurchaseRequestLinePayload[];
}

export interface DepartmentOption { id: number; code: string; nom: string; }

@Injectable({ providedIn: 'root' })
export class PurchaseRequestsService {
  private readonly http = inject(HttpClient);
  private readonly endpoint = '/api/achats';

  list(): Observable<Record<string, unknown>[]> { return this.http.get<Record<string, unknown>[]>(`${this.endpoint}/demandes`, { withCredentials: true }); }
  pending(): Observable<Record<string, unknown>[]> { return this.http.get<Record<string, unknown>[]>(`${this.endpoint}/demandes/validation`, { withCredentials: true }); }
  articles(): Observable<ArticleOption[]> { return this.http.get<ArticleOption[]>(`${this.endpoint}/articles`, { withCredentials: true }); }
  departments(): Observable<DepartmentOption[]> { return this.http.get<DepartmentOption[]>(`${this.endpoint}/departements`, { withCredentials: true }); }
  create(payload: CreatePurchaseRequestPayload): Observable<Record<string, unknown>> { return this.http.post<Record<string, unknown>>(`${this.endpoint}/demandes`, payload, { withCredentials: true }); }
  submit(id: number): Observable<Record<string, unknown>> { return this.http.post<Record<string, unknown>>(`${this.endpoint}/demandes/${id}/soumettre`, {}, { withCredentials: true }); }
  decide(id: number, decision: 'APPROUVE' | 'REJETE', commentaire: string): Observable<Record<string, unknown>> {
    return this.http.post<Record<string, unknown>>(`${this.endpoint}/demandes/${id}/decision`, { decision, commentaire }, { withCredentials: true });
  }
}
