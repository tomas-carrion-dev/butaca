import { effect, inject } from '@angular/core';
import { Title } from '@angular/platform-browser';

/** Keeps the title of the tab up to date with the step. */
export function pageTitle(step: () => string): void {
  const title = inject(Title);
  effect(() => title.setTitle(`${step()} | Butaca`));
}
