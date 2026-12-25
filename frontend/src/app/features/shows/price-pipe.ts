import { Pipe, PipeTransform } from '@angular/core';
import type { Money } from '../../core/api/butaca-v1';

/** An amount in minor units as a price: "€24.00". */
@Pipe({ name: 'butacaPrice' })
export class PricePipe implements PipeTransform {
  transform({ currency, minorUnits }: Money): string {
    const format = new Intl.NumberFormat('en', { style: 'currency', currency });
    // Not every currency has two decimals: the yen has none
    const { maximumFractionDigits = 0 } = format.resolvedOptions();
    return format.format(minorUnits / 10 ** maximumFractionDigits);
  }
}
