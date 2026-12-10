import { HttpInterceptorFn } from '@angular/common/http';

function readCookie(name: string): string | null {
  const match = document.cookie.match(new RegExp('(?:^|; )' + name.replace(/([$?*|{}()\[\]\\/+^])/g, '\\$1') + '=([^;]*)'));
  return match ? decodeURIComponent(match[1]) : null;
}

export const xsrfInterceptor: HttpInterceptorFn = (request, next) => {
  const method = request.method.toUpperCase();
  if (method === 'GET' || method === 'HEAD' || method === 'OPTIONS') return next(request);
  const token = readCookie('XSRF-TOKEN');
  if (!token || request.headers.has('X-XSRF-TOKEN')) return next(request);
  return next(request.clone({ setHeaders: { 'X-XSRF-TOKEN': token } }));
};
