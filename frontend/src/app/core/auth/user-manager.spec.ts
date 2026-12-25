import { User } from 'oidc-client-ts';
import { createUserManager } from './user-manager';

describe('createUserManager', () => {
  afterEach(() => {
    localStorage.clear();
    sessionStorage.clear();
    vi.restoreAllMocks();
  });

  it('keeps the tokens out of the storage of the browser', async () => {
    const users = createUserManager();
    const user = new User({
      access_token: 'access-secret',
      id_token: 'id-secret',
      refresh_token: 'refresh-secret',
      token_type: 'Bearer',
      profile: { sub: 'buyer', iss: 'issuer', aud: 'butaca-web', exp: 1, iat: 0 },
    });

    await users.storeUser(user);

    expect((await users.getUser())?.access_token).toBe('access-secret');
    expect(JSON.stringify({ ...localStorage, ...sessionStorage })).not.toContain('secret');
    expect(localStorage.length + sessionStorage.length).toBe(0);
  });

  it('keeps what a login needs until the person returns', async () => {
    const users = createUserManager();

    await users.settings.stateStore.set('login', 'verifier');

    expect(Object.values({ ...sessionStorage })).toContain('verifier');
    expect(localStorage.length).toBe(0);
  });

  it('uses the addresses that Keycloak knows', () => {
    const { settings } = createUserManager();

    expect(settings.authority).toBe('http://localhost:8090/auth/realms/butaca');
    expect(settings.redirect_uri).toBe('http://localhost:3000/signed-in');
    expect(settings.silent_redirect_uri).toBe('http://localhost:3000/silent-login');
    expect(settings.post_logout_redirect_uri).toBe('http://localhost:3000/');
    expect(settings.disablePKCE).toBe(false);
  });

  it('uses the Keycloak that the page says', () => {
    const meta = document.createElement('meta');
    meta.name = 'keycloak-origin';
    meta.content = 'https://login.example.com';
    document.head.append(meta);

    try {
      const { settings } = createUserManager();

      expect(settings.authority).toBe('https://login.example.com/auth/realms/butaca');
    } finally {
      // The other tests share the page
      meta.remove();
    }
  });
});
