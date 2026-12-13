import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { environment } from '../../../environments/environment';
import { Account } from './models';

@Injectable({ providedIn: 'root' })
export class AccountApi {
  private readonly http = inject(HttpClient);
  private readonly url = `${environment.apiUrl}/api/v1/accounts`;

  /** The logged-in user's accounts. */
  list() {
    return this.http.get<Account[]>(this.url);
  }

  open(currency = 'MAD') {
    return this.http.post<Account>(this.url, { currency });
  }

  deposit(id: string, amount: number) {
    return this.http.post<Account>(`${this.url}/${id}/deposits`, { amount });
  }

  freeze(id: string) {
    return this.http.post<Account>(`${this.url}/${id}/freeze`, null);
  }

  /** Admins only. */
  activate(id: string) {
    return this.http.post<Account>(`${this.url}/${id}/activate`, null);
  }
}
