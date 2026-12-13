import { Transfer } from '../../core/api/models';

export type Direction = 'sent' | 'received';

/**
 * A user sees transfers they started or received, and a transfer is shown to the receiver only
 * once it is completed. So a transfer from someone else's account that completed was received;
 * anything else was started by the user.
 */
export function directionOf(transfer: Transfer, myAccountIds: ReadonlySet<string>): Direction {
  const fromMe = myAccountIds.has(transfer.sourceAccountId);
  return !fromMe && transfer.status === 'COMPLETED' ? 'received' : 'sent';
}
