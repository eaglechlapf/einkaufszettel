// Wird im <head> geladen, damit beim Start kein heller Blitz entsteht.
(function () {
  var t = localStorage.getItem('theme');
  if (t === 'light' || t === 'dark') document.documentElement.setAttribute('data-theme', t);
})();
