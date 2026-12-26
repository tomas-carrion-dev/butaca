import { Location } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { fireEvent, screen } from '@testing-library/angular';
import type { CheckInDetails, ShowDetails } from '../../core/api/butaca-v1';
import { routes } from '../../app.routes';
import { Session, SessionStatus } from '../../core/auth/session';
import { MAX_WAITING } from './code-reader';
import { ANSWER_TIMEOUT_MS } from './ticket-check';

const SHOW: ShowDetails = {
  showId: 'show-1',
  title: 'Eleven Doors',
  venue: 'Teatro Almirante',
  startsAt: '2027-01-14T20:00:00',
  salesPolicy: {
    salesOpenAt: '2026-12-01T10:00:00',
    maxTicketsPerBuyer: 4,
  },
  sections: [],
};

const ACCEPTED: CheckInDetails = {
  ticketId: 'ticket-1',
  attendeeName: 'Lucía Ferrer',
  sectionName: 'Stalls',
  seat: { row: 'B', number: 12 },
  checkedInAt: '2027-01-14T19:30:05',
};

const session = {
  status: signal<SessionStatus>('signed-in'),
  roles: signal<string[]>(['gate-staff']),
  resolved: Promise.resolve(),
  logIn: vi.fn(),
};

/** Lets the pending promises, effects and renders finish. */
const settle = () => vi.advanceTimersByTimeAsync(20);
const http = () => TestBed.inject(HttpTestingController);
const codeBox = () => screen.getByRole<HTMLInputElement>('textbox', { name: 'Ticket code' });
/** What each result says, one block after another. */
const results = () =>
  [...document.querySelectorAll('butaca-check-in-result')].map((result) =>
    [...result.children].map((block) => block.textContent.replace(/\s+/g, ' ').trim()).join(' '),
  );
const words = () => screen.queryAllByRole('heading', { level: 2 }).map((h) => h.textContent.trim());

/** Every key and Enter in one go, as a reader does. The field adds each key to what it has. */
function scan(code: string): void {
  for (const key of code) {
    fireEvent.input(codeBox(), { target: { value: codeBox().value + key } });
  }
  screen.getByRole('button', { name: /^Check/ }).click();
}

const nextCheck = () => http().expectOne('/api/v1/check-ins');
const sentCode = (request: TestRequest) =>
  (request.request.body as { credential: string }).credential;

async function accept(request: TestRequest, changes: Partial<CheckInDetails> = {}) {
  request.flush({ ...ACCEPTED, ...changes }, { status: 201, statusText: 'Created' });
  await settle();
}

async function reject(request: TestRequest, status: number, problem: object | null = null) {
  request.flush(problem, { status, statusText: 'Rejected' });
  await settle();
}

const NOT_VALID = { type: '/problems/credential-invalid', title: 'Invalid', status: 422 };

async function open(): Promise<void> {
  await RouterTestingHarness.create('/check-in/show-1');
  await settle();
}

async function openShow(): Promise<void> {
  await open();
  http().expectOne('/api/v1/shows/show-1').flush(SHOW);
  await settle();
}

describe('CheckInPage', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    session.status.set('signed-in');
    session.roles.set(['gate-staff']);
    session.logIn.mockReset();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter(routes, withComponentInputBinding()),
        { provide: Session, useValue: session },
      ],
    });
  });

  afterEach(() => {
    try {
      http().verify();
    } finally {
      TestBed.resetTestingModule();
      vi.useRealTimers();
      // The id of the device stays there, and the tests of other files can share it
      localStorage.clear();
    }
  });

  describe('who can open it', () => {
    it.each(['/check-in', '/check-in/show-1'])(
      'sends a visitor of %s to log in and return there',
      async (address) => {
        session.status.set('anonymous');

        await RouterTestingHarness.create(address);

        expect(session.logIn).toHaveBeenCalledWith(address);
      },
    );

    it.each([
      ['/check-in', 'buyer'],
      ['/check-in/show-1', 'buyer'],
      ['/check-in', 'organizer'],
      ['/check-in/show-1', 'organizer'],
    ])('does not open %s to a %s', async (address, role) => {
      session.roles.set([role]);

      await RouterTestingHarness.create(address);

      expect(screen.getByRole('heading', { name: 'You cannot open this page' })).toBeTruthy();
    });

    it('opens the choice of the show to the gate staff', async () => {
      await RouterTestingHarness.create('/check-in');
      await settle();

      expect(screen.getByRole('heading', { name: 'Check-in' })).toBeTruthy();
      http().expectOne('/api/v1/shows').flush({ items: [] });
    });
  });

  describe('the show', () => {
    it('says which show it is and is ready to read', async () => {
      await open();
      expect(screen.getByRole('status').textContent).toBe('Loading the show');

      http().expectOne('/api/v1/shows/show-1').flush(SHOW);
      await settle();

      expect(screen.getByRole('heading', { name: 'Eleven Doors' })).toBeTruthy();
      expect(document.activeElement).toBe(codeBox());
    });

    it.each([400, 404])('offers another show if the answer is %i', async (status) => {
      await open();
      await reject(http().expectOne('/api/v1/shows/show-1'), status);

      expect(screen.getByRole('heading', { name: 'We could not find this show' })).toBeTruthy();
      const choose = screen.getByRole('link', { name: 'Choose another show' });
      expect(choose.getAttribute('href')).toBe('/check-in');
    });

    it('loads the show again after a failure', async () => {
      await open();
      await reject(http().expectOne('/api/v1/shows/show-1'), 503);
      expect(screen.getByRole('alert').textContent).toContain('could not load the show');

      screen.getByRole('button', { name: 'Try again' }).click();
      await settle();
      http().expectOne('/api/v1/shows/show-1').flush(SHOW);
      await settle();

      expect(document.activeElement).toBe(codeBox());
    });
  });

  describe('the result', () => {
    beforeEach(openShow);

    it('lets in the owner of a seat', async () => {
      scan('a-code');
      await accept(nextCheck());

      expect(results()).toEqual(['Let them in Lucía Ferrer Stalls Row B, seat 12']);
    });

    it('lets in a person without a seat', async () => {
      scan('a-code');
      await accept(nextCheck(), { seat: undefined, sectionName: 'Floor' });

      expect(results()).toEqual(['Let them in Lucía Ferrer Floor Standing, no assigned place']);
    });

    it.each([
      [false, /^Already used Someone entered .* at 19:30:05 GMT\S*, on another device\.$/],
      [true, /^Already scanned here This device let this ticket in at 19:30:05 GMT\S*$/],
    ])('says when a ticket was used, and if it was here: %s', async (sameDevice, text) => {
      scan('a-code');
      await reject(nextCheck(), 409, {
        type: '/problems/ticket-already-used',
        title: 'Used',
        status: 409,
        firstCheckInAt: '2027-01-14T19:30:05',
        sameDevice,
      });

      expect(results()).toEqual([expect.stringMatching(text)]);
    });

    it('says that the ticket is for another show', async () => {
      scan('a-code');
      await reject(nextCheck(), 422, { type: '/problems/wrong-show', title: 'No', status: 422 });

      expect(results()).toEqual(['Another show This ticket is not for this show.']);
    });

    it('says that the code is not valid', async () => {
      scan('a-code');
      await reject(nextCheck(), 422, NOT_VALID);

      expect(results()).toEqual(['Not valid This code is not a Butaca ticket, or it was changed.']);
    });

    it.each([
      ['there is no connection', (r: TestRequest) => r.error(new ProgressEvent('error'))],
      ['the server fails', (r: TestRequest) => r.flush(null, { status: 503, statusText: 'No' })],
    ])('neither accepts nor rejects when %s', async (_case, fail) => {
      scan('a-code');
      fail(nextCheck());
      await settle();

      expect(results()).toEqual([
        'We could not check it We do not know if this ticket was let in. Read the code again.',
      ]);
    });

    it('does not wait for an answer for ever', async () => {
      scan('a-code');
      const request = nextCheck();

      expect(request.request.timeout).toBe(ANSWER_TIMEOUT_MS);
      await accept(request);
    });

    it('interrupts the screen reader, except to let someone in', async () => {
      scan('a-code');
      await accept(nextCheck());
      expect(screen.queryByRole('alert')).toBeNull();
      const accepted = screen.getByRole('heading', { name: 'Let them in' });
      expect(accepted.closest('[aria-live="polite"]')).toBeTruthy();

      scan('another');
      await reject(nextCheck(), 422, NOT_VALID);
      expect(screen.getByRole('alert').textContent).toContain('Not valid');
    });

    it('gives each result a shape of its own', async () => {
      const problem = (type: string, more = {}) => ({ type: `/problems/${type}`, ...more });
      const used = { firstCheckInAt: '2027-01-14T19:30:05' };
      const rejections = [
        [409, problem('ticket-already-used', { ...used, sameDevice: true })],
        [409, problem('ticket-already-used', { ...used, sameDevice: false })],
        [422, problem('wrong-show')],
        [422, problem('credential-invalid')],
        [503, null],
        [401, null],
      ] as const;
      const shape = () => document.querySelector('butaca-check-in-result path')?.getAttribute('d');

      scan('a-code');
      await accept(nextCheck());
      const shapes = [shape()];
      for (const [status, body] of rejections) {
        scan('a-code');
        await reject(nextCheck(), status, body);
        shapes.push(shape());
      }

      expect(new Set(shapes).size).toBe(7);
    });

    it('offers to log in again and return to the same show', async () => {
      scan('a-code');
      await reject(nextCheck(), 401);
      expect(results()[0]).toContain('this code was not checked');

      screen.getByRole('button', { name: 'Log in' }).click();

      expect(session.logIn).toHaveBeenCalledWith('/check-in/show-1');
    });

    it('leaves for the page without permission, and sends nothing else', async () => {
      scan('a-code');
      scan('another');
      await reject(nextCheck(), 403);

      await vi.waitFor(() =>
        expect(screen.getByRole('heading', { name: 'You cannot open this page' })).toBeTruthy(),
      );
      expect(TestBed.inject(Location).path()).toBe('/check-in/show-1');
    });
  });

  describe('the code', () => {
    beforeEach(openShow);

    it('is sent without the spaces around it, for this show and device', async () => {
      scan('  a code ');
      const request = nextCheck();

      expect(request.request.body).toEqual({
        credential: 'a code',
        showId: 'show-1',
        deviceId: localStorage.getItem('butaca.device-id'),
      });
      await accept(request);
    });

    it('is not sent when it is empty', async () => {
      scan('   ');
      await settle();

      http().expectNone('/api/v1/check-ins');
      expect(codeBox().value).toBe('');
    });

    it('is not sent when the API would reject its length', async () => {
      fireEvent.input(codeBox(), { target: { value: 'x'.repeat(7090) } });
      screen.getByRole('button', { name: 'Check' }).click();
      await settle();

      http().expectNone('/api/v1/check-ins');
      expect(screen.getByText('Use 7089 characters or fewer.')).toBeTruthy();
      // The next code replaces it instead of being added to it
      expect([codeBox().selectionStart, codeBox().selectionEnd]).toEqual([0, 7090]);
    });

    it('leaves the field empty and with the focus, without moving the page', async () => {
      const focus = vi.spyOn(codeBox(), 'focus');
      screen.getByRole('button', { name: 'Check' }).focus();

      scan('a-code');

      expect(codeBox().value).toBe('');
      expect(document.activeElement).toBe(codeBox());
      expect(focus).toHaveBeenCalledWith({ preventScroll: true });
      await accept(nextCheck());
    });

    it('never appears in the page, the console or the storage', async () => {
      const methods = ['log', 'info', 'warn', 'error', 'debug'] as const;
      const spies = methods.map((method) => vi.spyOn(console, method).mockReturnValue());
      onTestFinished(() => spies.forEach((spy) => spy.mockRestore()));
      const secret = 'the-secret-code';
      const nowhere = () => {
        expect(document.documentElement.outerHTML).not.toContain(secret);
        expect(codeBox().value).toBe('');
        expect(JSON.stringify({ ...localStorage, ...sessionStorage })).not.toContain(secret);
        expect(TestBed.inject(Location).path()).not.toContain(secret);
        expect(JSON.stringify(spies.map((spy) => spy.mock.calls))).not.toContain(secret);
      };

      scan(secret);
      await settle();
      nowhere();
      await accept(nextCheck());
      nowhere();
      for (const status of [401, 409, 422, 503]) {
        scan(secret);
        await reject(nextCheck(), status);
        nowhere();
      }
    });
  });

  describe('codes read before the answer', () => {
    beforeEach(openShow);

    it('are checked one by one, each with its result', async () => {
      scan('first');
      scan('second');

      const first = nextCheck();
      expect(sentCode(first)).toBe('first');
      await reject(first, 422, NOT_VALID);
      expect(words()).toEqual(['Not valid']);

      const second = nextCheck();
      expect(sentCode(second)).toBe('second');
      await accept(second);

      expect(words()).toEqual(['Let them in', 'Not valid']);
      expect(screen.getByText('2 codes, the last one first')).toBeTruthy();
    });

    it('do not mix with the one that is being sent', async () => {
      scan('first');
      await settle();
      expect(screen.getByRole('button', { name: 'Checking' })).toBeTruthy();
      fireEvent.input(codeBox(), { target: { value: 'sec' } });
      await accept(nextCheck());

      expect(codeBox().value).toBe('sec');
      scan('ond');

      const second = nextCheck();
      expect(sentCode(second)).toBe('second');
      await accept(second);
    });

    it('leave the previous result in its place until the next one', async () => {
      scan('first');
      await accept(nextCheck());
      scan('second');
      await settle();
      expect(words()).toEqual(['Let them in']);
      expect(document.querySelectorAll('.previous')).toHaveLength(1);

      await reject(nextCheck(), 422, NOT_VALID);

      expect(words()).toEqual(['Not valid']);
      expect(document.querySelector('.previous')).toBeNull();
    });

    it('say that they were not checked when there are too many', async () => {
      for (let read = 0; read < MAX_WAITING + 2; read++) {
        scan(`code-${read}`);
      }
      await settle();
      expect(words()).toEqual(['We could not check it']);

      for (let read = 0; read <= MAX_WAITING; read++) {
        await accept(nextCheck());
      }

      expect(words()).toHaveLength(MAX_WAITING + 2);
    });

    it('do not take the person out of the page where they went', async () => {
      scan('first');
      const first = nextCheck();
      await TestBed.inject(Router).navigateByUrl('/login-failed');

      const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl');
      await reject(first, 403);

      expect(navigate).not.toHaveBeenCalled();
      expect(screen.getByRole('heading', { name: 'We could not log you in' })).toBeTruthy();
    });

    it('stay in their show when the address changes to another one', async () => {
      scan('first');
      await accept(nextCheck());
      scan('second');
      scan('third');
      const second = nextCheck();
      fireEvent.input(codeBox(), { target: { value: 'half a co' } });

      await TestBed.inject(Router).navigateByUrl('/check-in/show-2');
      await settle();
      http()
        .expectOne('/api/v1/shows/show-2')
        .flush({ ...SHOW, showId: 'show-2' });
      await settle();
      expect(words()).toEqual([]);
      expect(codeBox().value).toBe('');

      scan('fourth');
      const fourth = nextCheck();
      expect(fourth.request.body).toMatchObject({ credential: 'fourth', showId: 'show-2' });
      await accept(second);
      expect(words()).toEqual([]);
      await reject(fourth, 422, NOT_VALID);
      expect(words()).toEqual(['Not valid']);
    });

    it('are not sent after leaving the page', async () => {
      scan('first');
      scan('second');
      await TestBed.inject(Router).navigateByUrl('/forbidden');

      await accept(nextCheck());

      http().expectNone('/api/v1/check-ins');
    });
  });
});
