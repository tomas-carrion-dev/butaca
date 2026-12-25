import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, Routes, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { completeLogin, roleGuard } from './guards';
import { Session, SessionStatus } from './session';

@Component({ template: 'Organizer page' })
class OrganizerPage {}
@Component({ template: 'No permission' })
class NoPermissionPage {}
@Component({ template: 'Login failed' })
class FailedPage {}
@Component({ template: 'Start' })
class StartPage {}

const routes: Routes = [
  { path: '', component: StartPage },
  { path: 'organizer', component: OrganizerPage, canActivate: [roleGuard('organizer')] },
  { path: 'signed-in', canActivate: [completeLogin], children: [] },
  { path: 'forbidden', component: NoPermissionPage },
  { path: 'login-failed', component: FailedPage },
];

describe('guards', () => {
  const status = signal<SessionStatus>('resolving');
  const roles = signal<string[]>([]);
  const logIn = vi.fn();
  const finish = vi.fn<() => Promise<string | null>>();
  let resolve: () => void;
  let harness: RouterTestingHarness;

  function resolveAs(newStatus: SessionStatus, newRoles: string[] = []): void {
    status.set(newStatus);
    roles.set(newRoles);
    resolve();
  }

  beforeEach(async () => {
    status.set('resolving');
    logIn.mockReset();
    const resolved = new Promise<void>((done) => (resolve = done));
    const session = { status, roles, logIn, resolved, completeLogin: finish };
    TestBed.configureTestingModule({
      providers: [provideRouter(routes), { provide: Session, useValue: session }],
    });
    harness = await RouterTestingHarness.create('/');
  });

  const shown = () => harness.routeNativeElement?.textContent;

  it('waits until the session is known, then opens the page to its role', async () => {
    const navigation = harness.navigateByUrl('/organizer');
    await new Promise((done) => setTimeout(done));
    expect(shown()).toBe('Start');

    resolveAs('signed-in', ['organizer']);
    await navigation;

    expect(shown()).toBe('Organizer page');
    expect(logIn).not.toHaveBeenCalled();
  });

  it('sends a visitor to log in and back to the same page', async () => {
    resolveAs('anonymous');

    await harness.navigateByUrl('/organizer?tab=sales');

    expect(logIn).toHaveBeenCalledWith('/organizer?tab=sales');
    expect(shown()).toBe('Start');
  });

  it('explains that another role has no permission', async () => {
    resolveAs('signed-in', ['buyer']);

    await harness.navigateByUrl('/organizer');

    expect(shown()).toBe('No permission');
    expect(logIn).not.toHaveBeenCalled();
  });

  it('returns to the page where the login started', async () => {
    resolveAs('signed-in', ['organizer']);
    finish.mockResolvedValue('/organizer?tab=sales');

    await harness.navigateByUrl('/signed-in?code=one-use');

    expect(shown()).toBe('Organizer page');
    expect(TestBed.inject(Router).url).toBe('/organizer?tab=sales');
  });

  it('explains that the login failed', async () => {
    finish.mockResolvedValue(null);

    await harness.navigateByUrl('/signed-in?error=access_denied');

    expect(shown()).toBe('Login failed');
  });
});
