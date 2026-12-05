import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { ThemeService } from '../../../core/services/theme.service';
import { AuthService } from '../../../core/services/auth.service';
import { IconComponent } from '../icon/icon.component';

@Component({
    selector: 'app-footer',
    imports: [CommonModule, RouterModule, IconComponent],
    templateUrl: './footer.component.html',
    styleUrl: './footer.component.css'
})
export class FooterComponent {
  public themeService = inject(ThemeService);
  public authService = inject(AuthService);
  public currentYear = new Date().getFullYear();
}
