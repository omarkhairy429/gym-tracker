import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './auth';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <router-outlet />
    @if (auth.isLoggedIn()) {
      <nav class="tabs">
        <a routerLink="/" routerLinkActive="on" [routerLinkActiveOptions]="{exact: true}">Workout</a>
        <a routerLink="/exercises" routerLinkActive="on">Exercises</a>
        <a routerLink="/history" routerLinkActive="on">History</a>
      </nav>
    }
  `,
})
export class AppComponent { auth = inject(AuthService); }
