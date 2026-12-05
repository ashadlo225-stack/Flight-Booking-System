import { Routes } from '@angular/router';
import { authGuard, adminGuard, staffGuard } from './core/guards/auth.guard';

export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./features/landing/landing.component').then(m => m.LandingComponent)
  },
  {
    path: 'flights/dashboard',
    loadComponent: () =>
      import('./features/flights/search-dashboard/search-dashboard.component').then(
        m => m.SearchDashboardComponent
      )
  },
  {
    path: 'booking/seats/:id',
    loadComponent: () =>
      import('./features/booking/seat-selection/seat-selection.component').then(
        m => m.SeatSelectionComponent
      )
  },
  {
    path: 'booking/passenger-details',
    loadComponent: () =>
      import('./features/booking/passenger-details/passenger-details.component').then(
        m => m.PassengerDetailsComponent
      )
  },
  {
    path: 'booking/checkout',
    loadComponent: () =>
      import('./features/payment/checkout/checkout.component').then(
        m => m.CheckoutComponent
      )
  },
  {
    path: 'payment/checkout',
    redirectTo: 'booking/checkout',
    pathMatch: 'full'
  },
  {
    path: 'tickets/boarding-pass/:reference',
    loadComponent: () =>
      import('./features/ticket/boarding-pass/boarding-pass.component').then(
        m => m.BoardingPassComponent
      )
  },
  {
    path: 'tickets/my-tickets',
    loadComponent: () =>
      import('./features/ticket/my-tickets/my-tickets.component').then(
        m => m.MyTicketsComponent
      )
  },
  {
    path: 'tickets/history',
    loadComponent: () =>
      import('./features/ticket/my-tickets/my-tickets.component').then(
        m => m.MyTicketsComponent
      )
  },
  {
    path: 'tracking/live-radar',
    loadComponent: () =>
      import('./features/tracking/flight-radar/flight-radar.component').then(
        m => m.FlightRadarComponent
      )
  },
  {
    path: 'admin/dashboard',
    loadComponent: () =>
      import('./features/admin/admin-dashboard/admin-dashboard.component').then(
        m => m.AdminDashboardComponent
      ),
    canActivate: [adminGuard]
  },
  {
    path: 'support',
    loadComponent: () =>
      import('./features/support/customer-support/customer-support.component').then(
        m => m.CustomerSupportComponent
      ),
    canActivate: [authGuard]
  },
  {
    path: 'customer-support',
    redirectTo: 'support',
    pathMatch: 'full'
  },
  {
    path: 'support/console',
    loadComponent: () =>
      import('./features/admin/support-console/support-console.component').then(
        m => m.SupportConsoleComponent
      ),
    canActivate: [staffGuard]
  },
  {
    path: 'airport/console',
    loadComponent: () =>
      import('./features/admin/airport-console/airport-console.component').then(
        m => m.AirportConsoleComponent
      ),
    canActivate: [staffGuard]
  },
  {
    path: 'aircraft/console',
    loadComponent: () =>
      import('./features/admin/fleet-console/fleet-console.component').then(
        m => m.FleetConsoleComponent
      ),
    canActivate: [staffGuard]
  },
  {
    path: 'fleet/console',
    redirectTo: 'aircraft/console'
  },
  {
    path: 'profile',
    loadComponent: () =>
      import('./features/profile/profile-view/profile-view.component').then(
        m => m.ProfileViewComponent
      ),
    canActivate: [authGuard]
  },
  {
    path: 'auth/login',
    loadComponent: () =>
      import('./features/auth/login/login.component').then(m => m.LoginComponent)
  },
  {
    path: 'auth/register',
    loadComponent: () =>
      import('./features/auth/register/register.component').then(m => m.RegisterComponent)
  },
  {
    path: 'error/404',
    loadComponent: () =>
      import('./features/errors/error-page.component').then(m => m.ErrorPageComponent),
    data: { code: '404' }
  },
  {
    path: 'error/403',
    loadComponent: () =>
      import('./features/errors/error-page.component').then(m => m.ErrorPageComponent),
    data: { code: '403' }
  },
  {
    path: 'error/500',
    loadComponent: () =>
      import('./features/errors/error-page.component').then(m => m.ErrorPageComponent),
    data: { code: '500' }
  },
  {
    path: 'error/503',
    loadComponent: () =>
      import('./features/errors/error-page.component').then(m => m.ErrorPageComponent),
    data: { code: '503' }
  },
  {
    path: '**',
    redirectTo: 'error/404'
  }
];
