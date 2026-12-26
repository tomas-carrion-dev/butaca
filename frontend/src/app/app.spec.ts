import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ApplicationInitStatus, ApplicationRef, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Title } from '@angular/platform-browser';
import { Router } from '@angular/router';
import { render, screen } from '@testing-library/angular';
import { App } from './app';
import { appConfig } from './app.config';
import { routes } from './app.routes';
import { Session, SessionStatus } from './core/auth/session';

describe('App', () => {
  const session = {
    status: signal<SessionStatus>('resolving'),
    resolved: Promise.resolve(),
    name: signal('Bruna Buyer'),
    roles: signal<string[]>([]),
    recover: vi.fn(() => new Promise<void>(() => undefined)),
    logoutFailed: signal(false),
    logIn: vi.fn(),
    logOut: vi.fn(),
  };

  async function open(initialRoute: string, status: SessionStatus): Promise<void> {
    session.status.set(status);
    await render(App, {
      routes,
      initialRoute,
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: Session, useValue: session },
      ],
    });
  }

  it('loads the list of shows without waiting for the session', async () => {
    await open('', 'resolving');

    expect(await screen.findByRole('heading', { name: 'Shows' })).toBeTruthy();
    expect(TestBed.inject(Title).getTitle()).toBe('Shows | Butaca');
    expect(screen.queryByRole('button')).toBeNull();
  });

  it('leads to the list of shows from any page', async () => {
    await open('forbidden', 'resolving');

    screen.getByRole('link', { name: 'Butaca' }).click();

    expect(await screen.findByRole('heading', { name: 'Shows' })).toBeTruthy();
  });

  it('opens a show with the id of its address, from the top of the page', async () => {
    const scrollTo = vi.spyOn(window, 'scrollTo').mockReturnValue();
    const root = document.body.appendChild(document.createElement('butaca-root'));
    onTestFinished(() => {
      root.remove();
      scrollTo.mockRestore();
    });
    TestBed.configureTestingModule({
      providers: [
        ...appConfig.providers,
        provideHttpClientTesting(),
        { provide: Session, useValue: { ...session, accessToken: () => undefined } },
      ],
    });
    // Only a real start turns on the scrolling of the router
    TestBed.inject(ApplicationRef).bootstrap(App, root);

    await TestBed.inject(Router).navigateByUrl('/shows/show-1');

    await vi.waitFor(() => TestBed.inject(HttpTestingController).expectOne('/api/v1/shows/show-1'));
    await vi.waitFor(() => expect(scrollTo).toHaveBeenLastCalledWith({ left: 0, top: 0 }));
    expect(TestBed.inject(Title).getTitle()).toBe('Show | Butaca');
  });

  it('lets a visitor log in and return to the same page', async () => {
    await open('forbidden', 'anonymous');

    screen.getByRole('button', { name: 'Log in' }).click();

    expect(session.logIn).toHaveBeenLastCalledWith('/forbidden');
  });

  it('does not return to the page of a failed login', async () => {
    await open('login-failed', 'anonymous');
    expect(screen.getByRole('heading', { name: 'We could not log you in' })).toBeTruthy();

    screen.getByRole('button', { name: 'Log in' }).click();

    expect(session.logIn).toHaveBeenLastCalledWith('/');
  });

  it('shows who is logged in and lets them log out', async () => {
    await open('', 'signed-in');
    expect(screen.getByText('Bruna Buyer')).toBeTruthy();

    screen.getByRole('button', { name: 'Log out' }).click();

    expect(session.logOut).toHaveBeenCalled();
    expect(screen.queryByRole('alert')).toBeNull();

    session.logoutFailed.set(true);

    expect((await screen.findByRole('alert')).textContent).toContain('could not log you out');
  });

  describe.each([
    ['/shows/show-1/sections/floor', '/api/v1/shows/show-1/availability'],
    ['/holds/hold-1', '/api/v1/holds/hold-1'],
    ['/orders/order-1', '/api/v1/orders/order-1'],
    ['/orders', '/api/v1/orders'],
    ['/tickets', '/api/v1/tickets'],
  ])('%s', (address, request) => {
    it('opens for a buyer, with the ids of its address', async () => {
      TestBed.configureTestingModule({
        providers: [
          ...appConfig.providers,
          provideHttpClientTesting(),
          { provide: Session, useValue: { ...session, accessToken: () => undefined } },
        ],
      });
      session.status.set('signed-in');
      session.roles.set(['buyer']);
      onTestFinished(() => session.roles.set([]));
      const app = TestBed.createComponent(App);
      app.autoDetectChanges();

      await TestBed.inject(Router).navigateByUrl(address);

      await vi.waitFor(() => TestBed.inject(HttpTestingController).expectOne(request));
    });

    it('sends a visitor to log in and return there', async () => {
      await open(address, 'anonymous');

      expect(session.logIn).toHaveBeenLastCalledWith(address);
    });

    it('says that another role has no permission', async () => {
      session.roles.set(['organizer']);
      onTestFinished(() => session.roles.set([]));
      await open(address, 'signed-in');

      expect(
        await screen.findByRole('heading', { name: 'You cannot open this page' }),
      ).toBeTruthy();
    });
  });

  it('leads only the buyers to their tickets', async () => {
    session.roles.set(['gate-staff', 'organizer']);
    onTestFinished(() => session.roles.set([]));
    await open('', 'signed-in');
    expect(screen.queryByRole('link', { name: 'My tickets' })).toBeNull();

    session.roles.set(['buyer']);

    const link = await screen.findByRole('link', { name: 'My tickets' });
    expect(link.getAttribute('href')).toBe('/tickets');
  });

  it('leads only the gate staff to the check-in', async () => {
    session.roles.set(['buyer', 'organizer']);
    await open('', 'signed-in');
    expect(screen.queryByRole('link', { name: 'Check-in' })).toBeNull();

    session.roles.set(['gate-staff']);

    const link = await screen.findByRole('link', { name: 'Check-in' });
    expect(link.getAttribute('href')).toBe('/check-in');
    session.roles.set([]);
  });

  it('looks for the session at the start, and nobody waits for it', async () => {
    TestBed.configureTestingModule({
      providers: [...appConfig.providers, { provide: Session, useValue: session }],
    });

    await TestBed.inject(ApplicationInitStatus).donePromise;

    expect(session.recover).toHaveBeenCalledOnce();
  });
});
