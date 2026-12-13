import { MoneyPipe } from './money.pipe';
import { moneyAmount } from './validators';
import { FormControl } from '@angular/forms';

describe('MoneyPipe', () => {
  const pipe = new MoneyPipe();

  it('formats with two decimals, thousands separators and the currency code', () => {
    expect(pipe.transform(1250.5, 'MAD')).toBe('1,250.50 MAD');
  });

  it('defaults to MAD and prints nothing for a missing amount', () => {
    expect(pipe.transform(3, null)).toBe('3.00 MAD');
    expect(pipe.transform(null)).toBe('');
  });
});

describe('moneyAmount validator', () => {
  it.each([10, 10.5, 10.25, '7'])('accepts %s', (value) => {
    expect(moneyAmount(new FormControl(value))).toBeNull();
  });

  it.each([10.255, -3])('rejects %s', (value) => {
    expect(moneyAmount(new FormControl(value))).toEqual({ money: true });
  });
});
