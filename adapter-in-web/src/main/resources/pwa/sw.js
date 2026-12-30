// Service worker of the Family Wall web app.
//
// - App shell (CSS, JS, fonts, icons) is precached in a cache named after the build version. A new release ships a new
//   version, so the browser installs a new worker, which drops the caches of older versions on activation.
// - Pages are always loaded from the network (they carry personal data and the CSRF token, so they are never cached);
//   only when the network is unavailable the precached offline hint is shown instead.
// - Everything else, in particular /api/** (authenticated JSON, server-sent events) and form posts, is not touched.
// - Web Push messages are shown as notifications; tapping one focuses an open window of the app (or opens one) at the linked page.
'use strict';

var VERSION = '__APP_VERSION__';
var CACHE_PREFIX = 'family-wall-shell-';
var CACHE_NAME = CACHE_PREFIX + VERSION;
var OFFLINE_URL = '/offline.html';
var SHELL_URLS = [
  OFFLINE_URL,
  '/favicon.svg',
  '/apple-touch-icon.png',
  '/icons/icon-192.png',
  '/icons/icon-512.png',
  '/sw-register.js',
  '/dashboard/theme.js',
  '/dashboard/loading.js',
  '/dashboard/base.css',
  '/dashboard/shell.css',
  '/dashboard/gear-menu.css',
  '/dashboard/gear-menu.js',
  '/dashboard/dashboard.css',
  '/dashboard/dashboard.js',
  '/dashboard/planning.css',
  '/dashboard/planning.js',
  '/dashboard/figtree.woff2',
  '/sse-utils.js',
  '/theme-utils.js',
  '/settings-utils.js',
  '/webjars/bootstrap/css/bootstrap.min.css',
  '/webjars/bootstrap/js/bootstrap.bundle.min.js',
  '/webjars/bootstrap-icons/font/bootstrap-icons.css',
  '/webjars/marked/lib/marked.umd.js'
];
var SHELL_PATH = /^\/(dashboard|icons|webjars)\/|^\/[\w-]+\.(css|js|svg|png|woff2)$/;
// Scripts and styles change with every release and must match the page and API of that release: always ask the network
// first and fall back to the cache only offline. Fonts and icons rarely change and are answered from the cache right away.
var CODE_PATH = /\.(js|css)$/;
var NEVER_HANDLED_PATH = /^\/(api|q|login|logout)(\/|$)|^\/sw\.js$|^\/manifest\.webmanifest$/;

self.addEventListener('install', function (event) {
  event.waitUntil(
    caches.open(CACHE_NAME).then(function (cache) {
      // The offline hint is required; a single missing asset must not block the update to a new release.
      return cache.add(new Request(OFFLINE_URL, { cache: 'reload' })).then(function () {
        return Promise.all(SHELL_URLS.slice(1).map(function (url) {
          return cache.add(new Request(url, { cache: 'reload' })).catch(function () {});
        }));
      });
    }).then(function () {
      return self.skipWaiting();
    })
  );
});

self.addEventListener('activate', function (event) {
  event.waitUntil(
    caches.keys().then(function (keys) {
      return Promise.all(keys.filter(function (key) {
        return key.indexOf(CACHE_PREFIX) === 0 && key !== CACHE_NAME;
      }).map(function (key) {
        return caches.delete(key);
      }));
    }).then(function () {
      return self.clients.claim();
    })
  );
});

self.addEventListener('fetch', function (event) {
  var request = event.request;
  if (request.method !== 'GET') {
    return;
  }
  var url = new URL(request.url);
  if (url.origin !== self.location.origin || NEVER_HANDLED_PATH.test(url.pathname)) {
    return;
  }
  if (request.mode === 'navigate') {
    event.respondWith(fetch(request).catch(function () {
      return caches.match(OFFLINE_URL, { cacheName: CACHE_NAME });
    }));
    return;
  }
  if (CODE_PATH.test(url.pathname)) {
    event.respondWith(networkFirst(request));
    return;
  }
  if (SHELL_PATH.test(url.pathname)) {
    event.respondWith(staleWhileRevalidate(event, request));
  }
});

function networkFirst(request) {
  return caches.open(CACHE_NAME).then(function (cache) {
    return fetch(request).then(function (response) {
      if (response.ok && response.type === 'basic') {
        return cache.put(request, response.clone()).then(function () {
          return response;
        });
      }
      return response;
    }).catch(function () {
      return cache.match(request).then(function (cached) {
        return cached || Response.error();
      });
    });
  });
}

// Answer from the versioned cache right away and refresh the entry in the background, so the wall starts instantly and
// still picks up asset changes within one release.
function staleWhileRevalidate(event, request) {
  return caches.open(CACHE_NAME).then(function (cache) {
    return cache.match(request).then(function (cached) {
      var refresh = fetch(request).then(function (response) {
        if (response.ok && response.type === 'basic') {
          return cache.put(request, response.clone()).then(function () {
            return response;
          });
        }
        return response;
      });
      if (cached) {
        event.waitUntil(refresh.catch(function () {}));
        return cached;
      }
      return refresh;
    });
  });
}

var DEFAULT_NOTIFICATION_URL = '/ui/dashboard';

self.addEventListener('push', function (event) {
  var data = {};
  try {
    data = event.data ? event.data.json() : {};
  } catch (e) {
    data = { body: event.data ? event.data.text() : '' };
  }
  event.waitUntil(self.registration.showNotification(data.title || 'Family Wall', {
    body: data.body || '',
    tag: data.tag || undefined,
    icon: '/icons/icon-192.png',
    badge: '/icons/icon-192.png',
    data: { url: data.link || DEFAULT_NOTIFICATION_URL }
  }));
});

self.addEventListener('notificationclick', function (event) {
  event.notification.close();
  var target = new URL((event.notification.data && event.notification.data.url) || DEFAULT_NOTIFICATION_URL, self.location.origin);
  // only ever navigate within the app
  var url = target.origin === self.location.origin ? target.href : new URL(DEFAULT_NOTIFICATION_URL, self.location.origin).href;
  event.waitUntil(
    self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then(function (clients) {
      for (var i = 0; i < clients.length; i++) {
        var client = clients[i];
        if (new URL(client.url).origin === self.location.origin && 'focus' in client) {
          return client.focus().then(function (focused) {
            var windowClient = focused || client;
            return 'navigate' in windowClient ? windowClient.navigate(url) : windowClient;
          });
        }
      }
      return self.clients.openWindow(url);
    })
  );
});
