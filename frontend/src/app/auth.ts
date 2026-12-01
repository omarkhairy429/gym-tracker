import { HttpInterceptorFn } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { HttpClient } from '@angular/common/http';
import { catchError, tap, throwError } from 'rxjs';
import { AuthRes } from './api';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private http = inject(HttpClient);
  private router = inject(Router);
  token = signal<string | null>(localStorage.getItem('gym_token'));
  name = signal(localStorage.getItem('gym_name') ?? '');
  isLoggedIn = computed(() => !!this.token());

  login(email: string, password: string) {
    return this.http.post<AuthRes>('/api/auth/login', { email, password }).pipe(tap(r => this.save(r)));
  }
  register(email: string, password: string, displayName: string) {
    return this.http.post<AuthRes>('/api/auth/register', { email, password, displayName }).pipe(tap(r => this.save(r)));
  }
  logout() {
    localStorage.removeItem('gym_token'); localStorage.removeItem('gym_name');
    this.token.set(null); this.name.set('');
    this.router.navigate(['/login']);
  }
  private save(r: AuthRes) {
    localStorage.setItem('gym_token', r.token); localStorage.setItem('gym_name', r.user.displayName);
    this.token.set(r.token); this.name.set(r.user.displayName);
  }
}

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const isAuthCall = req.url.startsWith('/api/auth');
  const t = auth.token();
  const r = t && req.url.startsWith('/api') && !isAuthCall ? req.clone({ setHeaders: { Authorization: `Bearer ${t}` } }) : req;
  return next(r).pipe(catchError(e => {
    if (e.status === 401 && !isAuthCall) auth.logout();
    return throwError(() => e);
  }));
};

export const authGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  return auth.isLoggedIn() ? true : inject(Router).createUrlTree(['/login']);
};
