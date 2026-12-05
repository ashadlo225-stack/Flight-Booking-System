import { TestBed } from '@angular/core/testing';
import { FlightRadarComponent } from './flight-radar.component';
import { provideHttpClient } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { TrackingService } from '../../../core/services/tracking.service';
import { FlightTracking } from '../../../core/models/tracking.models';

function mockFlight(flightNumber: string): FlightTracking {
  return {
    id: 1,
    flightId: 1,
    flightNumber,
    airline: 'Air India',
    source: 'CHENNAI',
    destination: 'DELHI',
    status: 'SCHEDULED',
  } as FlightTracking;
}

describe('FlightRadarComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [FlightRadarComponent],
      providers: [provideHttpClient(), provideRouter([])]
    }).compileComponents();
  });

  it('should create flight radar component', () => {
    const fixture = TestBed.createComponent(FlightRadarComponent);
    const component = fixture.componentInstance;
    expect(component).toBeTruthy();
  });

  it('should normalize flight numbers for comparison (case, hyphens, spaces)', () => {
    const fixture = TestBed.createComponent(FlightRadarComponent);
    const component = fixture.componentInstance;
    expect(component.normalizeFlightNumber('ai-101')).toBe('AI101');
    expect(component.normalizeFlightNumber(' AI 101 ')).toBe('AI101');
    expect(component.normalizeFlightNumber('6E201')).toBe('6E201');
  });

  it('should build deterministic mock tracking for the same flight and step', () => {
    const fixture = TestBed.createComponent(FlightRadarComponent);
    const component = fixture.componentInstance;
    const a = component.buildMockTracking(mockFlight('AI101'), 0);
    const b = component.buildMockTracking(mockFlight('AI101'), 0);
    expect(a.latitude).toBe(b.latitude);
    expect(a.longitude).toBe(b.longitude);
    expect(a.status).toBe('IN_AIR');
    const later = component.buildMockTracking(mockFlight('AI101'), 3);
    expect(later.progressPercentage).toBeGreaterThan(a.progressPercentage!);
  });

  it('should fall back to mock tracking when the backend has no record for a displayed flight', () => {
    const fixture = TestBed.createComponent(FlightRadarComponent);
    const component = fixture.componentInstance;
    component.activeFlights = [mockFlight('AI101')];
    const trackingService = TestBed.inject(TrackingService);
    spyOn(trackingService, 'getLiveStream').and.returnValue(
      throwError(() => ({ status: 404 }))
    );
    component.flightNumber = 'AI101';
    component.startTracking();
    expect(component.tracking).toBeTruthy();
    expect(component.tracking!.flightNumber).toBe('AI101');
    expect(component.errorMessage).toBeNull();
    component.ngOnDestroy();
  });

  it('should show a friendly error for unknown flight numbers', () => {
    const fixture = TestBed.createComponent(FlightRadarComponent);
    const component = fixture.componentInstance;
    component.activeFlights = [mockFlight('AI101')];
    const trackingService = TestBed.inject(TrackingService);
    spyOn(trackingService, 'getLiveStream').and.returnValue(
      throwError(() => ({ status: 404 }))
    );
    component.flightNumber = 'ZZ999';
    component.startTracking();
    expect(component.tracking).toBeNull();
    expect(component.errorMessage).toContain('ZZ999');
    component.ngOnDestroy();
  });

  it('should use the mock stream when search input uses hyphens (AI-101)', () => {
    const fixture = TestBed.createComponent(FlightRadarComponent);
    const component = fixture.componentInstance;
    component.activeFlights = [mockFlight('AI101')];
    const trackingService = TestBed.inject(TrackingService);
    spyOn(trackingService, 'getLiveStream').and.returnValue(
      throwError(() => ({ status: 404 }))
    );
    component.flightNumber = 'AI-101';
    component.startTracking();
    expect(component.tracking).toBeTruthy();
    expect(component.tracking!.flightNumber).toBe('AI101');
    component.ngOnDestroy();
  });

  it('should pass backend records through untouched when the backend has them', () => {
    const fixture = TestBed.createComponent(FlightRadarComponent);
    const component = fixture.componentInstance;
    component.activeFlights = [mockFlight('AI101')];
    const backend = { ...mockFlight('AI101'), status: 'IN_AIR', latitude: 20, longitude: 76 } as FlightTracking;
    const trackingService = TestBed.inject(TrackingService);
    spyOn(trackingService, 'getLiveStream').and.returnValue(of(backend));
    component.flightNumber = 'AI101';
    component.startTracking();
    expect(component.tracking).toEqual(backend);
    expect(component.errorMessage).toBeNull();
    component.ngOnDestroy();
  });
});
