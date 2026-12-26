import { DatePipe } from '@angular/common';
import { Component, computed, signal } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { form, FormField, maxLength } from '@angular/forms/signals';
import { RouterLink } from '@angular/router';
import { debounceTime, filter, map } from 'rxjs';
import { MAX_SEARCH_LENGTH, showList } from '../../core/api/show-queries';
import { Button } from '../../shared/button/button';
import { Field, Input } from '../../shared/field/field';
import { LoadFailure } from '../../shared/load-failure/load-failure';
import { Message } from '../../shared/message/message';
import { ZonePipe } from '../../shared/zone/zone-pipe';

const PAUSE_BEFORE_SEARCH_MS = 300;

@Component({
  selector: 'butaca-choose-show-page',
  imports: [Button, DatePipe, Field, FormField, Input, LoadFailure, Message, RouterLink, ZonePipe],
  styleUrl: './choose-show-page.css',
  template: `
    <h1>Check-in</h1>
    <p>
      A show leaves this list when it starts. Open its check-in page before, or use its address.
    </p>
    <div role="search">
      <butaca-field controlId="search" label="Search shows">
        <input butacaInput type="search" autocomplete="off" [formField]="searchForm" />
      </butaca-field>
    </div>

    <p role="status">{{ summary() }}</p>

    <ul>
      @for (show of shows(); track show.showId) {
        <li>
          <a [routerLink]="['/check-in', show.showId]">{{ show.title }}</a>
          <p>
            {{ show.startsAt | date: 'EEE d MMM, HH:mm' }} {{ show.startsAt | butacaZone }},
            {{ show.venue }}
          </p>
        </li>
      }
    </ul>
    @if (list.shown().nextCursor) {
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
    } @else if (list.failed()) {
      <butaca-load-failure [retrying]="list.loading()" (retry)="list.loadMore()">
        We could not load the shows. It can be your connection or our server.
      </butaca-load-failure>
    }
  `,
})
export class ChooseShowPage {
  private readonly text = signal('');
  protected readonly searchForm = form(this.text, (path) => {
    maxLength(path, MAX_SEARCH_LENGTH, {
      message: `Use ${MAX_SEARCH_LENGTH} characters or fewer.`,
    });
  });
  private readonly search = toSignal(
    toObservable(this.text).pipe(
      debounceTime(PAUSE_BEFORE_SEARCH_MS),
      filter(() => this.searchForm().valid()),
      map((text) => text.trim()),
    ),
    { initialValue: '' },
  );

  protected readonly list = showList(this.search);
  protected readonly shows = computed(() => this.list.shown().items);

  protected readonly moreLabel = computed(() => {
    if (this.list.loading()) {
      return 'Loading more shows';
    }
    return this.list.failed() ? 'Try again' : 'Show more shows';
  });

  protected readonly summary = computed(() => {
    const count = this.shows().length;
    if (count > 0) {
      const shows = `${count} ${count === 1 ? 'show' : 'shows'}`;
      return this.list.shown().nextCursor ? `First ${shows}` : shows;
    }
    if (this.list.loading()) {
      return 'Loading shows';
    }
    if (this.list.failed()) {
      return '';
    }
    return this.search() ? `No shows match “${this.search()}”` : 'No shows to check in';
  });
}
