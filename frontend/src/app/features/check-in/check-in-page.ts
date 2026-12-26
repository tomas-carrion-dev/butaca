import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  computed,
  effect,
  ElementRef,
  inject,
  input,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { form, FormField, maxLength } from '@angular/forms/signals';
import { Router, RouterLink } from '@angular/router';
import { showDetails } from '../../core/api/show-queries';
import { Session } from '../../core/auth/session';
import { Button } from '../../shared/button/button';
import { Field, Input } from '../../shared/field/field';
import { LoadFailure } from '../../shared/load-failure/load-failure';
import { ZonePipe } from '../../shared/zone/zone-pipe';
import { CheckInResult } from './check-in-result';
import { CodeReader } from './code-reader';

// The API rejects a longer code
const MAX_CODE_LENGTH = 7089;

// 400 is the answer to an address whose id is not even an id
const NOT_FOUND = [400, 404];

@Component({
  selector: 'butaca-check-in-page',
  imports: [
    Button,
    CheckInResult,
    DatePipe,
    Field,
    FormField,
    Input,
    LoadFailure,
    RouterLink,
    ZonePipe,
  ],
  providers: [CodeReader],
  styleUrl: './check-in-page.css',
  template: `
    @if (show(); as show) {
      <header>
        <h1>{{ show.title }}</h1>
        <p>
          <time [attr.datetime]="show.startsAt"
            >{{ show.startsAt | date: 'EEE d MMM, HH:mm' }} {{ show.startsAt | butacaZone }}</time
          >, {{ show.venue }}
        </p>
      </header>
      <form novalidate (submit)="read($event)">
        <butaca-field controlId="code" label="Ticket code">
          <input
            #codeBox
            butacaInput
            type="text"
            autocomplete="off"
            autocapitalize="off"
            spellcheck="false"
            [formField]="codeForm"
          />
        </butaca-field>
        <!-- Without [sending]: it would leave a code read meanwhile in the field, and the next one
             would be added to it. The reader sends one at a time and the field is already empty -->
        <button type="submit" butacaButton>{{ reader.checking() ? 'Checking' : 'Check' }}</button>
      </form>
      @if (reader.readings().length > 1) {
        <p>{{ reader.readings().length }} codes, the last one first</p>
      }
      <div class="results" aria-live="polite">
        @for (reading of reader.readings(); track reading.id) {
          <butaca-check-in-result
            [class.previous]="reader.checking()"
            [result]="reading.result"
            (logIn)="logIn()"
          />
        }
      </div>
    } @else if (notFound()) {
      <h1>We could not find this show</h1>
      <p><a routerLink="/check-in">Choose another show</a></p>
    } @else if (details.error()) {
      <h1>This show did not load</h1>
      <butaca-load-failure [retrying]="details.isLoading()" (retry)="details.reload()">
        We could not load the show. It can be your connection or our server.
      </butaca-load-failure>
    } @else {
      <div role="status"><h1>Loading the show</h1></div>
    }
  `,
})
export class CheckInPage {
  /** From the address. */
  readonly showId = input.required<string>();

  private readonly router = inject(Router);
  private readonly session = inject(Session);
  protected readonly reader = inject(CodeReader);
  private readonly codeBox = viewChild<ElementRef<HTMLInputElement>>('codeBox');

  protected readonly details = showDetails(this.showId);
  protected readonly show = computed(() =>
    this.details.hasValue() ? this.details.value() : undefined,
  );
  protected readonly notFound = computed(() => {
    const error = this.details.error();
    return error instanceof HttpErrorResponse && NOT_FOUND.includes(error.status);
  });

  private readonly code = signal('');
  protected readonly codeForm = form(this.code, (path) => {
    maxLength(path, MAX_CODE_LENGTH, { message: `Use ${MAX_CODE_LENGTH} characters or fewer.` });
  });

  constructor() {
    effect(() => this.focusCode());
    // The router keeps this page when only the show of the address changes
    effect(() => {
      this.showId();
      untracked(() => {
        this.reader.reset();
        this.code.set('');
      });
    });
  }

  protected read(submission: Event): void {
    submission.preventDefault();
    this.focusCode();
    const code = this.code().trim();
    if (!this.codeForm().valid()) {
      this.codeForm().markAsTouched();
      // So the next code replaces it
      this.codeBox()?.nativeElement.select();
      return;
    }
    this.emptyCode();
    if (code) {
      this.reader.read(code, this.showId());
    }
  }

  protected logIn(): void {
    void this.session.logIn(this.router.url);
  }

  /** At once: a reader can type the next code before the next render, and they would be joined. */
  private emptyCode(): void {
    this.code.set('');
    const box = this.codeBox();
    if (box) {
      box.nativeElement.value = '';
    }
  }

  private focusCode(): void {
    this.codeBox()?.nativeElement.focus({ preventScroll: true });
  }
}
