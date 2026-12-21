(function () {
  let deferredPrompt = null;

  if ("serviceWorker" in navigator) {
    window.addEventListener("load", () => {
      navigator.serviceWorker.register("/sw.js").catch(() => {});
    });
  }

  function updateInstallButtons(visible) {
    document.querySelectorAll("[data-pwa-install]").forEach((btn) => {
      btn.classList.toggle("d-none", !visible);
    });
  }

  window.addEventListener("beforeinstallprompt", (e) => {
    e.preventDefault();
    deferredPrompt = e;
    updateInstallButtons(true);
  });

  window.addEventListener("appinstalled", () => {
    deferredPrompt = null;
    updateInstallButtons(false);
    if (window.PrintFlowApi) {
      PrintFlowApi.toast("PrintFlow installed! Launch it from your home screen or desktop.", "success");
    }
  });

  window.installPrintFlowApp = async function () {
    if (deferredPrompt) {
      deferredPrompt.prompt();
      const { outcome } = await deferredPrompt.userChoice;
      if (outcome === "accepted") {
        deferredPrompt = null;
        updateInstallButtons(false);
      }
      return;
    }
    const isStandalone = window.matchMedia("(display-mode: standalone)").matches || window.navigator.standalone;
    if (isStandalone) {
      PrintFlowApi.toast("PrintFlow is already installed as an app.", "info");
    } else {
      PrintFlowApi.toast("Use your browser menu → 'Install PrintFlow' or 'Add to Home Screen'.", "info");
    }
  };
})();
