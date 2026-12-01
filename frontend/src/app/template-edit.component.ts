import { Component, OnInit, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { ApiService, Exercise, TemplateItem, errMsg } from './api';
import { ExercisePickerComponent } from './exercise-picker.component';

@Component({
  selector: 'app-template-edit',
  standalone: true,
  imports: [FormsModule, ExercisePickerComponent],
  template: `
    <main>
      <h1>{{ id ? 'Edit template' : 'New template' }}</h1>
      <label for="tn">Template name</label>
      <input id="tn" [(ngModel)]="name" placeholder="Leg day">

      <h2>Exercises</h2>
      @for (it of items; track $index) {
        <div class="card">
          <div class="row">
            @if (it.imageUrl) { <img class="thumb" [src]="it.imageUrl" [alt]="it.name"> } @else { <div class="thumb"></div> }
            <div class="grow"><strong>{{ it.name }}</strong><div class="muted cap">{{ it.muscleGroup }}</div></div>
            <button (click)="move($index, -1)" [disabled]="$first" aria-label="Move up">↑</button>
            <button (click)="move($index, 1)" [disabled]="$last" aria-label="Move down">↓</button>
          </div>
          <div class="row" style="margin-top:8px">
            <div class="grow"><label>Sets</label><input type="number" min="1" [(ngModel)]="it.targetSets"></div>
            <div class="grow"><label>Reps</label><input type="number" min="1" [(ngModel)]="it.targetReps"></div>
            <button class="danger" (click)="items.splice($index, 1)" style="align-self:flex-end">Remove</button>
          </div>
        </div>
      } @empty {
        <p class="muted">Add exercises from the library, or create your own.</p>
      }
      <button class="big" (click)="picking = true">Add exercise</button>

      @if (error) { <div class="err">{{ error }}</div> }
      <p><button class="primary big" (click)="save()" [disabled]="!name.trim()">Save template</button></p>
      @if (id) { <p><button class="danger" (click)="remove()">Delete template</button></p> }
    </main>

    @if (picking) {
      <div class="sheet">
        <div class="row"><h1 class="grow">Add exercise</h1><button (click)="picking = false">Close</button></div>
        <app-exercise-picker [selectable]="true" (picked)="add($event)" />
      </div>
    }
  `,
})
export class TemplateEditComponent implements OnInit {
  private api = inject(ApiService); private route = inject(ActivatedRoute); private router = inject(Router);
  id: number | null = null; name = ''; items: TemplateItem[] = []; picking = false; error = '';

  ngOnInit() {
    const p = this.route.snapshot.paramMap.get('id');
    if (p && p !== 'new') {
      this.id = +p;
      this.api.template(this.id).subscribe({ next: t => { this.name = t.name; this.items = t.exercises; }, error: e => this.error = errMsg(e) });
    }
  }
  add(x: Exercise) {
    this.items.push({ exerciseId: x.id, name: x.name, imageUrl: x.imageUrl, muscleGroup: x.muscleGroup, targetSets: 3, targetReps: 10 });
    this.picking = false;
  }
  move(i: number, d: number) { const j = i + d; [this.items[i], this.items[j]] = [this.items[j], this.items[i]]; }
  save() {
    const body = { name: this.name, notes: null, exercises: this.items.map(i => ({ exerciseId: i.exerciseId, targetSets: i.targetSets || null, targetReps: i.targetReps || null })) };
    this.api.saveTemplate(this.id, body).subscribe({ next: () => this.router.navigate(['/']), error: e => this.error = errMsg(e) });
  }
  remove() {
    if (confirm('Delete this template? Past workouts stay in your history.'))
      this.api.deleteTemplate(this.id!).subscribe({ next: () => this.router.navigate(['/']), error: e => this.error = errMsg(e) });
  }
}
