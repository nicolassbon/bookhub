import { render, screen } from '@testing-library/angular';
import { TestBed } from '@angular/core/testing';
import { GoalsWidgetComponent } from './goals-widget';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';

describe('GoalsWidgetComponent', () => {
  it('should render yearly goal progress', async () => {
    const { fixture } = await render(GoalsWidgetComponent, {
      providers: [
        provideHttpClient(),
        provideHttpClientTesting()
      ]
    });

    const httpMock = TestBed.inject(HttpTestingController);
    const req = httpMock.expectOne('/api/v1/goals/yearly');
    req.flush({ goalId: 'g1', year: 2026, targetBooks: 12, completedBooks: 6, status: 'IN_PROGRESS', progressPercentage: 50 });

    fixture.detectChanges();

    expect(screen.getByText(/Meta de Lectura/i)).toBeTruthy();
    expect(screen.getByText('50%')).toBeTruthy();
    expect(screen.getByText('6 de 12 libros')).toBeTruthy();
    expect(screen.getByText(/Te faltan 6 libros/)).toBeTruthy();
  });
});
