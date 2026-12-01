import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { errMsg } from './api';
import { AuthService } from './auth';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [FormsModule],
  template: `
    <main>
      <h1>{{ register ? 'Create your account' : 'Log in' }}</h1>
      <div class="card">
        @if (register) {
          <label for="n">Your name</label>
          <input id="n" [(ngModel)]="name" autocomplete="name">
        }
        <label for="e">Email</label>
        <input id="e" type="email" [(ngModel)]="email" autocomplete="email">
        <label for="p">Password {{ register ? '(8+ characters)' : '' }}</label>
        <input id="p" type="password" [(ngModel)]="password" autocomplete="current-password" (keyup.enter)="submit()">
        @if (error) { <div class="err">{{ error }}</div> }
        <p><button class="primary big" (click)="submit()" [disabled]="busy">{{ register ? 'Sign up' : 'Log in' }}</button></p>
        <button class="link" (click)="register = !register; error = ''">
          {{ register ? 'I already have an account' : 'Create an account' }}
        </button>
      </div>
    </main>
  `,
})
export class LoginComponent {
  private auth = inject(AuthService);
  private router = inject(Router);
  register = false; email = ''; password = ''; name = ''; error = ''; busy = false;

  submit() {
    this.busy = true; this.error = '';
    const call = this.register ? this.auth.register(this.email, this.password, this.name) : this.auth.login(this.email, this.password);
    call.subscribe({
      next: () => this.router.navigate(['/']),
      error: e => { this.error = errMsg(e); this.busy = false; },
    });
  }
}
