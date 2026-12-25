import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { authInterceptor } from './auth-interceptor';
import { Session } from './session';

function authorizationSentTo(url: string, accessToken: string | undefined): string | null {
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(withInterceptors([authInterceptor])),
      provideHttpClientTesting(),
      { provide: Session, useValue: { accessToken: () => accessToken } },
    ],
  });
  TestBed.inject(HttpClient).get(url).subscribe();
  const [sent] = TestBed.inject(HttpTestingController).match(() => true);
  return sent.request.headers.get('Authorization');
}

describe('authInterceptor', () => {
  it.each(['/api/v1/orders', 'api/v1/orders', 'http://localhost:3000/api/v1/orders'])(
    'adds the token to %s',
    (url) => {
      expect(authorizationSentTo(url, 'secret')).toBe('Bearer secret');
    },
  );

  it.each([
    'https://other.example/api/v1/orders',
    '//other.example/api/v1/orders',
    '/\\other.example/api/v1/orders',
    'http://localhost.other.example/api/v1/orders',
    'http://localhost:8091/api/v1/orders',
    '/api.example/v1/orders',
    '/apis/v1/orders',
    '/api/../other',
    '/other?next=/api/v1/orders',
  ])('does not add the token to %s', (url) => {
    expect(authorizationSentTo(url, 'secret')).toBeNull();
  });

  it('sends a visitor without a token', () => {
    expect(authorizationSentTo('/api/v1/shows', undefined)).toBeNull();
  });
});
