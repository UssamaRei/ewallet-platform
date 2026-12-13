import { TestBed } from '@angular/core/testing';
import { AuthService, KEYCLOAK } from './auth.service';

function fakeKeycloak(overrides: Record<string, unknown> = {}) {
  return {
    init: vi.fn().mockResolvedValue(true),
    tokenParsed: { sub: 'kc-user-1', name: 'Oussama Sina', preferred_username: 'oussama' },
    token: 'access-token',
    hasRealmRole: vi.fn((role: string) => role === 'admin'),
    updateToken: vi.fn().mockResolvedValue(false),
    login: vi.fn().mockResolvedValue(undefined),
    ...overrides,
  };
}

function setUp(keycloak: ReturnType<typeof fakeKeycloak>) {
  TestBed.configureTestingModule({ providers: [{ provide: KEYCLOAK, useValue: keycloak }] });
  return TestBed.inject(AuthService);
}

describe('AuthService', () => {
  it('reads the user profile from the token after login', async () => {
    const auth = setUp(fakeKeycloak());

    await auth.init();

    expect(auth.authenticated()).toBe(true);
    expect(auth.user()).toEqual({
      id: 'kc-user-1',
      name: 'Oussama Sina',
      username: 'oussama',
      admin: true,
    });
  });

  it('stays anonymous when there is no Keycloak session', async () => {
    const auth = setUp(fakeKeycloak({ init: vi.fn().mockResolvedValue(false) }));

    await auth.init();

    expect(auth.authenticated()).toBe(false);
    expect(auth.unavailable()).toBe(false);
  });

  it('flags Keycloak as unavailable instead of crashing the app', async () => {
    const auth = setUp(fakeKeycloak({ init: vi.fn().mockRejectedValue(new Error('timeout')) }));

    await auth.init();

    expect(auth.unavailable()).toBe(true);
    expect(auth.authenticated()).toBe(false);
  });

  it('refreshes the token when it is about to expire', async () => {
    const keycloak = fakeKeycloak();
    const auth = setUp(keycloak);

    await expect(auth.accessToken()).resolves.toBe('access-token');
    expect(keycloak.updateToken).toHaveBeenCalledWith(30);
  });

  it('sends the user to the login page when the session has ended', async () => {
    const keycloak = fakeKeycloak({ updateToken: vi.fn().mockRejectedValue(new Error('expired')) });
    const auth = setUp(keycloak);

    await expect(auth.accessToken()).rejects.toThrow('Session expired');
    expect(keycloak.login).toHaveBeenCalled();
  });
});
