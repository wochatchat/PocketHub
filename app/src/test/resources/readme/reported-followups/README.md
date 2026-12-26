# Reported README regressions, 2026-12-13

- `librepods/README.md`: `librepods-org/librepods@89356c08cea3db0b6b54792d9329d09a87cc85fa`, original GPL-3.0-or-later README and license. Eleven public supporter avatars are fixed snapshots; image URLs, sizes, and SHA-256 are in `librepods/images.json`.
- `omniroute/`: all sixteen `docs/diagrams/*.svg` images referenced by the existing original README fixture at `cheaper-inference/OmniRoute@68b36bec98bfa031d391f89472a7f9b1d0182e0d`. Original README, MIT license, and source record remain in `../screenshot-regressions/omniroute/`. Original URL, file length, and SHA-256 are in `omniroute/images.json`.

These reproduce the supporter link markup leak and image failures under The Promise / Why OmniRoute?. The source images are used unchanged to exercise the actual request, decoder, and Compose paths. Remote availability remains a separate device/network check.
