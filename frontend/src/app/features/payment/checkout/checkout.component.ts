import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormGroup, Validators, ReactiveFormsModule, FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';
import { PaymentService } from '../../../core/services/payment.service';
import { BookingService } from '../../../core/services/booking.service';
import { AuthService } from '../../../core/services/auth.service';
import { BookingResponse } from '../../../core/models/booking.models';
import { CurrencyFormatterPipe } from '../../../shared/pipes/currency-formatter.pipe';
import { ToastService } from '../../../core/services/toast.service';
import * as QRCode from 'qrcode';
import { IconComponent } from '../../../shared/components/icon/icon.component';

@Component({
    selector: 'app-checkout',
    imports: [CommonModule, ReactiveFormsModule, FormsModule, RouterModule, CurrencyFormatterPipe, IconComponent],
    templateUrl: './checkout.component.html',
    styleUrl: './checkout.component.css'
})
export class CheckoutComponent implements OnInit {
  private fb = inject(FormBuilder);
  private paymentService = inject(PaymentService);
  private bookingService = inject(BookingService);
  private authService = inject(AuthService);
  private toastService = inject(ToastService);
  private route = inject(ActivatedRoute);
  private router = inject(Router);

  public bookingId = 0;
  public bookingReference = '';
  public allBookingReferences = '';
  public tripType = 'ONE_WAY';
  public amount = 0;
  public booking: BookingResponse | null = null;
  public selectedMethod = 'UPI';

  /**
   * The airline's own collection VPA. Every UPI app pays this same VPA — selecting an app only
   * chooses how the UPI intent is opened, it never swaps the payee or the QR code.
   */
  public readonly upiPayeeVpa = 'skywings.pay@hdfcbank';
  public readonly upiPayeeName = 'SkyWings Airlines';
  public upiId = '';
  public selectedBank = 'HDFC Bank';
  public isPaying = false;
  public isLoadingBooking = false;

  /** Selected UPI app for the intent link. 'ANY' keeps the flow app-agnostic. */
  public selectedUpiApp: 'ANY' | 'GPAY' | 'PHONE_PE' | 'PAYTM' = 'ANY';
  public qrCodeDataUrl = '';
  public qrError = '';
  private qrPayload = '';

  public availableBanks = [
    { id: 'HDFC', name: 'HDFC Bank', code: 'HDFC' },
    { id: 'ICICI', name: 'ICICI Bank', code: 'ICICI' },
    { id: 'SBI', name: 'State Bank of India', code: 'SBI' },
    { id: 'AXIS', name: 'Axis Bank', code: 'UTIB' },
    { id: 'KOTAK', name: 'Kotak Mahindra', code: 'KKBK' },
    { id: 'PNB', name: 'Punjab National Bank', code: 'PUNB' }
  ];

  public cardForm: FormGroup = this.fb.group({
    cardholderName: ['', Validators.required],
    cardNumber: ['4532 8901 2345 8921', [Validators.required, Validators.minLength(12)]],
    cardExpiry: ['12/28', Validators.required],
    cardCvv: ['888', [Validators.required, Validators.minLength(3)]]
  });

  ngOnInit(): void {
    this.route.queryParams.subscribe(params => {
      if (params['bookingId']) this.bookingId = +params['bookingId'];
      if (params['bookingReference']) this.bookingReference = params['bookingReference'];
      if (params['allBookingReferences']) this.allBookingReferences = params['allBookingReferences'];
      if (params['tripType']) this.tripType = params['tripType'];
      if (params['amount']) this.amount = +params['amount'];

      if (this.bookingReference) {
        this.fetchBookingDetails(this.bookingReference);
      }
      this.refreshUpiQr();
    });
  }

  /**
   * Standard UPI intent URI: payee VPA, payee name, exact payable amount, currency and the
   * booking reference as the transaction note. No PIN, card or credential is ever collected.
   */
  public get upiUri(): string {
    const amount = Number(this.amount || 0).toFixed(2);
    const note = encodeURIComponent(`SkyWings ${this.bookingReference || 'booking'}`);
    return `upi://pay?pa=${encodeURIComponent(this.upiPayeeVpa)}`
      + `&pn=${encodeURIComponent(this.upiPayeeName)}`
      + `&am=${amount}&cu=INR&tn=${note}`;
  }

  /** App-specific UPI deep link for the selected provider (same payee and amount). */
  public get upiAppLink(): string {
    const query = this.upiUri.substring('upi://pay?'.length);
    switch (this.selectedUpiApp) {
      case 'GPAY': return `tez://upi/pay?${query}`;
      case 'PHONE_PE': return `phonepe://pay?${query}`;
      case 'PAYTM': return `paytmmp://pay?${query}`;
      default: return this.upiUri;
    }
  }

  public get selectedUpiAppName(): string {
    switch (this.selectedUpiApp) {
      case 'GPAY': return 'Google Pay';
      case 'PHONE_PE': return 'PhonePe';
      case 'PAYTM': return 'Paytm';
      default: return 'Any UPI app';
    }
  }

  public selectUpiApp(app: 'ANY' | 'GPAY' | 'PHONE_PE' | 'PAYTM'): void {
    this.selectedUpiApp = app;
  }

  /** Renders the QR from the live amount and booking reference, not a static image. */
  private refreshUpiQr(): void {
    if (!this.amount || this.amount <= 0) {
      this.qrCodeDataUrl = '';
      return;
    }
    const payload = this.upiUri;
    if (payload === this.qrPayload) return;
    this.qrPayload = payload;
    QRCode.toDataURL(payload, { width: 288, margin: 1, errorCorrectionLevel: 'M' })
      .then(url => {
        this.qrCodeDataUrl = url;
        this.qrError = '';
      })
      .catch(() => {
        this.qrCodeDataUrl = '';
        this.qrError = 'QR could not be rendered. Use the UPI ID shown below instead.';
      });
  }

  private fetchBookingDetails(ref: string): void {
    this.isLoadingBooking = true;
    this.bookingService.getBookingByReference(ref).subscribe({
      next: (b) => {
        this.booking = b;
        this.isLoadingBooking = false;
        if (b.id) this.bookingId = b.id;
        if (b.fareAmount && (!this.amount || this.amount === 0)) this.amount = b.fareAmount;
        this.refreshUpiQr();
      },
      error: () => {
        this.isLoadingBooking = false;
      }
    });
  }

  public selectBank(bankName: string): void {
    this.selectedBank = bankName;
  }

  public onPay(): void {
    if (this.selectedMethod === 'CARD' && this.cardForm.invalid) {
      this.cardForm.markAllAsTouched();
      this.toastService.warning('Card Details Required', 'Please enter valid payment card details.');
      return;
    }

    if (this.selectedMethod === 'UPI' && this.upiId && !this.upiId.includes('@')) {
      this.toastService.warning('Invalid UPI ID', 'A UPI ID must look like yourname@bank.');
      return;
    }

    this.isPaying = true;
    const user = this.authService.currentUserValue;

    this.paymentService.processPayment({
      bookingId: this.bookingId,
      userId: user?.userId || 1,
      amount: this.amount,
      currency: 'INR',
      paymentMethod: this.selectedMethod,
      cardNumber: this.selectedMethod === 'CARD' ? this.cardForm.value.cardNumber : undefined,
      cvv: this.selectedMethod === 'CARD' ? this.cardForm.value.cardCvv : undefined,
      expiryDate: this.selectedMethod === 'CARD' ? this.cardForm.value.cardExpiry : undefined
    }).subscribe({
      next: (res) => {
        this.isPaying = false;

        // Payment success is decided by the payment service and by it alone. The browser never
        // confirms the booking: the server records the payment, confirms the booking and
        // publishes the event. A non-success response must not show a ticket.
        if ((res.paymentStatus || '').toUpperCase() !== 'SUCCESS') {
          this.toastService.error('Payment Not Completed',
            `The payment service reported status ${res.paymentStatus || 'UNKNOWN'}. Your booking has not been issued.`);
          return;
        }

        // Emails are dispatched by booking-service and payment-service after the
        // authoritative state change. The browser must not send or claim them.
        this.toastService.success(
          'Payment & Booking Confirmed!',
          `Transaction: ${res.paymentReference || 'TXN-OK'} • Your e-ticket will be emailed to the address on the booking.`
        );

        if (this.allBookingReferences && this.allBookingReferences.includes(',')) {
          this.router.navigate(['/tickets/my-tickets']);
        } else {
          this.router.navigate(['/tickets/boarding-pass', this.bookingReference]);
        }
      },
      error: (err) => {
        this.isPaying = false;
        const msg = err.error?.message || 'Payment authorization failed. Please try again.';
        this.toastService.error('Payment Error', msg);
      }
    });
  }
}
