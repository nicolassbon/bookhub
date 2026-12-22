import { fireEvent, render, screen } from '@testing-library/angular';
import { TestBed } from '@angular/core/testing';
import { NotificationsComponent } from './notifications';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';

describe('NotificationsComponent', () => {
  it('should render notifications header and empty state when empty', async () => {
    const { fixture } = await render(NotificationsComponent, {
      providers: [
        provideHttpClient(),
        provideHttpClientTesting()
      ]
    });

    const httpMock = TestBed.inject(HttpTestingController);
    const req = httpMock.expectOne('/api/v1/notifications');
    req.flush([]);

    fixture.detectChanges();

    expect(screen.getByText('Notificaciones')).toBeTruthy();
    expect(screen.getByText('Sin notificaciones')).toBeTruthy();
  });

  it('should keep the notification on screen after marking it as read', async () => {
    const { fixture } = await render(NotificationsComponent, {
      providers: [provideHttpClient(), provideHttpClientTesting()]
    });
    const httpMock = TestBed.inject(HttpTestingController);
    const base = { type: 'GOAL_PROGRESS', message: 'Vas bien', payload: null, createdAt: '2026-07-23T20:00:00Z' };
    httpMock.expectOne('/api/v1/notifications').flush([
      { ...base, id: 'n1', title: 'Meta en marcha', status: 'UNREAD', readAt: null },
      { ...base, id: 'n2', title: 'Ya vista', status: 'READ', readAt: '2026-07-24T20:00:00Z' }
    ]);
    fixture.detectChanges();

    fireEvent.click(screen.getByRole('button', { name: /marcar como leída/i }));
    httpMock.expectOne('/api/v1/notifications/n1/read').flush(null);
    fixture.detectChanges();

    expect(screen.getByText('Meta en marcha')).toBeTruthy();
    expect(screen.queryByRole('button', { name: /marcar como leída/i })).toBeNull();
  });
});
