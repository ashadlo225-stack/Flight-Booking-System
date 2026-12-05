import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';

type ErrorCode = '403' | '404' | '500' | '503';

interface ErrorCopy {
  code: ErrorCode;
  eyebrow: string;
  title: string;
  message: string;
}

const ERROR_COPY: Record<ErrorCode, ErrorCopy> = {
  '403': {
    code: '403',
    eyebrow: 'Restricted Airspace',
    title: 'Access Denied',
    message: 'Your account does not have the clearance required for this area. If you believe this is a mistake, please contact SkyWings support.'
  },
  '404': {
    code: '404',
    eyebrow: 'Off The Flight Path',
    title: 'Page Not Found',
    message: 'The page you are looking for has departed or never existed. Check the address or head back to a familiar runway.'
  },
  '500': {
    code: '500',
    eyebrow: 'Turbulence Detected',
    title: 'Internal Server Error',
    message: 'Something went wrong on our side while preparing this page. Our crew has been notified — please try again in a moment.'
  },
  '503': {
    code: '503',
    eyebrow: 'Temporarily Grounded',
    title: 'Service Unavailable',
    message: 'One of our services is temporarily unavailable. Your data is safe — please retry shortly while we restore the connection.'
  }
};

@Component({
    selector: 'app-error-page',
    imports: [CommonModule, RouterModule],
    templateUrl: './error-page.component.html'
})
export class ErrorPageComponent {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private authService = inject(AuthService);

  public copy: ErrorCopy = this.resolveCopy();

  private resolveCopy(): ErrorCopy {
    const requested = (this.route.snapshot.data?.['code'] || this.route.snapshot.paramMap.get('code') || '404') as ErrorCode;
    return ERROR_COPY[requested] ?? ERROR_COPY['404'];
  }

  public get isSignedIn(): boolean {
    return this.authService.isAuthenticated;
  }

  public goHome(): void {
    this.router.navigateByUrl(this.isSignedIn ? '/flights/dashboard' : '/');
  }

  public goBack(): void {
    if (window.history.length > 1) {
      window.history.back();
    } else {
      this.goHome();
    }
  }

  public tryAgain(): void {
    window.location.reload();
  }

  public goToSearch(): void {
    this.router.navigate(['/flights/dashboard']);
  }
}
