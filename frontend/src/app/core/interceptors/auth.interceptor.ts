import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthService } from '../services/auth.service';
import { ToastService } from '../services/toast.service';

const PUBLIC_AUTH_PATHS = ['/auth/login', '/auth/register', '/auth/forgot-password', '/auth/reset-password'];

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const authService = inject(AuthService);
  const toast = inject(ToastService);
  const router = inject(Router);

  const isApiCall = req.url.startsWith(environment.apiUrl);
  const isPublicAuth = PUBLIC_AUTH_PATHS.some((path) => req.url.includes(path));
  const token = isApiCall && !isPublicAuth ? authService.getToken() : null;

  const authReq = token
    ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
    : req;

  return next(authReq).pipe(
    catchError((err) => {
      if (isApiCall && !isPublicAuth && err.status === 401 && authService.isAuthenticated()) {
        const currentUrl = router.url;
        const returnUrl = currentUrl && !currentUrl.startsWith('/login') ? currentUrl : undefined;
        authService.logout('/login', returnUrl ? { returnUrl } : undefined);
        toast.info('Votre session a expiré. Veuillez vous reconnecter.');
      }
      return throwError(() => err);
    })
  );
};
