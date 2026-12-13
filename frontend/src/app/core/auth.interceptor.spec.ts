import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../environments/environment';
import { flushPromises } from '../../testing';
import { authInterceptor } from './auth.interceptor';
import { AuthService } from './auth.service';

describe('authInterceptor', () => {
  let http: HttpClient;
  let backend: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { accessToken: () => Promise.resolve('token-123') } },
      ],
    });
    http = TestBed.inject(HttpClient);
    backend = TestBed.inject(HttpTestingController);
  });

  afterEach(() => backend.verify());

  it('adds the bearer token to calls to the gateway', async () => {
    http.get(`${environment.apiUrl}/api/v1/accounts`).subscribe();
    await flushPromises();

    const request = backend.expectOne(`${environment.apiUrl}/api/v1/accounts`);
    expect(request.request.headers.get('Authorization')).toBe('Bearer token-123');
  });

  it('never sends the token to another host', async () => {
    http.get('https://cdn.example.com/rates.json').subscribe();
    await flushPromises();

    const request = backend.expectOne('https://cdn.example.com/rates.json');
    expect(request.request.headers.has('Authorization')).toBe(false);
  });
});
