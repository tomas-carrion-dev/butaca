import { TestBed } from '@angular/core/testing';
import { Title } from '@angular/platform-browser';
import { render, screen } from '@testing-library/angular';
import { App } from './app';
import { routes } from './app.routes';

describe('App', () => {
  it('loads the list of shows on the home route', async () => {
    await render(App, { routes, initialRoute: '' });

    expect(await screen.findByRole('heading', { name: 'Shows' })).toBeTruthy();
    expect(TestBed.inject(Title).getTitle()).toBe('Shows | Butaca');
  });
});
