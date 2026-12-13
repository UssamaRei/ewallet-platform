import { HttpErrorResponse } from '@angular/common/http';
import { errorMessage } from './error-message';

describe('errorMessage', () => {
  it('uses the detail of an RFC 7807 problem', () => {
    const error = new HttpErrorResponse({
      status: 422,
      error: {
        title: 'Insufficient funds',
        detail: 'Account has balance 10.00, cannot debit 50.00',
      },
    });

    expect(errorMessage(error)).toBe('Account has balance 10.00, cannot debit 50.00');
  });

  it('lists the invalid fields of a validation problem', () => {
    const error = new HttpErrorResponse({
      status: 400,
      error: {
        detail: 'Validation failed',
        errors: { amount: 'must be greater than or equal to 0.01' },
      },
    });

    expect(errorMessage(error)).toBe('amount: must be greater than or equal to 0.01');
  });

  it('explains when the server cannot be reached', () => {
    expect(errorMessage(new HttpErrorResponse({ status: 0 }))).toContain('cannot be reached');
  });

  it('has a message for a forbidden call without a body', () => {
    expect(errorMessage(new HttpErrorResponse({ status: 403 }))).toBe(
      'You are not allowed to do this.',
    );
  });

  it('falls back to a generic message', () => {
    expect(errorMessage(new Error('boom'))).toBe('Something went wrong. Please try again.');
  });
});
