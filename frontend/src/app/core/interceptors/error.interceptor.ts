import { HttpInterceptorFn, HttpErrorResponse, HttpContextToken } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { ToastService } from '../services/toast.service';
import { AuthService } from '../services/auth.service';

/**
 * Opt-out flag for callers that handle an expected HTTP error locally
 * (e.g. the flight radar falls back to mock telemetry on 404).
 * Set it via the request HttpContext; the error is still rethrown,
 * only the global toast is skipped.
 */
export const SKIP_ERROR_TOAST = new HttpContextToken<boolean>(() => false);

export const errorInterceptor: HttpInterceptorFn = (req, next) => {
  const toastService = inject(ToastService);
  const authService = inject(AuthService);

  return next(req).pipe(
    catchError((error: HttpErrorResponse) => {
      let errorMessage = 'An unexpected error occurred. Please try again.';

      if (error.error instanceof ErrorEvent) {
        // Client-side error
        errorMessage = error.error.message;
      } else {
        // Server-side error
        if (error.status === 401) {
          const isAuthEndpoint = req.url.includes('/auth/login') || req.url.includes('/auth/google') || req.url.includes('/auth/register');
          if (isAuthEndpoint) {
            errorMessage = error.error?.message || 'Authentication failed. Please verify your credentials or try again.';
          } else {
            errorMessage = 'Session expired or unauthorized. Please log in.';
            authService.logout();
          }
        } else if (error.status === 403) {
          errorMessage = error.error?.message || 'Access denied. You do not have permission for this action.';
        } else if (error.status === 404) {
          errorMessage = error.error?.message || 'Requested resource was not found.';
        } else if (error.status === 409) {
          errorMessage = error.error?.message || 'This record was changed by another request. Refresh and try again.';
        } else if (error.status === 422) {
          errorMessage = error.error?.message || 'Some details are invalid. Please review the highlighted fields.';
        } else if (error.status === 429) {
          errorMessage = error.error?.message || 'Too many requests. Please wait a moment before trying again.';
        } else if (error.status === 0) {
          errorMessage = 'SkyWings services are unreachable. Check your connection or try again shortly.';
        } else if (error.status >= 500) {
          errorMessage = error.error?.message || 'Server error occurred. Please try again later.';
        } else if (error.error?.message) {
          errorMessage = error.error.message;
        }
      }

      if (!req.context.get(SKIP_ERROR_TOAST)) {
        toastService.error(error.status === 0 ? 'Service Unavailable' : 'Request Failed', errorMessage);
      }
      return throwError(() => error);
    })
  );
};
