import { Component, OnInit, inject } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { ApiService, Template, Workout, errMsg } from './api';
import { AuthService } from './auth';

@Component({
  selector: 'app-home',
  standalone: true,
  imports: [RouterLink],
  template: `
    <main>
      <h1>Hi, {{ auth.name() }}</h1>
      @if (active) {
        <div class="card live row">
          <div class="grow"><strong>{{ active.name }}</strong><div class="muted">Workout in progress</div></div>
          <a class="btn primary" [routerLink]="['/workout', active.id]">Resume</a>
        </div>
      }
      @if (error) { <div class="err">{{ error }}</div> }
      <h2>Templates</h2>
      @for (t of templates; track t.id) {
        <div class="card row">
          <div class="grow"><strong>{{ t.name }}</strong><div class="muted">{{ t.exerciseCount }} exercises</div></div>
          <a class="btn" [routerLink]="['/templates', t.id]">Edit</a>
          <button class="primary" (click)="start(t.id)" [disabled]="!!active">Start</button>
        </div>
      } @empty {
        <p class="muted">No templates yet. Create one such as “Leg day” and pick its exercises.</p>
      }
      <p><a class="btn" routerLink="/templates/new">New template</a>
         <button (click)="start(null)" [disabled]="!!active" style="margin-left:8px">Start empty workout</button></p>
      <p><button class="link" (click)="auth.logout()">Log out</button></p>
    </main>
  `,
})
export class HomeComponent implements OnInit {
  api = inject(ApiService); auth = inject(AuthService); private router = inject(Router);
  templates: Template[] = []; active: Workout | null = null; error = '';

  ngOnInit() {
    this.api.templates().subscribe(t => this.templates = t);
    this.api.active().subscribe(w => this.active = w);
  }
  start(id: number | null) {
    this.api.start(id).subscribe({ next: w => this.router.navigate(['/workout', w.id]), error: e => this.error = errMsg(e) });
  }
}
