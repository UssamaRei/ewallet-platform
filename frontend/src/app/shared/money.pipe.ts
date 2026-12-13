import { Pipe, PipeTransform } from '@angular/core';

const FORMAT = new Intl.NumberFormat('en-US', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

/** 1250.5 → "1,250.50 MAD": the amount, then the currency code, as on Moroccan statements. */
@Pipe({ name: 'money' })
export class MoneyPipe implements PipeTransform {
  transform(amount: number | null | undefined, currency: string | null = 'MAD'): string {
    return amount === null || amount === undefined
      ? ''
      : `${FORMAT.format(amount)} ${currency ?? 'MAD'}`;
  }
}
