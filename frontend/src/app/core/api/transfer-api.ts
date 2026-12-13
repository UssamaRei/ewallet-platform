import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { environment } from '../../../environments/environment';
import { Transfer, TransferRequest } from './models';

@Injectable({ providedIn: 'root' })
export class TransferApi {
  private readonly http = inject(HttpClient);
  private readonly url = `${environment.apiUrl}/api/v1/transfers`;

  /**
   * Sending the same request again with the same key returns the first transfer
   * instead of moving the money twice.
   */
  send(request: TransferRequest, idempotencyKey: string) {
    return this.http.post<Transfer>(this.url, request, {
      headers: { 'Idempotency-Key': idempotencyKey },
    });
  }

  /** Transfers the logged-in user sent or received, newest first. */
  list() {
    return this.http.get<Transfer[]>(this.url);
  }
}
