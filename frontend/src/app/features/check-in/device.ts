import { Injectable } from '@angular/core';

const KEY = 'butaca.device-id';
const UUID = /^[\da-f]{8}(?:-[\da-f]{4}){3}-[\da-f]{12}$/i;

/** What this browser scans with. Its id only tells a repeated scan from a copied code. */
@Injectable({ providedIn: 'root' })
export class Device {
  readonly id = rememberedId();
}

function rememberedId(): string {
  try {
    const saved = localStorage.getItem(KEY);
    // The API rejects every check-in with an id that is not a UUID
    if (saved && UUID.test(saved)) {
      return saved;
    }
    const id = crypto.randomUUID();
    localStorage.setItem(KEY, id);
    return id;
  } catch {
    // The browser can forbid the storage. The id then lasts as long as the page
    return crypto.randomUUID();
  }
}
