import { Component, EventEmitter, Input, OnInit, Output, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { of, switchMap } from 'rxjs';
import { ApiService, Exercise, errMsg } from './api';

@Component({
  selector: 'app-exercise-picker',
  standalone: true,
  imports: [FormsModule],
  template: `
    <div class="row" style="margin-bottom:8px">
      <input class="grow" placeholder="Search exercises" [(ngModel)]="q" (ngModelChange)="onSearch()">
      <button (click)="creating = !creating">{{ creating ? 'Cancel' : 'Custom' }}</button>
    </div>

    @if (creating) {
      <div class="card">
        <label for="cn">Exercise name</label>
        <input id="cn" [(ngModel)]="draft.name">
        <label for="cm">Muscle group</label>
        <input id="cm" [(ngModel)]="draft.muscleGroup" list="mg">
        <datalist id="mg">@for (m of muscles; track m) { <option [value]="m"></option> }</datalist>
        <label for="ce">Equipment</label>
        <input id="ce" [(ngModel)]="draft.equipment">
        <label for="cf">Photo (optional)</label>
        <input id="cf" type="file" accept="image/*" (change)="onFile($event)">
        @if (error) { <div class="err">{{ error }}</div> }
        <p><button class="primary big" (click)="save()" [disabled]="!draft.name.trim()">Save exercise</button></p>
      </div>
    }

    <div class="chips">
      <button [class.on]="muscle === ''" (click)="setMuscle('')">All</button>
      @for (m of muscles; track m) { <button [class.on]="muscle === m" (click)="setMuscle(m)">{{ m }}</button> }
    </div>

    @for (x of items; track x.id) {
      <div class="card">
        <div class="row" (click)="tap(x)" style="cursor:pointer">
          @if (x.imageUrl) { <img class="thumb" [src]="x.imageUrl" [alt]="x.name" loading="lazy"> } @else { <div class="thumb"></div> }
          <div class="grow">
            <strong>{{ x.name }}</strong>
            <div class="muted cap">{{ x.muscleGroup }}{{ x.equipment ? ', ' + x.equipment : '' }}{{ x.custom ? ' (yours)' : '' }}</div>
          </div>
          @if (selectable) { <span class="btn primary">Add</span> }
        </div>
        @if (!selectable && expanded === x.id) {
          <p class="muted" style="white-space:pre-line">{{ x.instructions || 'No instructions.' }}</p>
          @if (x.custom) { <button class="danger" (click)="remove(x)">Delete exercise</button> }
        }
      </div>
    } @empty {
      @if (!loading) { <p class="muted">Nothing found. Try another search or add a custom exercise.</p> }
    }
    @if (more) { <button class="big" (click)="next()" [disabled]="loading">Load more</button> }
  `,
})
export class ExercisePickerComponent implements OnInit {
  private api = inject(ApiService);
  @Input() selectable = false;
  @Output() picked = new EventEmitter<Exercise>();
  q = ''; muscle = ''; items: Exercise[] = []; muscles: string[] = []; page = 0; more = false; loading = false;
  creating = false; draft = { name: '', muscleGroup: '', equipment: '' }; file: File | null = null; error = '';
  expanded: number | null = null;
  private timer: any;

  ngOnInit() { this.api.muscles().subscribe(m => this.muscles = m); this.reload(); }
  onSearch() { clearTimeout(this.timer); this.timer = setTimeout(() => this.reload(), 250); }
  setMuscle(m: string) { this.muscle = m; this.reload(); }
  reload() { this.page = 0; this.items = []; this.load(); }
  next() { this.page++; this.load(); }
  private load() {
    this.loading = true;
    this.api.exercises(this.q, this.muscle, this.page).subscribe({
      next: l => { this.items = [...this.items, ...l]; this.more = l.length === 40; this.loading = false; },
      error: e => { this.error = errMsg(e); this.loading = false; },
    });
  }
  tap(x: Exercise) { if (this.selectable) this.picked.emit(x); else this.expanded = this.expanded === x.id ? null : x.id; }
  onFile(e: Event) { this.file = (e.target as HTMLInputElement).files?.[0] ?? null; }
  save() {
    this.error = '';
    this.api.createExercise(this.draft).pipe(
      switchMap(ex => this.file ? this.api.uploadImage(ex.id, this.file) : of(ex))
    ).subscribe({
      next: ex => {
        this.creating = false; this.draft = { name: '', muscleGroup: '', equipment: '' }; this.file = null;
        if (this.selectable) this.picked.emit(ex); else this.reload();
      },
      error: e => this.error = errMsg(e),
    });
  }
  remove(x: Exercise) {
    if (!confirm(`Delete “${x.name}”?`)) return;
    this.api.deleteExercise(x.id).subscribe({ next: () => this.reload(), error: e => this.error = errMsg(e) });
  }
}

@Component({
  selector: 'app-exercises-page',
  standalone: true,
  imports: [ExercisePickerComponent],
  template: `<main><h1>Exercises</h1><app-exercise-picker /></main>`,
})
export class ExercisesPageComponent {}
