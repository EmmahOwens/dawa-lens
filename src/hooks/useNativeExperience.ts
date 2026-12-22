import { useEffect } from "react";

/**
 * Synchronizes the browser `<meta name="theme-color">` across Light, Dark, and
 * Adaptive Mood themes for installed PWAs and mobile browser chrome.
 */
export function useNativeExperience() {
  useEffect(() => {
    const root = document.documentElement;

    const syncChromeColors = () => {
      const isDark = root.classList.contains("dark");
      const bgColor = isDark ? "#000000" : "#ffffff";

      let meta = document.querySelector<HTMLMetaElement>(
        'meta[name="theme-color"][data-dynamic="true"]'
      );
      if (!meta) {
        meta = document.createElement("meta");
        meta.name = "theme-color";
        meta.setAttribute("data-dynamic", "true");
        document.head.appendChild(meta);
      }
      meta.content = bgColor;
    };

    syncChromeColors();

    const themeObserver = new MutationObserver(() => {
      syncChromeColors();
    });
    themeObserver.observe(root, {
      attributes: true,
      attributeFilter: ["class", "data-mood"],
    });

    return () => {
      themeObserver.disconnect();
    };
  }, []);
}
