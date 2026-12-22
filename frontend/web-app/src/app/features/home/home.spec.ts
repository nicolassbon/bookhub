import { render, screen } from '@testing-library/angular';
import { TestBed } from '@angular/core/testing';
import { HomeComponent } from './home';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

describe('HomeComponent', () => {
  it('should render home hero section and featured books', async () => {
    const { fixture } = await render(HomeComponent, {
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([])
      ]
    });

    const httpMock = TestBed.inject(HttpTestingController);
    const req = httpMock.expectOne(r => r.url === '/api/v1/books');
    expect(req.request.params.get('limit')).toBe('4');
    req.flush([{ id: 'b1', title: 'Cien años de soledad', authorName: 'Gabriel García Márquez', coverUrl: null }]);

    fixture.detectChanges();

    expect(screen.getByText(/Bienvenido a BookHub/i)).toBeTruthy();
    expect(screen.getByText('Cien años de soledad')).toBeTruthy();
    expect(screen.getByText('por Gabriel García Márquez')).toBeTruthy();
  });
});
