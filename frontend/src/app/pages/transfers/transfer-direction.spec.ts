import { Transfer, TransferStatus } from '../../core/api/models';
import { directionOf } from './transfer-direction';

const MINE = new Set(['my-account']);

function transfer(sourceAccountId: string, status: TransferStatus): Transfer {
  return {
    id: 't1',
    sourceAccountId,
    targetAccountId: sourceAccountId === 'my-account' ? 'their-account' : 'my-account',
    amount: 10,
    currency: 'MAD',
    status,
    failureReason: null,
    createdAt: '',
    updatedAt: '',
  };
}

describe('directionOf', () => {
  it('a transfer from one of my accounts was sent', () => {
    expect(directionOf(transfer('my-account', 'COMPLETED'), MINE)).toBe('sent');
  });

  it('a completed transfer from someone else was received', () => {
    expect(directionOf(transfer('their-account', 'COMPLETED'), MINE)).toBe('received');
  });

  it('a failed transfer from someone else account was one I tried to send', () => {
    // Receivers only see completed transfers, so a failed one here was started by me.
    expect(directionOf(transfer('their-account', 'FAILED'), MINE)).toBe('sent');
  });
});
