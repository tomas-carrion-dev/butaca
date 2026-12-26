import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { Component, Type } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { render, screen } from '@testing-library/angular';
import { vi } from 'vitest';
import type { OrderDetails, TicketDetails } from '../../core/api/butaca-v1';
import { Session } from '../../core/auth/session';

// What the tests of the two lists share. The application does not import it

export const TICKETS = '/api/v1/tickets';
export const ORDERS = '/api/v1/orders';
export const credentialOf = (ticketId: string) => `${TICKETS}/${ticketId}/credential`;

export function aTicket(changes: Partial<TicketDetails> = {}): TicketDetails {
  return {
    ticketId: 'ticket-1',
    orderId: 'order-1',
    showId: 'show-1',
    showTitle: 'Los Faroles',
    showStartsAt: '2027-01-30T21:00:00',
    venue: 'Palacio del Puerto',
    sectionName: 'Floor',
    attendeeName: 'Lucía Ferrer',
    status: 'VALID',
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
    status: 'COMPLETED',
    totalPrice: { currency: 'EUR', minorUnits: 7600 },
    createdAt: '2026-12-24T20:45:00',
    ...changes,
  };
}

@Component({ selector: 'butaca-other-page', template: '' })
class OtherPage {}

export const logIn = vi.fn();

export async function openPage(page: Type<unknown>): Promise<void> {
  logIn.mockClear();
  await render(page, {
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      provideRouter([{ path: '**', component: OtherPage }]),
      { provide: Session, useValue: { logIn } },
    ],
  });
}

/** Fails if the page asked for something that the test did not expect. */
export const verifyRequests = () => TestBed.inject(HttpTestingController).verify();

/** The request in progress to an address, with its cursor. */
export function requestTo(url: string): Promise<TestRequest> {
  return vi.waitFor(() => {
    const open = TestBed.inject(HttpTestingController)
      .match(({ urlWithParams }) => urlWithParams === url)
      .filter(({ cancelled }) => !cancelled);
    if (open.length !== 1) {
      throw new Error(`Expected one request to ${url}, found ${open.length}`);
    }
    return open[0];
  });
}

export async function answer(url: string, body: object): Promise<void> {
  (await requestTo(url)).flush(body);
}

/** Status 0 is a lost connection. */
export async function refuse(url: string, status: number): Promise<void> {
  const request = await requestTo(url);
  if (status === 0) {
    request.error(new ProgressEvent('error'));
  } else {
    request.flush(null, { status, statusText: 'Refused' });
  }
}

export const text = () => document.body.textContent.replace(/\s+/g, ' ');

export async function press(name: string): Promise<void> {
  (await screen.findByRole('button', { name })).click();
}
