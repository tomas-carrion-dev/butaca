import { Pipe, type PipeTransform } from '@angular/core';

/**
 * The zone of the browser at that date, such as "GMT-3", because the times are not in the one of the
 * venue. The date pipe leaves out the minutes, and some zones have them.
 */
@Pipe({ name: 'butacaZone' })
export class ZonePipe implements PipeTransform {
  transform(date: string): string {
    const parts = new Intl.DateTimeFormat('en', { timeZoneName: 'shortOffset' }).formatToParts(
      new Date(date),
    );
    return parts.find(({ type }) => type === 'timeZoneName')?.value ?? '';
  }
}
