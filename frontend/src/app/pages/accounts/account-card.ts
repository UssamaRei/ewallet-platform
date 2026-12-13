import { Component, inject, input, output, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Observable } from 'rxjs';
import { AccountApi } from '../../core/api/account-api';
import { errorMessage } from '../../core/api/error-message';
import { Account } from '../../core/api/models';
import { MoneyPipe } from '../../shared/money.pipe';
import { StatusBadge } from '../../shared/status-badge';
import { moneyAmount } from '../../shared/validators';

/** One account: balance, top-up form, freeze (owner) and reactivate (admin) actions. */
@Component({
  selector: 'app-account-card',
  imports: [ReactiveFormsModule, MoneyPipe, StatusBadge],
  templateUrl: './account-card.html',
  styleUrl: './account-card.scss',
})
export class AccountCard {
  private readonly api = inject(AccountApi);

  readonly account = input.required<Account>();
  readonly admin = input(false);
  /** Emits the account as the server returned it after a change. */
  readonly changed = output<Account>();

  protected readonly topUp = new FormGroup({
    amount: new FormControl<number | null>(null, [
      Validators.required,
      Validators.min(0.01),
      moneyAmount,
    ]),
  });
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly copied = signal(false);

  protected deposit(): void {
    if (this.topUp.invalid) {
      this.topUp.markAllAsTouched();
      return;
    }
    const amount = this.topUp.controls.amount.value!;
    this.run(this.api.deposit(this.account().id, amount), () => this.topUp.reset());
  }

  protected freeze(): void {
    if (confirm('Freeze this account? Only the back office can reactivate it.')) {
      this.run(this.api.freeze(this.account().id));
    }
  }

  protected activate(): void {
    this.run(this.api.activate(this.account().id));
  }

  protected async copyId(): Promise<void> {
    await navigator.clipboard.writeText(this.account().id);
    this.copied.set(true);
    setTimeout(() => this.copied.set(false), 1500);
  }

  private run(request: Observable<Account>, onSuccess?: () => void): void {
    this.busy.set(true);
    this.error.set(null);
    request.subscribe({
      next: (account) => {
        this.busy.set(false);
        onSuccess?.();
        this.changed.emit(account);
      },
      error: (error) => {
        this.busy.set(false);
        this.error.set(errorMessage(error));
      },
    });
  }
}
