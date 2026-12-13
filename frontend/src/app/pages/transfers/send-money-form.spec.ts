import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { Account, Transfer } from '../../core/api/models';
import { SendMoneyForm } from './send-money-form';

const MY_ACCOUNT: Account = {
  id: '11111111-1111-1111-1111-111111111111',
  accountNumber: 'EW0001',
  ownerId: 'me',
  ownerName: 'Oussama Sina',
  currency: 'MAD',
  balance: 100,
  status: 'ACTIVE',
  createdAt: '',
};
const SARA_ACCOUNT_ID = '22222222-2222-2222-2222-222222222222';
const URL = `${environment.apiUrl}/api/v1/transfers`;

describe('SendMoneyForm', () => {
  let fixture: ComponentFixture<SendMoneyForm>;
  let backend: HttpTestingController;
  let page: HTMLElement;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [SendMoneyForm],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    fixture = TestBed.createComponent(SendMoneyForm);
    fixture.componentRef.setInput('accounts', [MY_ACCOUNT]);
    await fixture.whenStable();
    backend = TestBed.inject(HttpTestingController);
    page = fixture.nativeElement;
  });

  afterEach(() => backend.verify());

  function type(selector: string, value: string) {
    const input = page.querySelector<HTMLInputElement>(selector)!;
    input.value = value;
    input.dispatchEvent(new Event('input'));
  }

  async function submit() {
    page.querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    await fixture.whenStable();
  }

  function fillValidTransfer(amount = '25.50') {
    type('#target', SARA_ACCOUNT_ID);
    type('#amount', amount);
  }

  it('sends the transfer from the preselected account with an idempotency key', async () => {
    fillValidTransfer();
    await submit();

    const request = backend.expectOne(URL);
    expect(request.request.body).toEqual({
      sourceAccountId: MY_ACCOUNT.id,
      targetAccountId: SARA_ACCOUNT_ID,
      amount: 25.5,
    });
    expect(request.request.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/);
  });

  it('reuses the same key when the same transfer is retried after a network error', async () => {
    fillValidTransfer();
    await submit();
    const first = backend.expectOne(URL);
    first.error(new ProgressEvent('error'), { status: 0 });
    await fixture.whenStable();
    expect(page.textContent).toContain('cannot be reached');

    await submit();
    const retry = backend.expectOne(URL);

    expect(retry.request.headers.get('Idempotency-Key')).toBe(
      first.request.headers.get('Idempotency-Key'),
    );
  });

  it('uses a new key as soon as the transfer details change', async () => {
    fillValidTransfer('10');
    await submit();
    const first = backend.expectOne(URL);
    first.error(new ProgressEvent('error'), { status: 0 });
    await fixture.whenStable();

    type('#amount', '20');
    await submit();
    const second = backend.expectOne(URL);

    expect(second.request.headers.get('Idempotency-Key')).not.toBe(
      first.request.headers.get('Idempotency-Key'),
    );
  });

  it('shows why a transfer failed', async () => {
    fillValidTransfer();
    await submit();
    backend
      .expectOne(URL)
      .flush({ status: 'FAILED', failureReason: 'Insufficient funds' } as Transfer);
    await fixture.whenStable();

    expect(page.querySelector('.alert-error')?.textContent).toContain('Insufficient funds');
  });

  it('does not call the server when the receiver is not a valid account ID', async () => {
    type('#target', 'sara');
    type('#amount', '10');
    await submit();

    backend.expectNone(URL);
    expect(page.querySelector('.field-error')?.textContent).toContain("receiver's account ID");
  });
});
