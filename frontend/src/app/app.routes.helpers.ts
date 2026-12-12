import { Route, Routes } from '@angular/router';
import { authGuard } from './core/auth.guard';
import { routes } from './app.routes';

/** Authenticated AppShell layout route (children hold feature pages). */
export function shellRoute(all: Routes = routes): Route {
  const shell = all.find((entry) => entry.canActivate?.includes(authGuard) && entry.children?.length);
  if (!shell) {
    throw new Error('AppShell layout route not found');
  }
  return shell;
}

export function shellChildren(all: Routes = routes): Route[] {
  return shellRoute(all).children ?? [];
}

export function findShellChild(path: string, all: Routes = routes): Route | undefined {
  return shellChildren(all).find((entry) => entry.path === path);
}
