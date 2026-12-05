import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { AdminService, AdminDashboardMetrics } from '../../../core/services/admin.service';
import { BookingService } from '../../../core/services/booking.service';
import { FlightService } from '../../../core/services/flight.service';
import { BookingResponse } from '../../../core/models/booking.models';
import { Flight } from '../../../core/models/flight.models';
import { UserResponse } from '../../../core/models/auth.models';
import { CurrencyFormatterPipe } from '../../../shared/pipes/currency-formatter.pipe';
import { StatusBadgeDirective } from '../../../shared/directives/status-badge.directive';
import { ToastService } from '../../../core/services/toast.service';
import { NotificationService } from '../../../core/services/notification.service';
import { IconComponent } from '../../../shared/components/icon/icon.component';

@Component({
    selector: 'app-admin-dashboard',
    imports: [CommonModule, FormsModule, RouterModule, CurrencyFormatterPipe, StatusBadgeDirective, IconComponent],
    templateUrl: './admin-dashboard.component.html',
    styleUrl: './admin-dashboard.component.css'
})
export class AdminDashboardComponent implements OnInit {
  private adminService = inject(AdminService);
  private bookingService = inject(BookingService);
  private flightService = inject(FlightService);
  private notificationService = inject(NotificationService);
  private toastService = inject(ToastService);

  public metrics: AdminDashboardMetrics | null = null;
  public bookings: BookingResponse[] = [];
  public pendingRefunds: BookingResponse[] = [];
  public flights: Flight[] = [];
  public users: UserResponse[] = [];
  public activeTab: 'bookings' | 'flights' | 'users' = 'bookings';

  // ==========================================
  // DASHBOARD NAVBAR PAGINATION STATE
  // ==========================================
  public currentPage = 1;
  public pageSize = 5;
  public pageSizeOptions = [5, 10, 20, 50];

  public get currentTotalItems(): number {
    if (this.activeTab === 'bookings') return this.bookings.length;
    if (this.activeTab === 'flights') return this.flights.length;
    if (this.activeTab === 'users') return this.users.length;
    return 0;
  }

  public get totalPages(): number {
    return Math.ceil(this.currentTotalItems / this.pageSize) || 1;
  }

  public get startItemIndex(): number {
    if (this.currentTotalItems === 0) return 0;
    return (this.currentPage - 1) * this.pageSize + 1;
  }

  public get endItemIndex(): number {
    return Math.min(this.currentPage * this.pageSize, this.currentTotalItems);
  }

  // ==========================================
  // SORTING (latest first by default, deterministic id tie-breaker)
  // ==========================================
  public bookingSort: 'LATEST' | 'EARLIEST' | 'DEPARTURE_SOONEST' | 'DEPARTURE_LATEST' | 'STATUS' = 'LATEST';
  public flightSort: 'LATEST' | 'EARLIEST' | 'DEPARTURE_SOONEST' | 'DEPARTURE_LATEST' | 'STATUS' = 'LATEST';

  private bookingCreated(b: BookingResponse): number {
    const t = new Date(b.createdAt || 0).getTime();
    return isNaN(t) ? 0 : t;
  }

  private bookingDeparture(b: BookingResponse): number {
    if (b.departureDateTime) {
      const t = new Date(b.departureDateTime).getTime();
      if (!isNaN(t)) return t;
    }
    if (b.departureDate) {
      const t = new Date(b.departureDate + 'T00:00:00').getTime();
      if (!isNaN(t)) return t;
    }
    return 0;
  }

  public get sortedBookings(): BookingResponse[] {
    const list = [...this.bookings];
    list.sort((a, b) => {
      let primary = 0;
      switch (this.bookingSort) {
        case 'EARLIEST': primary = this.bookingCreated(a) - this.bookingCreated(b); break;
        case 'DEPARTURE_SOONEST': primary = this.bookingDeparture(a) - this.bookingDeparture(b); break;
        case 'DEPARTURE_LATEST': primary = this.bookingDeparture(b) - this.bookingDeparture(a); break;
        case 'STATUS': primary = (a.bookingStatus || '').localeCompare(b.bookingStatus || ''); break;
        default: primary = this.bookingCreated(b) - this.bookingCreated(a); break;
      }
      return primary !== 0 ? primary : (Number(b.id) || 0) - (Number(a.id) || 0);
    });
    return list;
  }

  private flightCreated(f: Flight): number {
    const t = new Date((f as any).createdAt || 0).getTime();
    return isNaN(t) ? 0 : t;
  }

  private flightDeparture(f: Flight): number {
    if (!f.departureDate) return 0;
    const t = new Date(f.departureDate + 'T' + (f.departureTime || '00:00:00')).getTime();
    return isNaN(t) ? 0 : t;
  }

  public get sortedFlights(): Flight[] {
    const list = [...this.flights];
    list.sort((a, b) => {
      let primary = 0;
      switch (this.flightSort) {
        case 'EARLIEST': primary = this.flightCreated(a) - this.flightCreated(b); break;
        case 'DEPARTURE_SOONEST': primary = this.flightDeparture(a) - this.flightDeparture(b); break;
        case 'DEPARTURE_LATEST': primary = this.flightDeparture(b) - this.flightDeparture(a); break;
        case 'STATUS': primary = (a.status || '').localeCompare(b.status || ''); break;
        default: primary = this.flightCreated(b) - this.flightCreated(a); break;
      }
      return primary !== 0 ? primary : (Number(b.id) || 0) - (Number(a.id) || 0);
    });
    return list;
  }

  public onBookingSortChange(): void {
    this.currentPage = 1;
  }

  public onFlightSortChange(): void {
    this.currentPage = 1;
  }

  public isPassEligible(b: BookingResponse): boolean {
    return (b.bookingStatus || '').toUpperCase() === 'CONFIRMED'
      && (b.paymentStatus || '').toUpperCase() === 'SUCCESS'
      && (b.cancellationStatus || 'NONE').toUpperCase() !== 'CANCELLED';
  }

  public get paginatedBookings(): BookingResponse[] {
    const start = (this.currentPage - 1) * this.pageSize;
    return this.sortedBookings.slice(start, start + this.pageSize);
  }

  public get paginatedFlights(): Flight[] {
    const start = (this.currentPage - 1) * this.pageSize;
    return this.sortedFlights.slice(start, start + this.pageSize);
  }

  public get paginatedUsers(): UserResponse[] {
    const start = (this.currentPage - 1) * this.pageSize;
    return this.users.slice(start, start + this.pageSize);
  }

  public get pageNumbers(): number[] {
    const total = this.totalPages;
    const current = this.currentPage;
    const pages: number[] = [];
    const maxVisible = 5;

    let start = Math.max(1, current - Math.floor(maxVisible / 2));
    let end = Math.min(total, start + maxVisible - 1);

    if (end - start + 1 < maxVisible) {
      start = Math.max(1, end - maxVisible + 1);
    }

    for (let i = start; i <= end; i++) {
      pages.push(i);
    }
    return pages;
  }

  public switchTab(tab: 'bookings' | 'flights' | 'users'): void {
    this.activeTab = tab;
    this.currentPage = 1;
  }

  public setPage(page: number): void {
    if (page >= 1 && page <= this.totalPages) {
      this.currentPage = page;
    }
  }

  public nextPage(): void {
    if (this.currentPage < this.totalPages) {
      this.currentPage++;
    }
  }

  public prevPage(): void {
    if (this.currentPage > 1) {
      this.currentPage--;
    }
  }

  public onPageSizeChange(newSize: number): void {
    this.pageSize = Number(newSize);
    this.currentPage = 1;
  }

  // Refund Review Modal State
  public selectedRefund: BookingResponse | null = null;
  public adminRemarks = '';
  public isProcessingRefund = false;

  public get totalUsersCount(): number {
    if (this.users && this.users.length > 0) {
      return this.users.length;
    }
    return this.metrics?.totalCustomers || 0;
  }

  private syncMetricsFromUsers(): void {
    const userCount = this.users.length;
    if (this.metrics && userCount > 0) {
      this.metrics.totalCustomers = userCount;
      this.metrics.activeUsers = userCount;
    }
  }

  ngOnInit(): void {
    this.loadData();
  }

  public loadData(): void {
    this.adminService.getDashboardMetrics().subscribe({
      next: (m) => {
        this.metrics = m;
        if (this.users.length > 0) {
          this.syncMetricsFromUsers();
        }
        if (this.pendingRefunds.length > 0 && this.metrics) {
          this.metrics.cancellationRequests = Math.max(this.metrics.cancellationRequests, this.pendingRefunds.length);
        }
        if (this.bookings.length > 0) {
          this.syncMetricsFromBookings();
        }
      },
      error: () => this.toastService.error('Metrics Error', 'Unable to fetch admin summary metrics.')
    });

    this.adminService.getAllBookings().subscribe({
      next: (b) => {
        this.bookings = b || [];
        if (this.metrics && this.bookings.length > 0) {
          this.syncMetricsFromBookings();
        }
      },
      error: () => this.toastService.error('Bookings Error', 'Unable to fetch passenger bookings.')
    });

    // Fetch Pending Refund Approvals for Admin
    this.bookingService.getPendingAdminRefunds().subscribe({
      next: (r) => {
        this.pendingRefunds = r || [];
        if (this.metrics && this.pendingRefunds.length > this.metrics.cancellationRequests) {
          this.metrics.cancellationRequests = this.pendingRefunds.length;
        }
      },
      error: () => {}
    });

    this.adminService.getAllFlights().subscribe({
      next: (f) => this.flights = f || [],
      error: () => {}
    });

    this.adminService.getAllUsers().subscribe({
      next: (u) => {
        this.users = u || [];
        this.syncMetricsFromUsers();
      },
      error: () => {}
    });
  }

  private syncMetricsFromBookings(): void {
    if (!this.metrics) return;
    const pendingCancels = this.bookings.filter(b => 
      b.cancellationStatus === 'CANCELLATION_REQUESTED' || 
      b.cancellationStatus === 'SUPPORT_APPROVED' || 
      b.cancellationStatus === 'REFUND_PENDING_ADMIN_APPROVAL' || 
      b.bookingStatus === 'CANCELLATION_REQUESTED' ||
      b.paymentStatus === 'REFUND_PENDING_ADMIN_APPROVAL'
    ).length;
    this.metrics.cancellationRequests = Math.max(this.metrics.cancellationRequests, pendingCancels, this.pendingRefunds.length);
  }

  public refreshMetrics(): void {
    this.loadData();
    this.toastService.success('Dashboard Refreshed', 'Latest metrics, bookings and refund requests loaded.');
  }

  public openRefundModal(b: BookingResponse): void {
    this.selectedRefund = b;
    this.adminRemarks = '';
  }

  public closeRefundModal(): void {
    this.selectedRefund = null;
    this.adminRemarks = '';
  }

  public submitAdminRefundReview(decision: 'APPROVE' | 'REJECT'): void {
    if (!this.selectedRefund) return;

    if (decision === 'REJECT' && !this.adminRemarks.trim()) {
      this.toastService.warning('Remarks Required', 'Please provide a reason for rejecting the refund request.');
      return;
    }

    this.isProcessingRefund = true;
    const ref = this.selectedRefund.bookingReference || String(this.selectedRefund.id);

    this.bookingService.reviewRefundByAdmin(ref, decision, this.adminRemarks).subscribe({
      next: (res) => {
        this.isProcessingRefund = false;
        if (decision === 'APPROVE') {
          const refundAmount = res.calculatedRefundAmount ?? res.eligibleRefundAmount ?? 0;

          // booking-service publishes the cancellation/refund event after the approval is
          // saved; payment-service publishes the refund event after the refund is recorded.
          this.toastService.success('Refund Authorized & Seats Released', `Refund of ₹${refundAmount} processed for PNR ${ref}. The passenger will be notified at the email on the booking.`);
        } else {
          // booking-service publishes the refund-denied event after the decision is saved.
          this.toastService.info('Refund Rejected', `Refund for PNR ${ref} rejected. The passenger will be notified at the email on the booking.`);
        }
        this.closeRefundModal();
        this.loadData();
      },
      error: (err) => {
        this.isProcessingRefund = false;
        this.toastService.error('Refund Processing Error', err?.error?.message || 'Failed to process refund authorization.');
      }
    });
  }

  public onDeleteFlight(flightId: number): void {
    if (!confirm('Are you sure you want to delete this flight?')) return;

    this.flightService.deleteFlight(flightId).subscribe({
      next: () => {
        this.toastService.success('Flight Deleted', 'Flight has been removed successfully.');
        this.loadData();
      },
      error: (err) => {
        this.toastService.error('Delete Failed', err?.error?.message || 'Failed to delete flight.');
      }
    });
  }

  // ==========================================
  // INDIVIDUAL KPI DETAILED REPORT STATE & ACTIONS
  // ==========================================
  public isKpiReportModalOpen = false;
  public selectedKpiReport: {
    kpiKey: string;
    title: string;
    icon: string;
    description: string;
    badgeClass: string;
    totalCount: number;
    totalAmount?: number;
    columns: string[];
    rows: Array<{
      col1: string;
      col2: string;
      col3: string;
      col4: string;
      col5: string;
      col6?: string;
      status?: string;
      statusType?: 'confirmed' | 'pending' | 'cancelled' | 'info';
    }>;
    generatedAt: string;
  } | null = null;

  public openKpiReport(kpiKey: string): void {
    const timestamp = new Date().toLocaleString('en-IN', {
      day: '2-digit',
      month: 'short',
      year: 'numeric',
      hour: '2-digit',
      minute: '2-digit'
    });

    switch (kpiKey) {
      case 'totalFlights': {
        const rows = this.flights.map(f => ({
          col1: f.flightNumber,
          col2: f.airline,
          col3: `${f.origin || f.source} to ${f.destination}`,
          col4: f.departureTime || '-',
          col5: `${f.availableSeats} / ${f.totalSeats}`,
          col6: this.formatBaseFare(f),
          status: f.status,
          statusType: this.getStatusType(f.status)
        }));
        this.selectedKpiReport = {
          kpiKey,
          title: 'Total Flights Catalog Report',
          icon: 'plane',
          description: 'Comprehensive route inventory and fleet capacity catalog',
          badgeClass: 'badge-info',
          totalCount: this.flights.length,
          columns: ['Flight No', 'Airline', 'Route', 'Departure', 'Seats', 'Base Fare', 'Status'],
          rows,
          generatedAt: timestamp
        };
        break;
      }

      case 'activeFlights': {
        const activeStatuses = ['ACTIVE', 'ON_TIME', 'BOARDING', 'IN_AIR', 'DEPARTED', 'DELAYED', 'IN_FLIGHT', 'LANDED'];
        const activeList = this.flights.filter(f => {
          const s = (f.status || '').toUpperCase();
          return activeStatuses.includes(s) || (s !== 'CANCELLED' && s !== 'SCHEDULED' && s !== 'COMPLETED');
        });
        const rows = activeList.map(f => ({
          col1: f.flightNumber,
          col2: f.airline,
          col3: `${f.origin || f.source} to ${f.destination}`,
          col4: f.departureTime || '-',
          col5: `${f.availableSeats} / ${f.totalSeats}`,
          col6: this.formatBaseFare(f),
          status: f.status,
          statusType: 'confirmed' as const
        }));
        this.selectedKpiReport = {
          kpiKey,
          title: 'Active & Operational Flights Report',
          icon: 'circle-check',
          description: 'Flights currently operational, in-air, boarding, departed, or operating on schedule',
          badgeClass: 'badge-success',
          totalCount: activeList.length,
          columns: ['Flight No', 'Airline', 'Route', 'Departure', 'Seats', 'Base Fare', 'Current Status'],
          rows,
          generatedAt: timestamp
        };
        break;
      }

      case 'scheduledFlights': {
        const scheduledList = this.flights.filter(f => (f.status || '').toUpperCase() === 'SCHEDULED');
        const rows = scheduledList.map(f => ({
          col1: f.flightNumber,
          col2: f.airline,
          col3: `${f.origin || f.source} to ${f.destination}`,
          col4: f.departureTime || '-',
          col5: `${f.availableSeats} / ${f.totalSeats}`,
          col6: this.formatBaseFare(f),
          status: f.status,
          statusType: 'pending' as const
        }));
        this.selectedKpiReport = {
          kpiKey,
          title: 'Scheduled Flights Report',
          icon: 'clock',
          description: 'Upcoming scheduled flight departures awaiting gate assignment and boarding',
          badgeClass: 'badge-warning',
          totalCount: scheduledList.length,
          columns: ['Flight No', 'Airline', 'Route', 'Departure', 'Seats', 'Base Fare', 'Flight Status'],
          rows,
          generatedAt: timestamp
        };
        break;
      }

      case 'cancelledFlights': {
        // Newest cancellation first; undated legacy records fall to the bottom deterministically.
        const cancelledList = this.flights
          .filter(f => (f.status || '').toUpperCase() === 'CANCELLED')
          .sort((a, b) => {
            const at = new Date(a.cancelledAt || a.updatedAt || 0).getTime() || 0;
            const bt = new Date(b.cancelledAt || b.updatedAt || 0).getTime() || 0;
            return bt !== at ? bt - at : (Number(b.id) || 0) - (Number(a.id) || 0);
          });
        const rows = cancelledList.map(f => ({
          col1: f.flightNumber,
          col2: f.airline,
          col3: `${f.origin || f.source} to ${f.destination}`,
          col4: `${f.departureDate || '-'} ${f.departureTime || ''}`.trim(),
          col5: f.cancellationReason || 'Reason not recorded',
          col6: f.cancelledAt
            ? new Date(f.cancelledAt).toLocaleString('en-IN', { day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' })
            : (f.updatedAt ? new Date(f.updatedAt).toLocaleString('en-IN', { day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' }) : '-'),
          status: f.status,
          statusType: 'cancelled' as const
        }));
        this.selectedKpiReport = {
          kpiKey,
          title: 'Cancelled Flights Operations Report',
          icon: 'circle-alert',
          description: 'Flight services cancelled, grounded, or withdrawn from the active schedule — newest cancellation first',
          badgeClass: 'badge-danger',
          totalCount: cancelledList.length,
          columns: ['Flight No', 'Airline', 'Route', 'Departure', 'Cancellation Reason', 'Cancelled At', 'Status'],
          rows,
          generatedAt: timestamp
        };
        break;
      }

      case 'totalCustomers': {
        const usersToShow = this.users;
        const rows = usersToShow.map(u => ({
          col1: `#${u.id}`,
          col2: u.fullName,
          col3: u.email,
          col4: u.phone || '-',
          col5: u.role,
          col6: u.active !== false ? 'Active' : 'Inactive',
          status: u.active !== false ? 'Active' : 'Inactive',
          statusType: (u.active !== false ? 'confirmed' : 'cancelled') as 'confirmed' | 'cancelled'
        }));
        this.selectedKpiReport = {
          kpiKey,
          title: 'Total Customers & Users Report',
          icon: 'users',
          description: 'Verified passenger profiles and active user accounts registered in SkyWings',
          badgeClass: 'badge-info',
          totalCount: usersToShow.length,
          columns: ['User ID', 'Full Name', 'Email Address', 'Phone Number', 'Account Role', 'Profile Status'],
          rows,
          generatedAt: timestamp
        };
        break;
      }

      case 'totalBookings': {
        const rows = this.bookings.map(b => ({
          col1: b.bookingReference,
          col2: b.passengerName || 'Passenger',
          col3: b.flightNumber || `Flight #${b.flightId}`,
          col4: b.seatNumber || (b.passengers?.length ? `${b.passengers.length} Seat(s)` : '-'),
          col5: `₹${(b.fareAmount || 0).toLocaleString('en-IN')}`,
          col6: b.paymentStatus || 'PENDING',
          status: b.bookingStatus,
          statusType: this.getStatusType(b.bookingStatus)
        }));
        this.selectedKpiReport = {
          kpiKey,
          title: 'Total Passenger Bookings Report',
          icon: 'ticket',
          description: 'Complete reservations master register with passenger, seat, and payment details',
          badgeClass: 'badge-info',
          totalCount: this.bookings.length,
          columns: ['Booking Ref (PNR)', 'Passenger Name', 'Flight', 'Seat / Seats', 'Fare Amount', 'Payment', 'Booking Status'],
          rows,
          generatedAt: timestamp
        };
        break;
      }

      case 'totalRevenue': {
        const revList = this.bookings.filter(b => 
          b.bookingStatus === 'CONFIRMED' || 
          b.paymentStatus === 'SUCCESS' || 
          b.paymentStatus === 'PAID'
        );
        const totalRev = revList.reduce((acc, curr) => acc + (curr.fareAmount || 0), 0);
        const rows = revList.map(b => ({
          col1: b.bookingReference,
          col2: b.passengerName || 'Passenger',
          col3: b.flightNumber || `Flight #${b.flightId}`,
          col4: b.seatNumber || (b.passengers?.length ? `${b.passengers.length} Seat(s)` : '-'),
          col5: `₹${(b.fareAmount || 0).toLocaleString('en-IN')}`,
          col6: b.bookingStatus,
          status: b.paymentStatus || 'PAID',
          statusType: 'confirmed' as const
        }));
        this.selectedKpiReport = {
          kpiKey,
          title: 'Total Commercial Revenue Report',
          icon: 'banknote',
          description: 'Audited gross revenue collections from confirmed and paid flight ticket reservations',
          badgeClass: 'badge-success',
          totalCount: revList.length,
          totalAmount: totalRev,
          columns: ['Booking Ref (PNR)', 'Passenger Name', 'Flight', 'Seat / Seats', 'Audited Amount', 'Booking Status', 'Payment Status'],
          rows,
          generatedAt: timestamp
        };
        break;
      }

      case 'pendingPayments': {
        const pendList = this.bookings.filter(b => 
          b.paymentStatus === 'PENDING' || 
          (b.bookingStatus === 'PENDING' && b.paymentStatus !== 'SUCCESS' && b.paymentStatus !== 'PAID')
        );
        const totalPending = pendList.reduce((acc, curr) => acc + (curr.fareAmount || 0), 0);
        const rows = pendList.map(b => ({
          col1: b.bookingReference,
          col2: b.passengerName || 'Passenger',
          col3: b.flightNumber || `Flight #${b.flightId}`,
          col4: b.seatNumber || (b.passengers?.length ? `${b.passengers.length} Seat(s)` : '-'),
          col5: `₹${(b.fareAmount || 0).toLocaleString('en-IN')}`,
          col6: b.bookingStatus || 'PENDING',
          status: 'PENDING',
          statusType: 'pending' as const
        }));
        this.selectedKpiReport = {
          kpiKey,
          title: 'Pending Payments & Checkout Queue Report',
          icon: 'credit-card',
          description: 'Flight reservations currently in checkout stage awaiting transaction settlement',
          badgeClass: 'badge-warning',
          totalCount: pendList.length,
          totalAmount: totalPending,
          columns: ['Booking Ref (PNR)', 'Passenger Name', 'Flight', 'Seat / Seats', 'Pending Amount', 'Booking Status', 'Payment Status'],
          rows,
          generatedAt: timestamp
        };
        break;
      }
    }

    this.isKpiReportModalOpen = true;
  }

  public closeKpiReportModal(): void {
    this.isKpiReportModalOpen = false;
    this.selectedKpiReport = null;
  }

  /**
   * Base price for reports/CSV exports. A flight whose fare is missing from
   * fare-service is reported as unavailable rather than as a valid ₹0 fare.
   */
  private formatBaseFare(flight: Flight): string {
    if (flight.basePrice === null || flight.basePrice === undefined || isNaN(Number(flight.basePrice))) {
      return 'Fare unavailable';
    }
    return `₹${Number(flight.basePrice).toLocaleString('en-IN')}`;
  }

  public getStatusType(status: string): 'confirmed' | 'pending' | 'cancelled' | 'info' {
    const s = (status || '').toUpperCase();
    if (['CONFIRMED', 'SUCCESS', 'PAID', 'ON_TIME', 'ACTIVE', 'LANDED'].includes(s)) return 'confirmed';
    if (['PENDING', 'SCHEDULED', 'BOARDING', 'IN_FLIGHT'].includes(s)) return 'pending';
    if (['CANCELLED', 'FAILED', 'DELAYED'].includes(s)) return 'cancelled';
    return 'info';
  }

  public downloadSelectedKpiCsv(): void {
    if (!this.selectedKpiReport) return;
    const r = this.selectedKpiReport;

    const lines: string[] = [
      `SkyWings Aviation - ${r.title}`,
      `Scope:,"${r.description}"`,
      `Generated At:,"${r.generatedAt}"`,
      `Total Records:,"${r.totalCount}"`,
      r.totalAmount != null ? `Total Value:,"INR ${r.totalAmount.toLocaleString('en-IN')}"` : '',
      '',
      r.columns.map(c => `"${c}"`).join(',')
    ].filter(line => line !== '');

    r.rows.forEach(row => {
      const rowCells = [
        row.col1,
        row.col2,
        row.col3,
        row.col4,
        row.col5,
        row.col6 || '',
        row.status || ''
      ].slice(0, r.columns.length);

      lines.push(rowCells.map(val => `"${(val || '').replace(/"/g, '""')}"`).join(','));
    });

    const csvContent = lines.join('\n');
    const blob = new Blob([csvContent], { type: 'text/csv;charset=utf-8;' });
    const url = window.URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `SkyWings_${r.kpiKey}_Report_${Date.now()}.csv`;
    a.click();
    window.URL.revokeObjectURL(url);
    this.toastService.success('CSV Downloaded', `${r.title} CSV file downloaded successfully.`);
  }

  public downloadSelectedKpiPdf(): void {
    if (!this.selectedKpiReport) return;
    const r = this.selectedKpiReport;

    const printWin = window.open('', '_blank');
    if (!printWin) {
      window.print();
      return;
    }

    const tableHeaders = r.columns.map(c => `<th>${c}</th>`).join('');
    const tableRows = r.rows.map(row => {
      const cells = [
        row.col1,
        row.col2,
        row.col3,
        row.col4,
        row.col5,
        row.col6,
        row.status
      ].filter(x => x !== undefined).slice(0, r.columns.length);

      return `<tr>${cells.map(c => `<td>${c || '-'}</td>`).join('')}</tr>`;
    }).join('');

    const totalAmtBlock = r.totalAmount != null ? `
      <div style="background: #ecfdf5; border: 1px solid #a7f3d0; padding: 12px 18px; border-radius: 8px; margin-bottom: 18px; display: inline-block;">
        <span style="font-size: 12px; color: #047857; font-weight: bold; text-transform: uppercase;">Total Audited Amount:</span>
        <span style="font-size: 18px; color: #065f46; font-weight: 900; margin-left: 8px;">₹${r.totalAmount.toLocaleString('en-IN')}</span>
      </div>
    ` : '';

    printWin.document.write(`
      <!DOCTYPE html>
      <html>
      <head>
        <title>${r.title} - SkyWings Official Report</title>
        <style>
          @page { size: A4 landscape; margin: 15mm; }
          body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; color: #0f172a; margin: 0; padding: 20px; font-size: 11px; }
          .header { display: flex; justify-content: space-between; align-items: flex-start; border-bottom: 2px solid #1e3c72; padding-bottom: 12px; margin-bottom: 16px; }
          .brand { font-size: 20px; font-weight: 900; color: #1e3c72; }
          .subbrand { font-size: 11px; color: #64748b; margin-top: 2px; }
          .report-tag { text-align: right; }
          .badge { background: #1e3c72; color: #ffffff; padding: 4px 10px; border-radius: 12px; font-weight: bold; font-size: 10px; text-transform: uppercase; }
          .meta-grid { display: flex; gap: 20px; background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 8px; padding: 10px 16px; margin-bottom: 16px; }
          .meta-item { display: flex; flex-direction: column; }
          .meta-lbl { font-size: 9px; color: #64748b; text-transform: uppercase; font-weight: bold; }
          .meta-val { font-size: 12px; color: #0f172a; font-weight: bold; }
          table { width: 100%; border-collapse: collapse; margin-top: 10px; }
          th { background: #1e3c72; color: #ffffff; padding: 8px 10px; text-align: left; font-size: 10px; text-transform: uppercase; border: 1px solid #1e3c72; }
          td { padding: 7px 10px; border-bottom: 1px solid #e2e8f0; font-size: 10px; border-right: 1px solid #f1f5f9; }
          tr:nth-child(even) { background-color: #f8fafc; }
          .footer { margin-top: 24px; padding-top: 12px; border-top: 1px solid #cbd5e1; display: flex; justify-content: space-between; font-size: 10px; color: #64748b; }
        </style>
      </head>
      <body>
        <div class="header">
          <div>
            <div class="brand"><svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#1e3c72" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" style="vertical-align:-4px;margin-right:7px"><path d="M17.8 19.2 16 11l3.5-3.5C21 6 21.5 4 21 3c-1-.5-3 0-4.5 1.5L13 8 4.8 6.2c-.5-.1-.9.1-1.1.5l-.3.5c-.2.5-.1 1 .3 1.3L9 12l-2 3H4l-1 1 3 2 2 3 1-1v-3l3-2 3.5 5.3c.3.4.8.5 1.3.3l.5-.2c.4-.3.6-.7.5-1.2z"/></svg>SKYWINGS AIRLINES</div>
            <div class="subbrand">Central Operations Command & Commercial Analytics Bureau</div>
          </div>
          <div class="report-tag">
            <span class="badge">OFFICIAL OPERATIONS REPORT</span>
            <div style="font-size: 11px; color: #475569; margin-top: 6px; font-weight: bold;">${r.title}</div>
          </div>
        </div>

        <div class="meta-grid">
          <div class="meta-item"><span class="meta-lbl">Report Scope</span><span class="meta-val">${r.description}</span></div>
          <div class="meta-item"><span class="meta-lbl">Generated At</span><span class="meta-val">${r.generatedAt}</span></div>
          <div class="meta-item"><span class="meta-lbl">Total Records</span><span class="meta-val">${r.totalCount} Entries</span></div>
          <div class="meta-item"><span class="meta-lbl">Classification</span><span class="meta-val">CONFIDENTIAL</span></div>
        </div>

        ${totalAmtBlock}

        <table>
          <thead><tr>${tableHeaders}</tr></thead>
          <tbody>${tableRows}</tbody>
        </table>

        <div class="footer">
          <div>Certified By: Operations Administrator • SkyWings Aviation Authority</div>
          <div>Generated directly from verified central database cluster</div>
        </div>
      </body>
      </html>
    `);

    printWin.document.close();
    printWin.focus();
    setTimeout(() => {
      printWin.print();
    }, 400);
  }

  public printSelectedKpiReport(): void {
    this.downloadSelectedKpiPdf();
  }

  // ==========================================
  // ALL-OPERATIONS SUMMARY REPORT ACTIONS
  // ==========================================
  public isReportModalOpen = false;
  public reportGeneratedAt = '';
  public isExportingPdf = false;

  public openReportModal(): void {
    this.reportGeneratedAt = new Date().toLocaleString('en-IN', {
      day: '2-digit',
      month: 'short',
      year: 'numeric',
      hour: '2-digit',
      minute: '2-digit'
    });
    this.isReportModalOpen = true;
  }

  public closeReportModal(): void {
    this.isReportModalOpen = false;
  }

  public printReport(): void {
    window.print();
  }

  public exportReportCsv(): void {
    const p = this.getReportPayload();
    const csvRows = [
      'SkyWings Aviation - Executive Operations & Analytics Report',
      `Generated At:,"${this.reportGeneratedAt}"`,
      `Authority:,"Operations Administrator"`,
      '',
      'Metric Code,Key Performance Indicator (KPI),Value,Unit / Status',
      `FL-01,Total Flights,${p.totalFlights},Routes`,
      `FL-02,Active Flights,${p.activeFlights},Operational`,
      `FL-03,Scheduled Flights,${p.scheduledFlights},Upcoming`,
      `FL-04,Cancelled Flights,${p.cancelledFlights},Grounded`,
      `US-01,Total Customers,${p.totalCustomers},Registered Accounts`,
      `BK-01,Total Bookings,${p.totalBookings},Reservations`,
      `RV-01,Total Revenue,${p.totalRevenue},INR`,
      `PY-01,Pending Payments,${p.pendingPayments},Pending Checkout`
    ];

    const blob = new Blob([csvRows.join('\n')], { type: 'text/csv;charset=utf-8;' });
    const url = window.URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `SkyWings_Operations_Report_${Date.now()}.csv`;
    a.click();
    window.URL.revokeObjectURL(url);
    this.toastService.success('CSV Exported', 'Operations report CSV downloaded successfully.');
  }

  public exportReportPdf(): void {
    this.isExportingPdf = true;
    const payload = this.getReportPayload();

    this.notificationService.downloadOperationsReportPdf(payload).subscribe({
      next: (blob) => {
        this.isExportingPdf = false;
        const url = window.URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = `SkyWings_Operations_Report_${Date.now()}.pdf`;
        a.click();
        window.URL.revokeObjectURL(url);
        this.toastService.success('PDF Downloaded', 'Official Executive Operations Report PDF downloaded.');
      },
      error: () => {
        this.isExportingPdf = false;
        window.print();
      }
    });
  }

  public getReportPayload(): any {
    return {
      totalFlights: this.metrics?.totalFlights ?? this.flights.length,
      activeFlights: this.metrics?.activeFlights ?? 0,
      scheduledFlights: this.metrics?.scheduledFlights ?? 0,
      cancelledFlights: this.metrics?.cancelledFlights ?? 0,
      totalCustomers: this.totalUsersCount,
      totalBookings: this.metrics?.totalBookings ?? this.bookings.length,
      totalRevenue: (this.metrics?.totalRevenue ?? 0).toFixed(2),
      pendingPayments: this.metrics?.pendingPayments ?? 0,
      adminUser: 'Operations Administrator'
    };
  }
}
