import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterOutlet, Router, NavigationEnd } from '@angular/router';
import { filter } from 'rxjs/operators';
import { SidebarComponent } from './shared/components/sidebar/sidebar.component';
import { NavbarComponent } from './shared/components/navbar/navbar.component';
import { ToastComponent } from './shared/components/toast/toast.component';
import { FooterComponent } from './shared/components/footer/footer.component';

@Component({
    selector: 'app-root',
    imports: [CommonModule, RouterOutlet, SidebarComponent, NavbarComponent, ToastComponent, FooterComponent],
    templateUrl: './app.component.html',
    styleUrl: './app.component.css'
})
export class AppComponent {
  private router = inject(Router);
  public currentUrl = typeof window !== 'undefined' ? window.location.pathname : '';

  constructor() {
    this.router.events.pipe(
      filter(event => event instanceof NavigationEnd)
    ).subscribe((event: any) => {
      this.currentUrl = event.urlAfterRedirects || event.url;
    });
  }

  public isLandingOrAuthPage(): boolean {
    const path = (this.currentUrl || (typeof window !== 'undefined' ? window.location.pathname : '')).split('?')[0];
    return path === '/' ||
           path === '' ||
           path.startsWith('/auth') ||
           path.startsWith('/error');
  }

  public isLandingPage(): boolean {
    const path = (this.currentUrl || (typeof window !== 'undefined' ? window.location.pathname : '')).split('?')[0];
    return path === '/' || path === '';
  }

  public isAuthPage(): boolean {
    const path = (this.currentUrl || (typeof window !== 'undefined' ? window.location.pathname : '')).split('?')[0];
    return path.startsWith('/auth');
  }
}

