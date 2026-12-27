import { createHash, randomBytes, randomUUID } from 'node:crypto';
import { expect } from '@playwright/test';
import type {
  CreateShowRequest,
  HoldDetails,
  OrderDetails,
  PlaceHoldRequest,
  SectionDetails,
  ShowAvailability,
  ShowDetails,
  StartOrderRequest,
} from '../../src/app/core/api/butaca-v1';
import { demoPassword, site } from './environment';

export type Account = 'buyer' | 'organizer' | 'gate-staff';

const DAY_MS = 24 * 60 * 60 * 1_000;
const TIMEOUT_MS = 15_000;

interface Call {
  readonly as?: Account;
  readonly body?: unknown;
  readonly key?: string;
}

/** What a test prepares or checks without the website. */
async function call<T>(path: string, { as, body, key }: Call = {}): Promise<T> {
  const headers = new Headers();
  if (as) {
    // It lasts 5 minutes, so it is never kept
    headers.set('Authorization', `Bearer ${await accessToken(as)}`);
  }
  if (body) {
    headers.set('Content-Type', 'application/json');
  }
  if (key) {
    headers.set('Idempotency-Key', key);
  }
  const answer = await fetch(`${site}/api/v1${path}`, {
    method: body ? 'POST' : 'GET',
    headers,
    body: body ? JSON.stringify(body) : undefined,
    signal: AbortSignal.timeout(TIMEOUT_MS),
  });
  const text = await answer.text();
  if (!answer.ok) {
    throw new Error(`${path} answered ${answer.status}: ${text}`);
  }
  return (text ? JSON.parse(text) : undefined) as T;
}

const realm = `${site}/auth/realms/butaca/protocol/openid-connect`;
const client = { client_id: 'butaca-web', redirect_uri: `${site}/signed-in` };

/** The login of the website, with PKCE: Keycloak accepts no other for this API. */
async function accessToken(account: Account): Promise<string> {
  const verifier = randomBytes(32).toString('base64url');
  const answer = await fetch(`${realm}/token`, {
    method: 'POST',
    body: new URLSearchParams({
      ...client,
      grant_type: 'authorization_code',
      code: await loginCode(account, createHash('sha256').update(verifier).digest('base64url')),
      code_verifier: verifier,
    }),
    signal: AbortSignal.timeout(TIMEOUT_MS),
  });
  if (!answer.ok) {
    throw new Error(`Keycloak answered ${answer.status} instead of a token for ${account}`);
  }
  return ((await answer.json()) as { access_token: string }).access_token;
}

/** Sends the form of Keycloak, as the browser does. */
async function loginCode(account: Account, challenge: string): Promise<string> {
  const question = new URLSearchParams({
    ...client,
    response_type: 'code',
    scope: 'openid',
    code_challenge: challenge,
    code_challenge_method: 'S256',
  });
  const signal = AbortSignal.timeout(TIMEOUT_MS);
  const page = await fetch(`${realm}/auth?${question.toString()}`, { signal });
  const cookies = page.headers.getSetCookie().map((cookie) => cookie.split(';')[0]);
  const form = /action="([^"]*)"/.exec(await page.text())?.[1].replaceAll('&amp;', '&');
  const login = await fetch(form ?? page.url, {
    method: 'POST',
    redirect: 'manual',
    headers: { Cookie: cookies.join('; ') },
    body: new URLSearchParams({ username: account, password: demoPassword }),
    signal,
  });
  const code = /[?&]code=([^&]*)/.exec(login.headers.get('location') ?? '')?.[1];
  if (!code) {
    throw new Error(`Keycloak answered ${page.status} and ${login.status}: ${account} is not in`);
  }
  return code;
}

type ShowOptions = Partial<
  Pick<CreateShowRequest, 'numberedSections' | 'generalAdmissionSections'>
> & { readonly limit?: number };

/** A show on sale that no other test uses, so they can run together and be repeated. */
export async function newShow({ limit = 4, ...sections }: ShowOptions): Promise<ShowDetails> {
  const request: CreateShowRequest = {
    title: `Test Show ${randomUUID()}`,
    venue: 'Teatro Imaginario',
    currency: 'EUR',
    startsAt: new Date(Date.now() + 30 * DAY_MS).toISOString(),
    salesPolicy: {
      maxTicketsPerBuyer: limit,
      salesOpenAt: new Date(Date.now() - DAY_MS).toISOString(),
    },
    numberedSections: [],
    generalAdmissionSections: [],
    ...sections,
  };
  const show = await call<ShowDetails>('/shows', { as: 'organizer', body: request });
  await call(`/shows/${show.showId}/publication`, { as: 'organizer', body: {} });
  // Booking creates the places when the message of the publication arrives, a moment later
  await expect(() => availability(show)).toPass({ timeout: 10_000 });
  return show;
}

const availability = ({ showId }: ShowDetails) =>
  call<ShowAvailability>(`/shows/${showId}/availability`);

export async function placesLeft(show: ShowDetails, section: SectionDetails) {
  const { sections } = await availability(show);
  return sections.find(({ sectionId }) => sectionId === section.sectionId)?.available;
}

export function placeHold(request: PlaceHoldRequest): Promise<HoldDetails> {
  return call('/holds', { as: 'buyer', body: request, key: randomUUID() });
}

/** It answers before the purchase ends. The page of the order says when it does. */
export function startOrder(request: StartOrderRequest): Promise<OrderDetails> {
  return call('/orders', { as: 'buyer', body: request, key: request.holdId });
}
