/** Shapes of the JSON returned by the services (see their API tables in the README). */

export type AccountStatus = 'ACTIVE' | 'FROZEN' | 'CLOSED';

export interface Account {
  id: string;
  accountNumber: string;
  ownerId: string;
  ownerName: string;
  currency: string;
  balance: number;
  status: AccountStatus;
  createdAt: string;
}

export type TransferStatus = 'PENDING' | 'COMPLETED' | 'FAILED';

export interface Transfer {
  id: string;
  sourceAccountId: string;
  targetAccountId: string;
  amount: number;
  currency: string | null;
  status: TransferStatus;
  failureReason: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface TransferRequest {
  sourceAccountId: string;
  targetAccountId: string;
  amount: number;
}

export type NotificationType = 'TRANSFER_SENT' | 'TRANSFER_RECEIVED' | 'TRANSFER_FAILED';

export interface Notification {
  id: string;
  accountId: string;
  transferId: string;
  type: NotificationType;
  message: string;
  createdAt: string;
}
