import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { showList } from './show-queries';

describe('showList', () => {
  it('asks for nothing after the last page', async () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    const http = TestBed.inject(HttpTestingController);
    const list = TestBed.runInInjectionContext(() => showList(signal('')));
    TestBed.tick();
    http.expectOne('/api/v1/shows').flush({ items: [], nextCursor: 'page-2' });
    await vi.waitFor(() => expect(list.shown().nextCursor).toBe('page-2'));
    list.loadMore();
    TestBed.tick();
    http.expectOne('/api/v1/shows?cursor=page-2').flush({ items: [] });
    await vi.waitFor(() => expect(list.loading()).toBe(false));

    list.loadMore();
    TestBed.tick();

    http.expectNone('/api/v1/shows');
  });
});
