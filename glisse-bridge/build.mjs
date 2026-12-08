// Builds www/glisse-bridge.js + www/glisse-bridge.css from src/index.jsx
import { build } from "esbuild";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import path from "node:path";
const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");

/* glisse animates with springs. SB_MOTION (< 1 = calmer) scales every spring's speed
   (stiffness * k^2, damping * k keeps the same feel, just slower). Default 0.8, localStorage "sb2.mot" overrides. */
const calmSprings = {
  name: "calm-springs",
  setup(b) {
    b.onLoad({ filter: /glisse[\\/]dist[\\/]index\.js$/ }, (a) => {
      let s = readFileSync(a.path, "utf8");
      const a1 = "function createSpring(value, stiffness, damping, paint) {";
      const a2 = "s.stiffness = nextStiffness;\n\t\t\ts.damping = nextDamping;";
      if (!s.includes(a1) || !s.includes(a2)) throw new Error("glisse spring code changed - update build.mjs");
      s = s.replace(a1, a1 + "\n\tconst K = window.SB_MOTION || 1; stiffness *= K * K; damping *= K;")
           .replace(a2, "const K = window.SB_MOTION || 1; s.stiffness = nextStiffness * K * K;\n\t\t\ts.damping = nextDamping * K;");
      /* two WebGL2 contexts + shaders are built the first time a glass bends an <img>/<video>/<canvas> behind it
         (~1 s on a mid phone at launch). The app's glass never needs it (Settings > Glass refraction uses the SVG lens). */
      for (const fn of ["function build() {", "function build$1() {"]) {
        if (!s.includes(fn)) throw new Error("glisse changed: " + fn);
        s = s.replace(fn, fn + "\n\tif (window.SB_WEBGL !== true) return null;");
      }
      /* glisse paints its rims / lenses into canvases at devicePixelRatio (up to 3x = 9x the pixels). On phones that is
         the biggest cost. SB_DENSITY (default 1) renders them at 1x; the rim is a soft line, it is not noticeable. */
      s = s.replace(/Math\.min\(devicePixelRatio \|\| 1, [23]\)/g, "(window.SB_DENSITY || 1)");
      return { contents: s, loader: "js" };
    });
  },
};
await build({
  entryPoints: [path.join(root, "glisse-bridge/src/index.jsx")],
  outfile: path.join(root, "www/glisse-bridge.js"),
  bundle: true, minify: true, format: "iife", target: ["chrome90"],
  jsx: "automatic", legalComments: "none",
  define: { "process.env.NODE_ENV": '"production"' },
  loader: { ".css": "css" }, plugins: [calmSprings],
  logLevel: "info",
});
