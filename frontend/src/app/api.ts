import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';

export interface Exercise { id: number; name: string; muscleGroup: string | null; equipment: string | null; instructions: string | null; imageUrl: string | null; custom: boolean; }
export interface TemplateItem { exerciseId: number; name: string; imageUrl: string | null; muscleGroup: string | null; targetSets: number | null; targetReps: number | null; }
export interface Template { id: number; name: string; notes: string | null; exerciseCount: number; exercises: TemplateItem[]; }
export interface SetRow { id: number; setNumber: number; reps: number; weightKg: number; warmup: boolean; }
export interface SessionExercise { id: number; exerciseId: number; name: string; imageUrl: string | null; muscleGroup: string | null; position: number; startedAt: string | null; endedAt: string | null; sets: SetRow[]; }
export interface Workout { id: number; name: string; status: 'ACTIVE' | 'FINISHED'; startedAt: string; endedAt: string | null; serverTime: string; exercises: SessionExercise[]; }
export interface Summary { id: number; name: string; startedAt: string; endedAt: string | null; exerciseCount: number; totalSets: number; volumeKg: number; }
export interface AuthRes { token: string; user: { id: number; email: string; displayName: string }; }

export const errMsg = (e: any): string => e?.error?.message ?? (e?.status === 0 ? 'Cannot reach the server.' : 'Something went wrong.');

@Injectable({ providedIn: 'root' })
export class ApiService {
  private http = inject(HttpClient);

  muscles() { return this.http.get<string[]>('/api/muscle-groups'); }
  exercises(q: string, muscle: string, page: number) {
    return this.http.get<Exercise[]>('/api/exercises', { params: { q, muscle, page, size: 40 } });
  }
  createExercise(b: { name: string; muscleGroup: string; equipment: string; instructions?: string }) { return this.http.post<Exercise>('/api/exercises', b); }
  deleteExercise(id: number) { return this.http.delete<void>(`/api/exercises/${id}`); }
  uploadImage(id: number, file: File) { const f = new FormData(); f.append('file', file); return this.http.post<Exercise>(`/api/exercises/${id}/image`, f); }
  lastPerformance(exerciseId: number) { return this.http.get<SetRow[]>(`/api/exercises/${exerciseId}/last-performance`); }

  templates() { return this.http.get<Template[]>('/api/templates'); }
  template(id: number) { return this.http.get<Template>(`/api/templates/${id}`); }
  saveTemplate(id: number | null, b: { name: string; notes: string | null; exercises: { exerciseId: number; targetSets: number | null; targetReps: number | null }[] }) {
    return id ? this.http.put<Template>(`/api/templates/${id}`, b) : this.http.post<Template>('/api/templates', b);
  }
  deleteTemplate(id: number) { return this.http.delete<void>(`/api/templates/${id}`); }

  start(templateId: number | null) { return this.http.post<Workout>('/api/workouts/start', { templateId }); }
  active() { return this.http.get<Workout | null>('/api/workouts/active'); }
  workout(id: number) { return this.http.get<Workout>(`/api/workouts/${id}`); }
  history(page = 0) { return this.http.get<Summary[]>('/api/workouts', { params: { page } }); }
  addExercise(id: number, exerciseId: number) { return this.http.post<Workout>(`/api/workouts/${id}/exercises`, { exerciseId }); }
  startExercise(id: number, seId: number) { return this.http.post<Workout>(`/api/workouts/${id}/exercises/${seId}/start`, {}); }
  finishExercise(id: number, seId: number) { return this.http.post<Workout>(`/api/workouts/${id}/exercises/${seId}/finish`, {}); }
  addSet(id: number, seId: number, b: { reps: number; weightKg: number; warmup: boolean }) { return this.http.post<Workout>(`/api/workouts/${id}/exercises/${seId}/sets`, b); }
  deleteSet(id: number, setId: number) { return this.http.delete<Workout>(`/api/workouts/${id}/sets/${setId}`); }
  finishWorkout(id: number) { return this.http.post<Workout>(`/api/workouts/${id}/finish`, {}); }
  discard(id: number) { return this.http.delete<void>(`/api/workouts/${id}`); }
}
