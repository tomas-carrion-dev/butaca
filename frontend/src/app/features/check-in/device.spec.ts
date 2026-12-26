import { TestBed } from '@angular/core/testing';
import { Device } from './device';

const UUID = /^[\da-f]{8}(-[\da-f]{4}){3}-[\da-f]{12}$/;

/** The id that the page would have after opening it again. */
function idOfANewPage(): string {
  TestBed.resetTestingModule();
  return TestBed.inject(Device).id;
}

describe('Device', () => {
  beforeEach(() => localStorage.clear());
  afterEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
  });

  it('keeps the same id after opening the page again', () => {
    const id = idOfANewPage();

    expect(id).toMatch(UUID);
    expect(idOfANewPage()).toBe(id);
  });

  it('replaces a saved id that the API would reject', () => {
    localStorage.setItem('butaca.device-id', 'door-1');

    const id = idOfANewPage();

    expect(id).toMatch(UUID);
    expect(idOfANewPage()).toBe(id);
  });

  it('keeps one id while the page lasts if the browser forbids the storage', () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new DOMException('Forbidden', 'SecurityError');
    });

    const id = idOfANewPage();

    expect(id).toMatch(UUID);
    expect(TestBed.inject(Device).id).toBe(id);
  });
});
