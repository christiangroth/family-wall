// Registers the service worker and keeps the installed web app on the current release: the wall runs for days without
// navigating, so it checks for a new worker regularly and reloads once a new version has taken over.
(function () {
  if (!('serviceWorker' in navigator)) {
    return;
  }
  var UPDATE_INTERVAL_MS = 60 * 60 * 1000;
  var hadController = !!navigator.serviceWorker.controller;
  var reloading = false;
  navigator.serviceWorker.addEventListener('controllerchange', function () {
    // The very first installation takes control without a release change, no reload needed then.
    if (!hadController) {
      hadController = true;
      return;
    }
    if (!reloading) {
      reloading = true;
      window.location.reload();
    }
  });
  window.addEventListener('load', function () {
    navigator.serviceWorker.register('/sw.js', { scope: '/' }).then(function (registration) {
      var update = function () {
        registration.update().catch(function () {});
      };
      setInterval(update, UPDATE_INTERVAL_MS);
      document.addEventListener('visibilitychange', function () {
        if (document.visibilityState === 'visible') {
          update();
        }
      });
    }).catch(function () {});
  });
})();
