import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { AbstractControl, FormBuilder, FormGroup, ValidationErrors, Validators, ReactiveFormsModule } from '@angular/forms';
import { ProfileService } from '../../../core/services/profile.service';
import { AuthService } from '../../../core/services/auth.service';
import { UserProfile } from '../../../core/models/profile.models';
import { AuthResponse } from '../../../core/models/auth.models';
import { ToastService } from '../../../core/services/toast.service';
import { IconComponent } from '../../../shared/components/icon/icon.component';

@Component({
    selector: 'app-profile-view',
    imports: [CommonModule, ReactiveFormsModule, IconComponent],
    templateUrl: './profile-view.component.html',
    styleUrl: './profile-view.component.css'
})
export class ProfileViewComponent implements OnInit {
  private fb = inject(FormBuilder);
  private profileService = inject(ProfileService);
  private authService = inject(AuthService);
  private toastService = inject(ToastService);

  public profile: UserProfile | null = null;
  public currentUser: AuthResponse | null = null;
  public isSaving = false;
  public isLoading = false;
  public loadError = '';
  public saveError = '';
  public profileMissing = false;

  /** Earliest selectable passport expiry (today) so an expired passport cannot be saved. */
  public readonly today: string = new Date().toISOString().slice(0, 10);

  private futureDateValidator = (control: AbstractControl): ValidationErrors | null => {
    if (!control.value) return null;
    const chosen = new Date(control.value + 'T00:00:00');
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    return chosen.getTime() <= today.getTime() ? { notFuture: true } : null;
  };

  public profileForm: FormGroup = this.fb.group({
    fullName: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(120)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(150)]],
    phoneNumber: ['', [Validators.pattern(/^$|^[+]?[0-9 ()-]{7,20}$/)]],
    city: [''],
    country: [''],
    address: [''],
    dateOfBirth: [''],
    gender: [''],
    emergencyContactName: [''],
    emergencyContactPhone: ['', [Validators.pattern(/^$|^[+]?[0-9 ()-]{7,20}$/)]],
    preferredSeatType: [''],
    preferredMeal: [''],
    // Passport details are optional, but validated when filled in
    passportNumber: ['', [Validators.pattern(/^$|^[A-Za-z0-9-]{5,20}$/)]],
    passportExpiryDate: ['', [this.futureDateValidator]],
    passportIssuingCountry: [''],
    nationality: ['']
  });

  ngOnInit(): void {
    this.currentUser = this.authService.getCurrentUser();
    this.loadProfile();
  }

  private loadProfile(): void {
    this.isLoading = true;
    this.loadError = '';
    this.profileService.getMyProfile().subscribe({
      next: (p) => {
        this.profile = p;
        this.profileMissing = false;
        this.isLoading = false;
        this.patchForm(p);
      },
      error: (err) => {
        this.isLoading = false;
        // 404 means the account has no profile row yet. The form is still usable because the
        // save endpoint creates the profile on first save.
        if (err?.status === 404) {
          this.profileMissing = true;
          const fallback: UserProfile = {
            id: 0,
            userId: this.currentUser?.userId || 0,
            fullName: this.currentUser?.fullName || '',
            email: this.currentUser?.email || '',
            phoneNumber: (this.currentUser as any)?.phone || ''
          };
          this.profile = fallback;
          this.patchForm(fallback);
        } else {
          this.loadError = err?.error?.message || 'Could not load your profile. Please retry.';
          this.toastService.error('Profile Load Failed', this.loadError);
        }
      }
    });
  }

  private patchForm(p: UserProfile): void {
    this.profileForm.patchValue({
      fullName: p.fullName || this.currentUser?.fullName || '',
      email: p.email || this.currentUser?.email || '',
      phoneNumber: p.phoneNumber || '',
      city: p.city || '',
      country: p.country || '',
      address: p.address || '',
      dateOfBirth: p.dateOfBirth || '',
      gender: p.gender || '',
      emergencyContactName: p.emergencyContactName || '',
      emergencyContactPhone: p.emergencyContactPhone || '',
      preferredSeatType: p.preferredSeatType || '',
      preferredMeal: p.preferredMeal || '',
      passportNumber: p.passportNumber || '',
      passportExpiryDate: p.passportExpiryDate || '',
      passportIssuingCountry: p.passportIssuingCountry || '',
      nationality: p.nationality || ''
    });
  }

  public getInitials(): string {
    const name = this.profileForm.get('fullName')?.value || this.profile?.fullName || this.currentUser?.fullName || 'User';
    return name
      .split(' ')
      .map((part: string) => part[0])
      .filter(Boolean)
      .slice(0, 2)
      .join('')
      .toUpperCase() || 'U';
  }

  public hasError(field: string, error?: string): boolean {
    const control = this.profileForm.get(field);
    if (!control) return false;
    const invalid = !!control.invalid && (control.touched || control.dirty);
    if (!invalid) return false;
    return error ? control.hasError(error) : true;
  }

  public onSaveProfile(): void {
    this.saveError = '';
    if (this.profileForm.invalid) {
      this.profileForm.markAllAsTouched();
      this.toastService.warning('Check Your Details', 'Please correct the highlighted fields before saving.');
      return;
    }

    this.isSaving = true;
    const val = this.profileForm.value;
    const userId = this.currentUser?.userId;
    if (!userId) {
      this.isSaving = false;
      this.toastService.error('Session Expired', 'Please log in again to save your profile.');
      return;
    }

    // One request, all editable fields. The backend resolves the record from the authenticated
    // user id and ignores any protected fields such as id, userId or role.
    this.profileService.updateProfile({
      fullName: (val.fullName || '').trim(),
      email: (val.email || '').trim().toLowerCase(),
      phoneNumber: (val.phoneNumber || '').trim(),
      city: (val.city || '').trim(),
      country: (val.country || '').trim(),
      address: (val.address || '').trim(),
      dateOfBirth: val.dateOfBirth || undefined,
      gender: val.gender || '',
      emergencyContactName: (val.emergencyContactName || '').trim(),
      emergencyContactPhone: (val.emergencyContactPhone || '').trim(),
      preferredSeatType: val.preferredSeatType || '',
      preferredMeal: val.preferredMeal || '',
      passportNumber: (val.passportNumber || '').trim().toUpperCase(),
      passportExpiryDate: val.passportExpiryDate || undefined,
      passportIssuingCountry: (val.passportIssuingCountry || '').trim(),
      nationality: (val.nationality || '').trim()
    } as any).subscribe({
      next: (updatedProfile) => {
        this.isSaving = false;
        this.profile = updatedProfile;
        this.profileMissing = false;
        this.patchForm(updatedProfile);
        this.profileForm.markAsPristine();

        // Keep the cached session display name/email in sync so the header and greeting update
        // without a logout/login cycle. The token and role are untouched.
        this.authService.updateSessionProfile({
          fullName: updatedProfile.fullName,
          email: updatedProfile.email
        });
        this.currentUser = this.authService.getCurrentUser();

        this.toastService.success('Profile Saved', 'Your contact details and passport have been saved.');
      },
      error: (err) => {
        this.isSaving = false;
        const message = err?.error?.message || 'Failed to save your profile. Please try again.';
        this.saveError = message;
        if (err?.status === 409) {
          this.profileForm.get('email')?.setErrors({ duplicate: true });
          this.profileForm.get('email')?.markAsTouched();
        }
        if (err?.status === 401 || err?.status === 403) {
          this.toastService.error('Session Expired or Forbidden', message);
        } else {
          this.toastService.error('Profile Save Failed', message);
        }
      }
    });
  }
}
