import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export interface StockArticleResponse {
  id: number;
  sku: string;
  libelle: string;
  unite: string;
  stock_disponible: number;
  stock_quarantaine: number;
  est_matiere_premiere: boolean;
  surplus_reception_autorise: boolean;
}

@Injectable({ providedIn: 'root' })
export class StockService {
  private readonly http = inject(HttpClient);
  articles(): Observable<StockArticleResponse[]> { return this.http.get<StockArticleResponse[]>('/api/stock/articles', { withCredentials: true }); }
  movements(): Observable<Record<string, unknown>[]> { return this.http.get<Record<string, unknown>[]>('/api/stock/mouvements', { withCredentials: true }); }
  release(articleId: number, quantity: number): Observable<Record<string, unknown>> {
    return this.http.post<Record<string, unknown>>(`/api/stock/articles/${articleId}/liberer-quarantaine`, { quantite: quantity }, { withCredentials: true });
  }
  inventory(lines: Array<{ articleId: number; stockCompte: number; mettreEnQuarantaine: boolean }>): Observable<Record<string, unknown>> {
    return this.http.post<Record<string, unknown>>('/api/stock/inventaires', { lignes: lines }, { withCredentials: true });
  }
}
