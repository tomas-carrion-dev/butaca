import {
  Component,
  computed,
  ElementRef,
  inject,
  input,
  linkedSignal,
  viewChild,
} from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { form, FormField, maxLength } from '@angular/forms/signals';
import { ActivatedRoute, Router } from '@angular/router';
import { debounceTime, filter, map } from 'rxjs';
import { Button } from '../../shared/button/button';
import { Field, Input } from '../../shared/field/field';
import { Message } from '../../shared/message/message';
import { LoadFailure } from '../../shared/load-failure/load-failure';
import { LoadingTickets } from '../../shared/loading-tickets/loading-tickets';
import { ShowEntry } from './show-entry';
import { MAX_SEARCH_LENGTH, showList } from '../../core/api/show-queries';

const PAUSE_BEFORE_SEARCH_MS = 300;

@Component({
  selector: 'butaca-show-list-page',
  imports: [Button, Field, FormField, Input, LoadFailure, LoadingTickets, Message, ShowEntry],
  styleUrl: './show-list-page.css',
  template: `
    <h1>Shows</h1>
    <div role="search">
      <butaca-field controlId="search" label="Search shows">
        <input #searchBox butacaInput type="search" autocomplete="off" [formField]="searchForm" />
      </butaca-field>
    </div>

    <div role="status">
      @if (nothingFound()) {
        @if (search()) {
          <h2>No shows match “{{ search() }}”</h2>
        } @else {
          <h2>No shows on sale yet</h2>
          <p>They appear here as soon as an organizer publishes them.</p>
        }
      } @else {
        <p>{{ summary() }}</p>
      }
    </div>

    @if (shows().length > 0) {
      <ul>
        @for (show of shows(); track show.showId) {
          <li><butaca-show-entry [show]="show" /></li>
        }
      </ul>
      @if (list.shown().nextCursor) {
        <div class="more">
          @if (list.failed() && !list.loading()) {
            <butaca-message kind="error">
              We could not load more shows. It can be your connection or our server.
            </butaca-message>
          }
          <!-- One button for the three cases, so it keeps the focus -->
          <button
            type="button"
            butacaButton
            variant="quiet"
            [sending]="list.loading()"
            (click)="list.loadMore()"
          >
            {{ moreLabel() }}
          </button>
        </div>
      }
    } @else if (list.failed()) {
      <butaca-load-failure [retrying]="list.loading()" (retry)="list.loadMore()">
        We could not load the shows. It can be your connection or our server.
      </butaca-load-failure>
    } @else if (list.loading()) {
      <butaca-loading-tickets />
    } @else if (search()) {
      <button type="button" butacaButton variant="quiet" (click)="clearSearch()">
        Clear the search
      </button>
    }
  `,
})
export class ShowListPage {
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly searchBox = viewChild.required<ElementRef<HTMLInputElement>>('searchBox');

  /** From the address, the only source of the search. */
  readonly search = input('', { transform: searchFromAddress });

  /** The search that the address has, or will have when the navigation in progress ends. */
  private readonly requested = linkedSignal(() => this.search());

  /** Follows the address, except when it only catches up with what the buyer typed. */
  private readonly text = linkedSignal<string, string>({
    source: this.requested,
    computation: (requested, previous) =>
      previous?.value.trim() === requested ? previous.value : requested,
  });

  protected readonly searchForm = form(this.text, (path) => {
    maxLength(path, MAX_SEARCH_LENGTH, {
      message: `Use ${MAX_SEARCH_LENGTH} characters or fewer.`,
    });
  });

  protected readonly list = showList(this.search);
  protected readonly shows = computed(() => this.list.shown().items);
  protected readonly nothingFound = computed(
    () => this.shows().length === 0 && !this.list.loading() && !this.list.failed(),
  );

  protected readonly summary = computed(() => {
    const count = this.shows().length;
    if (count === 0) {
      return this.list.loading() ? 'Loading shows' : '';
    }
    const shows = `${count} ${count === 1 ? 'show' : 'shows'}`;
    const matching = this.search() ? ` for “${this.search()}”` : '';
    return (this.list.shown().nextCursor ? `First ${shows}` : shows) + matching;
  });

  protected readonly moreLabel = computed(() => {
    if (this.list.loading()) {
      return 'Loading more shows';
    }
    return this.list.failed() ? 'Try again' : 'Show more shows';
  });

  constructor() {
    toObservable(this.text)
      .pipe(
        map((text) => text.trim()),
        debounceTime(PAUSE_BEFORE_SEARCH_MS),
        filter((text) => text !== this.requested() && this.searchForm().valid()),
        // The buyer already chose a show: searching now would cancel that click
        filter(() => this.router.currentNavigation() === null),
        takeUntilDestroyed(),
      )
      .subscribe((text) => this.searchFor(text));
  }

  protected clearSearch(): void {
    this.searchFor('');
    // The button that had the focus is about to disappear
    this.searchBox().nativeElement.focus();
  }

  private searchFor(text: string): void {
    this.requested.set(text);
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { search: text || null },
      replaceUrl: true,
    });
  }
}

/** Anyone can write the address: a repeated parameter arrives as a list. */
function searchFromAddress(value: unknown): string {
  return typeof value === 'string' ? value.trim().slice(0, MAX_SEARCH_LENGTH) : '';
}
