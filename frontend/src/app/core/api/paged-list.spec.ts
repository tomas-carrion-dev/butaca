import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { PagedList, pagedList } from './paged-list';

describe('pagedList', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  function open(): PagedList<string> {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    return TestBed.runInInjectionContext(() => pagedList<string>('/api/v1/things'));
  }

  function request(url: string): TestRequest {
    TestBed.tick();
    return TestBed.inject(HttpTestingController).expectOne(url);
  }

  it('starts again from the first page, without what it had', async () => {
    const list = open();
    request('/api/v1/things').flush({ items: ['a'], nextCursor: 'page-2' });
    await vi.waitFor(() => expect(list.shown().items).toEqual(['a']));
    list.loadMore();
    request('/api/v1/things?cursor=page-2').flush({ items: ['b'] });
    await vi.waitFor(() => expect(list.shown().items).toEqual(['a', 'b']));

    list.restart();

    expect(list.shown().items).toEqual([]);
    request('/api/v1/things').flush({ items: ['b'] });
    await vi.waitFor(() => expect(list.shown().items).toEqual(['b']));
  });

  it('starts again while it still shows only the first page', async () => {
    const list = open();
    request('/api/v1/things').flush({ items: ['a'] });
    await vi.waitFor(() => expect(list.shown().items).toEqual(['a']));

    list.restart();

    request('/api/v1/things').flush({ items: ['b'] });
    await vi.waitFor(() => expect(list.shown().items).toEqual(['b']));
  });

  it('does not start again a retry that is on its way', async () => {
    const list = open();
    request('/api/v1/things').flush(null, { status: 503, statusText: 'Refused' });
    await vi.waitFor(() => expect(list.failed()).toBe(true));
    list.loadMore();
    const retry = request('/api/v1/things');

    list.loadMore();
    TestBed.tick();

    expect(retry.cancelled).toBe(false);
    retry.flush({ items: ['a'] });
    await vi.waitFor(() => expect(list.shown().items).toEqual(['a']));
  });

  it('says why a page did not arrive', async () => {
    const list = open();

    request('/api/v1/things').flush(null, { status: 401, statusText: 'Refused' });

    await vi.waitFor(() => expect(list.failure()).toBe('signed-out'));
    expect(list.failed()).toBe(true);
  });
});
