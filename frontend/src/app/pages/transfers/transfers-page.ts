import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { forkJoin } from 'rxjs';
import { AccountApi } from '../../core/api/account-api';
import { errorMessage } from '../../core/api/error-message';
import { Account, Transfer } from '../../core/api/models';
import { TransferApi } from '../../core/api/transfer-api';
import { MoneyPipe } from '../../shared/money.pipe';
import { StatusBadge } from '../../shared/status-badge';
import { SendMoneyForm } from './send-money-form';
import { directionOf } from './transfer-direction';

@Component({
  selector: 'app-transfers-page',
  imports: [SendMoneyForm, StatusBadge, MoneyPipe, DatePipe],
  templateUrl: './transfers-page.html',
  styleUrl: './transfers-page.scss',
})
export class TransfersPage {
  private readonly accountApi = inject(AccountApi);
  private readonly transferApi = inject(TransferApi);

  protected readonly accounts = signal<Account[]>([]);
  protected readonly transfers = signal<Transfer[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);

  protected readonly rows = computed(() => {
    const mine = new Map(this.accounts().map((account) => [account.id, account.accountNumber]));
    const myIds = new Set(mine.keys());
    return this.transfers().map((transfer) => {
      const direction = directionOf(transfer, myIds);
      const other = direction === 'sent' ? transfer.targetAccountId : transfer.sourceAccountId;
      return { transfer, direction, counterparty: mine.get(other) ?? `${other.slice(0, 8)}…` };
    });
  });

  constructor() {
    this.load();
  }

  /** Balances and history both change after a transfer, so both are reloaded. */
  protected load(): void {
    forkJoin({ accounts: this.accountApi.list(), transfers: this.transferApi.list() }).subscribe({
      next: ({ accounts, transfers }) => {
        this.accounts.set(accounts);
        this.transfers.set(transfers);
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
