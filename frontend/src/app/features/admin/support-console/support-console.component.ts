import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { BookingService } from '../../../core/services/booking.service';
import { FlightService } from '../../../core/services/flight.service';
import { SupportTicketService } from '../../../core/services/support-ticket.service';
import { AuthService } from '../../../core/services/auth.service';
import { BookingResponse } from '../../../core/models/booking.models';
import { Flight } from '../../../core/models/flight.models';
import {
  SupportTicket,
  TICKET_CATEGORY_LABELS,
  TICKET_STATUS_LABELS,
  TicketDashboard,
  TicketListFilters,
  TicketStatus
} from '../../../core/models/support-ticket.models';
import { CurrencyFormatterPipe } from '../../../shared/pipes/currency-formatter.pipe';
import { StatusBadgeDirective } from '../../../shared/directives/status-badge.directive';
import { ToastService } from '../../../core/services/toast.service';
import { IconComponent } from '../../../shared/components/icon/icon.component';

@Component({
    selector: 'app-support-console',
    imports: [CommonModule, FormsModule, RouterModule, CurrencyFormatterPipe, StatusBadgeDirective, IconComponent],
    templateUrl: './support-console.component.html'
})
export class SupportConsoleComponent implements OnInit {
  private bookingService = inject(BookingService);
  private flightService = inject(FlightService);
  private supportTicketService = inject(SupportTicketService);
  private toastService = inject(ToastService);
  public authService = inject(AuthService);

  public activeTab: 'TICKETS' | 'BOOKINGS' = 'TICKETS';
  public statusLabels = TICKET_STATUS_LABELS;
  public categoryLabels = TICKET_CATEGORY_LABELS;
  public statusOptions: TicketStatus[] = ['OPEN', 'IN_PROGRESS', 'AWAITING_CUSTOMER', 'RESOLVED', 'CLOSED'];
  public categoryOptions = Object.keys(TICKET_CATEGORY_LABELS);
  public priorityOptions = ['LOW', 'NORMAL', 'HIGH', 'URGENT'];
  public pageSizeOptions = [10, 20, 50];
  public pageNumbers: number[] = [];

  // ------------------------------------------------------------ ticket console
  public dashboard: TicketDashboard | null = null;
  public tickets: SupportTicket[] = [];
  public ticketsTotal = 0;
  public ticketsTotalPages = 1;
  public isLoadingTickets = false;
  public ticketsError = '';
  public selectedTicket: SupportTicket | null = null;
  public isLoadingDetail = false;
  public agentReply = '';
  public isInternalNote = false;
  public isSendingReply = false;
  public isUpdatingStatus = false;
  public isAssigning = false;
  public pendingStatus: TicketStatus | null = null;

  public ticketFilters: TicketListFilters = {
    search: '',
    status: '*',
    priority: '*',
    category: '*',
    assignment: 'ALL',
    sort: 'NEWEST',
    page: 0,
    size: 10
  };

  // ------------------------------------------------------------ bookings ledger (unchanged feature)
  public searchTerm = '';
  public allBookings: BookingResponse[] = [];
  public filteredBookings: BookingResponse[] = [];
  public flights: Flight[] = [];
  public isLoading = false;

  public get confirmedCount(): number {
    return this.allBookings.filter(b => b.bookingStatus === 'CONFIRMED').length;
  }

  /** Ticket management is limited to the support and admin roles. */
  public get canManageTickets(): boolean {
    return this.authService.isAdmin || this.authService.isSupport;
  }

  ngOnInit(): void {
    if (this.canManageTickets) {
      this.loadTickets();
      this.loadDashboard();
    } else {
      this.activeTab = 'BOOKINGS';
      this.loadData();
    }
  }

  public switchTab(tab: 'TICKETS' | 'BOOKINGS'): void {
    this.activeTab = tab;
    if (tab === 'BOOKINGS' && this.allBookings.length === 0) {
      this.loadData();
    }
    if (tab === 'TICKETS' && this.tickets.length === 0) {
      this.loadTickets();
      this.loadDashboard();
    }
  }

  // ================================================================
  // TICKET DASHBOARD + LIST
  // ================================================================
  public loadDashboard(): void {
    this.supportTicketService.getDashboard().subscribe({
      next: (counts) => (this.dashboard = counts),
      error: () => {
        this.dashboard = null;
        this.toastService.error('Dashboard Unavailable', 'Unable to load support ticket counts.');
      }
    });
  }

  public loadTickets(): void {
    this.isLoadingTickets = true;
    this.ticketsError = '';
    this.supportTicketService.listTickets(this.ticketFilters).subscribe({
      next: (page) => {
        this.tickets = page.content || [];
        this.ticketsTotal = page.totalElements;
        this.ticketsTotalPages = Math.max(page.totalPages, 1);
        this.ticketFilters.page = page.page;
        this.pageNumbers = this.buildPageNumbers(page.page + 1, this.ticketsTotalPages);
        this.isLoadingTickets = false;
      },
      error: (err) => {
        this.isLoadingTickets = false;
        this.ticketsError = err?.error?.message || 'Unable to load support tickets.';
      }
    });
  }

  private buildPageNumbers(current: number, total: number): number[] {
    const pages: number[] = [];
    const maxVisible = 5;
    let start = Math.max(1, current - Math.floor(maxVisible / 2));
    const end = Math.min(total, start + maxVisible - 1);
    start = Math.max(1, Math.min(start, Math.max(1, end - maxVisible + 1)));
    for (let i = start; i <= end; i++) {
      pages.push(i);
    }
    return pages;
  }

  public applyTicketFilters(): void {
    this.ticketFilters.page = 0;
    this.loadTickets();
  }

  public resetTicketFilters(): void {
    this.ticketFilters = {
      search: '',
      status: '*',
      priority: '*',
      category: '*',
      assignment: 'ALL',
      sort: 'NEWEST',
      page: 0,
      size: this.ticketFilters.size || 10
    };
    this.loadTickets();
  }

  public setTicketPage(page: number): void {
    if (page < 1 || page > this.ticketsTotalPages) {
      return;
    }
    this.ticketFilters.page = page - 1;
    this.loadTickets();
  }

  public nextTicketPage(): void {
    this.setTicketPage((this.ticketFilters.page ?? 0) + 2);
  }

  public prevTicketPage(): void {
    this.setTicketPage(this.ticketFilters.page ?? 0);
  }

  public onTicketPageSizeChange(size: number | string): void {
    this.ticketFilters.size = Number(size);
    this.ticketFilters.page = 0;
    this.loadTickets();
  }

  public get showingFrom(): number {
    if (this.ticketsTotal === 0) {
      return 0;
    }
    return (this.ticketFilters.page ?? 0) * (this.ticketFilters.size ?? 10) + 1;
  }

  public get showingTo(): number {
    return Math.min(this.showingFrom + this.tickets.length - 1, this.ticketsTotal);
  }

  // ================================================================
  // TICKET DETAIL + ACTIONS
  // ================================================================
  public openTicket(ticket: SupportTicket): void {
    this.isLoadingDetail = true;
    this.agentReply = '';
    this.isInternalNote = false;
    this.pendingStatus = null;
    this.supportTicketService.getTicket(ticket.ticketReference).subscribe({
      next: (detail) => {
        this.selectedTicket = detail;
        this.isLoadingDetail = false;
      },
      error: (err) => {
        this.isLoadingDetail = false;
        this.toastService.error('Ticket Unavailable', err?.error?.message || 'Unable to open this ticket.');
      }
    });
  }

  public closeTicketDetail(): void {
    this.selectedTicket = null;
    this.agentReply = '';
    this.isInternalNote = false;
  }

  public sendReply(): void {
    if (!this.selectedTicket || !this.agentReply.trim()) {
      return;
    }
    const reference = this.selectedTicket.ticketReference;
    const internalNote = this.isInternalNote;
    this.isSendingReply = true;

    this.supportTicketService.reply(reference, this.agentReply.trim(), internalNote).subscribe({
      next: (updated) => {
        this.isSendingReply = false;
        this.agentReply = '';
        this.isInternalNote = false;
        this.selectedTicket = updated;
        this.toastService.success(internalNote ? 'Internal Note Saved' : 'Reply Sent',
          `${reference} was updated.`);
        this.refreshAfterMutation();
      },
      error: (err) => {
        this.isSendingReply = false;
        this.toastService.error('Action Failed', err?.error?.message || 'The reply could not be saved.');
      }
    });
  }

  public changeStatus(status: TicketStatus): void {
    if (!this.selectedTicket || this.isUpdatingStatus) {
      return;
    }
    const reference = this.selectedTicket.ticketReference;

    if (status === 'CLOSED' && !confirm(`Close ticket ${reference}? Customers can no longer reply until it is reopened.`)) {
      return;
    }

    this.isUpdatingStatus = true;
    this.pendingStatus = status;
    this.supportTicketService.updateStatus(reference, status).subscribe({
      next: (updated) => {
        this.isUpdatingStatus = false;
        this.pendingStatus = null;
        this.selectedTicket = updated;
        this.toastService.success('Status Updated', `${reference} is now ${this.statusLabels[updated.status]}.`);
        this.refreshAfterMutation();
      },
      error: (err) => {
        this.isUpdatingStatus = false;
        this.pendingStatus = null;
        this.toastService.error('Status Not Updated', err?.error?.message || 'That status change is not allowed.');
      }
    });
  }

  public assignToMe(): void {
    if (!this.selectedTicket || this.isAssigning) {
      return;
    }
    const reference = this.selectedTicket.ticketReference;
    this.isAssigning = true;

    this.supportTicketService.assignTicket(reference).subscribe({
      next: (updated) => {
        this.isAssigning = false;
        this.selectedTicket = updated;
        this.toastService.success('Ticket Assigned', `${reference} is assigned to you.`);
        this.refreshAfterMutation();
      },
      error: (err) => {
        this.isAssigning = false;
        this.toastService.error('Assignment Failed', err?.error?.message || 'Could not assign this ticket.');
      }
    });
  }

  public releaseTicket(): void {
    if (!this.selectedTicket || this.isAssigning) {
      return;
    }
    const reference = this.selectedTicket.ticketReference;
    this.isAssigning = true;

    this.supportTicketService.releaseTicket(reference).subscribe({
      next: (updated) => {
        this.isAssigning = false;
        this.selectedTicket = updated;
        this.toastService.info('Assignment Released', `${reference} is back in the unassigned queue.`);
        this.refreshAfterMutation();
      },
      error: (err) => {
        this.isAssigning = false;
        this.toastService.error('Action Failed', err?.error?.message || 'Could not release this ticket.');
      }
    });
  }

  /** Keeps the dashboard counts and the list in sync after a successful operation. */
  private refreshAfterMutation(): void {
    this.loadDashboard();
    this.loadTickets();
  }

  public statusBadgeClass(status: TicketStatus | string): string {
    switch (status) {
      case 'OPEN':
        return 'bg-blue-50 text-blue-700 border-blue-200';
      case 'IN_PROGRESS':
        return 'bg-indigo-50 text-indigo-700 border-indigo-200';
      case 'AWAITING_CUSTOMER':
        return 'bg-amber-50 text-amber-700 border-amber-200';
      case 'RESOLVED':
        return 'bg-emerald-50 text-emerald-700 border-emerald-200';
      default:
        return 'bg-slate-100 text-slate-600 border-slate-200';
    }
  }

  public priorityBadgeClass(priority: string): string {
    switch (priority) {
      case 'URGENT':
        return 'bg-red-50 text-red-700 border-red-200';
      case 'HIGH':
        return 'bg-orange-50 text-orange-700 border-orange-200';
      case 'LOW':
        return 'bg-slate-50 text-slate-600 border-slate-200';
      default:
        return 'bg-sky-50 text-sky-700 border-sky-200';
    }
  }

  public categoryLabel(category: string): string {
    return this.categoryLabels[category as keyof typeof TICKET_CATEGORY_LABELS] || category;
  }

  public statusLabel(status: TicketStatus | string): string {
    return this.statusLabels[status as TicketStatus] || status;
  }

  // ================================================================
  // PASSENGER BOOKINGS LEDGER (preserved)
  // ================================================================
  public loadData(): void {
    this.isLoading = true;

    // Load All Bookings
    this.bookingService.getAllBookings().subscribe({
      next: (b) => {
        this.allBookings = b || [];
        this.applyFilter();
        this.isLoading = false;
      },
      error: () => {
        this.isLoading = false;
        this.toastService.error('Error', 'Unable to fetch passenger bookings.');
      }
    });

    this.flightService.getAllFlights().subscribe({
      next: (f) => this.flights = f || [],
      error: () => {}
    });
  }

  public applyFilter(): void {
    const term = (this.searchTerm || '').trim().toLowerCase();
    if (!term) {
      this.filteredBookings = [...this.allBookings];
      return;
    }
    this.filteredBookings = this.allBookings.filter(b =>
      (b.bookingReference && b.bookingReference.toLowerCase().includes(term)) ||
      (b.passengerName && b.passengerName.toLowerCase().includes(term)) ||
      (b.passengerEmail && b.passengerEmail.toLowerCase().includes(term))
    );
  }
}
