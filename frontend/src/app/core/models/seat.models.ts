export type SeatStatus = 'AVAILABLE' | 'HELD' | 'BOOKED' | 'OCCUPIED' | 'CHECKED_IN' | 'MAINTENANCE';
export type SeatClass = 'ECONOMY' | 'BUSINESS' | 'PREMIUM_ECONOMY' | 'FIRST';

export interface Seat {
  id: number;
  flightId: number;
  seatNumber: string; // e.g. "1A", "1B", "12C"
  seatClass: string;
  status: SeatStatus;
  bookingId?: number;
  price?: number;
  rowNumber?: number;
  columnLetter?: string;
  isWindow?: boolean;
  isAisle?: boolean;
  isExtraLegroom?: boolean;

  // --- Seat hold metadata, all generated and evaluated on the server ---
  /** Passenger that owns the current hold. */
  heldBy?: number | null;
  /** Server timestamp of the moment the hold was created. */
  heldAt?: string | null;
  /** Server timestamp after which the hold is no longer valid (2 minutes). */
  expiresAt?: string | null;
  /** Seconds left on the hold, taken from server time. */
  holdSecondsRemaining?: number | null;
  /** Server time that produced holdSecondsRemaining, used to absorb clock skew. */
  serverTime?: string | null;
  /** True when the seat is reserved by a hold that has not expired yet. */
  holdActive?: boolean | null;
}

export interface SeatHoldRequest {
  userId?: number;
  /** Informational only: the server always grants exactly two minutes. */
  holdDurationMinutes?: number;
}

export interface SeatBookRequest {
  bookingId: number;
  userId?: number;
}
