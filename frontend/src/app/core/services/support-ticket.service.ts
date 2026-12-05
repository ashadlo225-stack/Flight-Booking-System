import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  CreateTicketRequest,
  SupportTicket,
  TicketDashboard,
  TicketListFilters,
  TicketPage,
  TicketStatus
} from '../models/support-ticket.models';

/**
 * Support ticket API used by both the customer help desk page and the support
 * console. Every call goes through the gateway, which validates the JWT; the
 * backend derives ticket ownership from that token, never from the request body.
 */
@Injectable({
  providedIn: 'root'
})
export class SupportTicketService {
  private http = inject(HttpClient);
  private apiUrl = 'http://localhost:8080/api/notifications/support/tickets';

  // ------------------------------------------------------------ customer

  createTicket(request: CreateTicketRequest): Observable<SupportTicket> {
    return this.http.post<SupportTicket>(this.apiUrl, request);
  }

  getMyTickets(): Observable<SupportTicket[]> {
    return this.http.get<SupportTicket[]>(`${this.apiUrl}/my`);
  }

  getTicket(ticketReference: string): Observable<SupportTicket> {
    return this.http.get<SupportTicket>(`${this.apiUrl}/${ticketReference}`);
  }

  reply(ticketReference: string, message: string, internalNote = false): Observable<SupportTicket> {
    return this.http.post<SupportTicket>(`${this.apiUrl}/${ticketReference}/messages`, { message, internalNote });
  }

  reopenTicket(ticketReference: string): Observable<SupportTicket> {
    return this.http.post<SupportTicket>(`${this.apiUrl}/${ticketReference}/reopen`, {});
  }

  // ------------------------------------------------------------ support console

  getDashboard(): Observable<TicketDashboard> {
    return this.http.get<TicketDashboard>(`${this.apiUrl}/dashboard`);
  }

  listTickets(filters: TicketListFilters = {}): Observable<TicketPage> {
    let params = new HttpParams()
      .set('search', filters.search ?? '')
      .set('status', filters.status ?? '*')
      .set('priority', filters.priority ?? '*')
      .set('category', filters.category ?? '*')
      .set('assignment', filters.assignment ?? 'ALL')
      .set('sort', filters.sort ?? 'NEWEST')
      .set('page', String(filters.page ?? 0))
      .set('size', String(filters.size ?? 10));
    return this.http.get<TicketPage>(this.apiUrl, { params });
  }

  updateStatus(ticketReference: string, status: TicketStatus, note?: string): Observable<SupportTicket> {
    return this.http.patch<SupportTicket>(`${this.apiUrl}/${ticketReference}/status`, { status, note });
  }

  assignTicket(ticketReference: string, agentId?: number, agentName?: string): Observable<SupportTicket> {
    return this.http.post<SupportTicket>(`${this.apiUrl}/${ticketReference}/assign`, { agentId, agentName });
  }

  releaseTicket(ticketReference: string): Observable<SupportTicket> {
    return this.http.post<SupportTicket>(`${this.apiUrl}/${ticketReference}/assign`, { unassign: true });
  }
}
