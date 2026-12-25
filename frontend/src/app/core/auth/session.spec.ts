import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { ErrorResponse, User, UserManager } from 'oidc-client-ts';
import type { MockInstance } from 'vitest';
import { Session } from './session';
import { USER_MANAGER } from './user-manager';

function userWith(changes: Partial<User> = {}): User {
  const user = new User({
    access_token: 'access-secret',
    id_token: 'id-secret',
    token_type: 'Bearer',
    expires_at: Math.floor(Date.now() / 1000) + 300,
    profile: {
      sub: 'buyer-id',
      iss: 'issuer',
      aud: 'butaca-web',
      exp: 1,
      iat: 0,
      name: 'Bruna Buyer',
      realm_access: { roles: ['buyer'] },
    },
  });
  return Object.assign(user, changes);
}

describe('Session', () => {
  let session: Session;
  let users: UserManager;
  let errors: MockInstance<typeof console.error>;

  /** As the library does when it receives a token. */
  async function load(user: User): Promise<User> {
    await users.storeUser(user);
    await users.events.load(user);
    return user;
  }

  beforeEach(() => {
    errors = vi.spyOn(console, 'error').mockReturnValue();
    session = TestBed.inject(Session);
    users = TestBed.inject(USER_MANAGER);
  });

  afterEach(async () => {
    vi.restoreAllMocks();
    // Without a user, the library stops its timers
    await users.removeUser();
    vi.useRealTimers();
    window.history.replaceState(null, '', '/');
    document.querySelectorAll('form').forEach((form) => form.remove());
  });

  it('starts without knowing who is there', () => {
    expect(session.status()).toBe('resolving');
    expect(session.name()).toBe('');
    expect(session.roles()).toEqual([]);
    expect(session.accessToken()).toBeUndefined();
  });

  it('recovers the session of Keycloak', async () => {
    vi.spyOn(users, 'signinSilent').mockImplementation(() => load(userWith()));

    await session.recover();
    await session.resolved;

    expect(session.status()).toBe('signed-in');
    expect(session.name()).toBe('Bruna Buyer');
    expect(session.roles()).toEqual(['buyer']);
    expect(session.accessToken()).toBe('access-secret');
  });

  it('takes a visitor without a session as anonymous, not as an error', async () => {
    vi.spyOn(users, 'signinSilent').mockRejectedValue(
      new ErrorResponse({ error: 'login_required' }),
    );

    await session.recover();

    expect(session.status()).toBe('anonymous');
    expect(errors).not.toHaveBeenCalled();
  });

  it('continues as anonymous when Keycloak does not answer', async () => {
    vi.spyOn(users, 'signinSilent').mockRejectedValue(new Error('no answer'));

    await session.recover();

    expect(session.status()).toBe('anonymous');
    expect(errors).toHaveBeenCalledWith('The session could not be recovered', 'no answer');
  });

  it('does not look for a session while a login is ending', async () => {
    window.history.replaceState(null, '', '/signed-in?code=one-use');
    const silent = vi.spyOn(users, 'signinSilent');

    await session.recover();

    expect(silent).not.toHaveBeenCalled();
    expect(session.status()).toBe('resolving');
  });

  it('becomes anonymous when the renewal fails', async () => {
    vi.useFakeTimers();
    await load(userWith());
    vi.spyOn(users, 'signinSilent').mockRejectedValue(new Error('the session ended'));

    await vi.advanceTimersByTimeAsync(245_000);

    expect(session.status()).toBe('anonymous');
    expect(session.accessToken()).toBeUndefined();
    expect(await users.getUser()).toBeNull();
  });

  /** The computer slept, so the warning before the expiry and the expiry arrive together. */
  it('renews an expired token without passing through anonymous', async () => {
    vi.useFakeTimers();
    await load(userWith());
    vi.spyOn(users, 'signinSilent').mockImplementation(async () => {
      await new Promise((done) => setTimeout(done, 100));
      expect((await users.getUser())?.id_token).toBe('id-secret');
      return load(userWith());
    });

    vi.setSystemTime(Date.now() + 600_000);
    await vi.advanceTimersByTimeAsync(5_050);
    expect(session.status()).toBe('signed-in');
    expect(session.accessToken()).toBeUndefined();

    await vi.advanceTimersByTimeAsync(100);
    expect(session.status()).toBe('signed-in');
    expect(session.accessToken()).toBe('access-secret');
  });

  it('never gives an expired token', async () => {
    await load(userWith({ expires_at: 1 }));

    expect(session.accessToken()).toBeUndefined();
  });

  it('remembers the page where the login started', async () => {
    const redirect = vi.spyOn(users, 'signinRedirect').mockResolvedValue();

    await session.logIn('/orders?page=2');

    expect(redirect).toHaveBeenCalledWith({ state: '/orders?page=2' });
  });

  it('explains that the login could not start', async () => {
    vi.spyOn(users, 'signinRedirect').mockRejectedValue(new Error('no answer'));
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);

    await session.logIn('/');

    expect(navigate).toHaveBeenCalledWith('/login-failed', { skipLocationChange: true });
  });

  it('ends the login without leaving the code in the address', async () => {
    window.history.replaceState(null, '', '/signed-in?code=one-use');
    const callback = vi
      .spyOn(users, 'signinRedirectCallback')
      .mockImplementation(() => load(userWith({ state: '/orders?page=2' })));

    expect(await session.completeLogin()).toBe('/orders?page=2');

    expect(callback).toHaveBeenCalledWith('http://localhost:3000/signed-in?code=one-use');
    expect(window.location.href).toBe('http://localhost:3000/signed-in');
    expect(session.status()).toBe('signed-in');
  });

  it.each(['https://evil.example/', '//evil.example/', '/\\evil.example/', undefined])(
    'returns to the start instead of %s',
    async (state) => {
      vi.spyOn(users, 'signinRedirectCallback').mockResolvedValue(userWith({ state }));

      expect(await session.completeLogin()).toBe('/');
    },
  );

  it('continues as anonymous when the login fails, without its code in the log', async () => {
    window.history.replaceState(null, '', '/signed-in?code=one-use');
    const failure = new ErrorResponse(
      { error: 'invalid_grant', error_description: 'Code not valid' },
      new URLSearchParams({ code: 'one-use' }),
    );
    vi.spyOn(users, 'signinRedirectCallback').mockRejectedValue(failure);

    expect(await session.completeLogin()).toBeNull();

    expect(window.location.search).toBe('');
    expect(session.status()).toBe('anonymous');
    expect(errors.mock.calls).toEqual([['The login could not finish', 'Code not valid']]);
  });

  it('logs out in Keycloak without the token in the address', async () => {
    const submit = vi.spyOn(HTMLFormElement.prototype, 'submit').mockReturnValue();
    vi.spyOn(users.metadataService, 'getEndSessionEndpoint').mockResolvedValue(
      'http://keycloak.example/logout',
    );
    await load(userWith());

    await session.logOut();

    const form = submit.mock.contexts[0] as HTMLFormElement;
    expect([form.method, form.action]).toEqual(['post', 'http://keycloak.example/logout']);
    expect(Object.fromEntries(new FormData(form))).toEqual({
      id_token_hint: 'id-secret',
      post_logout_redirect_uri: 'http://localhost:3000/',
    });
    expect(session.status()).toBe('anonymous');
  });

  it('stays logged in, without sending the token, when Keycloak gives no address', async () => {
    const submit = vi.spyOn(HTMLFormElement.prototype, 'submit').mockReturnValue();
    vi.spyOn(users.metadataService, 'getEndSessionEndpoint').mockResolvedValue(undefined);
    await load(userWith());

    await session.logOut();

    expect(submit).not.toHaveBeenCalled();
    expect(session.status()).toBe('signed-in');
    expect(session.logoutFailed()).toBe(true);
  });

  it('stays logged in when Keycloak cannot be reached to log out', async () => {
    vi.spyOn(users.metadataService, 'getEndSessionEndpoint').mockRejectedValue(new Error('down'));
    await load(userWith());
    expect(session.logoutFailed()).toBe(false);

    await session.logOut();

    expect(session.status()).toBe('signed-in');
    expect(session.logoutFailed()).toBe(true);
    expect(errors).toHaveBeenCalledWith('The logout could not finish', 'down');
  });
});
