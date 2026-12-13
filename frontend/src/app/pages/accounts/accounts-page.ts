import { Component, computed, inject, signal } from '@angular/core';
import { AccountApi } from '../../core/api/account-api';
import { errorMessage } from '../../core/api/error-message';
import { Account } from '../../core/api/models';
import { AuthService } from '../../core/auth.service';
import { MoneyPipe } from '../../shared/money.pipe';
import { AccountCard } from './account-card';

@Component({
  selector: 'app-accounts-page',
  imports: [AccountCard, MoneyPipe],
  templateUrl: './accounts-page.html',
  styleUrl: './accounts-page.scss',
})
export class AccountsPage {
  private readonly api = inject(AccountApi);
  protected readonly auth = inject(AuthService);

  protected readonly accounts = signal<Account[]>([]);
  protected readonly loading = signal(true);
  protected readonly opening = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly totalMad = computed(() =>
    this.accounts()
      .filter((account) => account.currency === 'MAD')
      .reduce((sum, account) => sum + account.balance, 0),
  );

  constructor() {
    this.api.list().subscribe({
      next: (accounts) => {
        this.accounts.set(accounts);
        this.loading.set(false);
      },
      error: (error) => {
        this.error.set(errorMessage(error));
        this.loading.set(false);
      },
    });
  }

  protected open(): void {
    this.opening.set(true);
    this.error.set(null);
    this.api.open().subscribe({
      next: (account) => {
        this.accounts.update((accounts) => [...accounts, account]);
        this.opening.set(false);
      },
      error: (error) => {
        this.error.set(errorMessage(error));
        this.opening.set(false);
      },
    });
  }

  protected replace(updated: Account): void {
    this.accounts.update((accounts) =>
      accounts.map((account) => (account.id === updated.id ? updated : account)),
    );
  }
}
