import { Component, computed, effect, inject, input, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  AbstractControl,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { errorMessage } from '../../core/api/error-message';
import { Account, Transfer } from '../../core/api/models';
import { TransferApi } from '../../core/api/transfer-api';
import { MoneyPipe } from '../../shared/money.pipe';
import { UUID_PATTERN, moneyAmount } from '../../shared/validators';

function differentAccounts(group: AbstractControl): ValidationErrors | null {
  const { sourceAccountId, targetAccountId } = group.value;
  return sourceAccountId && sourceAccountId === targetAccountId ? { sameAccount: true } : null;
}

@Component({
  selector: 'app-send-money-form',
  imports: [ReactiveFormsModule, MoneyPipe],
  templateUrl: './send-money-form.html',
})
export class SendMoneyForm {
  private readonly api = inject(TransferApi);

  readonly accounts = input.required<Account[]>();
  readonly sent = output<Transfer>();

  protected readonly activeAccounts = computed(() =>
    this.accounts().filter((account) => account.status === 'ACTIVE'),
  );
  protected readonly form = new FormGroup(
    {
      sourceAccountId: new FormControl('', { nonNullable: true, validators: Validators.required }),
      targetAccountId: new FormControl('', {
        nonNullable: true,
        validators: [Validators.required, Validators.pattern(UUID_PATTERN)],
      }),
      amount: new FormControl<number | null>(null, [
        Validators.required,
        Validators.min(0.01),
        moneyAmount,
      ]),
    },
    { validators: differentAccounts },
  );
  protected readonly sending = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly result = signal<Transfer | null>(null);

  /**
   * Identifies this transfer for the server. Kept when the same values are submitted again
   * (after a timeout, say), so a retry cannot pay twice; renewed as soon as the values change.
   */
  private idempotencyKey = crypto.randomUUID();

  constructor() {
    this.form.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe(() => (this.idempotencyKey = crypto.randomUUID()));

    // Preselect the first active account once the accounts are known.
    effect(() => {
      const first = this.activeAccounts()[0];
      const source = this.form.controls.sourceAccountId;
      if (first && !source.value) {
        source.setValue(first.id);
      }
    });
  }

  protected submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const { sourceAccountId, targetAccountId, amount } = this.form.getRawValue();
    this.sending.set(true);
    this.error.set(null);
    this.result.set(null);
    this.api
      .send({ sourceAccountId, targetAccountId, amount: amount! }, this.idempotencyKey)
      .subscribe({
        next: (transfer) => {
          this.sending.set(false);
          this.result.set(transfer);
          this.form.reset({ sourceAccountId, targetAccountId: '', amount: null });
          this.sent.emit(transfer);
        },
        error: (error) => {
          // The key is kept: sending the same values again is a safe retry.
          this.sending.set(false);
          this.error.set(errorMessage(error));
        },
      });
  }
}
