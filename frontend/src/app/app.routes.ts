import { Routes } from '@angular/router';
import { authGuard } from './auth';

export const routes: Routes = [
  { path: 'login', loadComponent: () => import('./login.component').then(m => m.LoginComponent) },
  { path: '', canActivate: [authGuard], loadComponent: () => import('./home.component').then(m => m.HomeComponent) },
  { path: 'exercises', canActivate: [authGuard], loadComponent: () => import('./exercise-picker.component').then(m => m.ExercisesPageComponent) },
  { path: 'templates/:id', canActivate: [authGuard], loadComponent: () => import('./template-edit.component').then(m => m.TemplateEditComponent) },
  { path: 'workout/:id', canActivate: [authGuard], loadComponent: () => import('./workout.component').then(m => m.WorkoutComponent) },
  { path: 'history', canActivate: [authGuard], loadComponent: () => import('./history.component').then(m => m.HistoryComponent) },
  { path: '**', redirectTo: '' },
];
