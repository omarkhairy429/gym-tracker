import { DatePipe } from '@angular/common';
import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { ApiService, Exercise, SessionExercise, SetRow, Workout, errMsg } from './api';
import { ExercisePickerComponent } from './exercise-picker.component';

@Component({
  selector: 'app-workout',
  standalone: true,
  imports: [FormsModule, DatePipe, ExercisePickerComponent],
  template: `
    @if (w) {
    <main>
      <div class="row">
        <div class="grow">
          <h1 style="margin:0">{{ w.name }}</h1>
          <div class="muted">{{ w.startedAt | date:'EEE d MMM, HH:mm' }}</div>
        </div>
        @if (!readonly) { <div class="timer" title="Total workout time">{{ fmt(secs(w.startedAt, null)) }}</div> }
        @else { <div class="num"><strong>{{ fmt(secs(w.startedAt, w.endedAt)) }}</strong><div class="muted">{{ volume() }} kg lifted</div></div> }
      </div>
      @if (error) { <div class="err">{{ error }}</div> }

      <h2>Exercises</h2>
      @for (ex of w.exercises; track ex.id) {
        <div class="card" [class.live]="running(ex)" [class.done]="!!ex.endedAt">
          <div class="row" (click)="open(ex)" style="cursor:pointer">
            @if (ex.imageUrl) { <img class="thumb" [src]="ex.imageUrl" [alt]="ex.name"> } @else { <div class="thumb"></div> }
            <div class="grow">
              <strong>{{ ex.name }}</strong>
              <div class="muted">{{ ex.sets.length }} sets{{ ex.endedAt ? ' · done' : '' }}</div>
            </div>
            @if (running(ex)) { <div class="timer">{{ fmt(secs(ex.startedAt, null)) }}</div> }
            @else if (ex.startedAt && ex.endedAt) { <div class="num muted">{{ fmt(secs(ex.startedAt, ex.endedAt)) }}</div> }
          </div>

          @if (active === ex.id || readonly) {
            @for (s of ex.sets; track s.id) {
              <div class="row num" style="padding:6px 0;border-top:1px solid var(--line)">
                <span class="grow">Set {{ s.setNumber }}{{ s.warmup ? ' (warm-up)' : '' }}</span>
                <strong>{{ s.weightKg }} kg × {{ s.reps }}</strong>
                @if (!readonly) { <button class="link danger" (click)="delSet(s)" aria-label="Delete set">Delete</button> }
              </div>
            }
          }

          @if (active === ex.id && !readonly) {
            @if (!ex.startedAt || ex.endedAt) {
              <p><button class="primary big" (click)="startEx(ex)">{{ ex.endedAt ? 'Resume exercise' : 'Start exercise' }}</button></p>
            } @else {
              @if (last.length) { <p class="muted num">Last time: {{ lastText() }}</p> }
              <label>Weight (kg)</label>
              <div class="stepper">
                <button (click)="kg = Math.max(0, kg - 2.5)">−</button>
                <input type="number" inputmode="decimal" step="0.5" [(ngModel)]="kg">
                <button (click)="kg = kg + 2.5">+</button>
              </div>
              <label>Reps</label>
              <div class="stepper">
                <button (click)="reps = Math.max(0, reps - 1)">−</button>
                <input type="number" inputmode="numeric" [(ngModel)]="reps">
                <button (click)="reps = reps + 1">+</button>
              </div>
              <label style="display:flex;gap:8px;align-items:center"><input type="checkbox" style="width:auto;min-height:0" [(ngModel)]="warmup"> Warm-up set</label>
              <p><button class="primary big" (click)="logSet(ex)">Log set</button></p>
              @if (restFrom) { <p class="num muted">Rest: {{ fmt(restSecs()) }}</p> }
              <button (click)="finishEx(ex)">Finish exercise</button>
            }
          }
        </div>
      } @empty {
        <p class="muted">No exercises yet. Add one below.</p>
      }

      @if (!readonly) {
        <button class="big" (click)="picking = true">Add exercise</button>
        <p><button class="primary big" (click)="finishWorkout()">Finish workout</button></p>
        <p><button class="danger" (click)="discard()">Discard workout</button></p>
      }
    </main>
    }

    @if (picking) {
      <div class="sheet">
        <div class="row"><h1 class="grow">Add exercise</h1><button (click)="picking = false">Close</button></div>
        <app-exercise-picker [selectable]="true" (picked)="addEx($event)" />
      </div>
    }
  `,
})
export class WorkoutComponent implements OnInit, OnDestroy {
  private api = inject(ApiService); private route = inject(ActivatedRoute); private router = inject(Router);
  Math = Math;
  w: Workout | null = null; active: number | null = null; offset = 0; now = Date.now();
  reps = 10; kg = 20; warmup = false; last: SetRow[] = []; restFrom: number | null = null;
  picking = false; error = '';
  private tick: any; private lock: any;
  private onVisible = () => { if (document.visibilityState === 'visible') this.acquireLock(); };

  get readonly() { return this.w?.status !== 'ACTIVE'; }

  ngOnInit() {
    const id = +this.route.snapshot.paramMap.get('id')!;
    this.api.workout(id).subscribe({
      next: w => { this.apply(w); this.open(w.exercises.find(e => this.running(e)) ?? null); },
      error: e => this.error = errMsg(e),
    });
    this.tick = setInterval(() => this.now = Date.now(), 1000);
    this.acquireLock();
    document.addEventListener('visibilitychange', this.onVisible);
  }
  ngOnDestroy() {
    clearInterval(this.tick);
    document.removeEventListener('visibilitychange', this.onVisible);
    this.lock?.release?.().catch(() => {});
  }
  private async acquireLock() { try { this.lock = await (navigator as any).wakeLock?.request('screen'); } catch { /* not supported */ } }

  private apply(w: Workout) { this.w = w; this.offset = Date.parse(w.serverTime) - Date.now(); this.error = ''; }
  running(ex: SessionExercise) { return !!ex.startedAt && !ex.endedAt; }

  /** Elapsed seconds computed from stored timestamps, so it survives reloads and phone lock. */
  secs(from: string | null, to: string | null) {
    if (!from) return 0;
    const end = to ? Date.parse(to) : this.now + this.offset;
    return Math.max(0, Math.floor((end - Date.parse(from)) / 1000));
  }
  restSecs() { return this.restFrom ? Math.floor((this.now - this.restFrom) / 1000) : 0; }
  fmt(s: number) {
    const h = Math.floor(s / 3600), m = Math.floor((s % 3600) / 60), sec = s % 60;
    const p = (n: number) => String(n).padStart(2, '0');
    return h ? `${h}:${p(m)}:${p(sec)}` : `${p(m)}:${p(sec)}`;
  }
  volume() {
    return Math.round((this.w?.exercises ?? []).flatMap(e => e.sets).filter(s => !s.warmup).reduce((a, s) => a + s.reps * s.weightKg, 0));
  }
  lastText() { return this.last.filter(s => !s.warmup).map(s => `${s.weightKg} kg × ${s.reps}`).join(', '); }

  open(ex: SessionExercise | null) {
    this.restFrom = null; this.last = [];
    if (!ex) { this.active = null; return; }
    this.active = this.active === ex.id && !this.running(ex) ? null : ex.id;
    if (this.active === null) return;
    const mine = ex.sets[ex.sets.length - 1];
    if (mine) { this.kg = mine.weightKg; this.reps = mine.reps; }
    this.api.lastPerformance(ex.exerciseId).subscribe(l => {
      this.last = l;
      const ref = l.filter(s => !s.warmup).pop();
      if (!mine && ref) { this.kg = ref.weightKg; this.reps = ref.reps; }
    });
  }

  private run(call: ReturnType<ApiService['finishWorkout']>, then?: (w: Workout) => void) {
    call.subscribe({ next: w => { this.apply(w); then?.(w); }, error: e => this.error = errMsg(e) });
  }
  startEx(ex: SessionExercise) { this.run(this.api.startExercise(this.w!.id, ex.id)); }
  finishEx(ex: SessionExercise) { this.run(this.api.finishExercise(this.w!.id, ex.id), () => { this.active = null; this.restFrom = null; }); }
  logSet(ex: SessionExercise) {
    this.run(this.api.addSet(this.w!.id, ex.id, { reps: this.reps, weightKg: this.kg, warmup: this.warmup }),
      () => { this.restFrom = Date.now(); this.warmup = false; });
  }
  delSet(s: SetRow) { this.run(this.api.deleteSet(this.w!.id, s.id)); }
  addEx(x: Exercise) { this.picking = false; this.run(this.api.addExercise(this.w!.id, x.id)); }
  finishWorkout() {
    if (confirm('Finish this workout?')) this.run(this.api.finishWorkout(this.w!.id), () => this.router.navigate(['/history']));
  }
  discard() {
    if (confirm('Discard this workout? Everything you logged is deleted.'))
      this.api.discard(this.w!.id).subscribe({ next: () => this.router.navigate(['/']), error: e => this.error = errMsg(e) });
  }
}
