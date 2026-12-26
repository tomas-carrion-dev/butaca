import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { Component, Type } from '@angular/core';
import { DeferBlockBehavior, DeferBlockState, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { render, screen } from '@testing-library/angular';
import { vi } from 'vitest';
import type { HoldDetails, OrderDetails, ShowDetails } from '../../core/api/butaca-v1';
import { Session } from '../../core/auth/session';

// What the tests of the three steps share. The application does not import it

export const SHOW = '/api/v1/shows/show-1';
export const HOLDS = '/api/v1/holds';
export const HOLD = `${HOLDS}/hold-1`;
export const ORDERS = '/api/v1/orders';
export const ORDER = `${ORDERS}/order-1`;

const euros = (amount: number) => ({ currency: 'EUR', minorUnits: amount * 100 });

export function aShow(changes: Partial<ShowDetails> = {}): ShowDetails {
  const section = { capacity: 900, price: euros(38), rows: [] };
  return {
    showId: 'show-1',
    title: 'Los Faroles',
    venue: 'Palacio del Puerto',
    startsAt: '2027-01-30T21:00:00',
    salesPolicy: { maxTicketsPerBuyer: 4, salesOpenAt: '2026-12-01T10:00:00' },
    sections: [
      { ...section, sectionId: 'floor', kind: 'GENERAL_ADMISSION', name: 'Floor' },
      { ...section, sectionId: 'circle', kind: 'NUMBERED', name: 'Circle' },
    ],
    ...changes,
  };
}

/** `seats('E', 12, 13)`. The id of each one is like "E12". */
export const seats = (row: string, ...numbers: number[]) =>
  numbers.map((number) => ({ seatId: `${row}${number}`, row, number }));

/** The clock of the server says that 7 minutes and 42 seconds are left. */
export function aHold(changes: Partial<HoldDetails> = {}): HoldDetails {
  return {
    holdId: 'hold-1',
    showId: 'show-1',
    sectionId: 'floor',
    status: 'ACTIVE',
    quantity: 2,
    seats: [],
    unitPrice: euros(38),
    totalPrice: euros(76),
    serverTime: '2026-12-24T20:44:18',
    expiresAt: '2026-12-24T20:52:00',
    ...changes,
  };
}

export function anOrder(changes: Partial<OrderDetails> = {}): OrderDetails {
  return {
    orderId: 'order-1',
    showId: 'show-1',
    showTitle: 'Los Faroles',
    showStartsAt: '2027-01-30T21:00:00',
    sectionName: 'Floor',
    quantity: 2,
    status: 'AUTHORIZING',
    totalPrice: euros(76),
    createdAt: '2026-12-24T20:45:00',
    ...changes,
  };
}

@Component({ selector: 'butaca-other-page', template: '' })
class OtherPage {}

export const logIn = vi.fn();

export async function openStep(
  step: Type<unknown>,
  inputs: Record<string, string>,
  { deferred = DeferBlockBehavior.Playthrough } = {},
): Promise<void> {
  const { fixture } = await render(step, {
    inputs,
    deferBlockBehavior: deferred,
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      provideRouter([{ path: '**', component: OtherPage }]),
      { provide: Session, useValue: { logIn } },
    ],
  });
  leave = () => fixture.destroy();
  goTo = async (other) => {
    Object.entries(other).forEach(([name, id]) => fixture.componentRef.setInput(name, id));
    await settle();
  };
  failDeferred = async () => {
    const [block] = await fixture.getDeferBlocks();
    await block.render(DeferBlockState.Error);
    await settle();
  };
  await settle();
}

/** The code of the `@defer` block does not arrive. Only with `DeferBlockBehavior.Manual`. */
export let failDeferred: () => Promise<void>;

/** Closes the page of the last `openStep`. */
export let leave: () => void;

/** Changes the ids of its address. The router keeps the same page. */
export let goTo: (inputs: Record<string, string>) => Promise<void>;

export const http = () => TestBed.inject(HttpTestingController);
export const address = () => TestBed.inject(Router).url;
export const wait = async (ms: number) => void (await vi.advanceTimersByTimeAsync(ms));
export const settle = () => wait(50);

export function requestTo(method: string, url: string): TestRequest {
  const open = http()
    .match((request) => request.method === method && request.url === url)
    .filter(({ cancelled }) => !cancelled);
  if (open.length !== 1) {
    throw new Error(`Expected one ${method} ${url}, found ${open.length}`);
  }
  return open[0];
}

export async function answer(url: string, body: object, method = 'GET'): Promise<void> {
  requestTo(method, url).flush(body);
  await settle();
}

/** With a `type`, it is one of our problems. Status 0 is a lost connection. */
export async function refuse(
  request: TestRequest,
  status: number,
  {
    headers = {},
    ...problem
  }: { type?: string; headers?: Record<string, string> } & Record<string, unknown> = {},
): Promise<void> {
  if (status === 0) {
    request.error(new ProgressEvent('error'));
  } else {
    request.flush(problem.type ? { ...problem, status } : null, {
      status,
      statusText: 'Refused',
      headers,
    });
  }
  await settle();
}

export const button = (name: string | RegExp) => screen.getByRole('button', { name });
export const heading = () => screen.getByRole('heading', { level: 1 }).textContent.trim();
export const text = () => document.body.textContent.replace(/\s+/g, ' ');

export async function press(name: string | RegExp): Promise<void> {
  button(name).click();
  await settle();
}
