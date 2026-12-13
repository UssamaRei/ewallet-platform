import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { Account } from '../../core/api/models';
import { AccountCard } from './account-card';

const ACCOUNT: Account = {
  id: '11111111-1111-1111-1111-111111111111',
  accountNumber: 'EW0001',
  ownerId: 'me',
  ownerName: 'Oussama Sina',
  currency: 'MAD',
  balance: 100,
  status: 'ACTIVE',
  createdAt: '',
};

describe('AccountCard', () => {
  let fixture: ComponentFixture<AccountCard>;
  let page: HTMLElement;

  async function render(account: Account, admin = false) {
    TestBed.configureTestingModule({
      imports: [AccountCard],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    fixture = TestBed.createComponent(AccountCard);
    fixture.componentRef.setInput('account', account);
    fixture.componentRef.setInput('admin', admin);
    await fixture.whenStable();
    page = fixture.nativeElement;
  }

  const buttons = () =>
    [...page.querySelectorAll('button')].map((button) => button.textContent!.trim());

  it('shows the balance with its currency', async () => {
    await render(ACCOUNT);

    expect(page.querySelector('.balance')?.textContent).toBe('100.00 MAD');
  });

  it('tops up the account and emits the updated account', async () => {
    await render(ACCOUNT);
    const changed = vi.fn();
    fixture.componentInstance.changed.subscribe(changed);
    const input = page.querySelector<HTMLInputElement>('input')!;
    input.value = '50';
    input.dispatchEvent(new Event('input'));

    page.querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    const request = TestBed.inject(HttpTestingController).expectOne(
      `${environment.apiUrl}/api/v1/accounts/${ACCOUNT.id}/deposits`,
    );
    expect(request.request.body).toEqual({ amount: 50 });
    request.flush({ ...ACCOUNT, balance: 150 });

    expect(changed).toHaveBeenCalledWith(expect.objectContaining({ balance: 150 }));
  });

  it('lets only the back office reactivate a frozen account', async () => {
    await render({ ...ACCOUNT, status: 'FROZEN' }, false);
    expect(buttons()).not.toContain('Reactivate');
    expect(page.textContent).toContain('contact the back office');

    TestBed.resetTestingModule();
    await render({ ...ACCOUNT, status: 'FROZEN' }, true);
    expect(buttons()).toContain('Reactivate');
  });
});
