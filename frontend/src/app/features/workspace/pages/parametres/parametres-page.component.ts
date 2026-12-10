import { Component, OnInit, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { NotificationService } from '../../../../core/notifications/notification.service';

@Component({
  selector: 'app-parametres-page',
  standalone: true,
  imports: [FormsModule, ButtonModule],
  templateUrl: './parametres-page.component.html',
  styleUrl: '../achats/achats-page.component.scss'
})
export class ParametresPageComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly notifications = inject(NotificationService);
  params: Array<{cle:string; valeur:string; description:string}> = [];
  users: Array<any> = [];
  roles: Array<any> = [];
  audit: Array<any> = [];
  ngOnInit(): void { this.load(); }
  load(): void {
    this.http.get<any[]>('/api/admin/parametres', {withCredentials:true}).subscribe({next: r => this.params = r});
    this.http.get<any[]>('/api/admin/users', {withCredentials:true}).subscribe({next: r => this.users = r});
    this.http.get<any[]>('/api/admin/roles', {withCredentials:true}).subscribe({next: r => this.roles = r});
    this.http.get<any[]>('/api/admin/audit-logs', {withCredentials:true}).subscribe({next: r => this.audit = r});
  }
  save(p: {cle:string; valeur:string}): void {
    this.http.put(`/api/admin/parametres/${encodeURIComponent(p.cle)}`, {valeur: p.valeur}, {withCredentials:true}).subscribe({
      next: () => this.notifications.success('Paramètre enregistré', p.cle),
      error: () => this.notifications.error('Erreur', 'Enregistrement impossible (rôle ADMIN requis).')
    });
  }
}
