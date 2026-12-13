import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { errorMessage } from '../../core/api/error-message';
import { Notification, NotificationType } from '../../core/api/models';
import { NotificationApi } from '../../core/api/notification-api';

const ICONS: Record<NotificationType, string> = {
  TRANSFER_SENT: '↗',
  TRANSFER_RECEIVED: '↙',
  TRANSFER_FAILED: '!',
};

@Component({
  selector: 'app-notifications-page',
  imports: [DatePipe],
  templateUrl: './notifications-page.html',
  styleUrl: './notifications-page.scss',
})
export class NotificationsPage {
  private readonly api = inject(NotificationApi);

  protected readonly icons = ICONS;
  protected readonly notifications = signal<Notification[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);

  constructor() {
    this.load();
  }

  protected load(): void {
    this.api.list().subscribe({
      next: (notifications) => {
        this.notifications.set(notifications);
        this.error.set(null);
        this.loading.set(false);
      },
      error: (error) => {
        this.error.set(errorMessage(error));
        this.loading.set(false);
      },
    });
  }
}
