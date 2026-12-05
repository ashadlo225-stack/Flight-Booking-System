import { Component, OnInit, OnDestroy, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, NavigationStart, Router, RouterModule } from '@angular/router';
import { Observable, Subscription, of } from 'rxjs';
import { catchError, filter, map } from 'rxjs/operators';
import { SeatService } from '../../../core/services/seat.service';
import { FlightService } from '../../../core/services/flight.service';
import { AuthService } from '../../../core/services/auth.service';
import { Seat } from '../../../core/models/seat.models';
import { Flight } from '../../../core/models/flight.models';
import { CurrencyFormatterPipe } from '../../../shared/pipes/currency-formatter.pipe';
import { ToastService } from '../../../core/services/toast.service';
import { IconComponent } from '../../../shared/components/icon/icon.component';

export interface PassengerSeatSelection {
  id: number;
  fullName: string;
  dateOfBirth: string;
  gender: string;
  travelClass: 'BUSINESS' | 'PREMIUM_ECONOMY' | 'ECONOMY';
  selectedSeat: Seat | null;
  fareAmount: number;
  passengerType?: 'ADULT' | 'CHILD' | 'INFANT';
}

export interface TripLegSelectionConfig {
  legIndex: number;
  flightId: number;
  flight: Flight | null;
  title: string;
  seats: { [passengerIdx: number]: Seat | null };
}

/** One live seat hold tracked by the page, keyed to a passenger and a leg. */
export interface SeatHoldTrack {
  seatId: number;
  seatNumber: string;
  flightId: number;
  legIndex: number;
  passengerIndex: number;
  /** Epoch milliseconds the hold dies, derived from server time. */
  deadlineMs: number;
  userId: number | null;
}

export interface CabinSection {
  key: string;
  label: string;
  icon: string;
  rows: number[];
  headerClass: string;
  seatClass: string;
}

/** Hold lifetime granted by the server. Informational only on the client. */
export const HOLD_DURATION_SECONDS = 120;

@Component({
    selector: 'app-seat-selection',
    imports: [CommonModule, FormsModule, RouterModule, CurrencyFormatterPipe, IconComponent],
    templateUrl: './seat-selection.component.html',
    styleUrl: './seat-selection.component.css'
})
export class SeatSelectionComponent implements OnInit, OnDestroy {
  private seatService = inject(SeatService);
  private flightService = inject(FlightService);
  private authService = inject(AuthService);
  private toastService = inject(ToastService);
  private route = inject(ActivatedRoute);
  private router = inject(Router);

  public flightId = 1;
  public flight: Flight | null = null;
  public seats: Seat[] = [];
  public isLoading = false;
  public isHolding = false;
  public isCheckingHolds = false;

  // Trip Mode
  public tripType: 'ONE_WAY' | 'ROUND_TRIP' | 'MULTI_CITY' = 'ONE_WAY';
  public tripLegs: TripLegSelectionConfig[] = [];
  public currentLegIndex = 0;

  // Multi-Passenger Selection (1 to 5 passengers)
  public passengerCount = 1;
  public adultsCount = 1;
  public childrenCount = 0;
  public infantsCount = 0;
  public passengers: PassengerSeatSelection[] = [];
  public activePassengerIndex = 0;

  public leftColumns: string[] = ['A', 'B', 'C'];
  public rightColumns: string[] = ['D', 'E', 'F'];
  /** Per-row aisle split, so a combined cabin can be 2-2 in business and 3-3 in economy. */
  private rowColumnLayout: { [row: number]: { left: string[]; right: string[] } } = {};

  public businessRows: number[] = [];
  public premiumEconomyRows: number[] = [];
  public economyRows: number[] = [];
  /** Derived exit rows (over-wing / rear) used for the legroom indicators. */
  public exitRows: number[] = [];
  /** Cabin sections in nose-to-tail order, rebuilt whenever the seat map loads. */
  public cabinSections: CabinSection[] = [];

  // --- Server driven 2 minute hold state ---
  public readonly holdDurationSeconds = HOLD_DURATION_SECONDS;
  public activeHolds: SeatHoldTrack[] = [];
  public holdSecondsRemaining = 0;
  public holdExpiredNotice: string | null = null;
  public holdExpiredSeats: string[] = [];
  /** difference between server time and browser time, in milliseconds. */
  private serverOffsetMs = 0;
  private offsetInitialised = false;
  private ticker: ReturnType<typeof setInterval> | null = null;
  private routerSub: Subscription | null = null;

  ngOnInit(): void {
    this.routerSub = this.router.events
      .pipe(filter((event): event is NavigationStart => event instanceof NavigationStart))
      .subscribe(event => {
        // Walking out of the booking flow hands the seats straight back; the
        // server would release them after two minutes anyway. Navigating onward
        // inside /booking (passenger details, checkout) deliberately keeps them.
        if (!event.url.startsWith('/booking')) {
          this.releaseAllHoldsOnExit();
        }
      });

    this.route.params.subscribe(params => {
      this.flightId = +params['id'] || 1;
      this.initPassengers();
      this.route.queryParams.subscribe(qParams => {
        if (qParams['tripType']) {
          this.tripType = qParams['tripType'];
        }
        if (qParams['adults']) {
          this.adultsCount = parseInt(qParams['adults'], 10) || 1;
        }
        if (qParams['children']) {
          this.childrenCount = parseInt(qParams['children'], 10) || 0;
        }
        if (qParams['infants']) {
          this.infantsCount = parseInt(qParams['infants'], 10) || 0;
        }

        if (qParams['adults'] || qParams['children'] || qParams['infants']) {
          this.setPassengerBreakdown(this.adultsCount, this.childrenCount, this.infantsCount);
        } else if (qParams['passengers']) {
          const count = parseInt(qParams['passengers'], 10);
          if (count >= 1 && count <= 5) {
            this.setPassengerBreakdown(count, 0, 0);
          }
        }
        if (qParams['cabin'] && qParams['cabin'] !== 'ALL') {
          const cabin = qParams['cabin'].toUpperCase();
          this.passengers.forEach(p => {
            p.travelClass = cabin as any;
          });
        }

        this.setupTripLegs(qParams);
      });
    });
  }

  ngOnDestroy(): void {
    // Stop the countdown and drop the local hold bookkeeping. Holds are only
    // released here when the passenger left the booking flow (see ngOnInit); a
    // refresh or a step forward keeps them, and the server enforces the two
    // minute lifetime for anybody who simply closes the tab.
    this.routerSub?.unsubscribe();
    this.routerSub = null;
    this.stopTicker();
    this.activeHolds = [];
  }

  /**
   * Gives every live hold back because the passenger left the booking flow.
   * Fire and forget: the view is being torn down, so there is no map to reload.
   */
  public releaseAllHoldsOnExit(): void {
    const holds = [...this.activeHolds];
    this.activeHolds = [];
    this.stopTicker();
    holds.forEach(hold => {
      this.seatService.releaseSeat(hold.seatId).subscribe({ next: () => {}, error: () => {} });
    });
  }

  public get currentUserId(): number | null {
    return this.authService.currentUserValue?.userId ?? null;
  }

  private setupTripLegs(qParams: any): void {
    this.tripLegs = [];
    if (this.tripType === 'ROUND_TRIP') {
      const returnFlightId = +qParams['returnFlightId'] || this.flightId;
      this.tripLegs = [
        { legIndex: 0, flightId: this.flightId, flight: null, title: 'Leg 1: Outbound Flight', seats: {} },
        { legIndex: 1, flightId: returnFlightId, flight: null, title: 'Leg 2: Return Flight', seats: {} }
      ];
    } else if (this.tripType === 'MULTI_CITY') {
      const legIds = (qParams['legFlightIds'] || String(this.flightId)).split(',').map((id: string) => +id.trim());
      this.tripLegs = legIds.map((fId: number, idx: number) => ({
        legIndex: idx,
        flightId: fId,
        flight: null,
        title: `Leg ${idx + 1} Flight`,
        seats: {}
      }));
    } else {
      this.tripLegs = [
        { legIndex: 0, flightId: this.flightId, flight: null, title: 'Flight', seats: {} }
      ];
    }

    // Preload flight details for all legs
    this.tripLegs.forEach(leg => {
      this.flightService.getFlightById(leg.flightId).subscribe(f => {
        leg.flight = f;
        if (this.tripType === 'ROUND_TRIP') {
          leg.title = leg.legIndex === 0
            ? `Leg 1: Outbound (${f?.source || f?.origin || 'DEL'} to ${f?.destination || 'BOM'})`
            : `Leg 2: Return (${f?.source || f?.origin || 'BOM'} to ${f?.destination || 'DEL'})`;
        } else if (this.tripType === 'MULTI_CITY') {
          leg.title = `Leg ${leg.legIndex + 1}: ${f?.source || f?.origin || 'DEP'} to ${f?.destination || 'ARR'}`;
        }
      });
    });

    this.currentLegIndex = 0;
    this.loadFlightAndSeats();
  }

  public switchLeg(index: number): void {
    if (index < 0 || index >= this.tripLegs.length) return;
    this.currentLegIndex = index;
    this.flightId = this.tripLegs[index].flightId;
    this.loadFlightAndSeats();
    this.syncPassengerSeatsForCurrentLeg();
  }

  private syncPassengerSeatsForCurrentLeg(): void {
    const curLeg = this.tripLegs[this.currentLegIndex];
    if (!curLeg) return;
    this.passengers.forEach((p, idx) => {
      p.selectedSeat = curLeg.seats[idx] || null;
    });
  }

  public isLegComplete(legIdx: number): boolean {
    const leg = this.tripLegs[legIdx];
    if (!leg) return false;
    return this.passengers.every((_, pIdx) => !!leg.seats[pIdx]);
  }

  public get allTripLegsHaveSeats(): boolean {
    return this.tripLegs.length > 0 && this.tripLegs.every((_, legIdx) => this.isLegComplete(legIdx));
  }

  public initPassengers(): void {
    const user = this.authService.currentUserValue;
    this.passengers = [
      {
        id: 1,
        fullName: user?.fullName || 'Adult 1',
        dateOfBirth: '1995-05-15',
        gender: 'MALE',
        travelClass: 'ECONOMY',
        selectedSeat: null,
        fareAmount: 5000,
        passengerType: 'ADULT'
      }
    ];
    this.passengerCount = 1;
    this.adultsCount = 1;
    this.childrenCount = 0;
    this.infantsCount = 0;
    this.activePassengerIndex = 0;
  }

  public setPassengerBreakdown(adults: number, children: number, infants: number): void {
    this.adultsCount = Math.max(1, adults);
    this.childrenCount = Math.max(0, children);
    this.infantsCount = Math.max(0, infants);
    const total = Math.min(5, this.adultsCount + this.childrenCount + this.infantsCount);
    this.passengerCount = total;

    const user = this.authService.currentUserValue;
    const newPassengers: PassengerSeatSelection[] = [];
    let pId = 1;

    for (let i = 0; i < this.adultsCount && newPassengers.length < total; i++) {
      newPassengers.push({
        id: pId++,
        fullName: i === 0 && user?.fullName ? user.fullName : `Adult ${i + 1}`,
        dateOfBirth: '1995-05-15',
        gender: 'MALE',
        travelClass: 'ECONOMY',
        selectedSeat: null,
        fareAmount: 5000,
        passengerType: 'ADULT'
      });
    }

    for (let i = 0; i < this.childrenCount && newPassengers.length < total; i++) {
      newPassengers.push({
        id: pId++,
        fullName: `Child ${i + 1}`,
        dateOfBirth: '2017-06-10',
        gender: 'MALE',
        travelClass: 'ECONOMY',
        selectedSeat: null,
        fareAmount: 5000,
        passengerType: 'CHILD'
      });
    }

    for (let i = 0; i < this.infantsCount && newPassengers.length < total; i++) {
      newPassengers.push({
        id: pId++,
        fullName: `Infant ${i + 1}`,
        dateOfBirth: '2025-02-15',
        gender: 'MALE',
        travelClass: 'ECONOMY',
        selectedSeat: null,
        fareAmount: 5000,
        passengerType: 'INFANT'
      });
    }

    // Preserve previously selected classes and seats if present
    if (this.passengers && this.passengers.length > 0) {
      newPassengers.forEach((np, idx) => {
        if (this.passengers[idx]) {
          np.travelClass = this.passengers[idx].travelClass || np.travelClass;
          np.selectedSeat = this.passengers[idx].selectedSeat || null;
          np.fareAmount = this.passengers[idx].fareAmount || np.fareAmount;
        }
      });
    }

    this.passengers = newPassengers;
    if (this.activePassengerIndex >= this.passengers.length) {
      this.activePassengerIndex = 0;
    }
  }

  public setPassengerCount(count: number): void {
    this.setPassengerBreakdown(count, 0, 0);
  }

  public get currentPassenger(): PassengerSeatSelection {
    return this.passengers[this.activePassengerIndex] || this.passengers[0];
  }

  public setActivePassenger(index: number): void {
    this.activePassengerIndex = index;
  }

  public onClassChange(p: PassengerSeatSelection): void {
    const base = this.flight?.basePrice || 5000;
    if (p.travelClass === 'BUSINESS') {
      p.fareAmount = Math.round(base * 1.75);
    } else if (p.travelClass === 'PREMIUM_ECONOMY') {
      p.fareAmount = Math.round(base * 1.35);
    } else {
      p.fareAmount = base;
    }

    // If current selected seat does not match new class, reset seat
    if (p.selectedSeat && p.selectedSeat.seatClass !== p.travelClass) {
      this.releaseLocalSelection(p.selectedSeat);
      this.toastService.info('Seat Reset', `Please choose a ${p.travelClass} seat for ${p.fullName}`);
    }
  }

  public loadFlightAndSeats(): void {
    this.isLoading = true;
    this.flightService.getFlightById(this.flightId).subscribe({
      next: (f) => {
        this.flight = f;
        if (this.tripLegs[this.currentLegIndex]) {
          this.tripLegs[this.currentLegIndex].flight = f;
        }
        // The flight carries the persisted combined-layout sections, which may arrive
        // after the seat response. Recompute the row-by-row aisle split when it does.
        this.configureRowColumns();
        if (this.seats.length > 0) {
          this.decorateSeatMap();
        }
        this.passengers.forEach(p => this.onClassChange(p));
      },
      error: () => {}
    });

    this.seatService.getSeatsForFlight(this.flightId).subscribe({
      next: (seats) => {
        this.seats = (seats || []).map(s => {
          if (!s.rowNumber && s.seatNumber) {
            const match = s.seatNumber.match(/^(\d+)([A-Z])$/);
            if (match) {
              s.rowNumber = parseInt(match[1], 10);
              s.columnLetter = match[2];
            }
          }
          return s;
        });

        const colSet = new Set<string>();
        this.seats.forEach(s => {
          const col = s.columnLetter || this.extractCol(s.seatNumber);
          if (col) colSet.add(col);
        });
        this.configureColumns(Array.from(colSet).sort());
        this.configureRowColumns();

        const allRows = Array.from(new Set(this.seats.map(s => s.rowNumber || this.extractRow(s.seatNumber)))).sort((a, b) => a - b);

        this.businessRows = allRows.filter(r =>
          this.seats.some(s => (s.rowNumber === r || this.extractRow(s.seatNumber) === r) && s.seatClass === 'BUSINESS')
        );
        this.premiumEconomyRows = allRows.filter(r =>
          this.seats.some(s => (s.rowNumber === r || this.extractRow(s.seatNumber) === r) && s.seatClass === 'PREMIUM_ECONOMY') &&
          !this.businessRows.includes(r)
        );
        this.economyRows = allRows.filter(r =>
          !this.businessRows.includes(r) && !this.premiumEconomyRows.includes(r)
        );

        // Fallback: If no premium economy rows exist in DB, designate rows 3 and 4 as PREMIUM_ECONOMY
        if (this.premiumEconomyRows.length === 0 && allRows.length >= 3) {
          const nonBusiness = allRows.filter(r => !this.businessRows.includes(r));
          const peRows = nonBusiness.slice(0, Math.min(2, nonBusiness.length - 1));
          if (peRows.length > 0) {
            peRows.forEach(r => {
              this.seats.filter(s => (s.rowNumber === r || this.extractRow(s.seatNumber) === r)).forEach(s => {
                s.seatClass = 'PREMIUM_ECONOMY';
              });
            });
            this.premiumEconomyRows = peRows;
            this.economyRows = allRows.filter(r => !this.businessRows.includes(r) && !this.premiumEconomyRows.includes(r));
          }
        }

        if (this.businessRows.length === 0 && this.economyRows.length === 0 && allRows.length > 0) {
          this.economyRows = allRows;
        }

        this.decorateSeatMap();

        this.syncPassengerSeatsForCurrentLeg();
        this.isLoading = false;

        // Restore any hold that is still alive on the server (refresh / back
        // navigation) instead of starting a fresh two minute countdown.
        this.restoreHoldsForCurrentLeg();
      },
      error: () => {
        this.seats = [];
        this.isLoading = false;
      }
    });
  }

  /**
   * Adds the presentation data that is not part of the seat inventory: window /
   * aisle position, exit rows and extra legroom hints.
   */
  private decorateSeatMap(): void {
    this.buildCabinSections();
    const economy = this.economyRows;
    const exits: number[] = [];
    if (economy.length > 0) {
      exits.push(economy[0]);
      if (economy.length >= 8) {
        exits.push(economy[Math.floor(economy.length / 2)]);
      }
    }
    this.exitRows = exits;

    const all = this.allColumns;

    this.seats.forEach(s => {
      const row = this.rowOf(s);
      const col = s.columnLetter || this.extractCol(s.seatNumber);
      s.isWindow = all.length > 1 && (col === all[0] || col === all[all.length - 1]);
      const rowLayout = this.rowColumnLayout[row];
      const leftForRow = rowLayout ? rowLayout.left : this.leftColumns;
      const rightForRow = rowLayout ? rowLayout.right : this.rightColumns;
      s.isAisle = leftForRow[leftSafe(leftForRow)] === col || rightForRow[0] === col;
      s.isExtraLegroom = this.exitRows.includes(row)
        || s.seatClass === 'BUSINESS'
        || s.seatClass === 'PREMIUM_ECONOMY';
    });
  }

  public get allColumns(): string[] {
    return [...this.leftColumns, ...this.rightColumns].sort();
  }

  public leftColumnsForRow(row: number): string[] {
    return this.rowColumnLayout[row]?.left || this.leftColumns;
  }

  public rightColumnsForRow(row: number): string[] {
    return this.rowColumnLayout[row]?.right || this.rightColumns;
  }

  /**
   * Derives the aisle position for every row from the persisted flight/aircraft
   * layout. A combined layout can therefore render 2-2 business rows and 3-3
   * economy rows in the same cabin instead of forcing one global split.
   */
  private configureRowColumns(): void {
    const byRow = new Map<number, string[]>();
    this.seats.forEach(seat => {
      const row = this.rowOf(seat);
      const col = seat.columnLetter || this.extractCol(seat.seatNumber);
      if (!row || !col) return;
      if (!byRow.has(row)) byRow.set(row, []);
      byRow.get(row)!.push(col);
    });

    this.rowColumnLayout = {};
    byRow.forEach((cols, row) => {
      const sorted = Array.from(new Set(cols)).sort();
      const counts = this.layoutCountsForRow(row);
      let leftCount = counts[0];
      if (!leftCount || leftCount < 1 || leftCount >= sorted.length) {
        leftCount = sorted.length === 4 ? 2 : sorted.length === 6 ? 3 : Math.ceil(sorted.length / 2);
      }
      this.rowColumnLayout[row] = {
        left: sorted.slice(0, leftCount),
        right: sorted.slice(leftCount)
      };
    });
  }

  /** Seat-group counts (e.g. [3,3] or [2,2]) for a row from the persisted layout. */
  private layoutCountsForRow(row: number): number[] {
    const sections = this.flight?.layoutSections || [];
    const section = sections.find(s => row >= s.fromRow && row <= s.toRow);
    const layout = section?.layout || this.flight?.seatLayout || '';
    if (!layout || layout.toUpperCase() === 'COMBINED') return [];
    return layout.toUpperCase().replace(/X/g, '-').split('-')
      .map(part => parseInt(part, 10))
      .filter(count => Number.isFinite(count) && count > 0);
  }

  /**
   * Splits the seat columns into a cabin layout with one central aisle. A narrow
   * body cabin always renders as A B C | aisle | D E F (2 | 2 for the four column
   * configuration) so the map reads like a real aircraft. Any extra column letter
   * present in the inventory stays selectable and is appended to the right block
   * rather than moving the aisle.
   */
  private configureColumns(allCols: string[]): void {
    const standard = ['A', 'B', 'C', 'D', 'E', 'F'];
    const known = allCols.filter(c => standard.includes(c));
    const extra = allCols.filter(c => !standard.includes(c));

    if (known.length === 6 || known.length >= 5) {
      this.leftColumns = known.slice(0, 3);
      this.rightColumns = [...known.slice(3), ...extra];
      return;
    }
    if (known.length === 4) {
      this.leftColumns = known.slice(0, 2);
      this.rightColumns = [...known.slice(2), ...extra];
      return;
    }
    if (known.length > 0) {
      const mid = Math.ceil(known.length / 2);
      this.leftColumns = known.slice(0, mid);
      this.rightColumns = [...known.slice(mid), ...extra];
      return;
    }
    this.leftColumns = [];
    this.rightColumns = [...extra];
  }

  /**
   * Cabin sections in nose-to-tail order. Built once per seat map load (not a
   * getter) so the rendered rows keep their identity between change detection
   * passes.
   */
  private buildCabinSections(): void {
    const sections: CabinSection[] = [];
    if (this.businessRows.length > 0) {
      sections.push({
        key: 'BUSINESS',
        label: 'Business Class Cabin',
        icon: 'crown',
        rows: this.businessRows,
        headerClass: 'bg-purple-50 border-purple-200 text-purple-800',
        seatClass: 'BUSINESS'
      });
    }
    if (this.premiumEconomyRows.length > 0) {
      sections.push({
        key: 'PREMIUM_ECONOMY',
        label: 'Premium Economy Cabin',
        icon: 'sparkles',
        rows: this.premiumEconomyRows,
        headerClass: 'bg-indigo-50 border-indigo-200 text-indigo-800',
        seatClass: 'PREMIUM_ECONOMY'
      });
    }
    if (this.economyRows.length > 0) {
      sections.push({
        key: 'ECONOMY',
        label: 'Economy Cabin',
        icon: 'armchair',
        rows: this.economyRows,
        headerClass: 'bg-blue-50 border-blue-200 text-blue-800',
        seatClass: 'ECONOMY'
      });
    }
    this.cabinSections = sections;
  }

  public isExitRow(row: number): boolean {
    return this.exitRows.includes(row);
  }

  /** Row number of a seat, derived from the seat number when needed. */
  public rowOf(seat: Seat): number {
    return seat.rowNumber || this.extractRow(seat.seatNumber);
  }

  public seatPosition(seat: Seat): string {
    if (seat.isWindow) return 'window';
    if (seat.isAisle) return 'aisle';
    return 'middle';
  }

  /**
   * Cabin price indicator for premium cabins, derived from the same multipliers
   * the fare calculation uses. Returns null for standard economy seats.
   */
  public seatPriceInfo(seat: Seat): { label: string; amount: number } | null {
    const base = this.flight?.basePrice || 0;
    if (!base) return null;
    if (seat.seatClass === 'BUSINESS') {
      return { label: 'Business cabin', amount: Math.round(base * 1.75) };
    }
    if (seat.seatClass === 'PREMIUM_ECONOMY') {
      return { label: 'Premium Economy', amount: Math.round(base * 1.35) };
    }
    return null;
  }

  public seatAriaLabel(seat: Seat): string {
    const state = this.isSeatSelectedByAnyPassenger(seat)
      ? `selected for passenger ${this.getPassengerIndexForSeat(seat) + 1}`
      : seat.status === 'AVAILABLE' ? 'available'
        : seat.status === 'HELD' ? 'held by another passenger'
          : seat.status === 'CHECKED_IN' ? 'checked in'
            : 'occupied';
    const legroom = seat.isExtraLegroom ? ', extra legroom' : '';
    const exit = this.isExitRow(this.rowOf(seat)) ? ' exit row' : '';
    return `Seat ${seat.seatNumber}, ${seat.seatClass ? seat.seatClass.toLowerCase().replace('_', ' ') : 'economy'}, ${this.seatPosition(seat)} seat${legroom}${exit}, ${state}`;
  }

  public getSeat(row: number, col: string): Seat | undefined {
    return this.seats.find(s =>
      (s.rowNumber === row || this.extractRow(s.seatNumber) === row) &&
      (s.columnLetter === col || this.extractCol(s.seatNumber) === col)
    );
  }

  public isSeatSelectedByAnyPassenger(seat: Seat): boolean {
    const curLeg = this.tripLegs[this.currentLegIndex];
    if (curLeg) {
      return Object.values(curLeg.seats).some(s => s?.id === seat.id || s?.seatNumber === seat.seatNumber);
    }
    return this.passengers.some(p => p.selectedSeat?.id === seat.id || p.selectedSeat?.seatNumber === seat.seatNumber);
  }

  public getPassengerIndexForSeat(seat: Seat): number {
    const curLeg = this.tripLegs[this.currentLegIndex];
    if (curLeg) {
      for (let i = 0; i < this.passengers.length; i++) {
        if (curLeg.seats[i]?.id === seat.id || curLeg.seats[i]?.seatNumber === seat.seatNumber) {
          return i;
        }
      }
    }
    return this.passengers.findIndex(p => p.selectedSeat?.id === seat.id || p.selectedSeat?.seatNumber === seat.seatNumber);
  }

  private extractRow(seatNumber: string): number {
    const match = (seatNumber || '').match(/^(\d+)/);
    return match ? parseInt(match[1], 10) : 1;
  }

  private extractCol(seatNumber: string): string {
    const match = (seatNumber || '').match(/([A-Z])$/);
    return match ? match[1] : 'A';
  }

  // ------------------------------------------------------------- selection ---

  /**
   * Clicking a seat either reserves it for two minutes or, when the passenger
   * clicks a seat they already hold, releases that hold again.
   */
  public selectSeat(seat: Seat): void {
    if (this.isSeatSelectedByAnyPassenger(seat)) {
      this.deselectSeat(seat);
      return;
    }

    if (seat.status === 'BOOKED' || seat.status === 'OCCUPIED' || seat.status === 'CHECKED_IN') return;
    if (seat.status === 'HELD') {
      this.toastService.warning('Seat Unavailable', `Seat ${seat.seatNumber} is held by another passenger.`);
      return;
    }
    if (this.isHolding) return;

    const passenger = this.currentPassenger;
    // Auto-align passenger travel class if picking a seat in another cabin class (e.g. Premium Economy or Business)
    if (seat.seatClass && seat.seatClass !== passenger.travelClass) {
      passenger.travelClass = seat.seatClass as any;
      this.onClassChange(passenger);
      this.toastService.info('Cabin Class Updated', `Assigned ${passenger.fullName} to ${seat.seatClass} cabin.`);
    }

    // Check if another passenger already took this seat on this leg
    const curLeg = this.tripLegs[this.currentLegIndex];
    if (curLeg) {
      for (let i = 0; i < this.passengers.length; i++) {
        if (i !== this.activePassengerIndex && curLeg.seats[i]?.seatNumber === seat.seatNumber) {
          this.toastService.warning('Seat Occupied', `Seat ${seat.seatNumber} is already selected for Passenger ${i + 1}`);
          return;
        }
      }
    }

    const passengerIndex = this.activePassengerIndex;
    const legIndex = this.currentLegIndex;

    // Picking a different seat for the same passenger gives the previous seat back
    // immediately instead of leaving it held for the rest of the two minutes.
    const previousSeat = curLeg?.seats[passengerIndex];
    if (previousSeat && previousSeat.id !== seat.id) {
      this.releaseHoldQuietly(previousSeat);
    }

    this.isHolding = true;
    this.seatService.holdSeat(seat.id, { userId: this.currentUserId ?? undefined }).subscribe({
      next: (held) => {
        this.isHolding = false;
        this.isLoading = false;

        seat.status = 'HELD';
        seat.heldBy = held.heldBy ?? this.currentUserId;
        seat.heldAt = held.heldAt ?? null;
        seat.expiresAt = held.expiresAt ?? null;
        seat.holdSecondsRemaining = held.holdSecondsRemaining ?? null;
        seat.holdActive = true;
        this.applyServerClockSample(held);

        passenger.selectedSeat = seat;
        if (curLeg) {
          curLeg.seats[passengerIndex] = seat;
        }

        // The deadline always comes from the server value, so re-holding a seat
        // that is already held never restarts the two minute window.
        this.registerHold({
          seatId: seat.id,
          seatNumber: seat.seatNumber,
          flightId: this.flightId,
          legIndex,
          passengerIndex,
          deadlineMs: this.deadlineFromServer(held),
          userId: this.currentUserId
        });

        this.holdExpiredNotice = null;
        this.holdExpiredSeats = [];
        this.ensureTicker();
        this.toastService.info('Seat Reserved', `Seat ${seat.seatNumber} held for ${passenger.fullName} • ${this.formattedTimer} to complete`);

        // Advance to next passenger if needed on this leg
        const nextUnseated = this.passengers.findIndex((_, idx) => !curLeg?.seats[idx]);
        if (nextUnseated !== -1) {
          this.activePassengerIndex = nextUnseated;
        } else if (this.currentLegIndex < this.tripLegs.length - 1) {
          // All passengers have seats for this leg! Suggest next leg
          this.toastService.success(
            `Leg ${this.currentLegIndex + 1} Seats Done!`,
            `Seats selected for all passengers. Switch to Leg ${this.currentLegIndex + 2} to pick return/next seats.`
          );
        }
      },
      error: (err) => {
        this.isHolding = false;
        const msg = err.status === 409 || err.status === 400 ?
          'This seat is no longer available. Please select another seat.' :
          (err?.error?.message || 'Unable to hold seat.');
        this.toastService.error('Seat Unavailable', msg);
        this.loadFlightAndSeats();
      }
    });
  }

  /**
   * Gives a held seat back without reloading the seat map, used when the passenger
   * switches to another seat of the same cabin.
   */
  private releaseHoldQuietly(seat: Seat): void {
    this.releaseLocalSelection(seat);
    this.seatService.releaseSeat(seat.id).subscribe({ next: () => {}, error: () => {} });
  }

  /** Explicitly gives a held seat back. */
  public deselectSeat(seat: Seat): void {
    this.releaseLocalSelection(seat);
    this.holdExpiredNotice = null;

    this.seatService.releaseSeat(seat.id).subscribe({
      next: () => {
        this.toastService.info('Seat Released', `Seat ${seat.seatNumber} is available again.`);
        this.loadFlightAndSeats();
      },
      error: () => {
        this.loadFlightAndSeats();
      }
    });
  }

  /** Clears the passenger allocation for a seat and forgets its hold locally. */
  private releaseLocalSelection(seat: Seat): void {
    const curLeg = this.tripLegs[this.currentLegIndex] || this.tripLegs[0];
    const trackedHolds = this.activeHolds.filter(h => h.seatId === seat.id);

    if (trackedHolds.length) {
      trackedHolds.forEach(h => this.clearPassengerSeat(h));
    } else {
      // Fall back to whatever this leg has recorded for the seat.
      if (curLeg) {
        Object.keys(curLeg.seats).forEach(key => {
          const idx = Number(key);
          if (curLeg.seats[idx]?.id === seat.id || curLeg.seats[idx]?.seatNumber === seat.seatNumber) {
            curLeg.seats[idx] = null;
            if (this.passengers[idx]) this.passengers[idx].selectedSeat = null;
          }
        });
      }
      this.passengers.forEach(p => {
        if (p.selectedSeat?.id === seat.id || p.selectedSeat?.seatNumber === seat.seatNumber) {
          p.selectedSeat = null;
        }
      });
    }

    this.activeHolds = this.activeHolds.filter(h => h.seatId !== seat.id);
    seat.status = 'AVAILABLE';
    seat.holdSecondsRemaining = null;
    seat.heldBy = null;
    seat.expiresAt = null;
    seat.holdActive = false;

    if (!this.activeHolds.length) {
      this.stopTicker();
    }
    this.refreshCountdown();
  }

  private clearPassengerSeat(hold: SeatHoldTrack): void {
    const leg = this.tripLegs[hold.legIndex];
    if (leg) {
      leg.seats[hold.passengerIndex] = null;
    }
    if (this.passengers[hold.passengerIndex]) {
      this.passengers[hold.passengerIndex].selectedSeat = null;
    }
    const seat = this.seats.find(s => s.id === hold.seatId);
    if (seat) {
      seat.status = 'AVAILABLE';
      seat.heldBy = null;
      seat.heldAt = null;
      seat.expiresAt = null;
      seat.holdSecondsRemaining = null;
      seat.holdActive = false;
    }
  }

  // ---------------------------------------------------------- hold tracking ---

  /** Server time in epoch milliseconds, corrected for browser clock skew. */
  public serverNowMs(): number {
    return Date.now() + this.serverOffsetMs;
  }

  private applyServerClockSample(seat: Seat | null | undefined): void {
    if (this.offsetInitialised || !seat?.serverTime) return;
    const parsed = Date.parse(seat.serverTime);
    if (!isNaN(parsed)) {
      this.serverOffsetMs = parsed - Date.now();
      this.offsetInitialised = true;
    }
  }

  /**
   * Deadline for a hold, based on the remaining seconds the server reported. The
   * expiresAt timestamp is only a fallback because it carries no timezone.
   */
  private deadlineFromServer(seat: Seat): number {
    const remaining = seat.holdSecondsRemaining;
    if (typeof remaining === 'number' && isFinite(remaining)) {
      return this.serverNowMs() + Math.max(0, remaining) * 1000;
    }
    if (seat.expiresAt) {
      const parsed = Date.parse(seat.expiresAt);
      if (!isNaN(parsed)) return parsed;
    }
    return this.serverNowMs() + this.holdDurationSeconds * 1000;
  }

  private registerHold(hold: SeatHoldTrack): void {
    this.activeHolds = this.activeHolds.filter(h => h.seatId !== hold.seatId);
    this.activeHolds.push(hold);
  }

  /**
   * Re-reads the holds this passenger still owns on the server and restores the
   * passenger allocation for the current leg. Called after every seat map load,
   * so a browser refresh / back navigation continues the same countdown.
   */
  public restoreHoldsForCurrentLeg(): void {
    const userId = this.currentUserId;
    if (userId === null) return;
    const leg = this.tripLegs[this.currentLegIndex];
    if (!leg) return;

    this.seatService.getActiveHolds(userId).subscribe({
      next: (holds) => {
        if (!holds || !holds.length) return;
        this.applyServerClockSample(holds[0]);

        holds.filter(h => h.flightId === leg.flightId).forEach(h => {
          const tracked = this.activeHolds.find(a => a.seatId === h.id);
          if (tracked) {
            tracked.deadlineMs = this.deadlineFromServer(h);
            const existingSeat = this.seats.find(s => s.id === h.id);
            if (existingSeat) {
              existingSeat.holdSecondsRemaining = h.holdSecondsRemaining ?? null;
            }
            return;
          }

          const seat = this.seats.find(s => s.id === h.id);
          if (!seat) return;

          const passengerIndex = this.passengers.findIndex((_, idx) => !leg.seats[idx]);
          if (passengerIndex === -1) return;

          seat.status = 'HELD';
          seat.heldBy = h.heldBy ?? userId;
          seat.heldAt = h.heldAt ?? null;
          seat.expiresAt = h.expiresAt ?? null;
          seat.holdSecondsRemaining = h.holdSecondsRemaining ?? null;
          seat.holdActive = true;

          leg.seats[passengerIndex] = seat;
          this.passengers[passengerIndex].selectedSeat = seat;

          this.registerHold({
            seatId: seat.id,
            seatNumber: seat.seatNumber,
            flightId: leg.flightId,
            legIndex: leg.legIndex,
            passengerIndex,
            deadlineMs: this.deadlineFromServer(h),
            userId
          });

          this.toastService.info('Hold Restored', `Seat ${seat.seatNumber} is still reserved • ${this.formattedTimer} remaining`);
        });

        if (this.activeHolds.length) {
          this.ensureTicker();
        }
      },
      error: () => {}
    });
  }

  private ensureTicker(): void {
    this.refreshCountdown();
    if (this.ticker || !this.activeHolds.length) return;
    this.ticker = setInterval(() => this.onHoldTick(), 1000);
  }

  private stopTicker(): void {
    if (this.ticker) {
      clearInterval(this.ticker);
      this.ticker = null;
    }
  }

  /** One second of the countdown. Public so the unit test can drive it. */
  public onHoldTick(): void {
    const now = this.serverNowMs();
    const expired = this.activeHolds.filter(h => h.deadlineMs <= now);
    expired.forEach(h => this.expireHold(h));

    this.refreshCountdown();

    if (!this.activeHolds.length) {
      this.stopTicker();
    }
  }

  private refreshCountdown(): void {
    if (!this.activeHolds.length) {
      this.holdSecondsRemaining = 0;
      return;
    }
    const earliest = Math.min(...this.activeHolds.map(h => h.deadlineMs));
    this.holdSecondsRemaining = Math.max(0, Math.ceil((earliest - this.serverNowMs()) / 1000));
  }

  /**
   * The countdown reached zero for one seat: the server is asked for the truth
   * before the allocation is dropped, then the seat is released and the map
   * refreshed.
   */
  private expireHold(hold: SeatHoldTrack): void {
    this.activeHolds = this.activeHolds.filter(h => h.seatId !== hold.seatId);
    this.clearPassengerSeat(hold);

    const userId = this.currentUserId;
    this.seatService.getActiveHolds(userId ?? undefined).subscribe({
      next: (holds) => {
        const stillLive = (holds || []).find(h => h.id === hold.seatId);
        if (stillLive && (stillLive.holdSecondsRemaining ?? 0) > 0) {
          // Browser clock was ahead of the server: reinstate with the real deadline.
          this.reinstateHold(hold, stillLive);
          return;
        }
        this.finishExpiredHold(hold);
      },
      error: () => {
        // The server owns expiry, so an unreachable server still means "expired".
        this.finishExpiredHold(hold);
      }
    });
  }

  private reinstateHold(hold: SeatHoldTrack, seat: Seat): void {
    const leg = this.tripLegs[hold.legIndex];
    if (leg) {
      leg.seats[hold.passengerIndex] = seat;
    }
    if (this.passengers[hold.passengerIndex]) {
      this.passengers[hold.passengerIndex].selectedSeat = seat;
    }
    hold.deadlineMs = this.deadlineFromServer(seat);
    this.activeHolds.push(hold);
    this.ensureTicker();
  }

  private finishExpiredHold(hold: SeatHoldTrack): void {
    this.seatService.releaseSeat(hold.seatId).subscribe({ next: () => {}, error: () => {} });
    this.notifyHoldExpired([hold.seatNumber]);
    if (hold.legIndex === this.currentLegIndex) {
      this.loadFlightAndSeats();
    }
    if (!this.activeHolds.length) {
      this.stopTicker();
    }
  }

  private notifyHoldExpired(seatNumbers: string[]): void {
    this.holdExpiredSeats = Array.from(new Set([...this.holdExpiredSeats, ...seatNumbers]));
    this.holdExpiredNotice = `Your seat hold has expired. Please select your seats again.${this.holdExpiredSeats.length ? ' (Seat ' + this.holdExpiredSeats.join(', ') + ')' : ''}`;
    this.toastService.warning('Hold Expired', `Your seat hold has expired. Please select your seats again. Seat ${seatNumbers.join(', ')}`);
  }

  public get formattedTimer(): string {
    const total = Math.max(0, this.holdSecondsRemaining);
    const mins = Math.floor(total / 60);
    const secs = total % 60;
    return `${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}`;
  }

  public get hasActiveHolds(): boolean {
    return this.activeHolds.length > 0;
  }

  /** Countdown shown on a passenger card, or null when that passenger holds nothing. */
  public holdTimerForPassenger(passengerIndex: number): string | null {
    const hold = this.activeHolds.find(h => h.passengerIndex === passengerIndex && h.legIndex === this.currentLegIndex);
    if (!hold) return null;
    const seconds = Math.max(0, Math.ceil((hold.deadlineMs - this.serverNowMs()) / 1000));
    const mins = Math.floor(seconds / 60);
    const secs = seconds % 60;
    return `${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}`;
  }

  public isHoldExpiringSoon(): boolean {
    return this.holdSecondsRemaining > 0 && this.holdSecondsRemaining <= 30;
  }

  // -------------------------------------------------------------- checkout ---

  public get totalCombinedFare(): number {
    return this.passengers.reduce((sum, p) => sum + (p.fareAmount || 5000), 0);
  }

  public get totalCombinedTripFare(): number {
    const multiplier = this.tripLegs.length || 1;
    return this.totalCombinedFare * multiplier;
  }

  public get allPassengersHaveSeats(): boolean {
    return this.allTripLegsHaveSeats;
  }

  /**
   * Confirms with the server that every seat the passenger selected is still
   * held. An expired hold can never be carried into checkout.
   */
  public validateHoldsBeforeCheckout(): Observable<boolean> {
    if (!this.activeHolds.length) {
      return of(false);
    }
    return this.seatService.getActiveHolds(this.currentUserId ?? undefined).pipe(
      map((holds) => {
        const live = new Map<number, Seat>((holds || []).map(h => [h.id, h]));
        const missing: SeatHoldTrack[] = [];

        this.activeHolds.forEach(h => {
          const serverSeat = live.get(h.seatId);
          if (!serverSeat || (serverSeat.holdSecondsRemaining ?? 0) <= 0) {
            missing.push(h);
          } else {
            h.deadlineMs = this.deadlineFromServer(serverSeat);
          }
        });

        if (missing.length) {
          missing.forEach(h => {
            this.activeHolds = this.activeHolds.filter(a => a.seatId !== h.seatId);
            this.clearPassengerSeat(h);
            this.seatService.releaseSeat(h.seatId).subscribe({ next: () => {}, error: () => {} });
          });
          this.notifyHoldExpired(missing.map(h => h.seatNumber));
          this.refreshCountdown();
          return false;
        }
        return this.activeHolds.length > 0;
      }),
      catchError(() => of(false))
    );
  }

  public proceedToPassengerDetails(): void {
    if (!this.allTripLegsHaveSeats) {
      this.toastService.error('Incomplete Seats', 'Please select a seat for all passengers across each flight leg.');
      return;
    }

    this.isCheckingHolds = true;
    this.validateHoldsBeforeCheckout().subscribe({
      next: (holdsValid) => {
        this.isCheckingHolds = false;
        if (!holdsValid) {
          if (!this.holdExpiredNotice) {
            this.holdExpiredNotice = 'Your seat hold has expired. Please select your seats again.';
          }
          this.toastService.error('Hold Expired', 'Your seat hold has expired. Please select your seats again.');
          if (this.currentLegIndex !== 0) {
            this.switchLeg(0);
          } else {
            this.loadFlightAndSeats();
          }
          return;
        }
        this.navigateToPassengerDetails();
      },
      error: () => {
        this.isCheckingHolds = false;
        this.toastService.error('Hold Check Failed', 'Could not verify your seat holds. Please try again.');
      }
    });
  }

  private navigateToPassengerDetails(): void {
    const payload = this.passengers.map((p, pIdx) => ({
      id: p.id,
      fullName: p.fullName,
      dateOfBirth: p.dateOfBirth,
      gender: p.gender,
      travelClass: p.travelClass,
      passengerType: p.passengerType || 'ADULT',
      seatNumber: this.tripLegs[0]?.seats[pIdx]?.seatNumber || '1A',
      fareAmount: p.fareAmount,
      legSeats: this.tripLegs.map(leg => leg.seats[pIdx]?.seatNumber || '1A')
    }));

    const legsInfo = this.tripLegs.map(leg => ({
      flightId: leg.flightId,
      flightNumber: leg.flight?.flightNumber || 'FL-' + leg.flightId,
      airline: leg.flight?.airline || 'SkyWings',
      route: `${leg.flight?.source || leg.flight?.origin || 'DEL'} to ${leg.flight?.destination || 'BOM'}`,
      departureDate: leg.flight?.departureDate || '',
      departureTime: leg.flight?.departureTime || '',
      fare: leg.flight?.basePrice || 4800
    }));

    this.router.navigate(['/booking/passenger-details'], {
      queryParams: {
        flightId: this.tripLegs[0].flightId,
        tripType: this.tripType,
        passengers: this.passengerCount,
        adults: this.adultsCount,
        children: this.childrenCount,
        infants: this.infantsCount,
        passengersData: JSON.stringify(payload),
        tripLegsData: JSON.stringify(legsInfo),
        totalAmount: this.totalCombinedTripFare
      }
    });
  }
}

/** Last index of a non empty column array, 0 otherwise. */
function leftSafe(columns: string[]): number {
  return columns.length > 0 ? columns.length - 1 : 0;
}
