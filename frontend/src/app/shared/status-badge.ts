import { Component, computed, input } from '@angular/core';

const STYLES: Record<string, string> = {
  ACTIVE: 'badge-success',
  COMPLETED: 'badge-success',
  PENDING: 'badge-warning',
  FROZEN: 'badge-info',
  FAILED: 'badge-danger',
  CLOSED: 'badge-danger',
};

/** Coloured pill for an account or transfer status. */
@Component({
  selector: 'app-status-badge',
  template: `<span class="badge" [class]="style()">{{ status() }}</span>`,
})
export class StatusBadge {
  readonly status = input.required<string>();
  protected readonly style = computed(() => STYLES[this.status()] ?? 'badge-info');
}
