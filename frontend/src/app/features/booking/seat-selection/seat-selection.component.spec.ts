import { Component } from '@angular/core';
import { TestBed, fakeAsync, tick } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { Router, provideRouter } from '@angular/router';
import { of } from 'rxjs';

import { SeatSelectionComponent, SeatHoldTrack, TripLegSelectionConfig } from './seat-selection.component';
import { SeatService } from '../../../core/services/seat.service';
import { FlightService } from '../../../core/services/flight.service';
import { AuthService } from '../../../core/services/auth.service';
import { ToastService } from '../../../core/services/toast.service';
import { Seat } from '../../../core/models/seat.models';

@Component({ standalone: true, template: '' })
class DashboardStubComponent {}

describe('SeatSelectionComponent', () => {
  let seatServiceSpy: jasmine.SpyObj<SeatService>;
  let flightServiceSpy: jasmine.SpyObj<FlightService>;

  const USER_ID = 501;

  const seatFixture = (overrides: Partial<Seat> = {}): Seat => ({
    id: 7,
    flightId: 1,
    seatNumber: '1A',
    seatClass: 'ECONOMY',
    status: 'AVAILABLE',
    rowNumber: 1,
    columnLetter: 'A',
    ...overrides
  });

  const heldResponse = (remaining: number): Seat => seatFixture({
    status: 'HELD',
    heldBy: USER_ID,
    heldAt: '2026-05-04T09:30:00',
    expiresAt: '2026-05-04T09:32:00',
    holdSecondsRemaining: remaining,
    serverTime: '2026-05-04T09:30:00',
    holdActive: true
  });

  beforeEach(async () => {
    seatServiceSpy = jasmine.createSpyObj<SeatService>('SeatService', [
      'getSeatsForFlight', 'getActiveHolds', 'holdSeat', 'releaseSeat',
      'getHoldStatus', 'bookSeat', 'markCheckedIn', 'createBatchSeats', 'createSeat'
    ]);
    seatServiceSpy.getSeatsForFlight.and.returnValue(of([]));
    seatServiceSpy.getActiveHolds.and.returnValue(of([]));
    seatServiceSpy.holdSeat.and.returnValue(of(heldResponse(120)));
    seatServiceSpy.releaseSeat.and.returnValue(of(seatFixture()));

    flightServiceSpy = jasmine.createSpyObj<FlightService>('FlightService', ['getFlightById', 'getAllFlights']);
    flightServiceSpy.getFlightById.and.returnValue(of({
      id: 1, flightNumber: 'SW-101', basePrice: 5000, source: 'DEL', destination: 'BOM'
    } as any));
    flightServiceSpy.getAllFlights.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [SeatSelectionComponent],
      providers: [
        provideHttpClient(),
        provideRouter([{ path: 'flights/dashboard', component: DashboardStubComponent }]),
        { provide: SeatService, useValue: seatServiceSpy },
        { provide: FlightService, useValue: flightServiceSpy },
        { provide: ToastService, useValue: jasmine.createSpyObj('ToastService', ['success', 'error', 'info', 'warning']) },
        {
          provide: AuthService,
          useValue: {
            currentUserValue: { userId: USER_ID, fullName: 'Test Passenger', role: 'CUSTOMER' },
            isAuthenticated: true
          }
        }
      ]
    }).compileComponents();
  });

  function buildComponent(): SeatSelectionComponent {
    const fixture = TestBed.createComponent(SeatSelectionComponent);
    // Run ngOnInit so the component subscribes to router events (hold handover on
    // exit) before the test drives it.
    fixture.detectChanges();
    const component = fixture.componentInstance;
    component.initPassengers();
    component.flightId = 1;
    component.currentLegIndex = 0;
    component.tripLegs = [{ legIndex: 0, flightId: 1, flight: null, title: 'Flight', seats: {} }];
    component.seats = [seatFixture()];
    return component;
  }

  function withSelectedHold(component: SeatSelectionComponent, seat: Seat): void {
    component.passengers = [component.passengers[0]];
    component.tripLegs = [{
      legIndex: 0, flightId: 1, flight: null, title: 'Flight', seats: { 0: seat }
    } as TripLegSelectionConfig];
    component.activeHolds = [{
      seatId: seat.id,
      seatNumber: seat.seatNumber,
      flightId: 1,
      legIndex: 0,
      passengerIndex: 0,
      deadlineMs: Date.now() + 120000,
      userId: USER_ID
    } as SeatHoldTrack];
  }

  it('should create seat selection component', () => {
    const fixture = TestBed.createComponent(SeatSelectionComponent);
    expect(fixture.componentInstance).toBeTruthy();
  });

  it('starts the countdown from the server hold value instead of a fresh two minutes', () => {
    const component = buildComponent();

    component.selectSeat(component.seats[0]);

    expect(component.hasActiveHolds).toBeTrue();
    expect(component.holdSecondsRemaining).toBe(120);
    expect(component.formattedTimer).toBe('02:00');
    expect(component.activeHolds[0].seatId).toBe(7);
    component.ngOnDestroy();
  });

  it('does not restart the countdown when the server reports a partially used hold', () => {
    seatServiceSpy.holdSeat.and.returnValue(of(heldResponse(37)));
    const component = buildComponent();

    component.selectSeat(component.seats[0]);

    expect(component.holdSecondsRemaining).toBe(37);
    expect(component.formattedTimer).toBe('00:37');
    component.ngOnDestroy();
  });

  it('ticks the countdown down every second and stops on destroy', fakeAsync(() => {
    const component = buildComponent();
    component.selectSeat(component.seats[0]);
    expect(component.formattedTimer).toBe('02:00');

    // fakeAsync advances Date.now with the timer queue, so one tick is one
    // second of server time.
    tick(1000);
    expect(component.holdSecondsRemaining).toBe(119);
    expect(component.formattedTimer).toBe('01:59');

    expect((component as any).ticker).not.toBeNull();

    component.ngOnDestroy();
    expect((component as any).ticker).toBeNull();

    const frozen = component.holdSecondsRemaining;
    tick(5000);
    // The interval is gone, so the countdown no longer moves and no periodic
    // timer is left behind for fakeAsync to complain about.
    expect(component.holdSecondsRemaining).toBe(frozen);
  }));

  it('hands the holds back when the passenger leaves the booking flow', async () => {
    const component = buildComponent();
    component.selectSeat(component.seats[0]);
    expect(component.activeHolds.length).toBe(1);

    await TestBed.inject(Router).navigate(['/flights/dashboard']);

    expect(seatServiceSpy.releaseSeat).toHaveBeenCalledWith(7);
    expect(component.activeHolds.length).toBe(0);
    expect(component.hasActiveHolds).toBeFalse();
    component.ngOnDestroy();
  });

  it('keeps the holds while the passenger moves on to the next booking step', async () => {
    const component = buildComponent();
    component.selectSeat(component.seats[0]);
    seatServiceSpy.releaseSeat.calls.reset();

    // No route exists for the next booking step in this test harness; only the
    // NavigationStart event matters here, so an unrecognised route is fine.
    await TestBed.inject(Router).navigate(['/booking/passenger-details']).catch(() => false);

    expect(seatServiceSpy.releaseSeat).not.toHaveBeenCalled();
    expect(component.activeHolds.length).toBe(1);
    component.ngOnDestroy();
  });

  it('blocks checkout when the server no longer recognises the hold', () => {
    const component = buildComponent();
    const navigateSpy = spyOn(TestBed.inject(Router), 'navigate');
    const seat = seatFixture({ status: 'HELD' });
    withSelectedHold(component, seat);
    seatServiceSpy.getActiveHolds.and.returnValue(of([]));

    component.proceedToPassengerDetails();

    expect(navigateSpy).not.toHaveBeenCalled();
    expect(component.holdExpiredNotice).toContain('expired');
    expect(component.activeHolds.length).toBe(0);
    expect(component.passengers[0].selectedSeat).toBeNull();
    component.ngOnDestroy();
  });

  it('lets checkout continue while the hold is still live on the server', () => {
    const component = buildComponent();
    const navigateSpy = spyOn(TestBed.inject(Router), 'navigate');
    const seat = seatFixture({ status: 'HELD' });
    withSelectedHold(component, seat);
    seatServiceSpy.getActiveHolds.and.returnValue(of([heldResponse(90)]));

    component.proceedToPassengerDetails();

    expect(navigateSpy).toHaveBeenCalledWith(['/booking/passenger-details'], jasmine.any(Object));
    component.ngOnDestroy();
  });

  // -------------------------------------------------------------------------
  // Cabin layout / exit-row rendering
  // -------------------------------------------------------------------------

  function seatsForRows(fromRow: number, toRow: number, columns: string[], seatClass: string): Seat[] {
    const seats: Seat[] = [];
    let id = 1;
    for (let row = fromRow; row <= toRow; row++) {
      for (const column of columns) {
        seats.push(seatFixture({
          id: id++,
          seatNumber: row + column,
          rowNumber: row,
          columnLetter: column,
          seatClass,
          status: 'AVAILABLE'
        }));
      }
    }
    return seats;
  }

  function renderLayout(seats: Seat[], layoutSections: any[], seatLayout = '3-3'): HTMLElement {
    seatServiceSpy.getSeatsForFlight.and.returnValue(of(seats));
    flightServiceSpy.getFlightById.and.returnValue(of({
      id: 1, flightNumber: 'SW-101', basePrice: 5000, source: 'DEL', destination: 'BOM',
      seatLayout, layoutSections
    } as any));

    const fixture = TestBed.createComponent(SeatSelectionComponent);
    fixture.detectChanges();
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  function rowElement(root: HTMLElement, rowNumber: number): HTMLElement {
    const rows = Array.from(root.querySelectorAll<HTMLElement>('.cabin-row'));
    const row = rows.find(candidate =>
      candidate.querySelector('.cabin-row-number')?.textContent?.trim() === String(rowNumber));
    expect(row).withContext('row ' + rowNumber + ' should render').toBeTruthy();
    return row!;
  }

  function expectNoExitOverlap(root: HTMLElement, rowNumber: number, expectedSeats: number): void {
    const row = rowElement(root, rowNumber);
    const seats = Array.from(row.querySelectorAll<HTMLElement>('.seat-btn'));
    expect(seats.length).toBe(expectedSeats);
    expect(row.querySelector('.cabin-exit-badge')).withContext('exit badge on row ' + rowNumber).toBeTruthy();

    const badge = row.querySelector('.cabin-exit-badge')!.getBoundingClientRect();
    for (const seat of seats) {
      const box = seat.getBoundingClientRect();
      const overlaps = !(badge.right <= box.left || badge.left >= box.right
        || badge.bottom <= box.top || badge.top >= box.bottom);
      expect(overlaps).withContext('EXIT badge must not overlap ' + seat.textContent?.trim()).toBeFalse();
    }

    const sizes = new Set(seats.map(seat => {
      const box = seat.getBoundingClientRect();
      return Math.round(box.width) + 'x' + Math.round(box.height);
    }));
    expect(sizes.size).withContext('seat buttons should share one size').toBe(1);
    expect(seats.map(seat => seat.textContent?.trim())).toEqual(
      Array.from({ length: expectedSeats }, (_, index) => rowNumber + String.fromCharCode(65 + index))
    );
  }

  it('renders a 3-3 economy layout with six readable seats and no row 7 exit-row overlap', () => {
    const premium = seatsForRows(4, 6, ['A', 'B', 'C', 'D', 'E', 'F'], 'PREMIUM_ECONOMY');
    const seats = seatsForRows(7, 16, ['A', 'B', 'C', 'D', 'E', 'F'], 'ECONOMY');
    const root = renderLayout([...premium, ...seats], []);

    const row7 = rowElement(root, 7);
    expectNoExitOverlap(root, 7, 6);

    const left = Array.from(row7.querySelectorAll<HTMLElement>('.cabin-side'))[0];
    const right = Array.from(row7.querySelectorAll<HTMLElement>('.cabin-side'))[1];
    expect(left.querySelectorAll('.seat-btn').length).toBe(3);
    expect(right.querySelectorAll('.seat-btn').length).toBe(3);

    const heights = new Set(Array.from(root.querySelectorAll<HTMLElement>('.cabin-row'))
      .map(row => Math.round(row.getBoundingClientRect().height)));
    expect(heights.size).withContext('exit rows must not change row height').toBe(1);
  });

  it('renders a 2-2 layout with two seats on each side of the aisle', () => {
    const premium = seatsForRows(4, 6, ['A', 'B', 'C', 'D'], 'PREMIUM_ECONOMY');
    const seats = seatsForRows(7, 16, ['A', 'B', 'C', 'D'], 'ECONOMY');
    const root = renderLayout([...premium, ...seats], [], '2-2');

    const row7 = rowElement(root, 7);
    expectNoExitOverlap(root, 7, 4);

    const left = Array.from(row7.querySelectorAll<HTMLElement>('.cabin-side'))[0];
    const right = Array.from(row7.querySelectorAll<HTMLElement>('.cabin-side'))[1];
    expect(left.querySelectorAll('.seat-btn').length).toBe(2);
    expect(right.querySelectorAll('.seat-btn').length).toBe(2);
  });

  it('renders a combined 2-2 business / 3-3 economy layout with row 7 as a clean exit row', () => {
    const business = seatsForRows(1, 3, ['A', 'B', 'C', 'D'], 'BUSINESS');
    const premium = seatsForRows(4, 6, ['A', 'B', 'C', 'D', 'E', 'F'], 'PREMIUM_ECONOMY');
    const economy = seatsForRows(7, 16, ['A', 'B', 'C', 'D', 'E', 'F'], 'ECONOMY');
    const root = renderLayout([...business, ...premium, ...economy], [
      { fromRow: 1, toRow: 3, layout: '2-2', cabin: 'BUSINESS' },
      { fromRow: 4, toRow: 6, layout: '3-3', cabin: 'PREMIUM_ECONOMY' },
      { fromRow: 7, toRow: 16, layout: '3-3', cabin: 'ECONOMY' }
    ]);

    expectNoExitOverlap(root, 7, 6);

    const businessRow = rowElement(root, 2);
    expect(businessRow.querySelectorAll('.cabin-side')[0].querySelectorAll('.seat-btn').length).toBe(2);
    expect(businessRow.querySelectorAll('.cabin-side')[1].querySelectorAll('.seat-btn').length).toBe(2);

    const economyRow = rowElement(root, 7);
    expect(economyRow.querySelectorAll('.cabin-side')[0].querySelectorAll('.seat-btn').length).toBe(3);
    expect(economyRow.querySelectorAll('.cabin-side')[1].querySelectorAll('.seat-btn').length).toBe(3);
  });
});
