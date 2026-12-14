import { Component, OnInit, inject } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { ButtonModule } from 'primeng/button';
import { FormsModule } from '@angular/forms';
import { StockArticleResponse, StockService } from '../../services/stock.service';

interface ArticleStock extends StockArticleResponse {}

@Component({
  selector: 'app-stock-page',
  standalone: true,
  imports: [DecimalPipe, FormsModule, ButtonModule],
  templateUrl: './stock-page.component.html',
  styleUrl: '../achats/achats-page.component.scss'
})
export class StockPageComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly stock = inject(StockService);
  rows: ArticleStock[] = [];
  movements: Record<string, unknown>[] = [];
  inventoryId: number | null = null;
  pendingInventories: Array<{ id: number; numero: string }> = [];
  inventoryRows: Array<{ articleId: number; stockCompte: number; mettreEnQuarantaine: boolean }> = [];
  busy = false;
  loading = true;
  ngOnInit(): void { this.load(); this.loadInventories(); }
  loadInventories(): void {
    this.http.get<Array<{ id: number; numero: string; statut: string }>>('/api/stock/inventaires', { withCredentials: true })
      .subscribe({ next: (items) => this.pendingInventories = items.filter((item) => item.statut === 'A_APPROUVER') });
  }
  load(): void {
    this.loading = true;
    this.stock.articles().subscribe({
      next: (r) => { this.rows = r; this.loading = false; this.stock.movements().subscribe({ next: (m) => this.movements = m }); },
      error: () => { this.loading = false; }
    });
  }
  liberer(a: ArticleStock): void {
    const raw = window.prompt(`Quantité à libérer (${a.libelle}), maximum ${a.stock_quarantaine} ${a.unite} :`);
    if (raw === null) return;
    const quantity = Number(raw);
    if (!Number.isFinite(quantity) || quantity <= 0) return;
    this.stock.release(a.id, quantity).subscribe({ next: () => this.load() });
  }
  demarrerInventaire(): void {
    if (!this.inventoryRows.length) this.inventoryRows = this.rows.map((a) => ({ articleId: a.id, stockCompte: a.stock_disponible + a.stock_quarantaine, mettreEnQuarantaine: false }));
  }
  enregistrerInventaire(): void {
    if (!this.inventoryRows.length || this.busy) return;
    this.busy = true;
    this.stock.inventory(this.inventoryRows).subscribe({
      next: (result) => { this.inventoryId = Number(result['id']); this.busy = false; },
      error: () => this.busy = false
    });
  }
  soumettreInventaire(): void {
    if (this.inventoryId === null || this.busy) return;
    this.busy = true;
    this.http.post(`/api/stock/inventaires/${this.inventoryId}/valider`, {}, { withCredentials: true }).subscribe({
      next: () => { this.busy = false; this.inventoryId = null; this.inventoryRows = []; this.loadInventories(); },
      error: () => this.busy = false
    });
  }
  approuverInventaire(id: number): void {
    if (this.busy) return;
    this.busy = true;
    this.http.post(`/api/stock/inventaires/${id}/approuver`, {}, { withCredentials: true }).subscribe({
      next: () => { this.busy = false; this.loadInventories(); this.load(); },
      error: () => this.busy = false
    });
  }
}
