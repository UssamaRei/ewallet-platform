import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, RouterStateSnapshot } from '@angular/router';
import { authGuard } from './auth.guard';
import { AuthService } from './auth.service';

describe('authGuard', () => {
  const route = {} as ActivatedRouteSnapshot;
  const state = { url: '/transfers' } as RouterStateSnapshot;

  function runGuard(authenticated: boolean) {
    const auth = {
      authenticated: signal(authenticated),
      login: vi.fn().mockResolvedValue(undefined),
    };
    TestBed.configureTestingModule({ providers: [{ provide: AuthService, useValue: auth }] });
    const result = TestBed.runInInjectionContext(() => authGuard(route, state));
    return { result, auth };
  }

  it('lets logged-in users through', () => {
    const { result, auth } = runGuard(true);

    expect(result).toBe(true);
    expect(auth.login).not.toHaveBeenCalled();
  });

  it('sends visitors to Keycloak and back to the page they asked for', () => {
    const { result, auth } = runGuard(false);

    expect(result).toBe(false);
    expect(auth.login).toHaveBeenCalledWith('/transfers');
  });
});
