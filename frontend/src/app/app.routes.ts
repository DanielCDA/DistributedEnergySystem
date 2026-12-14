import { Routes } from '@angular/router';
import { CentralPage } from './central/central';
import { Dashboard } from './dashboard/dashboard';
import { NodePage } from './node/node';

export const routes: Routes = [
  { path: '', component: Dashboard, title: 'Rede · Energia distribuída' },
  { path: 'central', component: CentralPage, title: 'Central · Energia distribuída' },
  { path: 'nos/:nodeId', component: NodePage, title: 'Nó · Energia distribuída' },
  { path: '**', redirectTo: '' },
];
