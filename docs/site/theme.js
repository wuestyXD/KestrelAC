(function () {
  var STORAGE_KEY = "kestrelac-theme";
  var root = document.documentElement;
  var button = document.getElementById("theme-toggle");

  function systemPrefersDark() {
    return window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches;
  }

  function effectiveTheme() {
    var stored = localStorage.getItem(STORAGE_KEY);
    if (stored === "dark" || stored === "light") {
      return stored;
    }
    return systemPrefersDark() ? "dark" : "light";
  }

  function applyStoredTheme() {
    var stored = localStorage.getItem(STORAGE_KEY);
    if (stored === "dark" || stored === "light") {
      root.setAttribute("data-theme", stored);
    } else {
      root.removeAttribute("data-theme");
    }
  }

  function applyButton() {
    if (!button) {
      return;
    }
    var theme = effectiveTheme();
    button.setAttribute("data-icon", theme);
    button.setAttribute("aria-label", theme === "dark" ? "Switch to light mode" : "Switch to dark mode");
  }

  applyStoredTheme();

  document.addEventListener("DOMContentLoaded", function () {
    applyButton();

    if (button) {
      button.addEventListener("click", function () {
        var next = effectiveTheme() === "dark" ? "light" : "dark";
        localStorage.setItem(STORAGE_KEY, next);
        root.setAttribute("data-theme", next);
        applyButton();
      });
    }

    var media = window.matchMedia ? window.matchMedia("(prefers-color-scheme: dark)") : null;
    if (media && media.addEventListener) {
      media.addEventListener("change", function () {
        if (!localStorage.getItem(STORAGE_KEY)) {
          applyButton();
        }
      });
    }

    var nav = document.getElementById("doc-nav");
    var toggle = document.getElementById("nav-toggle");
    if (nav && toggle) {
      var setOpen = function (open) {
        nav.classList.toggle("is-open", open);
        toggle.setAttribute("aria-expanded", open ? "true" : "false");
        toggle.setAttribute("aria-label", open ? "Close navigation" : "Open navigation");
      };

      toggle.addEventListener("click", function () {
        setOpen(!nav.classList.contains("is-open"));
      });

      document.addEventListener("keydown", function (event) {
        if (event.key === "Escape" && nav.classList.contains("is-open")) {
          setOpen(false);
          toggle.focus();
        }
      });
    }
  });
})();
