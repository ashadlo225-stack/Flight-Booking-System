import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormGroup, Validators, ReactiveFormsModule, FormsModule } from '@angular/forms';
import { Router, RouterModule, ActivatedRoute } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { GoogleAuthService } from '../../../core/services/google-auth.service';
import { ToastService } from '../../../core/services/toast.service';
import { IconComponent } from '../../../shared/components/icon/icon.component';

@Component({
    selector: 'app-login',
    imports: [CommonModule, ReactiveFormsModule, FormsModule, RouterModule, IconComponent],
    templateUrl: './login.component.html',
    styleUrl: './login.component.css'
})
export class LoginComponent implements OnInit {
  private fb = inject(FormBuilder);
  private authService = inject(AuthService);
  private googleAuthService = inject(GoogleAuthService);
  private toastService = inject(ToastService);
  private router = inject(Router);
  private route = inject(ActivatedRoute);

  public isLoading = false;
  public isGoogleLoading = false;

  // Forgot Password / OTP Modal State
  public showForgotModal = false;
  public forgotStep: 1 | 2 | 3 = 1;
  public forgotEmail = '';
  public otpToken = '';
  public newPassword = '';
  public isSendingOtp = false;
  public isResettingPassword = false;

  public loginForm: FormGroup = this.fb.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', Validators.required]
  });

  public ngOnInit(): void {
    if (this.authService.isAuthenticated) {
      this.navigateUser(this.authService.role);
    }
  }

  public onSubmit(): void {
    if (this.loginForm.invalid) return;

    this.isLoading = true;
    const val = this.loginForm.value;

    this.authService.login({
      email: val.email,
      password: val.password
    }).subscribe({
      next: (res) => {
        this.isLoading = false;
        this.toastService.success('Welcome to SkyWings!', `Logged in as ${res.fullName || res.email}`);
        this.navigateUser(res.role);
      },
      error: (err) => {
        this.isLoading = false;
        const msg = err?.error?.message || (err.status === 0 ? 'Cannot connect to SkyWings backend. Make sure services are running.' : 'Invalid email or password.');
        this.toastService.error('Authentication Error', msg);
      }
    });
  }

  public openForgotModal(): void {
    this.showForgotModal = true;
    this.forgotStep = 1;
    this.otpToken = '';
    this.newPassword = '';
  }

  public closeForgotModal(): void {
    this.showForgotModal = false;
  }

  public requestOtp(): void {
    if (!this.forgotEmail || !this.forgotEmail.includes('@')) {
      this.toastService.warning('Valid Email Required', 'Please enter your registered email address.');
      return;
    }

    this.isSendingOtp = true;

    // auth-service generates the real reset token and publishes the notification event.
    // The browser must not invent an OTP or send the email itself.
    this.authService.forgotPassword(this.forgotEmail).subscribe({
      next: () => {
        this.isSendingOtp = false;
        this.forgotStep = 2;
        this.toastService.success('Reset Code Requested',
          `If ${this.forgotEmail} is registered, a verification code has been sent to that address.`);
      },
      error: () => {
        this.isSendingOtp = false;
        this.toastService.error('Reset Request Failed',
          'We could not start the password reset. Please check the address and try again.');
      }
    });
  }

  public submitPasswordReset(): void {
    if (!this.otpToken || this.otpToken.trim().length < 4) {
      this.toastService.warning('Enter OTP', 'Please enter the verification code received on your email.');
      return;
    }

    if (!this.newPassword || this.newPassword.length < 6) {
      this.toastService.warning('Password Length', 'New password must be at least 6 characters.');
      return;
    }

    this.isResettingPassword = true;
    this.authService.resetPassword({
      email: this.forgotEmail,
      token: this.otpToken.trim(),
      newPassword: this.newPassword
    }).subscribe({
      next: () => {
        this.isResettingPassword = false;
        this.forgotStep = 3;
        this.toastService.success('Password Reset Successful!', 'You can now log in with your new password.');
        this.loginForm.patchValue({ email: this.forgotEmail, password: this.newPassword });
      },
      error: (err: any) => {
        this.isResettingPassword = false;
        this.toastService.error('Reset Failed', err?.error?.message || 'The code is invalid or has expired.');
      }
    });
  }

  public async signInWithGoogle(): Promise<void> {
    this.isGoogleLoading = true;
    try {
      const googleProfile = await this.googleAuthService.triggerGoogleSignIn();
      this.authService.loginWithGoogle({
        email: googleProfile.email,
        name: googleProfile.name,
        token: googleProfile.token,
        photoUrl: googleProfile.photoUrl
      }).subscribe({
        next: (res) => {
          this.isGoogleLoading = false;
          this.toastService.success('Google Authentication Successful', `Welcome to SkyWings, ${res.fullName || res.email}!`);
          this.navigateUser(res.role);
        },
        error: (err) => {
          this.isGoogleLoading = false;
          const msg = err?.error?.message || 'Google Sign-In could not be completed. Please try again or use standard credentials.';
          this.toastService.error('Google Sign-In Error', msg);
        }
      });
    } catch (err: any) {
      this.isGoogleLoading = false;
      if (err?.message && !err.message.includes('cancelled')) {
        this.toastService.error('Google Sign-In', err.message);
      }
    }
  }

  private navigateUser(role: string | null | undefined): void {
    let targetUrl = this.route.snapshot.queryParams['returnUrl'];

    // If returnUrl is missing, points to auth pages, or root, resolve the dashboard based on user role
    if (!targetUrl || targetUrl.startsWith('/auth') || targetUrl.startsWith('auth') || targetUrl === '/' || targetUrl === '') {
      const r = (role || this.authService.role || '').toUpperCase();
      if (r === 'ADMIN' || r === 'ROLE_ADMIN') {
        targetUrl = '/admin/dashboard';
      } else if (r === 'SUPPORT' || r === 'ROLE_SUPPORT') {
        targetUrl = '/support/console';
      } else if (r === 'AIRPORT_ADMIN' || r === 'ROLE_AIRPORT_ADMIN' || r === 'OPERATOR') {
        targetUrl = '/airport/console';
      } else if (r === 'AIRCRAFT_COMPANY_ADMIN' || r === 'ROLE_AIRCRAFT_COMPANY_ADMIN') {
        targetUrl = '/aircraft/console';
      } else {
        targetUrl = '/flights/dashboard';
      }
    }

    if (!targetUrl.startsWith('/')) {
      targetUrl = '/' + targetUrl;
    }

    this.router.navigateByUrl(targetUrl).then(navigated => {
      if (!navigated) {
        this.router.navigate(['/flights/dashboard']);
      }
    }).catch(err => {
      console.warn('Navigation by URL failed, falling back to /flights/dashboard', err);
      this.router.navigate(['/flights/dashboard']);
    });
  }
}
