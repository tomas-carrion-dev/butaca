import { DatePipe } from '@angular/common';
import { Component, input } from '@angular/core';
import type { ShowDetails } from '../../core/api/butaca-v1';
import { ZonePipe } from '../../shared/zone/zone-pipe';

/** The show that the places are for, in one sentence. */
@Component({
  selector: 'butaca-show-line',
  imports: [DatePipe, ZonePipe],
  styleUrl: './show-line.css',
  template: `
    {{ show().title }}.
    <time [attr.datetime]="show().startsAt"
      >{{ show().startsAt | date: 'EEEE d MMMM, HH:mm' }}
      <span>{{ show().startsAt | butacaZone }}</span></time
    >, {{ show().venue }}
  `,
})
export class ShowLine {
  readonly show = input.required<ShowDetails>();
}
