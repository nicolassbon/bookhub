import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient } from '@angular/common/http';
import { GoalsService } from './goals.service';

describe('GoalsService', () => {
  let service: GoalsService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        GoalsService,
        provideHttpClient(),
        provideHttpClientTesting()
      ]
    });

    service = TestBed.inject(GoalsService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should fetch yearly reading goal', () => {
    service.getYearlyGoal().subscribe(goal => {
      expect(goal.targetBooks).toBe(12);
    });

    const req = httpMock.expectOne('/api/v1/goals/yearly');
    expect(req.request.method).toBe('GET');

    req.flush({ goalId: 'g1', year: 2026, targetBooks: 12, completedBooks: 6, status: 'IN_PROGRESS', progressPercentage: 50 });
  });

  it('should send the year together with the target', () => {
    service.setYearlyGoal(2026, 20).subscribe();

    const req = httpMock.expectOne('/api/v1/goals/yearly');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ year: 2026, targetBooks: 20 });
    req.flush({ goalId: 'g1', year: 2026, targetBooks: 12, completedBooks: 6, status: 'IN_PROGRESS', progressPercentage: 50 });
  });
});
