import { TestBed } from '@angular/core/testing';
import { HttpContext, HttpErrorResponse, HttpHandlerFn, HttpRequest } from '@angular/common/http';
import { throwError } from 'rxjs';
import { SKIP_ERROR_TOAST, errorInterceptor } from './error.interceptor';
import { ToastService } from '../services/toast.service';
import { AuthService } from '../services/auth.service';

describe('errorInterceptor', () => {
  let toastService: jasmine.SpyObj<ToastService>;

  beforeEach(() => {
    toastService = jasmine.createSpyObj<ToastService>('ToastService', ['error']);
    TestBed.configureTestingModule({
      providers: [
        { provide: ToastService, useValue: toastService },
        { provide: AuthService, useValue: { logout: jasmine.createSpy('logout') } },
      ],
    });
  });

  function run(req: HttpRequest<unknown>, status: number): { errored: boolean; status?: number } {
    const handler: HttpHandlerFn = () =>
      throwError(() => new HttpErrorResponse({ status, error: { message: 'boom' } }));
    const outcome = { errored: false, status: undefined as number | undefined };
    TestBed.runInInjectionContext(() => errorInterceptor(req, handler)).subscribe({
      next: () => {},
      error: (e: HttpErrorResponse) => {
        outcome.errored = true;
        outcome.status = e.status;
      },
    });
    return outcome;
  }

  it('shows a toast for a 404 without the skip flag', () => {
    const outcome = run(new HttpRequest('GET', '/api/flights/number/XX'), 404);
    expect(outcome.errored).toBeTrue();
    expect(toastService.error).toHaveBeenCalledWith('Request Failed', 'boom');
  });

  it('shows a toast for a 500 without the skip flag', () => {
    run(new HttpRequest('GET', '/api/bookings/1'), 500);
    expect(toastService.error).toHaveBeenCalled();
  });

  it('skips the toast but still rethrows when the skip flag is set', () => {
    const req = new HttpRequest('GET', '/api/flight-tracking/flight-number/AI101', {
      context: new HttpContext().set(SKIP_ERROR_TOAST, true),
    });
    const outcome = run(req, 404);
    expect(outcome.errored).toBeTrue();
    expect(outcome.status).toBe(404);
    expect(toastService.error).not.toHaveBeenCalled();
  });
});
