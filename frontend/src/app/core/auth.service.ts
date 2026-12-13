import { Injectable, InjectionToken, computed, inject, signal } from '@angular/core';
import Keycloak from 'keycloak-js';
import { environment } from '../../environments/environment';

/** The Keycloak adapter, behind a token so tests can replace it with a fake. */
export const KEYCLOAK = new InjectionToken<Keycloak>('Keycloak', {
  providedIn: 'root',
  factory: () => new Keycloak(environment.keycloak),
});

export interface UserProfile {
  id: string;
  name: string;
  username: string;
  admin: boolean;
}

/**
 * Login with Keycloak (OpenID Connect, authorization code flow with PKCE).
 * The app never sees the password: Keycloak's login page handles it and sends back tokens.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly keycloak = inject(KEYCLOAK);
  private readonly profile = signal<UserProfile | null>(null);

  readonly user = this.profile.asReadonly();
  readonly authenticated = computed(() => this.profile() !== null);
  /** True when Keycloak could not be reached at startup. */
  readonly unavailable = signal(false);

  /**
   * Runs once at startup: picks up an existing Keycloak session without forcing a login.
   * check-sso does a quick redirect to Keycloak (prompt=none) instead of a hidden iframe,
   * because iframes need third-party cookies, which browsers now block.
   */
  async init(): Promise<void> {
    try {
      const authenticated = await this.keycloak.init({
        onLoad: 'check-sso',
        pkceMethod: 'S256',
        checkLoginIframe: false,
      });
      if (authenticated) {
        this.profile.set(this.readProfile());
      }
    } catch {
      this.unavailable.set(true);
    }
  }

  login(redirectPath = '/accounts'): Promise<void> {
    return this.keycloak.login({ redirectUri: location.origin + redirectPath });
  }

  register(): Promise<void> {
    return this.keycloak.register({ redirectUri: `${location.origin}/accounts` });
  }

  logout(): Promise<void> {
    return this.keycloak.logout({ redirectUri: location.origin });
  }

  /** A valid access token, refreshed first if it expires within 30 seconds. */
  async accessToken(): Promise<string> {
    try {
      await this.keycloak.updateToken(30);
    } catch {
      // The refresh token expired too (session ended in Keycloak): log in again.
      await this.login(location.pathname);
      throw new Error('Session expired');
    }
    return this.keycloak.token!;
  }

  private readProfile(): UserProfile {
    const token = this.keycloak.tokenParsed!;
    const username = String(token['preferred_username'] ?? '');
    return {
      id: token.sub!,
      name: String(token['name'] ?? username),
      username,
      admin: this.keycloak.hasRealmRole('admin'),
    };
  }
}
