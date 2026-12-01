import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, OnInit, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService, Summary } from './api';

@Component({
  selector: 'app-history',
  standalone: true,
  imports: [RouterLink, DatePipe, DecimalPipe],
  template: `
    <main>
      <h1>History</h1>
      @for (w of items; track w.id) {
        <a class="card row" style="color:inherit" [routerLink]="['/workout', w.id]">
          <div class="grow">
            <strong>{{ w.name }}</strong>
            <div class="muted">{{ w.startedAt | date:'EEE d MMM, HH:mm' }}</div>
          </div>
          <div class="num muted" style="text-align:right">
            {{ mins(w) }} min<br>{{ w.totalSets }} sets · {{ w.volumeKg | number:'1.0-0' }} kg
          </div>
        </a>
      } @empty {
        <p class="muted">Finished workouts show up here.</p>
      }
    </main>
  `,
})
export class HistoryComponent implements OnInit {
  private api = inject(ApiService);
  items: Summary[] = [];
  ngOnInit() { this.api.history().subscribe(l => this.items = l); }
  mins(w: Summary) { return w.endedAt ? Math.round((Date.parse(w.endedAt) - Date.parse(w.startedAt)) / 60000) : 0; }
}
