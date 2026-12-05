import { Component, OnInit, OnDestroy, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { Subscription, interval } from 'rxjs';
import { TrackingService } from '../../../core/services/tracking.service';
import { FlightService } from '../../../core/services/flight.service';
import { FlightTracking } from '../../../core/models/tracking.models';
import { StatusBadgeDirective } from '../../../shared/directives/status-badge.directive';
import { IconComponent } from '../../../shared/components/icon/icon.component';

/** Mock radar update cadence (ms). Kept in sync with the backend live-stream poll. */
const MOCK_TICK_MS = 4000;

/** Airport/city coordinates for deterministic mock positions (mirrors backend mock provider). */
const MOCK_COORDS: Record<string, [number, number]> = {
  DEL: [28.5562, 77.1],
  DELHI: [28.5562, 77.1],
  BOM: [19.0896, 72.8656],
  MUMBAI: [19.0896, 72.8656],
  BLR: [13.1986, 77.7066],
  BANGALORE: [13.1986, 77.7066],
  MAA: [12.9941, 80.1709],
  CHENNAI: [12.9941, 80.1709],
  HYD: [17.2403, 78.4294],
  HYDERABAD: [17.2403, 78.4294],
  CJB: [11.0299, 77.0434],
  CCU: [22.6547, 88.4467],
  GOI: [15.38, 73.8314],
  DXB: [25.2532, 55.3657],
  LHR: [51.47, -0.4543],
  JFK: [40.6413, -73.7781],
};

@Component({
    selector: 'app-flight-radar',
    imports: [CommonModule, FormsModule, RouterModule, StatusBadgeDirective, IconComponent],
    templateUrl: './flight-radar.component.html',
    styleUrl: './flight-radar.component.css'
})
export class FlightRadarComponent implements OnInit, OnDestroy {
  private trackingService = inject(TrackingService);
  private flightService = inject(FlightService);
  private route = inject(ActivatedRoute);

  public flightNumber = '';
  public activeFlights: FlightTracking[] = [];
  public tracking: FlightTracking | null = null;
  public errorMessage: string | null = null;
  public isLoading = false;
  private trackingSub?: Subscription;
  private mockSub?: Subscription;
  private mockStep = 0;

  ngOnInit(): void {
    this.flightService.getAllFlights().subscribe({
      next: (flights) => {
        if (flights && flights.length > 0) {
          this.activeFlights = flights.map(f => ({
            id: f.id,
            flightId: f.id,
            flightNumber: f.flightNumber,
            airline: f.airline,
            source: f.source || f.origin || 'DEL',
            destination: f.destination || 'BOM',
            departureAirport: f.source || f.origin || 'DEL',
            arrivalAirport: f.destination || 'BOM',
            departureTime: f.departureTime || '10:00',
            arrivalTime: f.arrivalTime || '12:00',
            status: f.status || 'SCHEDULED',
            latitude: 28.6139,
            longitude: 77.2090,
            altitude: 35000,
            speed: 850,
            heading: 210,
            progressPercentage: 45,
            gate: f.gate || 'Gate 4',
            terminal: f.terminal || 'T3',
            lastUpdated: new Date().toISOString()
          }));
        }

        this.route.queryParams.subscribe(params => {
          if (params['flightNumber']) {
            this.flightNumber = params['flightNumber'];
          } else if (this.activeFlights.length > 0) {
            this.flightNumber = this.activeFlights[0].flightNumber;
          }
          if (this.flightNumber) {
            this.startTracking();
          }
        });
      },
      error: () => {
        this.activeFlights = [];
      }
    });
  }

  public startTracking(): void {
    if (!this.flightNumber) return;
    this.stopStreams();
    this.isLoading = true;
    this.errorMessage = null;
    const requested = this.normalizeFlightNumber(this.flightNumber);

    // The radar handles a missing backend record locally (mock fallback / inline
    // message), so opt this stream out of the global error toast.
    this.trackingSub = this.trackingService.getLiveStream(this.flightNumber, true).subscribe({
      next: (data) => {
        this.tracking = data;
        this.isLoading = false;
      },
      error: () => {
        // Backend has no tracking record for this flight number: fall back to the
        // deterministic mock radar so every displayed demo flight still tracks.
        const known = this.findKnownFlight(requested);
        if (known) {
          this.flightNumber = known.flightNumber;
          this.startMockStream(known);
        } else {
          this.tracking = null;
          this.isLoading = false;
          this.errorMessage = `No tracking found for "${this.flightNumber.trim().toUpperCase()}". Try AI101, AI102, AI103, 6E201, 6E202 or 6E203.`;
        }
      }
    });
  }

  public selectActiveFlight(fn: string): void {
    this.flightNumber = fn;
    this.startTracking();
  }

  public onSearch(): void {
    this.startTracking();
  }

  public isSelected(fn: string): boolean {
    return this.normalizeFlightNumber(this.flightNumber) === this.normalizeFlightNumber(fn);
  }

  /** Normalizes user input / flight numbers for comparison (case, hyphens, spaces). */
  public normalizeFlightNumber(value: string | null | undefined): string {
    return (value || '').trim().toUpperCase().replace(/[\s-]+/g, '');
  }

  private findKnownFlight(normalized: string): FlightTracking | null {
    for (const f of this.activeFlights) {
      if (this.normalizeFlightNumber(f.flightNumber) === normalized) return f;
    }
    return null;
  }

  /** Starts the deterministic mock radar stream for a known demo flight (4s cadence). */
  private startMockStream(known: FlightTracking): void {
    this.mockStep = 0;
    this.tracking = this.buildMockTracking(known, 0);
    this.isLoading = false;
    this.mockSub = interval(MOCK_TICK_MS).subscribe(() => {
      this.mockStep++;
      this.tracking = this.buildMockTracking(known, this.mockStep);
    });
  }

  /**
   * Builds a deterministic, realistic-looking mock position for a demo flight.
   * Same flight number + same step always yields the same telemetry.
   */
  public buildMockTracking(flight: FlightTracking, step: number): FlightTracking {
    const originKey = (flight.source || flight.departureAirport || 'DEL').toUpperCase();
    const destKey = (flight.destination || flight.arrivalAirport || 'BOM').toUpperCase();
    const orig = MOCK_COORDS[originKey] || MOCK_COORDS['DEL'];
    const dest = MOCK_COORDS[destKey] || MOCK_COORDS['BOM'];

    let seed = 0;
    const key = this.normalizeFlightNumber(flight.flightNumber);
    for (let i = 0; i < key.length; i++) seed = (seed * 31 + key.charCodeAt(i)) % 1000;
    const baseProgress = 0.2 + (seed % 40) / 100; // 0.20 - 0.59
    const progress = Math.min(0.97, baseProgress + step * 0.02);

    const latitude = Math.round((orig[0] + (dest[0] - orig[0]) * progress) * 10000) / 10000;
    const longitude = Math.round((orig[1] + (dest[1] - orig[1]) * progress) * 10000) / 10000;

    return {
      ...flight,
      status: 'IN_AIR',
      latitude,
      longitude,
      altitude: 32000 + (seed % 30) * 100,
      speed: 820 + (seed % 60),
      groundSpeed: 820 + (seed % 60),
      heading: Math.round(this.bearing(orig[0], orig[1], dest[0], dest[1])),
      progressPercentage: Math.round(progress * 100),
      lastUpdated: new Date().toISOString(),
      trackingAvailable: true,
      trackingMessage: 'Live mock radar feed active',
    };
  }

  private bearing(lat1: number, lon1: number, lat2: number, lon2: number): number {
    const phi1 = (lat1 * Math.PI) / 180;
    const phi2 = (lat2 * Math.PI) / 180;
    const dLambda = ((lon2 - lon1) * Math.PI) / 180;
    const y = Math.sin(dLambda) * Math.cos(phi2);
    const x = Math.cos(phi1) * Math.sin(phi2) - Math.sin(phi1) * Math.cos(phi2) * Math.cos(dLambda);
    return ((Math.atan2(y, x) * 180) / Math.PI + 360) % 360;
  }

  private stopStreams(): void {
    if (this.trackingSub) this.trackingSub.unsubscribe();
    if (this.mockSub) this.mockSub.unsubscribe();
  }

  ngOnDestroy(): void {
    this.stopStreams();
  }
}
