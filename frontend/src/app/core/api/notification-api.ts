import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { environment } from '../../../environments/environment';
import { Notification } from './models';

@Injectable({ providedIn: 'root' })
export class NotificationApi {
  private readonly http = inject(HttpClient);
  private readonly url = `${environment.apiUrl}/api/v1/notifications`;

  /** The logged-in user's 50 latest notifications. */
  list() {
    return this.http.get<Notification[]>(this.url);
  }
}
