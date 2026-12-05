import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { BookingService } from '../../../core/services/booking.service';
import { FlightService } from '../../../core/services/flight.service';
import { BoardingPassResponse } from '../../../core/models/booking.models';
import { Flight } from '../../../core/models/flight.models';
import { CurrencyFormatterPipe } from '../../../shared/pipes/currency-formatter.pipe';
import { ToastService } from '../../../core/services/toast.service';
import { IconComponent } from '../../../shared/components/icon/icon.component';

@Component({
    selector: 'app-boarding-pass',
    imports: [CommonModule, RouterModule, CurrencyFormatterPipe, IconComponent],
    templateUrl: './boarding-pass.component.html',
    styleUrl: './boarding-pass.component.css'
})
export class BoardingPassComponent implements OnInit {
  private bookingService = inject(BookingService);
  private flightService = inject(FlightService);
  private toastService = inject(ToastService);
  private route = inject(ActivatedRoute);

  public bookingReference = '';
  /** Authoritative pass returned by booking-service; never derived from local UI state. */
  public pass: BoardingPassResponse | null = null;
  public booking = this.emptyBookingView();
  public flight: Flight | null = null;
  public isLoading = false;
  public loadError = '';

  public get isCancelled(): boolean {
    return this.pass?.boardingPassState === 'CANCELLED';
  }

  public get isSuperseded(): boolean {
    return this.pass?.boardingPassState === 'SUPERSEDED';
  }

  public get isNotEligible(): boolean {
    return this.pass?.boardingPassState === 'NOT_ELIGIBLE';
  }

  public get isValid(): boolean {
    return !!this.pass && this.pass.boardingPassState === 'VALID' && this.pass.eligibleForBoarding;
  }

  public get stateLabel(): string {
    switch (this.pass?.boardingPassState) {
      case 'VALID': return this.pass?.booking?.isRescheduled ? 'Reissued After Reschedule' : 'Confirmed & Issued';
      case 'CANCELLED': return 'CANCELLED — NOT VALID FOR TRAVEL';
      case 'SUPERSEDED': return 'SUPERSEDED — OLD PASS NOT VALID';
      case 'NOT_ELIGIBLE': return 'BOARDING PASS NOT ISSUED';
      default: return 'Checking Pass Status';
    }
  }

  ngOnInit(): void {
    this.route.params.subscribe(params => {
      this.bookingReference = params['reference'] || '';
      // A pass id may arrive from a printed pass or a shared link. When present it is sent to
      // the backend so a pass superseded by a reschedule is rejected rather than silently
      // replaced with a valid one.
      const passId = this.route.snapshot.queryParamMap.get('passId') || undefined;
      if (this.bookingReference) {
        this.loadPass(passId);
      }
    });
  }

  private loadPass(passId?: string): void {
    this.isLoading = true;
    this.loadError = '';
    this.bookingService.getBoardingPass(this.bookingReference, passId).subscribe({
      next: (pass) => {
        this.pass = pass;
        this.booking = pass.booking;
        this.isLoading = false;
        if (pass.booking?.flightId) {
          this.flightService.getFlightById(pass.booking.flightId).subscribe({
            next: (f) => this.flight = f,
            error: () => this.flight = null
          });
        }
      },
      error: (err) => {
        this.isLoading = false;
        this.loadError = err?.error?.message || 'Could not verify the status of this boarding pass.';
        this.toastService.error('Boarding Pass Unavailable', this.loadError);
      }
    });
  }

  public downloadPass(): void {
    if (!this.isValid) {
      this.toastService.warning('Not Valid for Travel',
        'This boarding pass cannot be printed because the booking is not in a valid state.');
      return;
    }
    window.print();
  }

  private emptyBookingView() {
    return {
      id: 0,
      bookingReference: '',
      userId: 0,
      flightId: 0,
      passengerName: '',
      passengerEmail: '',
      passengerPhone: '',
      seatNumber: '',
      fareAmount: 0,
      bookingStatus: '',
      paymentStatus: '',
      checkInStatus: '',
      passengers: [],
      createdAt: ''
    } as any;
  }
}
